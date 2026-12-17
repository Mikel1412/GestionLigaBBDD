package es.esports.dao.jbdc;

import es.esports.dao.PartidaDAO;
import es.esports.excepciones.DAOException;
import es.esports.excepciones.NoEncontradoException;
import es.esports.excepciones.reglaNegocioException.CampoObligatorioException;
import es.esports.excepciones.reglaNegocioException.PartidaInvalidaException;
import es.esports.excepciones.reglaNegocioException.ReglaDeNegocioException;
import es.esports.excepciones.reglaNegocioException.ValorFueraDeRangoException;
import es.esports.modelo.EstadoPartida;
import es.esports.modelo.Juego;
import es.esports.modelo.Partida;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import static es.esports.dao.jbdc.CodigosSQLState.CLAVE_AJENA;

/**
 * Implementación de {@link PartidaDAO} sobre PostgreSQL con JDBC.
 * <p>
 * Una partida ocupa dos tablas: sus datos en {@code partida} y sus alineaciones
 * (las listas jugadores1 y jugadores2 del modelo) en {@code partida_jugador},
 * con lado = 1 o 2. Por eso crear y actualizar escriben en las dos tablas dentro
 * de una transacción.
 */
public class PartidaDAOJdbc implements PartidaDAO {

    private static final String COLUMNAS = "id, torneo, equipo1, equipo2, ganador, estado, fecha, juego";

    // ---------- Métodos auxiliares ----------

