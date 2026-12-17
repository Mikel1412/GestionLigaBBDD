package es.esports.dao.jbdc;

import es.esports.dao.JugadorDAO;
import es.esports.excepciones.DAOException;
import es.esports.excepciones.DuplicadoException;
import es.esports.excepciones.NoEncontradoException;
import es.esports.excepciones.reglaNegocioException.CampoObligatorioException;
import es.esports.excepciones.reglaNegocioException.DatoInvalidoException;
import es.esports.excepciones.reglaNegocioException.JuegoIncompatibleException;
import es.esports.excepciones.reglaNegocioException.JugadorSinEquipoException;
import es.esports.excepciones.reglaNegocioException.JugadorYaFichadoException;
import es.esports.excepciones.reglaNegocioException.PlantillaLlenaException;
import es.esports.excepciones.reglaNegocioException.ReglaDeNegocioException;
import es.esports.modelo.Equipo;
import es.esports.modelo.Juego;
import es.esports.modelo.Jugador;
import es.esports.modelo.Rol;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import static es.esports.dao.jbdc.CodigosSQLState.CHECK_FALLIDO;
import static es.esports.dao.jbdc.CodigosSQLState.CLAVE_AJENA;
import static es.esports.dao.jbdc.CodigosSQLState.CLAVE_DUPLICADA;

/**
 * Implementación de {@link JugadorDAO} sobre PostgreSQL con JDBC.
 * <p>
 * Las operaciones de fichaje leen y escriben en varios pasos, así que van en una
 * transacción (setAutoCommit(false) + commit/rollback) y bloquean la fila del
 * jugador con SELECT ... FOR UPDATE para que dos fichajes a la vez no se pisen.
 */
public class JugadorDAOJdbc implements JugadorDAO {

    private static final String COLUMNAS =
            "nickname, nombre, apellido1, apellido2, edad, juego, rol1, rol2, equipo, titular";

    // ---------- Métodos auxiliares ----------

    /** Convierte la fila actual del ResultSet en un Jugador (antes se repetía en cada método). */
    private Jugador leerFila(ResultSet rs) throws SQLException, DAOException {
        try {
            String rol2 = rs.getString("rol2");
            Jugador jugador = new Jugador(
                    rs.getString("nombre"),
                    rs.getString("apellido1"),
                    rs.getString("apellido2"),
                    rs.getString("nickname"),
                    rs.getInt("edad"),
                    Juego.valueOf(rs.getString("juego")),
                    Rol.valueOf(rs.getString("rol1")),
                    rol2 == null ? null : Rol.valueOf(rol2),
                    rs.getString("equipo"));
            jugador.setTitular(rs.getBoolean("titular"));
            return jugador;
        } catch (ReglaDeNegocioException e) {
            throw new DAOException("Datos no válidos en la BD para el jugador " + rs.getString("nickname"), e);
        }
    }

