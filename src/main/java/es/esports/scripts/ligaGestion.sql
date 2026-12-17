-- =====================================================================
--  GestionLiga - Modelo relacional para PostgreSQL
--  Valorant y League of Legends: equipos, jugadores, torneos y partidas.
--
--  Usa tipos ENUM de PostgreSQL (igual que los enum del proyecto Java).
--  Los tipos se crean en este mismo script, antes de las tablas.
--
--  En DBeaver: conectado a ligaGestion, pegar todo y pulsar Alt+X.
--  Se puede ejecutar varias veces: borra y vuelve a crear las tablas.
-- =====================================================================

-- ---------------------------------------------------------------------
--  LIMPIEZA
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS partida_jugador CASCADE;
DROP TABLE IF EXISTS partida CASCADE;
DROP TABLE IF EXISTS torneo_equipo CASCADE;
DROP TABLE IF EXISTS jugador CASCADE;
DROP TABLE IF EXISTS torneo CASCADE;
DROP TABLE IF EXISTS equipo CASCADE;
DROP TYPE IF EXISTS partida_estado_enum CASCADE;
DROP TYPE IF EXISTS formato_enum CASCADE;
DROP TYPE IF EXISTS torneo_estado_enum CASCADE;
DROP TYPE IF EXISTS rol_enum CASCADE;
DROP TYPE IF EXISTS juego_enum CASCADE;

-- ---------------------------------------------------------------------
--  TIPOS ENUM
-- ---------------------------------------------------------------------
CREATE TYPE juego_enum AS ENUM ('Valorant', 'League_of_Legends');
CREATE TYPE rol_enum AS ENUM ('TOP', 'JGL', 'MID', 'ADC', 'SUPP', 'CENTINELA', 'INICIADOR', 'DUELISTA', 'CONTROLADOR');
CREATE TYPE torneo_estado_enum AS ENUM ('PREPARACION', 'ACTIVO', 'FINALIZADO');
CREATE TYPE formato_enum AS ENUM ('BO1', 'BO3', 'BO5');
CREATE TYPE partida_estado_enum AS ENUM ('PENDIENTE', 'FINALIZADA');

-- ---------------------------------------------------------------------
--  EQUIPO
--  Una organización solo puede tener un equipo por juego.
-- ---------------------------------------------------------------------
CREATE TABLE equipo (
    nombre       varchar(100) NOT NULL,
    tag          varchar(5)   NOT NULL,
    juego        juego_enum   NOT NULL,
    organizacion varchar(100) NOT NULL,
    CONSTRAINT equipo_pkey            PRIMARY KEY (nombre),
    CONSTRAINT uq_equipo_nombre_juego UNIQUE (nombre, juego),
    CONSTRAINT uq_equipo_org_juego    UNIQUE (organizacion, juego),
    CONSTRAINT ck_equipo_tag          CHECK (char_length(tag) BETWEEN 2 AND 5)
);

-- ---------------------------------------------------------------------
--  TORNEO
--  Nace en PREPARACION. Mínimo 2 equipos y fechaF >= fechaI.
-- ---------------------------------------------------------------------
CREATE TABLE torneo (
    nombre     varchar(100) NOT NULL,
    estado     torneo_estado_enum NOT NULL DEFAULT 'PREPARACION',
    juego      juego_enum   NOT NULL,
    formato    formato_enum NOT NULL,
    fechai     date         NOT NULL,
    fechaf     date         NOT NULL,
    maxequipos integer      NOT NULL,
    CONSTRAINT torneo_pkey            PRIMARY KEY (nombre),
    CONSTRAINT uq_torneo_nombre_juego UNIQUE (nombre, juego),
    CONSTRAINT ck_torneo_fechas       CHECK (fechaf >= fechai),
    CONSTRAINT ck_torneo_max_equipos  CHECK (maxequipos >= 2)
);

-- ---------------------------------------------------------------------
--  JUGADOR
--  - Edad entre 16 y 60.
--  - rol1 obligatorio, rol2 obligatorio en LoL y opcional en Valorant.
--  - Los roles tienen que ser del juego del jugador y distintos.
--  - equipo NULL = agente libre, y un agente libre no puede ser titular.
--  - Si tiene equipo, tiene que ser del mismo juego.
-- ---------------------------------------------------------------------
CREATE TABLE jugador (
    nickname  varchar(50)  NOT NULL,
    nombre    varchar(50)  NOT NULL,
    apellido1 varchar(50)  NOT NULL,
    apellido2 varchar(50)  NOT NULL DEFAULT '',
    edad      integer      NOT NULL,
    juego     juego_enum   NOT NULL,
    rol1      rol_enum     NOT NULL,
    rol2      rol_enum     NULL,
    equipo    varchar(100) NULL,
    titular   boolean      NOT NULL DEFAULT false,
    CONSTRAINT jugador_pkey          PRIMARY KEY (nickname),
    CONSTRAINT uq_jugador_nick_juego UNIQUE (nickname, juego),
    CONSTRAINT fk_jugador_equipo     FOREIGN KEY (equipo, juego) REFERENCES equipo (nombre, juego),
    CONSTRAINT ck_jugador_edad       CHECK (edad BETWEEN 16 AND 60),
    CONSTRAINT ck_jugador_roles_distintos CHECK (rol2 IS NULL OR rol1 <> rol2),
    CONSTRAINT ck_jugador_rol1_juego CHECK (
           (juego = 'Valorant'          AND rol1 IN ('CENTINELA', 'INICIADOR', 'DUELISTA', 'CONTROLADOR'))
        OR (juego = 'League_of_Legends' AND rol1 IN ('TOP', 'JGL', 'MID', 'ADC', 'SUPP'))),
    CONSTRAINT ck_jugador_rol2_juego CHECK (
           (juego = 'Valorant'          AND (rol2 IS NULL OR rol2 IN ('CENTINELA', 'INICIADOR', 'DUELISTA', 'CONTROLADOR')))
        OR (juego = 'League_of_Legends' AND rol2 IN ('TOP', 'JGL', 'MID', 'ADC', 'SUPP'))),
    CONSTRAINT ck_jugador_titular    CHECK (equipo IS NOT NULL OR titular = false)
);

