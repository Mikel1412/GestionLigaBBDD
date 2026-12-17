package es.esports.dao.jbdc;

import es.esports.dao.TorneoDAO;
import es.esports.excepciones.DAOException;
import es.esports.excepciones.DuplicadoException;
import es.esports.excepciones.NoEncontradoException;
import es.esports.excepciones.reglaNegocioException.CampoObligatorioException;
import es.esports.excepciones.reglaNegocioException.EquipoYaInscritoException;
import es.esports.excepciones.reglaNegocioException.EquiposInsuficientesException;
import es.esports.excepciones.reglaNegocioException.EstadoTorneoException;
import es.esports.excepciones.reglaNegocioException.JuegoIncompatibleException;
import es.esports.excepciones.reglaNegocioException.JugadoresInsuficientesException;
import es.esports.excepciones.reglaNegocioException.PlantillaLlenaException;
import es.esports.excepciones.reglaNegocioException.ReglaDeNegocioException;
import es.esports.modelo.EstadoTorneo;
import es.esports.modelo.Formato;
import es.esports.modelo.Juego;
import es.esports.modelo.Torneo;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import static es.esports.dao.jbdc.CodigosSQLState.*;

/**
 * Implementación de {@link TorneoDAO} sobre PostgreSQL con JDBC.
 * <p>
 * Los equipos inscritos están en la tabla {@code torneo_equipo}.
 * {@link #inscribirEquipo} se hace con la función almacenada inscribir_equipo
 * (sql/02_funciones.sql), llamada con un CallableStatement.
 * Iniciar, finalizar y borrar tocan varias tablas, así que van en una transacción.
 * <p>
 * A diferencia de TorneoDAOJson, no necesita los otros DAO: las consultas sobre
 * jugadores y partidas se hacen con SQL en la misma conexión y transacción.
 */
public class TorneoDAOJdbc implements TorneoDAO {

    private static final String COLUMNAS = "nombre, estado, juego, formato, fechai, fechaf, maxequipos";

    // ---------- Métodos auxiliares ----------

    /** Convierte la fila actual en un Torneo y le carga sus equipos inscritos. */
    private Torneo leerFila(Connection conexion, ResultSet rs) throws SQLException, DAOException {
        String nombre = rs.getString("nombre");
        try {
            Torneo torneo = new Torneo(
                    nombre,
                    Juego.valueOf(rs.getString("juego")),
                    Formato.valueOf(rs.getString("formato")),
                    rs.getDate("fechai").toString(),   // DATE -> "aaaa-mm-dd"
                    rs.getDate("fechaf").toString(),
                    rs.getInt("maxequipos"));
            torneo.setEstado(EstadoTorneo.valueOf(rs.getString("estado")));
            torneo.setEquipos(leerEquipos(conexion, nombre));
            return torneo;
        } catch (ReglaDeNegocioException e) {
            throw new DAOException("Datos no válidos en la BD para el torneo " + nombre, e);
        }
    }

