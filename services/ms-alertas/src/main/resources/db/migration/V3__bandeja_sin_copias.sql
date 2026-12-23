-- Los eventos ya publicados no se conservan: guardarían una copia de la alerta y de los tokens push aunque el titular
-- revoque su permiso (minimización, LOPDP). Desde ahora el relevo borra cada evento al publicarlo.
DELETE FROM evento_saliente WHERE publicado_en IS NOT NULL;

DROP INDEX ix_evento_pendiente;
ALTER TABLE evento_saliente DROP COLUMN publicado_en;
CREATE INDEX ix_evento_saliente_orden ON evento_saliente (creado_en);
