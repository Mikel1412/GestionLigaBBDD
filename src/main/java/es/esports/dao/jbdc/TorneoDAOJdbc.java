package es.esports.dao.jbdc;

import es.esports.dao.PartidaDAO;
import es.esports.dao.TorneoDAO;
import es.esports.excepciones.DAOException;
import es.esports.excepciones.DuplicadoException;
import es.esports.excepciones.NoEncontradoException;
import es.esports.excepciones.reglaNegocioException.*;
import es.esports.modelo.*;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class TorneoDAOJdbc implements TorneoDAO {
    @Override
    public void crear(Torneo torneo) throws DuplicadoException, DAOException {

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
