-- Llaves de idempotencia (cabecera Idempotency-Key): si la app reintenta, recibe el recurso original sin repetir la acción.
CREATE TABLE llave_idempotencia (
    id         UUID         PRIMARY KEY,   -- derivado de titular, operación y llave
    recurso_id UUID         NOT NULL,
    creada_en  TIMESTAMPTZ  NOT NULL
);
