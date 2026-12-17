package es.esports.dao.jbdc;

import es.esports.dao.EquipoDAO;
import es.esports.excepciones.DAOException;
import es.esports.excepciones.DuplicadoException;
import es.esports.excepciones.NoEncontradoException;
import es.esports.excepciones.reglaNegocioException.CampoObligatorioException;
import es.esports.excepciones.reglaNegocioException.JuegoIncompatibleException;
import es.esports.excepciones.reglaNegocioException.ReglaDeNegocioException;
import es.esports.modelo.Equipo;
import es.esports.modelo.Juego;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static es.esports.dao.jbdc.CodigosSQLState.CLAVE_AJENA;
import static es.esports.dao.jbdc.CodigosSQLState.CLAVE_DUPLICADA;

public class EquipoDAOJdbc implements EquipoDAO {

    private static final String COLUMNAS = "nombre, tag, juego, organizacion";

    // ---------- Métodos auxiliares ----------

    private Equipo leerFila(ResultSet rs) throws SQLException, DAOException {
        try {
            return new Equipo(
                    rs.getString("nombre"),
                    rs.getString("tag"),
                    Juego.valueOf(rs.getString("juego")),
                    rs.getString("organizacion"));
        } catch (ReglaDeNegocioException e) {
            // La BD tiene un dato que el modelo no acepta: es un fallo de datos, no del usuario
            throw new DAOException("Datos no válidos en la BD para el equipo " + rs.getString("nombre"), e);
        }
    }

    private List<Equipo> consultar(String sql, String... parametros) throws DAOException {
        List<Equipo> equipos = new ArrayList<>();
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                ps.setString(i + 1, parametros[i]);   // los ? empiezan en 1
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    equipos.add(leerFila(rs));
                }
            }
            return equipos;
        } catch (SQLException e) {
            throw new DAOException("Error al consultar los equipos: " + e.getMessage(), e);
        }
    }

    private String limpiarTexto(String texto) throws CampoObligatorioException {
        if (texto == null || texto.isBlank()) {
            throw new CampoObligatorioException("El texto no puede estar vacío");
        }
        return texto.trim();
    }

    // ---------- CRUD ----------

    @Override
    public void crear(Equipo equipo) throws DuplicadoException, DAOException {
        if (equipo == null) {
            throw new CampoObligatorioException("No puede ser NULO el equipo");
        }
        String sql = "INSERT INTO equipo (" + COLUMNAS + ") VALUES (?, ?, CAST(? AS juego_enum), ?)";
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            ps.setString(1, equipo.getNombre());
            ps.setString(2, equipo.getTag());
            ps.setString(3, equipo.getJuego().name());
            ps.setString(4, equipo.getOrganizacion());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (CLAVE_DUPLICADA.equals(e.getSQLState())) {
                // Puede fallar la clave primaria o la regla "una organización, un equipo por juego"
                if (e.getMessage().contains("uq_equipo_org_juego")) {
                    throw new DuplicadoException("La organización " + equipo.getOrganizacion()
                            + " ya tiene un equipo de " + equipo.getJuego());
                }
                throw new DuplicadoException("equipo " + equipo.getNombre());
            }
            throw new DAOException("Error al crear el equipo " + equipo.getNombre() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public Equipo leer(String nombre) throws NoEncontradoException, DAOException {
        String buscado = limpiarTexto(nombre);
        List<Equipo> equipos = consultar("SELECT " + COLUMNAS + " FROM equipo WHERE LOWER(nombre) = LOWER(?)", buscado);
        if (equipos.isEmpty()) {
            throw new NoEncontradoException("El equipo " + buscado + " no existe");
        }
        return equipos.get(0);
    }

    @Override
    public List<Equipo> leerTodos() throws DAOException {
        return consultar("SELECT " + COLUMNAS + " FROM equipo ORDER BY nombre");
    }

    @Override
    public void actualizar(Equipo equipo) throws NoEncontradoException, DAOException {
        if (equipo == null) {
            throw new CampoObligatorioException("No puede ser NULO el equipo");
        }
        // El nombre es la clave: no se cambia, se usa para encontrar la fila
        String sql = "UPDATE equipo SET tag = ?, juego = CAST(? AS juego_enum), organizacion = ? "
                + "WHERE LOWER(nombre) = LOWER(?)";
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            ps.setString(1, equipo.getTag());
            ps.setString(2, equipo.getJuego().name());
            ps.setString(3, equipo.getOrganizacion());
            ps.setString(4, equipo.getNombre());
            if (ps.executeUpdate() == 0) {
                throw new NoEncontradoException("No se ha encontrado el equipo " + equipo.getNombre());
            }
        } catch (SQLException e) {
            if (CLAVE_DUPLICADA.equals(e.getSQLState())) {
                throw new DAOException("La organización " + equipo.getOrganizacion()
                        + " ya tiene un equipo de " + equipo.getJuego(), e);
            }
            if (CLAVE_AJENA.equals(e.getSQLState())) {
                throw new JuegoIncompatibleException("No se puede cambiar el juego de " + equipo.getNombre()
                        + ": tiene jugadores o torneos de otro juego");
            }
            throw new DAOException("Error al actualizar el equipo " + equipo.getNombre() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void borrar(String nombre) throws NoEncontradoException, DAOException {
        String buscado = limpiarTexto(nombre);
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement("DELETE FROM equipo WHERE LOWER(nombre) = LOWER(?)")) {
            ps.setString(1, buscado);
            if (ps.executeUpdate() == 0) {
                throw new NoEncontradoException("No se ha encontrado el equipo " + buscado);
            }
        } catch (SQLException e) {
            if (CLAVE_AJENA.equals(e.getSQLState())) {
                // Lo impide la BD: el equipo tiene jugadores, está inscrito en un torneo o tiene partidas.
                // En JSON esto dejaba el nombre "huérfano" en el torneo; aquí no puede pasar.
                throw new ReglaDeNegocioException("No se puede borrar el equipo " + buscado
                        + ": tiene jugadores, está inscrito en un torneo o tiene partidas");
            }
            throw new DAOException("Error al borrar el equipo " + buscado + ": " + e.getMessage(), e);
        }
    }

    // ---------- Operaciones propias ----------

    @Override
    public List<Equipo> equiposPorJuego(Juego juego) throws DAOException {
        if (juego == null) {
            throw new CampoObligatorioException("El juego no puede ser null");
        }
        return consultar("SELECT " + COLUMNAS + " FROM equipo WHERE juego = CAST(? AS juego_enum) ORDER BY nombre",
                juego.name());
    }

    @Override
    public List<Equipo> buscarPorNombre(String texto) throws DAOException {
        String limpio = limpiarTexto(texto);
        // ILIKE = LIKE sin distinguir mayúsculas; '%' delante y detrás = "contiene"
        return consultar("SELECT " + COLUMNAS + " FROM equipo WHERE nombre ILIKE ? ORDER BY nombre",
                "%" + limpio + "%");
    }

    @Override
    public List<Equipo> equiposDeOrganizacion(String organizacion) throws DAOException {
        String limpio = limpiarTexto(organizacion);
        return consultar("SELECT " + COLUMNAS + " FROM equipo WHERE LOWER(organizacion) = LOWER(?) ORDER BY nombre",
                limpio);
    }
}
