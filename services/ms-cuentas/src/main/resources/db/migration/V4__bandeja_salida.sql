-- Bandeja de salida (Transactional Outbox): los eventos se guardan en la misma transacción que los datos y un relevo
-- los publica después. Al publicarse se borran, para no dejar aquí una copia de los movimientos (minimización, LOPDP).
CREATE TABLE evento_saliente (
    id                 UUID          PRIMARY KEY,
    tipo               VARCHAR(40)   NOT NULL,
    exchange           VARCHAR(60)   NOT NULL,
    clave_enrutamiento VARCHAR(60)   NOT NULL,
    carga              TEXT          NOT NULL,
    creado_en          TIMESTAMPTZ   NOT NULL,
    intentos           INTEGER       NOT NULL DEFAULT 0,
    ultimo_error       VARCHAR(300)
);

CREATE INDEX ix_evento_saliente_orden ON evento_saliente (creado_en);