    /** Ejecuta una consulta con los parámetros de texto que lleve (0, 1, 2...) y devuelve la lista. */
    private List<Jugador> consultar(String sql, String... parametros) throws DAOException {
        List<Jugador> jugadores = new ArrayList<>();
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                ps.setString(i + 1, parametros[i]);   // los ? empiezan en 1
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    jugadores.add(leerFila(rs));
                }
            }
            return jugadores;
        } catch (SQLException e) {
            throw new DAOException("Error al consultar los jugadores: " + e.getMessage(), e);
        }
    }

    /**
     * Lee un jugador dentro de una transacción ya abierta y bloquea su fila
     * hasta el commit (FOR UPDATE).
     */
    private Jugador leerParaModificar(Connection conexion, String nickname)
            throws SQLException, DAOException, NoEncontradoException {
        try (PreparedStatement ps = conexion.prepareStatement(
                "SELECT " + COLUMNAS + " FROM jugador WHERE LOWER(nickname) = LOWER(?) FOR UPDATE")) {
            ps.setString(1, nickname);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new NoEncontradoException("jugador " + nickname);
                }
                return leerFila(rs);
            }
        }
    }

    /**
     * Comprueba el juego y el hueco en la plantilla del equipo y mete al jugador.
     * Es lo mismo que asignarEquipo de la versión JSON: los 5 primeros entran de
     * titulares y los 2 siguientes de sustitutos.
     */
    private void asignarEquipo(Connection conexion, Jugador jugador, Equipo equipo)
            throws SQLException, JuegoIncompatibleException, PlantillaLlenaException {
        if (jugador.getJuego() != equipo.getJuego()) {
            throw new JuegoIncompatibleException("El jugador " + jugador.getNickname() + " juega a "
                    + jugador.getJuego() + " y el equipo " + equipo.getNombre() + " es de " + equipo.getJuego());
        }
        int total;
        int titulares;
        try (PreparedStatement ps = conexion.prepareStatement(
                "SELECT COUNT(*), COUNT(*) FILTER (WHERE titular) FROM jugador WHERE LOWER(equipo) = LOWER(?)")) {
            ps.setString(1, equipo.getNombre());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                total = rs.getInt(1);
                titulares = rs.getInt(2);
            }
        }
        if (total >= Equipo.MAX_PLANTILLA) {
            throw new PlantillaLlenaException("El equipo " + equipo.getNombre()
                    + " ya tiene " + Equipo.MAX_PLANTILLA + " jugadores");
        }
        try (PreparedStatement ps = conexion.prepareStatement(
                "UPDATE jugador SET equipo = ?, titular = ? WHERE nickname = ?")) {
            ps.setString(1, equipo.getNombre());
            ps.setBoolean(2, titulares < Equipo.MAX_TITULARES);
            ps.setString(3, jugador.getNickname());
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
    public void crearJugador(Jugador jugador) throws DuplicadoException, DAOException {
        if (jugador == null) {
            throw new CampoObligatorioException("El jugador no puede ser NULO");
        }
        if (jugador.getEquipo() != null) {
            throw new CampoObligatorioException("Un jugador nuevo se crea sin equipo: usa ficharPorEquipo");
        }
        String sql = "INSERT INTO jugador (" + COLUMNAS + ") VALUES "
                + "(?, ?, ?, ?, ?, CAST(? AS juego_enum), CAST(? AS rol_enum), CAST(? AS rol_enum), NULL, false)";
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            ps.setString(1, jugador.getNickname());
            ps.setString(2, jugador.getNombre());
            ps.setString(3, jugador.getApellido1());
            ps.setString(4, jugador.getApellido2());   // el modelo ya convierte null en ""
            ps.setInt(5, jugador.getEdad());
            ps.setString(6, jugador.getJuego().name());
            ps.setString(7, jugador.getRol1().name());
            if (jugador.getRol2() == null) {
                ps.setNull(8, Types.VARCHAR);
            } else {
                ps.setString(8, jugador.getRol2().name());
            }
            ps.executeUpdate();
        } catch (SQLException e) {
            if (CLAVE_DUPLICADA.equals(e.getSQLState())) {
                throw new DuplicadoException("jugador " + jugador.getNickname());
            }
            if (CHECK_FALLIDO.equals(e.getSQLState())) {
                throw new DatoInvalidoException("Datos no válidos para el jugador " + jugador.getNickname());
            }
            throw new DAOException("Error al crear el jugador " + jugador.getNickname() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public Jugador leerJugador(String nickname) throws NoEncontradoException, DAOException {
        String buscado = limpiarTexto(nickname);
        List<Jugador> jugadores = consultar(
                "SELECT " + COLUMNAS + " FROM jugador WHERE LOWER(nickname) = LOWER(?)", buscado);
        if (jugadores.isEmpty()) {
            throw new NoEncontradoException("jugador " + buscado);
        }
        return jugadores.get(0);
    }

    @Override
    public List<Jugador> leerTodosJugadores() throws DAOException {
        return consultar("SELECT " + COLUMNAS + " FROM jugador ORDER BY nickname");
    }

    @Override
    public void actualizarJugador(Jugador jugador) throws NoEncontradoException, DAOException {
        if (jugador == null) {
            throw new CampoObligatorioException("El jugador no puede ser NULO");
        }
        // Igual que en JSON: aquí solo se cambian los datos personales y los roles.
        // El equipo y la titularidad solo cambian con fichar, liberar, traspasar y cambiarTitularidad.
        String sql = "UPDATE jugador SET nombre = ?, apellido1 = ?, apellido2 = ?, edad = ?, "
                + "juego = CAST(? AS juego_enum), rol1 = CAST(? AS rol_enum), rol2 = CAST(? AS rol_enum) "
                + "WHERE LOWER(nickname) = LOWER(?)";
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            ps.setString(1, jugador.getNombre());
            ps.setString(2, jugador.getApellido1());
            ps.setString(3, jugador.getApellido2());
            ps.setInt(4, jugador.getEdad());
            ps.setString(5, jugador.getJuego().name());
            ps.setString(6, jugador.getRol1().name());
            if (jugador.getRol2() == null) {
                ps.setNull(7, Types.VARCHAR);
            } else {
                ps.setString(7, jugador.getRol2().name());
            }
            ps.setString(8, jugador.getNickname());
            if (ps.executeUpdate() == 0) {
                throw new NoEncontradoException("jugador " + jugador.getNickname());
            }
        } catch (SQLException e) {
            if (CLAVE_AJENA.equals(e.getSQLState())) {
                throw new JuegoIncompatibleException("El jugador " + jugador.getNickname()
                        + " no puede cambiar de juego mientras tenga equipo");
            }
            if (CHECK_FALLIDO.equals(e.getSQLState())) {
                throw new DatoInvalidoException("Datos no válidos para el jugador " + jugador.getNickname());
            }
            throw new DAOException("Error al actualizar el jugador " + jugador.getNickname() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void borrarJugador(String nickname) throws NoEncontradoException, DAOException {
        String buscado = limpiarTexto(nickname);
        // Sus alineaciones en partida_jugador se borran solas (ON DELETE CASCADE)
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement("DELETE FROM jugador WHERE LOWER(nickname) = LOWER(?)")) {
            ps.setString(1, buscado);
            if (ps.executeUpdate() == 0) {
                throw new NoEncontradoException("jugador " + buscado);
            }
        } catch (SQLException e) {
            throw new DAOException("Error al borrar el jugador " + buscado + ": " + e.getMessage(), e);
        }
    }

    // ---------- Consultas ----------

    @Override
    public int contarJugadores() throws DAOException {
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement("SELECT COUNT(*) FROM jugador");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new DAOException("Error al contar los jugadores: " + e.getMessage(), e);
        }
    }

    @Override
    public List<Jugador> jugadoresLibres() throws DAOException {
        return consultar("SELECT " + COLUMNAS + " FROM jugador WHERE equipo IS NULL ORDER BY nickname");
    }

    @Override
    public List<Jugador> buscarJugadorPorJuego(Juego juego) throws DAOException {
        if (juego == null) {
            throw new CampoObligatorioException("El juego no puede ser NULO");
        }
        return consultar("SELECT " + COLUMNAS + " FROM jugador WHERE juego = CAST(? AS juego_enum) ORDER BY nickname",
                juego.name());
    }

    @Override
    public List<Jugador> jugadoresDeEquipo(String equipo) throws DAOException {
        String buscado = limpiarTexto(equipo);
        return consultar("SELECT " + COLUMNAS + " FROM jugador WHERE LOWER(equipo) = LOWER(?) "
                + "ORDER BY titular DESC, nickname", buscado);
    }

    // ---------- Fichajes (con transacción) ----------

    @Override
    public void ficharPorEquipo(String nickname, Equipo equipo)
            throws NoEncontradoException, JugadorYaFichadoException, JuegoIncompatibleException,
            PlantillaLlenaException, DAOException {
        if (equipo == null) {
            throw new CampoObligatorioException("El equipo no puede ser NULO");
        }
        String nick = limpiarTexto(nickname);
        try (Connection conexion = GestorConexiones.getConexion()) {
            conexion.setAutoCommit(false);
            try {
                Jugador jugador = leerParaModificar(conexion, nick);
                if (jugador.getEquipo() != null) {
                    throw new JugadorYaFichadoException("El jugador " + nick + " ya tiene equipo: " + jugador.getEquipo());
                }
                asignarEquipo(conexion, jugador, equipo);
                conexion.commit();
            } catch (Exception e) {
                conexion.rollback();   // si algo falla, no se queda nada a medias
                throw e;
            }
        } catch (SQLException e) {
            if (CLAVE_AJENA.equals(e.getSQLState())) {
                throw new NoEncontradoException("equipo " + equipo.getNombre());
            }
            throw new DAOException("Error al fichar al jugador " + nick + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void liberarJugador(String nickname)
            throws NoEncontradoException, JugadorSinEquipoException, DAOException {
        String nick = limpiarTexto(nickname);
        try (Connection conexion = GestorConexiones.getConexion()) {
            conexion.setAutoCommit(false);
            try {
                Jugador jugador = leerParaModificar(conexion, nick);
                if (jugador.getEquipo() == null) {
                    throw new JugadorSinEquipoException("El jugador " + nick + " ya es agente libre");
                }
                try (PreparedStatement ps = conexion.prepareStatement(
                        "UPDATE jugador SET equipo = NULL, titular = false WHERE nickname = ?")) {
                    ps.setString(1, jugador.getNickname());
                    ps.executeUpdate();
                }
                conexion.commit();
            } catch (Exception e) {
                conexion.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DAOException("Error al liberar al jugador " + nick + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void traspasarJugador(String nickname, Equipo nuevoEquipo)
            throws NoEncontradoException, JugadorSinEquipoException, JugadorYaFichadoException,
            JuegoIncompatibleException, PlantillaLlenaException, DAOException {
        if (nuevoEquipo == null) {
            throw new CampoObligatorioException("El equipo no puede ser NULO");
        }
        String nick = limpiarTexto(nickname);
        try (Connection conexion = GestorConexiones.getConexion()) {
            conexion.setAutoCommit(false);
            try {
                Jugador jugador = leerParaModificar(conexion, nick);
                if (jugador.getEquipo() == null) {
                    throw new JugadorSinEquipoException("El jugador " + nick + " es agente libre: usa ficharPorEquipo");
                }
                if (jugador.getEquipo().equalsIgnoreCase(nuevoEquipo.getNombre())) {
                    throw new JugadorYaFichadoException("El jugador " + nick + " ya está en " + nuevoEquipo.getNombre());
                }
                // Si el nuevo equipo está lleno, el rollback deja al jugador en su equipo de antes
                asignarEquipo(conexion, jugador, nuevoEquipo);
                conexion.commit();
            } catch (Exception e) {
                conexion.rollback();
                throw e;
            }
        } catch (SQLException e) {
            if (CLAVE_AJENA.equals(e.getSQLState())) {
                throw new NoEncontradoException("equipo " + nuevoEquipo.getNombre());
            }
            throw new DAOException("Error al traspasar al jugador " + nick + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void cambiarTitularidad(String nickname, boolean titular)
            throws NoEncontradoException, JugadorSinEquipoException, PlantillaLlenaException, DAOException {
        String nick = limpiarTexto(nickname);
        try (Connection conexion = GestorConexiones.getConexion()) {
            conexion.setAutoCommit(false);
            try {
                Jugador jugador = leerParaModificar(conexion, nick);
                if (jugador.getEquipo() == null) {
                    throw new JugadorSinEquipoException("El jugador " + nick
                            + " es agente libre: sin equipo no puede ser titular");
                }
                // Solo se comprueba el cupo si pasa de sustituto a titular
                if (titular && !jugador.isTitular()) {
                    try (PreparedStatement ps = conexion.prepareStatement(
                            "SELECT COUNT(*) FROM jugador WHERE equipo = ? AND titular")) {
                        ps.setString(1, jugador.getEquipo());
                        try (ResultSet rs = ps.executeQuery()) {
                            rs.next();
                            if (rs.getInt(1) >= Equipo.MAX_TITULARES) {
                                throw new PlantillaLlenaException("El equipo " + jugador.getEquipo()
                                        + " ya tiene " + Equipo.MAX_TITULARES + " titulares");
                            }
                        }
                    }
                }
                try (PreparedStatement ps = conexion.prepareStatement(
                        "UPDATE jugador SET titular = ? WHERE nickname = ?")) {
                    ps.setBoolean(1, titular);
                    ps.setString(2, jugador.getNickname());
                    ps.executeUpdate();
                }
                conexion.commit();
            } catch (Exception e) {
                conexion.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DAOException("Error al cambiar la titularidad de " + nick + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void liberarJugadoresDeEquipo(String equipo) throws DAOException {
        String buscado = limpiarTexto(equipo);
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(
                     "UPDATE jugador SET equipo = NULL, titular = false WHERE LOWER(equipo) = LOWER(?)")) {
            ps.setString(1, buscado);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DAOException("Error al liberar los jugadores del equipo " + buscado + ": " + e.getMessage(), e);
        }
    }
}
