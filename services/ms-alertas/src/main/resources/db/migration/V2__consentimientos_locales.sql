-- Copia local de los consentimientos con finalidad DETECTAR_MOVIMIENTOS_INUSUALES (estado transportado por eventos).
-- Solo se crean alertas de los bancos donde el titular autorizó esta finalidad (limitación de finalidad, LOPDP).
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
