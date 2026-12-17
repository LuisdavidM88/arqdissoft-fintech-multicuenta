-- Registro de las sincronizaciones pedidas por cada titular (recurso /v1/sincronizaciones)

CREATE TABLE sincronizacion (
    id           UUID          PRIMARY KEY,
    titular_id   UUID          NOT NULL,
    estado       VARCHAR(12)   NOT NULL CHECK (estado IN ('EN_CURSO', 'COMPLETADA', 'PARCIAL', 'FALLIDA')),
    iniciada_en  TIMESTAMPTZ   NOT NULL,
    terminada_en TIMESTAMPTZ,
    bancos       VARCHAR(2000) NOT NULL  -- resultado por banco en JSON
);

CREATE INDEX ix_sincronizacion_titular ON sincronizacion (titular_id, iniciada_en DESC);
