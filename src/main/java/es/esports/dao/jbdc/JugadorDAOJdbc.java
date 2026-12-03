package es.esports.dao.jbdc;

import es.esports.dao.JugadorDAO;
import es.esports.excepciones.DAOException;
import es.esports.excepciones.DuplicadoException;
import es.esports.excepciones.NoEncontradoException;
import es.esports.excepciones.reglaNegocioException.CampoObligatorioException;
import es.esports.excepciones.reglaNegocioException.JuegoIncompatibleException;
import es.esports.excepciones.reglaNegocioException.JugadorSinEquipoException;
import es.esports.excepciones.reglaNegocioException.JugadorYaFichadoException;
import es.esports.excepciones.reglaNegocioException.PlantillaLlenaException;
import es.esports.excepciones.reglaNegocioException.RolInvalidoException;
import es.esports.excepciones.reglaNegocioException.ValorFueraDeRangoException;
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

public class JugadorDAOJdbc implements JugadorDAO {

    // Límites de plantilla: ajústalos a las reglas de vuestro proyecto
    private static final int MAX_JUGADORES = 7;
    private static final int MAX_TITULARES = 5;

    // Códigos SQLState de PostgreSQL
    private static final String CLAVE_DUPLICADA = "23505";
    private static final String CLAVE_AJENA = "23503";

    private static final String COLUMNAS =
            "nickname, nombre, apellido1, apellido2, edad, juego, rol1, rol2, equipo, titular";

