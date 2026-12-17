-- Copia local de los consentimientos que publica el servicio de consentimiento (eventos de fm.consentimientos).
-- Con ella el servicio de cuentas decide si puede consultar un banco sin llamar a otro servicio en cada operación.

CREATE TABLE autorizacion_banco (
    consentimiento_id UUID         PRIMARY KEY,
    titular_id        UUID         NOT NULL,
    banco_id          VARCHAR(10)  NOT NULL CHECK (banco_id IN ('BANCO_A', 'BANCO_B', 'BANCO_C')),
    finalidad         VARCHAR(40)  NOT NULL,
    alcance           VARCHAR(40)  NOT NULL,   -- SALDOS, MOVIMIENTOS o ambos separados por coma
    estado            VARCHAR(10)  NOT NULL CHECK (estado IN ('VIGENTE', 'REVOCADO', 'VENCIDO')),
    vigente_hasta     DATE         NOT NULL,
    actualizado_en    TIMESTAMPTZ  NOT NULL
);

CREATE INDEX ix_autorizacion_vigente ON autorizacion_banco (titular_id, banco_id) WHERE estado = 'VIGENTE';

CREATE INDEX ix_cuenta_titular_banco ON cuenta_vinculada (titular_id, banco_id) WHERE estado = 'ACTIVA';
