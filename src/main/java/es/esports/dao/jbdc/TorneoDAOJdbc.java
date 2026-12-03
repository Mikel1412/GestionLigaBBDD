package es.esports.dao.jbdc;

import es.esports.dao.PartidaDAO;
import es.esports.dao.TorneoDAO;
import es.esports.excepciones.DAOException;
import es.esports.excepciones.DuplicadoException;
import es.esports.excepciones.NoEncontradoException;
import es.esports.excepciones.reglaNegocioException.*;
import es.esports.modelo.EstadoTorneo;
import es.esports.modelo.Juego;
import es.esports.modelo.Torneo;

import java.util.List;

public class TorneoDAOJdbc implements TorneoDAO {
    @Override
    public void crear(Torneo torneo) throws DuplicadoException, DAOException {

    }

    @Override
    public Torneo leer(String nombre) throws NoEncontradoException, DAOException {
        return null;
    }

    @Override
    public List<Torneo> leerTodos() throws DAOException {
        return List.of();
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
