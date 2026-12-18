-- Servicio de recomendaciones. Guarda solo lo necesario para recomendar ahorro (minimización, LOPDP):
-- sin número de cuenta ni descripción del banco; el comercio y la categoría bastan.

-- Copia local de los consentimientos con finalidad RECOMENDAR_AHORRO (estado transportado por eventos)
CREATE TABLE consentimiento_local (
    consentimiento_id UUID PRIMARY KEY,
    titular_id        UUID        NOT NULL,
    banco_id          VARCHAR(20) NOT NULL,
    alcance           VARCHAR(40) NOT NULL,   -- SALDOS,MOVIMIENTOS
    estado            VARCHAR(10) NOT NULL CHECK (estado IN ('VIGENTE', 'REVOCADO', 'VENCIDO')),
    vigente_hasta     DATE        NOT NULL,
    actualizado_en    TIMESTAMPTZ NOT NULL
);
CREATE INDEX ix_consentimiento_local_titular ON consentimiento_local (titular_id, banco_id);

CREATE TABLE movimiento (
    movimiento_id UUID PRIMARY KEY,
    id_evento     UUID          NOT NULL UNIQUE,   -- consumidor idempotente
    titular_id    UUID          NOT NULL,
    banco_id      VARCHAR(20)   NOT NULL,
    fecha         TIMESTAMPTZ   NOT NULL,
    tipo          VARCHAR(7)    NOT NULL CHECK (tipo IN ('DEBITO', 'CREDITO')),
    monto         NUMERIC(14,2) NOT NULL CHECK (monto >= 0),
    moneda        CHAR(3)       NOT NULL,
    comercio      VARCHAR(120),
    categoria     VARCHAR(20)   NOT NULL,
    servicio      VARCHAR(40),                     -- suscripción reconocida (Netflix, Spotify...)
    recibido_en   TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_movimiento_titular_fecha ON movimiento (titular_id, fecha);
CREATE INDEX ix_movimiento_titular_banco ON movimiento (titular_id, banco_id);
CREATE INDEX ix_movimiento_recibido ON movimiento (recibido_en);

CREATE TABLE recomendacion (
    id             UUID PRIMARY KEY,
    titular_id     UUID          NOT NULL,
    estrategia     VARCHAR(25)   NOT NULL CHECK (estrategia IN ('GASTO_RECURRENTE', 'SUSCRIPCION_DUPLICADA', 'META_AHORRO')),
    clave          VARCHAR(80)   NOT NULL,         -- identifica la misma recomendación entre recálculos
    titulo         VARCHAR(160)  NOT NULL,
    descripcion    VARCHAR(600)  NOT NULL,
    ahorro_mensual NUMERIC(14,2) NOT NULL CHECK (ahorro_mensual >= 0),
    moneda         CHAR(3)       NOT NULL,
    estado         VARCHAR(10)   NOT NULL CHECK (estado IN ('NUEVA', 'ACEPTADA', 'DESCARTADA')),
    generada_en    TIMESTAMPTZ   NOT NULL,
    actualizada_en TIMESTAMPTZ   NOT NULL,
    version        BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uq_recomendacion_titular_clave UNIQUE (titular_id, clave)
);

-- Titulares con datos nuevos: el recálculo los procesa en lote (un recálculo por sincronización, no por movimiento)
CREATE TABLE recalculo_pendiente (
    titular_id    UUID PRIMARY KEY,
    solicitado_en TIMESTAMPTZ NOT NULL
);
