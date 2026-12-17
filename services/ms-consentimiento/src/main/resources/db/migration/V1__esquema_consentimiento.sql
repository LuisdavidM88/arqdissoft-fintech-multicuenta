-- Esquema del servicio de consentimiento (base fm_consentimiento, dueño svc_consentimiento)

-- Datos personales del titular; se pueden rectificar y se anonimizan al atender una solicitud de eliminación.
CREATE TABLE perfil_titular (
    titular_id     UUID         PRIMARY KEY,
    nombre         VARCHAR(80),
    correo         VARCHAR(120),
    telefono       VARCHAR(16),
    creado_en      TIMESTAMPTZ  NOT NULL,
    actualizado_en TIMESTAMPTZ  NOT NULL,
    version        BIGINT       NOT NULL DEFAULT 0
);

-- Consentimiento específico: un banco, una finalidad y un alcance, con vigencia máxima de 12 meses.
CREATE TABLE consentimiento (
    id            UUID         PRIMARY KEY,
    titular_id    UUID         NOT NULL,
    banco_id      VARCHAR(10)  NOT NULL CHECK (banco_id IN ('BANCO_A', 'BANCO_B', 'BANCO_C')),
    finalidad     VARCHAR(40)  NOT NULL
        CHECK (finalidad IN ('CONSOLIDAR_SALDOS', 'RECOMENDAR_AHORRO', 'DETECTAR_MOVIMIENTOS_INUSUALES')),
    alcance       VARCHAR(40)  NOT NULL,   -- SALDOS, MOVIMIENTOS o ambos separados por coma
    estado        VARCHAR(10)  NOT NULL CHECK (estado IN ('VIGENTE', 'REVOCADO', 'VENCIDO')),
    otorgado_en   TIMESTAMPTZ  NOT NULL,
    vigente_hasta DATE         NOT NULL,
    revocado_en   TIMESTAMPTZ,
    version       BIGINT       NOT NULL DEFAULT 0
);

-- Un solo consentimiento vigente por titular, banco y finalidad.
CREATE UNIQUE INDEX ux_consentimiento_vigente
    ON consentimiento (titular_id, banco_id, finalidad)
    WHERE estado = 'VIGENTE';

CREATE INDEX ix_consentimiento_titular ON consentimiento (titular_id, otorgado_en DESC);
CREATE INDEX ix_consentimiento_por_vencer ON consentimiento (vigente_hasta) WHERE estado = 'VIGENTE';

-- Solicitudes de eliminación u oposición que atiende el analista de soporte.
CREATE TABLE solicitud (
    id           UUID         PRIMARY KEY,
    titular_id   UUID         NOT NULL,
    tipo         VARCHAR(12)  NOT NULL CHECK (tipo IN ('ELIMINACION', 'OPOSICION')),
    motivo       VARCHAR(500),
    estado       VARCHAR(12)  NOT NULL CHECK (estado IN ('RECIBIDA', 'EN_REVISION', 'ATENDIDA', 'RECHAZADA')),
    creada_en    TIMESTAMPTZ  NOT NULL,
    atendida_en  TIMESTAMPTZ,
    respuesta    VARCHAR(500),
    atendida_por VARCHAR(80),
    version      BIGINT       NOT NULL DEFAULT 0
);

CREATE INDEX ix_solicitud_titular ON solicitud (titular_id, creada_en DESC);
CREATE INDEX ix_solicitud_estado ON solicitud (estado, creada_en DESC);

-- Registro de quién accedió o cambió los datos de cada titular.
CREATE TABLE registro_auditoria (
    id         UUID          PRIMARY KEY,
    titular_id UUID          NOT NULL,
    actor      VARCHAR(80)   NOT NULL,
    accion     VARCHAR(12)   NOT NULL
        CHECK (accion IN ('CONSULTA', 'CREACION', 'MODIFICACION', 'REVOCACION', 'ELIMINACION', 'EXPORTACION')),
    recurso    VARCHAR(120)  NOT NULL,
    finalidad  VARCHAR(40),
    detalle    VARCHAR(300),
    fecha      TIMESTAMPTZ   NOT NULL
);

CREATE INDEX ix_auditoria_titular_fecha ON registro_auditoria (titular_id, fecha DESC);

-- La auditoría es de solo inserción: ni el propio servicio puede modificar o borrar un registro.
CREATE FUNCTION impedir_cambios_auditoria() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'El registro de auditoría es de solo inserción';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER tr_auditoria_solo_insercion
    BEFORE UPDATE OR DELETE ON registro_auditoria
    FOR EACH ROW EXECUTE FUNCTION impedir_cambios_auditoria();

-- Bandeja de salida (Transactional Outbox): el evento se guarda en la misma transacción que el cambio y un
-- relevo lo publica en RabbitMQ. Si el broker no está disponible, el evento espera aquí y no se pierde.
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

-- Llaves de idempotencia (cabecera Idempotency-Key): repetir la misma petición devuelve el recurso original.
CREATE TABLE llave_idempotencia (
    id         UUID         PRIMARY KEY,   -- derivado de titular, operación y llave
    recurso_id UUID         NOT NULL,
    creada_en  TIMESTAMPTZ  NOT NULL
);