    @Override
    public void crearJugador(Jugador jugador) throws DuplicadoException, DAOException {
        String sql = "INSERT INTO jugador (" + COLUMNAS + ") VALUES "
                + "(?, ?, ?, ?, ?, CAST(? AS juego_enum), CAST(? AS rol_enum), CAST(? AS rol_enum), ?, ?)";
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            ps.setString(1, jugador.getNickname());
            ps.setString(2, jugador.getNombre());
            ps.setString(3, jugador.getApellido1());
            ps.setString(4, jugador.getApellido2() == null ? "" : jugador.getApellido2());
            ps.setInt(5, jugador.getEdad());
            ps.setString(6, jugador.getJuego().name());
            ps.setString(7, jugador.getRol1().name());
            ps.setString(8, jugador.getRol2() == null ? null : jugador.getRol2().name());
            if (jugador.getEquipo() == null) {
                ps.setNull(9, Types.VARCHAR);
            } else {
                ps.setString(9, jugador.getEquipo());
            }
            ps.setBoolean(10, jugador.isTitular());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (CLAVE_DUPLICADA.equals(e.getSQLState())) {
                throw new DuplicadoException("Ya existe un jugador con el nickname " + jugador.getNickname());
            }
            throw new DAOException("Error al crear el jugador " + jugador.getNickname() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public Jugador leerJugador(String nickname) throws NoEncontradoException, DAOException {
        String sql = "SELECT " + COLUMNAS + " FROM jugador WHERE nickname = ?";
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            ps.setString(1, nickname);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new NoEncontradoException("No existe el jugador " + nickname);
                }
                Jugador jugador = new Jugador(
                        rs.getString("nombre"),
                        rs.getString("apellido1"),
                        rs.getString("apellido2"),
                        rs.getString("nickname"),
                        rs.getInt("edad"),
                        Juego.valueOf(rs.getString("juego")),
                        Rol.valueOf(rs.getString("rol1")),
                        rs.getString("rol2") == null ? null : Rol.valueOf(rs.getString("rol2")),
                        rs.getString("equipo"));
                jugador.setTitular(rs.getBoolean("titular"));
                return jugador;
            }
        } catch (SQLException e) {
            throw new DAOException("Error al leer el jugador " + nickname + ": " + e.getMessage(), e);
        } catch (RolInvalidoException | CampoObligatorioException | ValorFueraDeRangoException e) {
            throw new DAOException("Datos no válidos en la BD para el jugador " + nickname + ": " + e.getMessage(), e);
        }
    }

    @Override
    public List<Jugador> leerTodosJugadores() throws DAOException {
        String sql = "SELECT " + COLUMNAS + " FROM jugador ORDER BY nickname";
        List<Jugador> jugadores = new ArrayList<>();
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Jugador jugador = new Jugador(
                        rs.getString("nombre"),
                        rs.getString("apellido1"),
                        rs.getString("apellido2"),
                        rs.getString("nickname"),
                        rs.getInt("edad"),
                        Juego.valueOf(rs.getString("juego")),
                        Rol.valueOf(rs.getString("rol1")),
                        rs.getString("rol2") == null ? null : Rol.valueOf(rs.getString("rol2")),
                        rs.getString("equipo"));
                jugador.setTitular(rs.getBoolean("titular"));
                jugadores.add(jugador);
            }
            return jugadores;
        } catch (SQLException e) {
            throw new DAOException("Error al leer los jugadores: " + e.getMessage(), e);
        } catch (RolInvalidoException | CampoObligatorioException | ValorFueraDeRangoException e) {
            throw new DAOException("Datos no válidos en la BD: " + e.getMessage(), e);
        }
    }

    @Override
    public void actualizarJugador(Jugador jugador) throws NoEncontradoException, DAOException {
        String sql = "UPDATE jugador SET nombre = ?, apellido1 = ?, apellido2 = ?, edad = ?, "
                + "juego = CAST(? AS juego_enum), rol1 = CAST(? AS rol_enum), rol2 = CAST(? AS rol_enum), "
                + "equipo = ?, titular = ? WHERE nickname = ?";
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            ps.setString(1, jugador.getNombre());
            ps.setString(2, jugador.getApellido1());
            ps.setString(3, jugador.getApellido2() == null ? "" : jugador.getApellido2());
            ps.setInt(4, jugador.getEdad());
            ps.setString(5, jugador.getJuego().name());
            ps.setString(6, jugador.getRol1().name());
            ps.setString(7, jugador.getRol2() == null ? null : jugador.getRol2().name());
            if (jugador.getEquipo() == null) {
                ps.setNull(8, Types.VARCHAR);
            } else {
                ps.setString(8, jugador.getEquipo());
            }
            ps.setBoolean(9, jugador.isTitular());
            ps.setString(10, jugador.getNickname());
            if (ps.executeUpdate() == 0) {
                throw new NoEncontradoException("No existe el jugador " + jugador.getNickname());
            }
        } catch (SQLException e) {
            throw new DAOException("Error al actualizar el jugador " + jugador.getNickname() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void borrarJugador(String nickname) throws NoEncontradoException, DAOException {
        String sql = "DELETE FROM jugador WHERE nickname = ?";
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            ps.setString(1, nickname);
            if (ps.executeUpdate() == 0) {
                throw new NoEncontradoException("No existe el jugador " + nickname);
            }
        } catch (SQLException e) {
            throw new DAOException("Error al borrar el jugador " + nickname + ": " + e.getMessage(), e);
        }
    }

    @Override
    public int contarJugadores() throws DAOException {
        String sql = "SELECT COUNT(*) FROM jugador";
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new DAOException("Error al contar los jugadores: " + e.getMessage(), e);
        }
    }

    @Override
    public List<Jugador> jugadoresLibres() throws DAOException {
        String sql = "SELECT " + COLUMNAS + " FROM jugador WHERE equipo IS NULL ORDER BY nickname";
        List<Jugador> jugadores = new ArrayList<>();
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Jugador jugador = new Jugador(
                        rs.getString("nombre"),
                        rs.getString("apellido1"),
                        rs.getString("apellido2"),
                        rs.getString("nickname"),
                        rs.getInt("edad"),
                        Juego.valueOf(rs.getString("juego")),
                        Rol.valueOf(rs.getString("rol1")),
                        rs.getString("rol2") == null ? null : Rol.valueOf(rs.getString("rol2")),
                        rs.getString("equipo"));
                jugador.setTitular(rs.getBoolean("titular"));
                jugadores.add(jugador);
            }
            return jugadores;
        } catch (SQLException e) {
            throw new DAOException("Error al leer los jugadores libres: " + e.getMessage(), e);
        } catch (RolInvalidoException | CampoObligatorioException | ValorFueraDeRangoException e) {
            throw new DAOException("Datos no válidos en la BD: " + e.getMessage(), e);
        }
    }

    @Override
    public List<Jugador> buscarJugadorPorJuego(Juego juego) throws DAOException {
        String sql = "SELECT " + COLUMNAS + " FROM jugador WHERE juego = CAST(? AS juego_enum) ORDER BY nickname";
        List<Jugador> jugadores = new ArrayList<>();
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            ps.setString(1, juego.name());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Jugador jugador = new Jugador(
                            rs.getString("nombre"),
                            rs.getString("apellido1"),
                            rs.getString("apellido2"),
                            rs.getString("nickname"),
                            rs.getInt("edad"),
                            Juego.valueOf(rs.getString("juego")),
                            Rol.valueOf(rs.getString("rol1")),
                            rs.getString("rol2") == null ? null : Rol.valueOf(rs.getString("rol2")),
                            rs.getString("equipo"));
                    jugador.setTitular(rs.getBoolean("titular"));
                    jugadores.add(jugador);
                }
            }
            return jugadores;
        } catch (SQLException e) {
            throw new DAOException("Error al buscar jugadores de " + juego + ": " + e.getMessage(), e);
        } catch (RolInvalidoException | CampoObligatorioException | ValorFueraDeRangoException e) {
            throw new DAOException("Datos no válidos en la BD: " + e.getMessage(), e);
        }
    }

    @Override
    public void ficharPorEquipo(String nickname, Equipo equipo) throws NoEncontradoException, JugadorYaFichadoException, JuegoIncompatibleException, PlantillaLlenaException, DAOException {
        try (Connection conexion = GestorConexiones.getConexion()) {
            // 1. El jugador existe y es agente libre
            String juegoJugador;
            try (PreparedStatement ps = conexion.prepareStatement(
                    "SELECT juego, equipo FROM jugador WHERE nickname = ?")) {
                ps.setString(1, nickname);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new NoEncontradoException("No existe el jugador " + nickname);
                    }
                    if (rs.getString("equipo") != null) {
                        throw new JugadorYaFichadoException("El jugador " + nickname + " ya está en el equipo " + rs.getString("equipo"));
                    }
                    juegoJugador = rs.getString("juego");
                }
            }
            // 2. Mismo juego que el equipo
            if (!juegoJugador.equals(equipo.getJuego().name())) {
                throw new JuegoIncompatibleException("El jugador " + nickname + " es de " + juegoJugador
                        + " y el equipo " + equipo.getNombre() + " es de " + equipo.getJuego());
            }
            // 3. Hueco en la plantilla
            try (PreparedStatement ps = conexion.prepareStatement(
                    "SELECT COUNT(*) FROM jugador WHERE equipo = ?")) {
                ps.setString(1, equipo.getNombre());
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    if (rs.getInt(1) >= MAX_JUGADORES) {
                        throw new PlantillaLlenaException("El equipo " + equipo.getNombre() + " ya tiene " + MAX_JUGADORES + " jugadores");
                    }
                }
            }
            // 4. Fichar (entra como suplente)
            try (PreparedStatement ps = conexion.prepareStatement(
                    "UPDATE jugador SET equipo = ?, titular = false WHERE nickname = ?")) {
                ps.setString(1, equipo.getNombre());
                ps.setString(2, nickname);
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            if (CLAVE_AJENA.equals(e.getSQLState())) {
                throw new NoEncontradoException("No existe el equipo " + equipo.getNombre());
            }
            throw new DAOException("Error al fichar al jugador " + nickname + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void liberarJugador(String nickname) throws NoEncontradoException, JugadorSinEquipoException, DAOException {
        try (Connection conexion = GestorConexiones.getConexion()) {
            try (PreparedStatement ps = conexion.prepareStatement(
                    "SELECT equipo FROM jugador WHERE nickname = ?")) {
                ps.setString(1, nickname);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new NoEncontradoException("No existe el jugador " + nickname);
                    }
                    if (rs.getString("equipo") == null) {
                        throw new JugadorSinEquipoException("El jugador " + nickname + " no tiene equipo");
                    }
                }
            }
            try (PreparedStatement ps = conexion.prepareStatement(
                    "UPDATE jugador SET equipo = NULL, titular = false WHERE nickname = ?")) {
                ps.setString(1, nickname);
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            throw new DAOException("Error al liberar al jugador " + nickname + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void traspasarJugador(String nickname, Equipo nuevoEquipo) throws NoEncontradoException, JugadorSinEquipoException, JugadorYaFichadoException, JuegoIncompatibleException, PlantillaLlenaException, DAOException {
        try (Connection conexion = GestorConexiones.getConexion()) {
            // 1. El jugador existe y tiene equipo, y no es ya el nuevo equipo
            String juegoJugador;
            try (PreparedStatement ps = conexion.prepareStatement(
                    "SELECT juego, equipo FROM jugador WHERE nickname = ?")) {
                ps.setString(1, nickname);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new NoEncontradoException("No existe el jugador " + nickname);
                    }
                    String equipoActual = rs.getString("equipo");
                    if (equipoActual == null) {
                        throw new JugadorSinEquipoException("El jugador " + nickname + " no tiene equipo, usa fichar");
                    }
                    if (equipoActual.equals(nuevoEquipo.getNombre())) {
                        throw new JugadorYaFichadoException("El jugador " + nickname + " ya está en el equipo " + equipoActual);
                    }
                    juegoJugador = rs.getString("juego");
                }
            }
            // 2. Mismo juego que el nuevo equipo
            if (!juegoJugador.equals(nuevoEquipo.getJuego().name())) {
                throw new JuegoIncompatibleException("El jugador " + nickname + " es de " + juegoJugador
                        + " y el equipo " + nuevoEquipo.getNombre() + " es de " + nuevoEquipo.getJuego());
            }
            // 3. Hueco en la plantilla del nuevo equipo
            try (PreparedStatement ps = conexion.prepareStatement(
                    "SELECT COUNT(*) FROM jugador WHERE equipo = ?")) {
                ps.setString(1, nuevoEquipo.getNombre());
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    if (rs.getInt(1) >= MAX_JUGADORES) {
                        throw new PlantillaLlenaException("El equipo " + nuevoEquipo.getNombre() + " ya tiene " + MAX_JUGADORES + " jugadores");
                    }
                }
            }
            // 4. Traspasar (llega como suplente)
            try (PreparedStatement ps = conexion.prepareStatement(
                    "UPDATE jugador SET equipo = ?, titular = false WHERE nickname = ?")) {
                ps.setString(1, nuevoEquipo.getNombre());
                ps.setString(2, nickname);
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            if (CLAVE_AJENA.equals(e.getSQLState())) {
                throw new NoEncontradoException("No existe el equipo " + nuevoEquipo.getNombre());
            }
            throw new DAOException("Error al traspasar al jugador " + nickname + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void cambiarTitularidad(String nickname, boolean titular) throws NoEncontradoException, JugadorSinEquipoException, PlantillaLlenaException, DAOException {
        try (Connection conexion = GestorConexiones.getConexion()) {
            String equipo;
            boolean yaEsTitular;
            try (PreparedStatement ps = conexion.prepareStatement(
                    "SELECT equipo, titular FROM jugador WHERE nickname = ?")) {
                ps.setString(1, nickname);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new NoEncontradoException("No existe el jugador " + nickname);
                    }
                    equipo = rs.getString("equipo");
                    yaEsTitular = rs.getBoolean("titular");
                }
            }
            if (equipo == null) {
                throw new JugadorSinEquipoException("El jugador " + nickname + " no tiene equipo");
            }
            // Solo se comprueba el cupo si pasa de suplente a titular
            if (titular && !yaEsTitular) {
                try (PreparedStatement ps = conexion.prepareStatement(
                        "SELECT COUNT(*) FROM jugador WHERE equipo = ? AND titular = true")) {
                    ps.setString(1, equipo);
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        if (rs.getInt(1) >= MAX_TITULARES) {
                            throw new PlantillaLlenaException("El equipo " + equipo + " ya tiene " + MAX_TITULARES + " titulares");
                        }
                    }
                }
            }
            try (PreparedStatement ps = conexion.prepareStatement(
                    "UPDATE jugador SET titular = ? WHERE nickname = ?")) {
                ps.setBoolean(1, titular);
                ps.setString(2, nickname);
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            throw new DAOException("Error al cambiar la titularidad de " + nickname + ": " + e.getMessage(), e);
        }
    }

    @Override
    public List<Jugador> jugadoresDeEquipo(String equipo) throws DAOException {
        String sql = "SELECT " + COLUMNAS + " FROM jugador WHERE equipo = ? ORDER BY titular DESC, nickname";
        List<Jugador> jugadores = new ArrayList<>();
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            ps.setString(1, equipo);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Jugador jugador = new Jugador(
                            rs.getString("nombre"),
                            rs.getString("apellido1"),
                            rs.getString("apellido2"),
                            rs.getString("nickname"),
                            rs.getInt("edad"),
                            Juego.valueOf(rs.getString("juego")),
                            Rol.valueOf(rs.getString("rol1")),
                            rs.getString("rol2") == null ? null : Rol.valueOf(rs.getString("rol2")),
                            rs.getString("equipo"));
                    jugador.setTitular(rs.getBoolean("titular"));
                    jugadores.add(jugador);
                }
            }
            return jugadores;
        } catch (SQLException e) {
            throw new DAOException("Error al leer los jugadores del equipo " + equipo + ": " + e.getMessage(), e);
        } catch (RolInvalidoException | CampoObligatorioException | ValorFueraDeRangoException e) {
            throw new DAOException("Datos no válidos en la BD: " + e.getMessage(), e);
        }
    }

    @Override
    public void liberarJugadoresDeEquipo(String equipo) throws DAOException {
        String sql = "UPDATE jugador SET equipo = NULL, titular = false WHERE equipo = ?";
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            ps.setString(1, equipo);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DAOException("Error al liberar los jugadores del equipo " + equipo + ": " + e.getMessage(), e);
        }
    }
}