    private List<String> leerEquipos(Connection conexion, String torneo) throws SQLException {
        List<String> equipos = new ArrayList<>();
        try (PreparedStatement ps = conexion.prepareStatement(
                "SELECT equipo FROM torneo_equipo WHERE torneo = ? ORDER BY equipo")) {
            ps.setString(1, torneo);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    equipos.add(rs.getString("equipo"));
                }
            }
        }
        return equipos;
    }

    /** Ejecuta una consulta con los parámetros de texto que lleve y devuelve la lista. */
    private List<Torneo> consultar(String sql, String... parametros) throws DAOException {
        List<Torneo> torneos = new ArrayList<>();
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                ps.setString(i + 1, parametros[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    torneos.add(leerFila(conexion, rs));
                }
            }
            return torneos;
        } catch (SQLException e) {
            throw new DAOException("Error al consultar los torneos: " + e.getMessage(), e);
        }
    }

    /** Lee un torneo dentro de una transacción abierta y bloquea su fila hasta el commit. */
    private Torneo leerParaModificar(Connection conexion, String nombre)
            throws SQLException, DAOException, NoEncontradoException {
        try (PreparedStatement ps = conexion.prepareStatement(
                "SELECT " + COLUMNAS + " FROM torneo WHERE LOWER(nombre) = LOWER(?) FOR UPDATE")) {
            ps.setString(1, nombre);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new NoEncontradoException("torneo " + nombre);
                }
                return leerFila(conexion, rs);
            }
        }
    }

    private void guardarEstado(Connection conexion, Torneo torneo) throws SQLException {
        try (PreparedStatement ps = conexion.prepareStatement(
                "UPDATE torneo SET estado = CAST(? AS torneo_estado_enum) WHERE nombre = ?")) {
            ps.setString(1, torneo.getEstado().name());
            ps.setString(2, torneo.getNombre());
            ps.executeUpdate();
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
    public void crear(Torneo torneo) throws DuplicadoException, DAOException {
        if (torneo == null) {
            throw new CampoObligatorioException("El torneo no puede ser null");
        }
        String sql = "INSERT INTO torneo (" + COLUMNAS + ") VALUES "
                + "(?, CAST(? AS torneo_estado_enum), CAST(? AS juego_enum), CAST(? AS formato_enum), ?, ?, ?)";
        // Torneo y equipos inscritos se guardan juntos: o todo o nada
        try (Connection conexion = GestorConexiones.getConexion()) {
            conexion.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conexion.prepareStatement(sql)) {
                    ps.setString(1, torneo.getNombre());
                    ps.setString(2, torneo.getEstado().name());
                    ps.setString(3, torneo.getJuego().name());
                    ps.setString(4, torneo.getFormato().name());
                    ps.setDate(5, Date.valueOf(torneo.getFechaI()));
                    ps.setDate(6, Date.valueOf(torneo.getFechaF()));
                    ps.setInt(7, torneo.getMaxEquipos());
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conexion.prepareStatement(
                        "INSERT INTO torneo_equipo (torneo, equipo, juego) VALUES (?, ?, CAST(? AS juego_enum))")) {
                    for (String equipo : torneo.getEquipos()) {
                        ps.setString(1, torneo.getNombre());
                        ps.setString(2, equipo);
                        ps.setString(3, torneo.getJuego().name());
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                conexion.commit();
            } catch (Exception e) {
                conexion.rollback();
                throw e;
            }
        } catch (SQLException e) {
            if (CLAVE_DUPLICADA.equals(e.getSQLState())) {
                throw new DuplicadoException("torneo " + torneo.getNombre());
            }
            if (CLAVE_AJENA.equals(e.getSQLState())) {
                throw new JuegoIncompatibleException("Algún equipo del torneo " + torneo.getNombre()
                        + " no existe o no es de " + torneo.getJuego());
            }
            throw new DAOException("Error al crear el torneo " + torneo.getNombre() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public Torneo leer(String nombre) throws NoEncontradoException, DAOException {
        String limpio = limpiarTexto(nombre);
        List<Torneo> torneos = consultar("SELECT " + COLUMNAS + " FROM torneo WHERE LOWER(nombre) = LOWER(?)", limpio);
        if (torneos.isEmpty()) {
            throw new NoEncontradoException("torneo " + limpio);
        }
        return torneos.get(0);
    }

    @Override
    public List<Torneo> leerTodos() throws DAOException {
        return consultar("SELECT " + COLUMNAS + " FROM torneo ORDER BY nombre");
    }

    @Override
    public void actualizar(Torneo torneo) throws NoEncontradoException, DAOException {
        if (torneo == null) {
            throw new CampoObligatorioException("El torneo no puede ser null");
        }
        String sql = "UPDATE torneo SET estado = CAST(? AS torneo_estado_enum), juego = CAST(? AS juego_enum), "
                + "formato = CAST(? AS formato_enum), fechai = ?, fechaf = ?, maxequipos = ? "
                + "WHERE LOWER(nombre) = LOWER(?)";
        try (Connection conexion = GestorConexiones.getConexion()) {
            conexion.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conexion.prepareStatement(sql)) {
                    ps.setString(1, torneo.getEstado().name());
                    ps.setString(2, torneo.getJuego().name());
                    ps.setString(3, torneo.getFormato().name());
                    ps.setDate(4, Date.valueOf(torneo.getFechaI()));
                    ps.setDate(5, Date.valueOf(torneo.getFechaF()));
                    ps.setInt(6, torneo.getMaxEquipos());
                    ps.setString(7, torneo.getNombre());
                    if (ps.executeUpdate() == 0) {
                        throw new NoEncontradoException("No se ha encontrado el torneo " + torneo.getNombre());
                    }
                }
                // Se deja en torneo_equipo exactamente la lista de equipos del objeto
                try (PreparedStatement ps = conexion.prepareStatement(
                        "DELETE FROM torneo_equipo WHERE LOWER(torneo) = LOWER(?) AND NOT (equipo = ANY (?))")) {
                    ps.setString(1, torneo.getNombre());
                    ps.setArray(2, conexion.createArrayOf("varchar", torneo.getEquipos().toArray()));
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conexion.prepareStatement(
                        "INSERT INTO torneo_equipo (torneo, equipo, juego) "
                                + "SELECT nombre, ?, juego FROM torneo WHERE LOWER(nombre) = LOWER(?) "
                                + "ON CONFLICT DO NOTHING")) {
                    for (String equipo : torneo.getEquipos()) {
                        ps.setString(1, equipo);
                        ps.setString(2, torneo.getNombre());
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                conexion.commit();
            } catch (Exception e) {
                conexion.rollback();
                throw e;
            }
        } catch (SQLException e) {
            if (CLAVE_AJENA.equals(e.getSQLState())) {
                throw new EstadoTorneoException("No se pueden cambiar los equipos del torneo " + torneo.getNombre()
                        + ": algún equipo no existe, es de otro juego o ya tiene partidas");
            }
            throw new DAOException("Error al actualizar el torneo " + torneo.getNombre() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void borrar(String nombre) throws NoEncontradoException, EstadoTorneoException, DAOException {
        String limpio = limpiarTexto(nombre);
        try (Connection conexion = GestorConexiones.getConexion()) {
            conexion.setAutoCommit(false);
            try {
                Torneo torneo = leerParaModificar(conexion, limpio);
                if (torneo.getEstado() == EstadoTorneo.ACTIVO) {
                    throw new EstadoTorneoException("No se puede borrar un torneo activo: " + torneo.getNombre());
                }
                // Primero sus partidas (y con ellas, sus alineaciones por el CASCADE).
                // Después el torneo; sus inscripciones se borran solas (ON DELETE CASCADE).
                try (PreparedStatement ps = conexion.prepareStatement("DELETE FROM partida WHERE torneo = ?")) {
                    ps.setString(1, torneo.getNombre());
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conexion.prepareStatement("DELETE FROM torneo WHERE nombre = ?")) {
                    ps.setString(1, torneo.getNombre());
                    ps.executeUpdate();
                }
                conexion.commit();
            } catch (Exception e) {
                conexion.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DAOException("Error al borrar el torneo " + limpio + ": " + e.getMessage(), e);
        }
    }

    // ---------- Operaciones propias ----------

    /**
     * Inscribe un equipo llamando a la función almacenada inscribir_equipo.
     * Todas las comprobaciones las hace la base de datos; aquí solo se traduce
     * cada SQLSTATE propio (LG001...LG007) a la excepción de la liga.
     */
    @Override
    public void inscribirEquipo(String nombreTorneo, String nombreEquipo)
            throws NoEncontradoException, JuegoIncompatibleException, JugadoresInsuficientesException,
            EquipoYaInscritoException, PlantillaLlenaException, EstadoTorneoException, DAOException {
        String torneo = limpiarTexto(nombreTorneo);
        String equipo = limpiarTexto(nombreEquipo);
        try (Connection conexion = GestorConexiones.getConexion();
             CallableStatement cs = conexion.prepareCall("{ ? = call inscribir_equipo(?, ?) }")) {
            cs.registerOutParameter(1, Types.INTEGER);   // lo que devuelve: equipos inscritos
            cs.setString(2, torneo);
            cs.setString(3, equipo);
            cs.execute();
            // cs.getInt(1) son los equipos inscritos tras la inscripción (lo usan las pruebas)
        } catch (SQLException e) {
            String codigo = e.getSQLState();
            String mensaje = e.getMessage();
            // PostgreSQL añade "ERROR: " delante y una línea "Where: ..." detrás:
            // nos quedamos solo con el texto que escribimos en la función
            if (mensaje != null && mensaje.startsWith("ERROR: ")) {
                mensaje = mensaje.substring(7);
            }
            if (mensaje != null && mensaje.contains("\n")) {
                mensaje = mensaje.substring(0, mensaje.indexOf("\n"));
            }
            if (TORNEO_NO_EXISTE.equals(codigo) || EQUIPO_NO_EXISTE.equals(codigo)) {
                throw new NoEncontradoException(mensaje);
            }
            if (JUEGO_INCOMPATIBLE.equals(codigo)) {
                throw new JuegoIncompatibleException(mensaje);
            }
            if (JUGADORES_INSUFICIENTES.equals(codigo)) {
                throw new JugadoresInsuficientesException(mensaje);
            }
            if (ESTADO_TORNEO.equals(codigo)) {
                throw new EstadoTorneoException(mensaje);
            }
            if (EQUIPO_YA_INSCRITO.equals(codigo)) {
                throw new EquipoYaInscritoException(mensaje);
            }
            if (TORNEO_LLENO.equals(codigo)) {
                throw new PlantillaLlenaException(mensaje);
            }
            throw new DAOException("Error al inscribir el equipo " + equipo + " en " + torneo + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void iniciarTorneo(String nombreTorneo)
            throws NoEncontradoException, EstadoTorneoException, EquiposInsuficientesException, DAOException {
        String limpio = limpiarTexto(nombreTorneo);
        try (Connection conexion = GestorConexiones.getConexion()) {
            conexion.setAutoCommit(false);
            try {
                Torneo torneo = leerParaModificar(conexion, limpio);
                torneo.iniciar();   // el modelo comprueba el estado y que haya al menos 2 equipos
                guardarEstado(conexion, torneo);
                // Todos contra todos: cada pareja de equipos juega una vez
                List<String> equipos = torneo.getEquipos();
                try (PreparedStatement ps = conexion.prepareStatement(
                        "INSERT INTO partida (torneo, equipo1, equipo2, fecha, juego) "
                                + "VALUES (?, ?, ?, ?, CAST(? AS juego_enum))")) {
                    for (int i = 0; i < equipos.size(); i++) {
                        for (int j = i + 1; j < equipos.size(); j++) {
                            ps.setString(1, torneo.getNombre());
                            ps.setString(2, equipos.get(i));
                            ps.setString(3, equipos.get(j));
                            ps.setDate(4, Date.valueOf(torneo.getFechaI()));
                            ps.setString(5, torneo.getJuego().name());
                            ps.addBatch();
                        }
                    }
                    ps.executeBatch();
                }
                conexion.commit();   // si falla una partida, no queda el torneo ACTIVO sin partidas
            } catch (Exception e) {
                conexion.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DAOException("Error al iniciar el torneo " + limpio + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void finalizarTorneo(String nombreTorneo)
            throws NoEncontradoException, EstadoTorneoException, DAOException {
        String limpio = limpiarTexto(nombreTorneo);
        try (Connection conexion = GestorConexiones.getConexion()) {
            conexion.setAutoCommit(false);
            try {
                Torneo torneo = leerParaModificar(conexion, limpio);
                try (PreparedStatement ps = conexion.prepareStatement(
                        "SELECT COUNT(*) FROM partida WHERE torneo = ? AND estado = 'PENDIENTE'")) {
                    ps.setString(1, torneo.getNombre());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        if (rs.getInt(1) > 0) {
                            throw new EstadoTorneoException("No se puede finalizar: aún hay partidas pendientes en "
                                    + torneo.getNombre());
                        }
                    }
                }
                torneo.finalizar();   // el modelo comprueba que esté ACTIVO
                guardarEstado(conexion, torneo);
                conexion.commit();
            } catch (Exception e) {
                conexion.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DAOException("Error al finalizar el torneo " + limpio + ": " + e.getMessage(), e);
        }
    }

    @Override
    public List<Torneo> torneosPorJuego(Juego juego) throws DAOException {
        if (juego == null) {
            throw new CampoObligatorioException("El juego no puede ser null");
        }
        return consultar("SELECT " + COLUMNAS + " FROM torneo WHERE juego = CAST(? AS juego_enum) ORDER BY nombre",
                juego.name());
    }

    @Override
    public List<Torneo> torneosPorEstado(EstadoTorneo estado) throws DAOException {
        if (estado == null) {
            throw new CampoObligatorioException("El estado no puede ser null");
        }
        return consultar("SELECT " + COLUMNAS + " FROM torneo WHERE estado = CAST(? AS torneo_estado_enum) ORDER BY nombre",
                estado.name());
    }
}
