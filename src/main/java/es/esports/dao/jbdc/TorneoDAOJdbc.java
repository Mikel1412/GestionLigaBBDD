package es.esports.dao.jbdc;

import es.esports.dao.PartidaDAO;
import es.esports.dao.TorneoDAO;
import es.esports.excepciones.DAOException;
import es.esports.excepciones.DuplicadoException;
import es.esports.excepciones.NoEncontradoException;
import es.esports.excepciones.reglaNegocioException.*;
import es.esports.modelo.*;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

import static es.esports.dao.jbdc.CodigosSQLState.CLAVE_AJENA;
import static es.esports.dao.jbdc.CodigosSQLState.CLAVE_DUPLICADA;

public class TorneoDAOJdbc implements TorneoDAO {

    private static final String COLUMNAS = "nombre, estado, juego, formato, fechaI, fechaF, maxEquipos";

    /*falta añadir los equipos*/
    @Override
    public void crear(Torneo torneo) throws DuplicadoException, DAOException, NoEncontradoException {
        String sql = "INSERT INTO torneo (" + COLUMNAS + ") VALUES "
                + "(?, CAST(? AS torneo_estado_emun),CAST(? AS juego_enum), CAST(? AS formato_enum),? ,? ,?)";
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            ps.setString(1, torneo.getNombre());
            ps.setString(2, torneo.getEstado().name());
            ps.setString(3, torneo.getJuego().name());
            ps.setString(4, torneo.getFormato().name());
            ps.setString(5, torneo.getFechaI());
            ps.setString(6, torneo.getFechaF());
            ps.setInt(7, torneo.getMaxEquipos());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (CLAVE_DUPLICADA.equals(e.getSQLState())) {
                throw new DuplicadoException("Ya existe un torneo con el nombre " + torneo.getNombre());
            }
            throw new DAOException("Error al crear el torneo " + torneo.getNombre() + ": " + e.getMessage(), e);
        }

        for (String s : torneo.getEquipos()) {
            try (Connection conexion = GestorConexiones.getConexion();
                 PreparedStatement ps = conexion.prepareStatement("INSERT INTO torneo_equipo (torneo, equipo, juego) VALUES(?, ?, CAST(? AS juego_enum))")) {
                ps.setString(1, torneo.getNombre());
                ps.setString(2, s);
                ps.setString(3, torneo.getJuego().name());
            } catch (SQLException e){
                if (CLAVE_AJENA.equals(e.getSQLState())) {
                    throw new NoEncontradoException("El equipo " + s + " no se encuentra en la vase de datos");
                }
                throw new DAOException("Error al relacionar el equipo " + s + " con el torneo " +torneo.getNombre() + ": " + e.getMessage(), e);
            }
        }
    }

    @Override
    public Torneo leer(String nombre) throws NoEncontradoException, DAOException {
        String sql = "SELECT * FROM torneo WHERE nombre = '" + nombre + "'";
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql)) {
            ps.setString(1, nombre);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new NoEncontradoException("No existe el torneo " + nombre);
                }
                Torneo torneo = new Torneo(
                        rs.getString("nombre"),
                        Juego.valueOf(rs.getString("juego")),
                        Formato.valueOf(rs.getString("formato")),
                        rs.getString("fechaI"),
                        rs.getString("fechaF"),
                        rs.getInt("maxEquipos"));
                return torneo;
            }
        } catch (SQLException e) {
            throw new DAOException("Error al leer el torneo " + nombre + ": " + e.getMessage(), e);
        } catch (CampoObligatorioException | ValorFueraDeRangoException e) {
            throw new DAOException("Datos no válidos en la BD para el torneo " + nombre + ": " + e.getMessage(), e);
        }
    }

    @Override
    public List<Torneo> leerTodos() throws DAOException {
        String sql = "SELECT * FROM jugador ORDER BY nickname";
        List<Torneo> torneos = new ArrayList<>();
        try (Connection conexion = GestorConexiones.getConexion();
             PreparedStatement ps = conexion.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Torneo torneo = new Torneo(
                        rs.getString("nombre"),
                        Juego.valueOf(rs.getString("juego")),
                        Formato.valueOf(rs.getString("formato")),
                        rs.getString("fechaI"),
                        rs.getString("fechaF"),
                        rs.getInt("maxEquipos"));
                torneos.add(torneo);
            }
            return torneos;
        } catch (SQLException e) {
            throw new DAOException("Error al leer los torneos: " + e.getMessage(), e);
        } catch (CampoObligatorioException | ValorFueraDeRangoException e) {
            throw new DAOException("Datos no válidos en la BD: " + e.getMessage(), e);
        }
    }

    @Override
    public void actualizar(Torneo torneo) throws NoEncontradoException, DAOException {

    }

    @Override
    public void borrar(String nombre) throws NoEncontradoException, EstadoTorneoException, DAOException {

    }

    @Override
    public void inscribirEquipo(String nombreTorneo, String nombreEquipo) throws NoEncontradoException, JuegoIncompatibleException, JugadoresInsuficientesException, EquipoYaInscritoException, PlantillaLlenaException, EstadoTorneoException, DAOException {

    }

    @Override
    public void iniciarTorneo(String nombreTorneo) throws NoEncontradoException, EstadoTorneoException, EquiposInsuficientesException, DAOException {

    }

    @Override
    public void finalizarTorneo(String nombreTorneo) throws NoEncontradoException, EstadoTorneoException, DAOException {

    }

    @Override
    public List<Torneo> torneosPorJuego(Juego juego) throws DAOException {
        return List.of();
    }

    @Override
    public List<Torneo> torneosPorEstado(EstadoTorneo estado) throws DAOException {
        return List.of();
    }

}
