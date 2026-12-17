package es.esports.dao.jbdc;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import es.esports.excepciones.DAOException;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

public final class GestorConexiones {
    private static HikariDataSource pool;

    private GestorConexiones() { }

    public static void iniciar(Properties props) throws DAOException {
        if (props == null || props.getProperty("db.url") == null) {
            throw new DAOException("Falta la propiedad db.url en la configuración");
        }
        cerrar();
        try {
            HikariConfig config = new HikariConfig();
            config.setJdbcUrl(props.getProperty("jdbc:postgresql:///ligagestion?stringtype=unspecified"));
            config.setUsername("alumno");
            config.setPassword("alumno");
            config.setMaximumPoolSize(20); /// como mucho 10 conexiones
            config.setMinimumIdle(2); /// al menos 2 abiertas y libres
            config.setConnectionTimeout(30_000); /// ms esperando una conexión libre
            pool = new HikariDataSource(config);
        } catch (RuntimeException e) {          // Hikari solo lanza RuntimeException
            throw new DAOException("No se pudo conectar con la base de datos", e);
        }
    }
    public static Connection getConexion() throws SQLException {
        return pool.getConnection();
    }
    /// Se llama una vez, al cerrar la aplicación.
    public static void cerrar() {
        pool.close();
    }
}
