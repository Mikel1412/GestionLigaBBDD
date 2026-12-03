package es.esports.dao.jbdc;

import es.esports.dao.EquipoDAO;
import es.esports.excepciones.DAOException;
import es.esports.excepciones.DuplicadoException;
import es.esports.excepciones.NoEncontradoException;
import es.esports.modelo.Equipo;
import es.esports.modelo.Juego;

import java.util.List;

public class EquipoDAOJdbc implements EquipoDAO {

    @Override
    public void crear(Equipo equipo) throws DuplicadoException, DAOException {

    }

    @Override
    public Equipo leer(String nombre) throws NoEncontradoException, DAOException {
        return null;
    }

    @Override
    public List<Equipo> leerTodos() throws NoEncontradoException, DAOException {
        return List.of();
    }

    @Override
    public void actualizar(Equipo equipo) throws NoEncontradoException, DAOException {

    }

    @Override
    public void borrar(String nombre) throws NoEncontradoException, DAOException {

    }

    @Override
    public List<Equipo> equiposPorJuego(Juego juego) throws DAOException {
        return List.of();
    }

    @Override
    public List<Equipo> buscarPorNombre(String texto) throws DAOException {
        return List.of();
    }

    @Override
    public List<Equipo> equiposDeOrganizacion(String organizacion) throws DAOException {
        return List.of();
    }
}
