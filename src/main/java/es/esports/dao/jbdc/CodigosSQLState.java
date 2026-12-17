package es.esports.dao.jbdc;


public class CodigosSQLState {

    // ---------- Estándar de SQL (los lanza la propia base de datos) ----------
    protected static final String CLAVE_DUPLICADA = "23505";
    protected static final String CLAVE_AJENA = "23503";
    protected static final String CHECK_FALLIDO = "23514";

    // ---------- Propios: los lanza la función inscribir_equipo (sql/02_funciones.sql) ----------
    protected static final String TORNEO_NO_EXISTE = "LG001";
    protected static final String EQUIPO_NO_EXISTE = "LG002";
    protected static final String JUEGO_INCOMPATIBLE = "LG003";
    protected static final String JUGADORES_INSUFICIENTES = "LG004";
    protected static final String ESTADO_TORNEO = "LG005";
    protected static final String EQUIPO_YA_INSCRITO = "LG006";
    protected static final String TORNEO_LLENO = "LG007";

    private CodigosSQLState() { }
}
