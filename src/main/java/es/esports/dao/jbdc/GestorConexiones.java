package es.esports.dao;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;

public final class GestorConexiones {
    private static final HikariDataSource POOL;
    static {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:postgresql:///ligagestion?stringtype=unspecified");
        config.setUsername("alumno");
        config.setPassword("alumno");
        config.setMaximumPoolSize(20); /// como mucho 10 conexiones
        config.setMinimumIdle(2); /// al menos 2 abiertas y libres
        config.setConnectionTimeout(30_000); /// ms esperando una conexión libre
        POOL = new HikariDataSource(config);
    }
    private GestorConexiones() { }
    public static Connection getConexion() throws SQLException {
        return POOL.getConnection();
    }
    /// Se llama una vez, al cerrar la aplicación.
    public static void cerrar() {
        POOL.close();
    }
}