    /** Lee los nicknames de un lado (1 o 2) de la partida. */
    private List<String> leerAlineacion(Connection conexion, int id, int lado) throws SQLException {
        List<String> nicknames = new ArrayList<>();
        try (PreparedStatement ps = conexion.prepareStatement(
                "SELECT jugador FROM partida_jugador WHERE partida = ? AND lado = ? ORDER BY jugador")) {
            ps.setInt(1, id);
            ps.setInt(2, lado);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    nicknames.add(rs.getString("jugador"));
                }
            }
        }
        return nicknames;
    }

    /** Convierte la fila actual en una Partida, con sus alineaciones y su ganador. */
    private Partida leerFila(Connection conexion, ResultSet rs) throws SQLException, DAOException {
        int id = rs.getInt("id");
        try {
            Partida partida = new Partida(
                    rs.getString("torneo"),
                    rs.getString("equipo1"),
                    rs.getString("equipo2"),
                    rs.getDate("fecha").toString(),   // DATE -> "aaaa-mm-dd", el formato del modelo
                    Juego.valueOf(rs.getString("juego")));
            partida.setId(id);
            partida.setJugadores1(leerAlineacion(conexion, id, 1));
            partida.setJugadores2(leerAlineacion(conexion, id, 2));
            String ganador = rs.getString("ganador");
            if (ganador != null) {
                partida.setGanador(ganador);   // también la pasa a FINALIZADA
            }
            return partida;
        } catch (ReglaDeNegocioException e) {
            throw new DAOException("Datos no válidos en la BD para la partida " + id, e);
        }
    }

    /** Ejecuta una consulta con los parámetros de texto que lleve (0, 1, 2...) y devuelve la lista. */
    private List<Partida> consultar(String sql, String... parametros) throws DAOException {
        List<Partida> partidas = new ArrayList<>();
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                ps.setString(i + 1, parametros[i]);   // los ? empiezan en 1
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    partidas.add(leerFila(conexion, rs));
                }
            }
            return partidas;
        } catch (SQLException e) {
            throw new DAOException("Error al consultar las partidas: " + e.getMessage(), e);
        }
    }

    /** Guarda las dos alineaciones de la partida (borra las que hubiera y mete las nuevas). */
    private void guardarAlineaciones(Connection conexion, Partida partida) throws SQLException {
        try (PreparedStatement ps = conexion.prepareStatement("DELETE FROM partida_jugador WHERE partida = ?")) {
            ps.setInt(1, partida.getId());
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conexion.prepareStatement(
                "INSERT INTO partida_jugador (partida, jugador, lado, juego) VALUES (?, ?, ?, CAST(? AS juego_enum))")) {
            for (String nick : partida.getJugadores1()) {
                ps.setInt(1, partida.getId());
                ps.setString(2, nick);
                ps.setInt(3, 1);
                ps.setString(4, partida.getJuego().name());
                ps.addBatch();   // se acumulan y se mandan todos juntos
            }
            for (String nick : partida.getJugadores2()) {
                ps.setInt(1, partida.getId());
                ps.setString(2, nick);
                ps.setInt(3, 2);
                ps.setString(4, partida.getJuego().name());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private String limpiarTexto(String texto) throws CampoObligatorioException {
        if (texto == null || texto.isBlank()) {
            throw new CampoObligatorioException("El texto no puede estar vacío");
        }
        return texto.trim();
    }

    private void validarId(int id) throws ValorFueraDeRangoException {
        if (id <= 0) {
            throw new ValorFueraDeRangoException("El id de la partida debe ser positivo");
        }
    }

    // ---------- CRUD ----------

    @Override
    public void crear(Partida partida) throws DAOException {
        if (partida == null) {
            throw new CampoObligatorioException("No puede ser NULA la partida");
        }
        // El id lo genera la BD (GENERATED ... AS IDENTITY) y lo recogemos con RETURNING
        String sql = "INSERT INTO partida (torneo, equipo1, equipo2, ganador, estado, fecha, juego) "
                + "VALUES (?, ?, ?, ?, CAST(? AS partida_estado_enum), ?, CAST(? AS juego_enum)) RETURNING id";
        try (Connection conexion = GestorConexiones.getConexion()) {
            conexion.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conexion.prepareStatement(sql)) {
                    ps.setString(1, partida.getTorneo());
                    ps.setString(2, partida.getEquipo1());
                    ps.setString(3, partida.getEquipo2());
                    if (partida.getGanador() == null) {
                        ps.setNull(4, Types.VARCHAR);
                    } else {
                        ps.setString(4, partida.getGanador());
                    }
                    ps.setString(5, partida.getEstado().name());
                    ps.setDate(6, Date.valueOf(partida.getFecha()));
                    ps.setString(7, partida.getJuego().name());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        partida.setId(rs.getInt("id"));
                    }
                }
                guardarAlineaciones(conexion, partida);
                conexion.commit();
            } catch (Exception e) {
                conexion.rollback();
                throw e;
            }
        } catch (SQLException e) {
            if (CLAVE_AJENA.equals(e.getSQLState())) {
                // fk_partida_equipo1/2: los dos equipos tienen que estar inscritos en ese torneo
                throw new PartidaInvalidaException("Los equipos " + partida.getEquipo1() + " y " + partida.getEquipo2()
                        + " tienen que estar inscritos en el torneo " + partida.getTorneo());
            }
            throw new DAOException("Error al crear la partida: " + e.getMessage(), e);
        }
    }

    @Override
    public Partida leer(int id) throws NoEncontradoException, DAOException {
        validarId(id);
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement("SELECT " + COLUMNAS + " FROM partida WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new NoEncontradoException("No existe la partida con id " + id);
                }
                return leerFila(conexion, rs);
            }
        } catch (SQLException e) {
            throw new DAOException("Error al leer la partida " + id + ": " + e.getMessage(), e);
        }
    }

    @Override
    public List<Partida> leerTodos() throws DAOException {
        return consultar("SELECT " + COLUMNAS + " FROM partida ORDER BY id");
    }

    @Override
    public void actualizar(Partida partida) throws NoEncontradoException, DAOException {
        if (partida == null) {
            throw new CampoObligatorioException("No puede ser NULA la partida");
        }
        validarId(partida.getId());
        String sql = "UPDATE partida SET ganador = ?, estado = CAST(? AS partida_estado_enum), fecha = ? WHERE id = ?";
        try (Connection conexion = GestorConexiones.getConexion()) {
            conexion.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conexion.prepareStatement(sql)) {
                    if (partida.getGanador() == null) {
                        ps.setNull(1, Types.VARCHAR);
                    } else {
                        ps.setString(1, partida.getGanador());
                    }
                    ps.setString(2, partida.getEstado().name());
                    ps.setDate(3, Date.valueOf(partida.getFecha()));
                    ps.setInt(4, partida.getId());
                    if (ps.executeUpdate() == 0) {
                        throw new NoEncontradoException("No existe la partida con id " + partida.getId());
                    }
                }
                guardarAlineaciones(conexion, partida);
                conexion.commit();
            } catch (Exception e) {
                conexion.rollback();
                throw e;
            }
        } catch (SQLException e) {
            if (CLAVE_AJENA.equals(e.getSQLState())) {
                throw new PartidaInvalidaException("Algún jugador de la alineación no existe o no es de "
                        + partida.getJuego());
            }
            throw new DAOException("Error al actualizar la partida " + partida.getId() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void borrar(int id) throws NoEncontradoException, DAOException {
        validarId(id);
        // Las alineaciones se borran solas (ON DELETE CASCADE en partida_jugador)
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement("DELETE FROM partida WHERE id = ?")) {
            ps.setInt(1, id);
            if (ps.executeUpdate() == 0) {
                throw new NoEncontradoException("No existe la partida con id " + id);
            }
        } catch (SQLException e) {
            throw new DAOException("Error al borrar la partida " + id + ": " + e.getMessage(), e);
        }
    }

    // ---------- Operaciones propias ----------

    @Override
    public List<Partida> partidasDeTorneo(String torneo) throws DAOException {
        String limpio = limpiarTexto(torneo);
        return consultar("SELECT " + COLUMNAS + " FROM partida WHERE LOWER(torneo) = LOWER(?) ORDER BY id", limpio);
    }

    @Override
    public List<Partida> partidasPorEquipo(String equipo) throws DAOException {
        String limpio = limpiarTexto(equipo);
        return consultar("SELECT " + COLUMNAS + " FROM partida "
                + "WHERE LOWER(equipo1) = LOWER(?) OR LOWER(equipo2) = LOWER(?) ORDER BY id", limpio, limpio);
    }

    @Override
    public List<Partida> partidasPorEstado(EstadoPartida estado) throws DAOException {
        if (estado == null) {
            throw new CampoObligatorioException("El estado no puede ser null");
        }
        return consultar("SELECT " + COLUMNAS + " FROM partida WHERE estado = CAST(? AS partida_estado_enum) ORDER BY id",
                estado.name());
    }

    @Override
    public boolean existePartida(int id) throws DAOException {
        validarId(id);
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement("SELECT 1 FROM partida WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DAOException("Error al buscar la partida " + id + ": " + e.getMessage(), e);
        }
    }

    @Override
    public Partida proximaPartida(String equipo) throws NoEncontradoException, DAOException {
        String limpio = limpiarTexto(equipo);
        // Pendiente, de hoy en adelante y la de fecha más cercana
        List<Partida> partidas = consultar("SELECT " + COLUMNAS + " FROM partida "
                + "WHERE (LOWER(equipo1) = LOWER(?) OR LOWER(equipo2) = LOWER(?)) "
                + "AND estado = 'PENDIENTE' AND fecha >= CURRENT_DATE "
                + "ORDER BY fecha, id LIMIT 1", limpio, limpio);
        if (partidas.isEmpty()) {
            throw new NoEncontradoException("El equipo " + limpio + " no tiene partidas pendientes");
        }
        return partidas.get(0);
    }

    @Override
    public List<Partida> partidasGanadasPorEquipo(String equipo) throws DAOException {
        String limpio = limpiarTexto(equipo);
        return consultar("SELECT " + COLUMNAS + " FROM partida "
                + "WHERE estado = 'FINALIZADA' AND LOWER(ganador) = LOWER(?) ORDER BY id", limpio);
    }

    @Override
    public int contarPartidasJugadas(String equipo) throws DAOException {
        String limpio = limpiarTexto(equipo);
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(
                     "SELECT COUNT(*) FROM partida WHERE estado = 'FINALIZADA' "
                             + "AND (LOWER(equipo1) = LOWER(?) OR LOWER(equipo2) = LOWER(?))")) {
            ps.setString(1, limpio);
            ps.setString(2, limpio);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        } catch (SQLException e) {
            throw new DAOException("Error al contar las partidas de " + limpio + ": " + e.getMessage(), e);
        }
    }
}
