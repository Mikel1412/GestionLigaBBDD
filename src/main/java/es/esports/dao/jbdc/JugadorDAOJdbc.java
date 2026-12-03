package es.esports.dao.jbdc;

import es.esports.dao.JugadorDAO;
import es.esports.excepciones.DAOException;
import es.esports.excepciones.DuplicadoException;
import es.esports.excepciones.NoEncontradoException;
import es.esports.excepciones.reglaNegocioException.JuegoIncompatibleException;
import es.esports.excepciones.reglaNegocioException.JugadorSinEquipoException;
import es.esports.excepciones.reglaNegocioException.JugadorYaFichadoException;
import es.esports.excepciones.reglaNegocioException.PlantillaLlenaException;
import es.esports.modelo.Equipo;
import es.esports.modelo.Juego;
import es.esports.modelo.Jugador;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

public class JugadorDAOJdbc implements JugadorDAO {
    @Override
    public void crearJugador(Jugador jugador) throws DuplicadoException, DAOException {
        try(Connection conexion = GestorConexiones.getConexion();
            Statement sentencia = conexion.createStatement();
            ResultSet resultado = sentencia.executeQuery("INSERT INTO jugador " +
                    "VALUES ("+jugador.getNickname()+","+jugador.getNombre()+"");){
            if (resultado.next()){
                System.out.println("Empleados: " + resultado.getInt(1));
            }
        }catch (SQLException e) {
            throw new RuntimeException(e);
    }

    @Override
    public Jugador leerJugador(String nickname) throws NoEncontradoException, DAOException {
        try(Connection conexion = GestorConexiones.getConexion();
            Statement sentencia = conexion.createStatement();
            ResultSet resultado = sentencia.executeQuery("SELECT * FROM jugador WHERE nickname='"+nickname+"';");){
                if (resultado.next()){
                    System.out.println("Empleados: " + resultado.getInt(1));
                }
        }catch (SQLException e) {
        throw new RuntimeException(e);
    }

    @Override
    public List<Jugador> leerTodosJugadores() throws DAOException {
        return List.of();
    }

    @Override
    public void actualizarJugador(Jugador jugador) throws NoEncontradoException, DAOException {

    }

    @Override
    public void borrarJugador(String nickname) throws NoEncontradoException, DAOException {

    }

    @Override
    public int contarJugadores() throws DAOException {
        return 0;
    }

    @Override
    public List<Jugador> jugadoresLibres() throws DAOException {
        return List.of();
    }

    @Override
    public List<Jugador> buscarJugadorPorJuego(Juego juego) throws DAOException {
        return List.of();
    }

    @Override
    public void ficharPorEquipo(String nickname, Equipo equipo) throws NoEncontradoException, JugadorYaFichadoException, JuegoIncompatibleException, PlantillaLlenaException, DAOException {

    }

    @Override
    public void liberarJugador(String nickname) throws NoEncontradoException, JugadorSinEquipoException, DAOException {

    }

    @Override
    public void traspasarJugador(String nickname, Equipo nuevoEquipo) throws NoEncontradoException, JugadorSinEquipoException, JugadorYaFichadoException, JuegoIncompatibleException, PlantillaLlenaException, DAOException {

    }

    @Override
    public void cambiarTitularidad(String nickname, boolean titular) throws NoEncontradoException, JugadorSinEquipoException, PlantillaLlenaException, DAOException {

    }

    @Override
    public List<Jugador> jugadoresDeEquipo(String equipo) throws DAOException {
        return List.of();
    }

    @Override
    public void liberarJugadoresDeEquipo(String equipo) throws DAOException {

    }
}
