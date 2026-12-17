-- Esquema del servicio de cuentas (base fm_cuentas, dueño svc_cuentas)

CREATE TABLE cuenta_vinculada (
    id                 UUID          PRIMARY KEY,
    titular_id         UUID          NOT NULL,
    banco_id           VARCHAR(10)   NOT NULL CHECK (banco_id IN ('BANCO_A', 'BANCO_B', 'BANCO_C')),
    tipo               VARCHAR(20)   CHECK (tipo IN ('AHORROS', 'CORRIENTE', 'TARJETA_CREDITO')),
    numero_cifrado     VARCHAR(255)  NOT NULL,
    numero_huella      VARCHAR(64)   NOT NULL,
    numero_enmascarado VARCHAR(20)   NOT NULL,
    alias              VARCHAR(40),
    estado             VARCHAR(12)   NOT NULL CHECK (estado IN ('ACTIVA', 'REVOCADA')),
    saldo_monto        NUMERIC(19, 2),
    saldo_moneda       VARCHAR(3),
    saldo_obtenido_en  TIMESTAMPTZ,
    vinculada_en       TIMESTAMPTZ   NOT NULL,
    version            BIGINT        NOT NULL DEFAULT 0
);

-- Un titular no puede tener dos veces activa la misma cuenta; sí puede volver a vincular una revocada.
CREATE UNIQUE INDEX ux_cuenta_activa_por_titular
    ON cuenta_vinculada (titular_id, banco_id, numero_huella)
    WHERE estado = 'ACTIVA';

CREATE INDEX ix_cuenta_titular ON cuenta_vinculada (titular_id);

CREATE TABLE movimiento (
    id            UUID           PRIMARY KEY,
    cuenta_id     UUID           NOT NULL REFERENCES cuenta_vinculada (id) ON DELETE CASCADE,
    banco_id      VARCHAR(10)    NOT NULL,
    id_externo    VARCHAR(80)    NOT NULL,
    fecha         TIMESTAMPTZ    NOT NULL,
    tipo          VARCHAR(7)     NOT NULL CHECK (tipo IN ('DEBITO', 'CREDITO')),
    monto         NUMERIC(19, 2) NOT NULL CHECK (monto >= 0),
    moneda        VARCHAR(3)     NOT NULL,
    descripcion   VARCHAR(200),
    comercio      VARCHAR(80),
    registrado_en TIMESTAMPTZ    NOT NULL,
    -- Idempotencia: el mismo movimiento del banco nunca se guarda dos veces.
    CONSTRAINT ux_movimiento_por_cuenta UNIQUE (cuenta_id, id_externo)
);

CREATE INDEX ix_movimiento_cuenta_fecha ON movimiento (cuenta_id, fecha DESC);
