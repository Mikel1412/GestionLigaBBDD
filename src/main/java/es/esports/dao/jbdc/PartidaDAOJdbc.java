package es.esports.dao.jbdc;

import es.esports.dao.PartidaDAO;
import es.esports.excepciones.DAOException;
import es.esports.excepciones.NoEncontradoException;
import es.esports.modelo.EstadoPartida;
import es.esports.modelo.Partida;

import java.util.List;

public class PartidaDAOJdbc implements PartidaDAO {
    @Override
    public void crear(Partida partida) throws DAOException {

    }

    @Override
    public Partida leer(int id) throws NoEncontradoException, DAOException {
        return null;
    }

    @Override
    public List<Partida> leerTodos() throws DAOException {
        return List.of();
    }

    @Override
    public void actualizar(Partida partida) throws NoEncontradoException, DAOException {

    }

    @Override
    public void borrar(int id) throws NoEncontradoException, DAOException {

    }

    @Override
    public List<Partida> partidasDeTorneo(String torneo) throws DAOException {
        return List.of();
    }

    @Override
    public List<Partida> partidasPorEquipo(String equipo) throws DAOException {
        return List.of();
    }

    @Override
    public List<Partida> partidasPorEstado(EstadoPartida estado) throws DAOException {
        return List.of();
    }

    @Override
    public boolean existePartida(int id) throws DAOException {
        return false;
    }

    @Override
    public Partida proximaPartida(String equipo) throws NoEncontradoException, DAOException {
        return null;
    }

    @Override
    public List<Partida> partidasGanadasPorEquipo(String equipo) throws DAOException {
        return List.of();
    }

    @Override
    public int contarPartidasJugadas(String equipo) throws DAOException {
        return 0;
    }
}
