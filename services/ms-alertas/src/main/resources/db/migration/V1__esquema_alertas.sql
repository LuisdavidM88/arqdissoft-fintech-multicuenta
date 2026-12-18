-- Esquema del servicio de alertas (base fm_alertas, dueño svc_alertas)

-- Reglas del usuario. MONTO_MAXIMO usa monto_maximo; HORARIO usa hora_desde y hora_hasta; COMERCIO_NUEVO no usa parámetros.
CREATE TABLE regla (
    id           UUID          PRIMARY KEY,
    titular_id   UUID          NOT NULL,
    tipo         VARCHAR(16)   NOT NULL CHECK (tipo IN ('MONTO_MAXIMO', 'HORARIO', 'COMERCIO_NUEVO')),
    monto_maximo NUMERIC(14,2),
    hora_desde   TIME,
    hora_hasta   TIME,
    canales      VARCHAR(20)   NOT NULL,   -- push, correo o ambos separados por coma
    activa       BOOLEAN       NOT NULL,
    creada_en    TIMESTAMPTZ   NOT NULL,
    version      BIGINT        NOT NULL DEFAULT 0,
    CHECK (tipo <> 'MONTO_MAXIMO' OR monto_maximo > 0),
    CHECK (tipo <> 'HORARIO' OR (hora_desde IS NOT NULL AND hora_hasta IS NOT NULL))
);

CREATE INDEX ix_regla_titular ON regla (titular_id, creada_en);

-- Alertas. id_evento es único: un MovimientoInusual repetido no crea otra alerta (Idempotent Consumer).
CREATE TABLE alerta (
    id               UUID          PRIMARY KEY,
    id_evento        UUID          NOT NULL UNIQUE,
    titular_id       UUID          NOT NULL,
    cuenta_id        UUID          NOT NULL,
    banco_id         VARCHAR(10)   NOT NULL,
    movimiento_id    UUID          NOT NULL,
    regla_id         UUID,
    motivo           VARCHAR(400)  NOT NULL,
    monto            NUMERIC(14,2) NOT NULL,
    moneda           CHAR(3)       NOT NULL,
    comercio         VARCHAR(120),
    fecha_movimiento TIMESTAMPTZ   NOT NULL,
    canales          VARCHAR(20)   NOT NULL,
    creada_en        TIMESTAMPTZ   NOT NULL,
    leida            BOOLEAN       NOT NULL DEFAULT FALSE,
    reconocida       BOOLEAN       NOT NULL DEFAULT FALSE,
    version          BIGINT        NOT NULL DEFAULT 0
);

CREATE INDEX ix_alerta_titular ON alerta (titular_id, creada_en DESC);
CREATE INDEX ix_alerta_titular_banco ON alerta (titular_id, banco_id);

-- Dispositivos móviles para las notificaciones push.
CREATE TABLE dispositivo (
    id            UUID          PRIMARY KEY,
    titular_id    UUID          NOT NULL,
    plataforma    VARCHAR(10)   NOT NULL CHECK (plataforma IN ('android', 'ios')),
    token_push    VARCHAR(200)  NOT NULL,
    registrado_en TIMESTAMPTZ   NOT NULL,
    UNIQUE (titular_id, token_push)
);

-- Comercios que el usuario reconoció como suyos al revisar una alerta; la regla COMERCIO_NUEVO ya no los marca.
CREATE TABLE comercio_reconocido (
    titular_id    UUID          NOT NULL,
    comercio      VARCHAR(120)  NOT NULL,
    reconocido_en TIMESTAMPTZ   NOT NULL,
    PRIMARY KEY (titular_id, comercio)
);

-- Bandeja de salida (Transactional Outbox) para AlertaCreada.
CREATE TABLE evento_saliente (
    id                 UUID          PRIMARY KEY,
    tipo               VARCHAR(40)   NOT NULL,
    clave_enrutamiento VARCHAR(60)   NOT NULL,
    carga              TEXT          NOT NULL,
    creado_en          TIMESTAMPTZ   NOT NULL,
    publicado_en       TIMESTAMPTZ,
    intentos           INTEGER       NOT NULL DEFAULT 0,
    ultimo_error       VARCHAR(300)
);

CREATE INDEX ix_evento_pendiente ON evento_saliente (creado_en) WHERE publicado_en IS NULL;