-- ---------------------------------------------------------------------
--  TORNEO_EQUIPO  (equipos inscritos en cada torneo, relación N:M)
--  El equipo tiene que ser del mismo juego que el torneo.
--  Al borrar un torneo se borran sus inscripciones.
-- ---------------------------------------------------------------------
CREATE TABLE torneo_equipo (
    torneo varchar(100) NOT NULL,
    equipo varchar(100) NOT NULL,
    juego  juego_enum   NOT NULL,
    CONSTRAINT torneo_equipo_pkey     PRIMARY KEY (torneo, equipo),
    CONSTRAINT uq_torneoequipo_juego  UNIQUE (torneo, equipo, juego),
    CONSTRAINT fk_torneoequipo_torneo FOREIGN KEY (torneo, juego) REFERENCES torneo (nombre, juego) ON DELETE CASCADE,
    CONSTRAINT fk_torneoequipo_equipo FOREIGN KEY (equipo, juego) REFERENCES equipo (nombre, juego)
);

-- ---------------------------------------------------------------------
--  PARTIDA
--  - Los dos equipos tienen que estar inscritos en el torneo y ser distintos.
--  - Nace PENDIENTE sin ganador. FINALIZADA <=> hay ganador, y el
--    ganador es uno de los dos equipos.
-- ---------------------------------------------------------------------
CREATE TABLE partida (
    id      integer      GENERATED BY DEFAULT AS IDENTITY,
    torneo  varchar(100) NOT NULL,
    equipo1 varchar(100) NOT NULL,
    equipo2 varchar(100) NOT NULL,
    ganador varchar(100) NULL,
    estado  partida_estado_enum NOT NULL DEFAULT 'PENDIENTE',
    fecha   date         NOT NULL,
    juego   juego_enum   NOT NULL,
    CONSTRAINT partida_pkey        PRIMARY KEY (id),
    CONSTRAINT uq_partida_id_juego UNIQUE (id, juego),
    CONSTRAINT fk_partida_equipo1  FOREIGN KEY (torneo, equipo1, juego) REFERENCES torneo_equipo (torneo, equipo, juego),
    CONSTRAINT fk_partida_equipo2  FOREIGN KEY (torneo, equipo2, juego) REFERENCES torneo_equipo (torneo, equipo, juego),
    CONSTRAINT fk_partida_ganador  FOREIGN KEY (ganador) REFERENCES equipo (nombre),
    CONSTRAINT ck_partida_equipos_distintos CHECK (equipo1 <> equipo2),
    CONSTRAINT ck_partida_ganador  CHECK (ganador IS NULL OR ganador IN (equipo1, equipo2)),
    CONSTRAINT ck_partida_estado   CHECK (
           (estado = 'PENDIENTE'  AND ganador IS NULL)
        OR (estado = 'FINALIZADA' AND ganador IS NOT NULL))
);

-- ---------------------------------------------------------------------
--  PARTIDA_JUGADOR  (alineaciones de cada partida)
--  lado = 1 -> juega con equipo1, lado = 2 -> con equipo2.
--  El jugador tiene que ser del mismo juego que la partida y no puede
--  repetirse dentro de ella.
-- ---------------------------------------------------------------------
CREATE TABLE partida_jugador (
    partida integer     NOT NULL,
    jugador varchar(50) NOT NULL,
    lado    smallint    NOT NULL,
    juego   juego_enum  NOT NULL,
    CONSTRAINT partida_jugador_pkey PRIMARY KEY (partida, jugador),
    CONSTRAINT fk_pj_partida FOREIGN KEY (partida, juego) REFERENCES partida (id, juego) ON DELETE CASCADE,
    CONSTRAINT fk_pj_jugador FOREIGN KEY (jugador, juego) REFERENCES jugador (nickname, juego) ON DELETE CASCADE,
    CONSTRAINT ck_pj_lado    CHECK (lado IN (1, 2))
);