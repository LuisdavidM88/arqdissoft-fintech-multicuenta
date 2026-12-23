-- Usuarios que se deben borrar del servicio de identidad (Keycloak) porque soporte atendió su solicitud de eliminación.
-- La fila se guarda en la misma transacción que atiende la solicitud y se quita cuando Keycloak confirma el borrado.
-- Si Keycloak no responde, espera aquí y se vuelve a intentar: la eliminación nunca queda a medias.
CREATE TABLE cuenta_acceso_por_borrar (
    titular_id   UUID         PRIMARY KEY,
    pedida_en    TIMESTAMPTZ  NOT NULL,
    intentos     INTEGER      NOT NULL DEFAULT 0,
    ultimo_error VARCHAR(300)
);
