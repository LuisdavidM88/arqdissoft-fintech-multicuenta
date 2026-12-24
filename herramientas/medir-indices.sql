-- Cuánto ayuda el índice (titular_id, fecha) a la consulta de gastos por categoría del servicio de recomendaciones.
-- Trabaja en un esquema aparte, con 1.000.000 de movimientos ficticios de 5.000 titulares, y lo borra al terminar.
-- Uso: docker exec -i fm-postgres psql -U fm_admin -d postgres -v ON_ERROR_STOP=1 -At < herramientas/medir-indices.sql
\set QUIET on
SET client_min_messages = warning;
DROP SCHEMA IF EXISTS medicion CASCADE;
CREATE SCHEMA medicion;
SET search_path = medicion, public;
SELECT setseed(0.42) \g /dev/null

-- Las mismas columnas e índices que crea Flyway en fm_recomendaciones (V1__esquema_recomendaciones.sql)
CREATE TABLE consentimiento_local (consentimiento_id UUID PRIMARY KEY, titular_id UUID NOT NULL, banco_id VARCHAR(20) NOT NULL,
    alcance VARCHAR(40) NOT NULL, estado VARCHAR(10) NOT NULL, vigente_hasta DATE NOT NULL, actualizado_en TIMESTAMPTZ NOT NULL);
CREATE INDEX ix_consentimiento_local_titular ON consentimiento_local (titular_id, banco_id);
CREATE TABLE movimiento (movimiento_id UUID PRIMARY KEY, id_evento UUID NOT NULL UNIQUE, titular_id UUID NOT NULL,
    banco_id VARCHAR(20) NOT NULL, fecha TIMESTAMPTZ NOT NULL, tipo VARCHAR(7) NOT NULL, monto NUMERIC(14,2) NOT NULL,
    moneda CHAR(3) NOT NULL, comercio VARCHAR(120), categoria VARCHAR(20) NOT NULL, servicio VARCHAR(40), recibido_en TIMESTAMPTZ NOT NULL);

INSERT INTO consentimiento_local
SELECT md5('c' || n || b)::uuid, md5('titular' || n)::uuid, b, 'SALDOS,MOVIMIENTOS', 'VIGENTE', DATE '2027-06-30', now()
  FROM generate_series(1, 5000) n, unnest(ARRAY['BANCO_A', 'BANCO_B', 'BANCO_C']) b;
INSERT INTO movimiento
SELECT md5('m' || g)::uuid, md5('e' || g)::uuid, md5('titular' || (1 + floor(random() * 5000))::int)::uuid,
       (ARRAY['BANCO_A', 'BANCO_B', 'BANCO_C'])[1 + floor(random() * 3)::int], TIMESTAMPTZ '2026-10-01' + random() * INTERVAL '90 days',
       CASE WHEN random() < 0.88 THEN 'DEBITO' ELSE 'CREDITO' END, round((random() * 120 + 1)::numeric, 2), 'USD', 'Comercio ' || (g % 400),
       (ARRAY['ALIMENTACION', 'COMPRAS', 'TRANSPORTE', 'SALUD', 'SUSCRIPCIONES', 'SERVICIOS', 'OTROS'])[1 + floor(random() * 7)::int], NULL, now()
  FROM generate_series(1, 1000000) g;

-- Mediana de 21 consultas de titulares distintos, con el tiempo que informa EXPLAIN ANALYZE
CREATE FUNCTION medir(OUT mediana_ms numeric, OUT paginas_leidas numeric) AS $$
DECLARE plan json; t numeric[] := '{}'; p numeric[] := '{}';
BEGIN
  FOR i IN 0..21 LOOP
    EXECUTE format($q$EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON)
      SELECT m.categoria, SUM(m.monto) AS total FROM medicion.movimiento m
       WHERE m.titular_id = %L AND m.tipo = 'DEBITO' AND m.fecha >= '2026-12-01' AND m.fecha < '2027-01-01'
         AND EXISTS (SELECT 1 FROM medicion.consentimiento_local c WHERE c.titular_id = m.titular_id AND c.banco_id = m.banco_id
                        AND c.estado = 'VIGENTE' AND c.vigente_hasta >= '2026-12-23' AND c.alcance LIKE '%%MOVIMIENTOS%%')
       GROUP BY m.categoria ORDER BY total DESC, m.categoria$q$, md5('titular' || (100 + i * 200))::uuid) INTO plan;
    CONTINUE WHEN i = 0;  -- la primera solo prepara la sesión
    t := t || (plan->0->>'Execution Time')::numeric;
    p := p || ((plan->0->'Plan'->>'Shared Hit Blocks')::numeric + (plan->0->'Plan'->>'Shared Read Blocks')::numeric);
  END LOOP;
  SELECT round(percentile_cont(0.5) WITHIN GROUP (ORDER BY x)::numeric, 2) INTO mediana_ms FROM unnest(t) x;
  SELECT percentile_cont(0.5) WITHIN GROUP (ORDER BY x)::numeric INTO paginas_leidas FROM unnest(p) x;
END $$ LANGUAGE plpgsql;

VACUUM ANALYZE movimiento;
ANALYZE consentimiento_local;
SELECT 'PostgreSQL ' || current_setting('server_version') || ', ' || count(*) || ' movimientos' FROM movimiento;
SELECT 'Sin el índice: ' || mediana_ms || ' ms, ' || paginas_leidas || ' páginas leídas' FROM medir();
CREATE INDEX ix_movimiento_titular_fecha ON movimiento (titular_id, fecha);
SELECT 'Con el índice: ' || mediana_ms || ' ms, ' || paginas_leidas || ' páginas leídas' FROM medir();
SELECT 'Tamaño del índice: ' || pg_size_pretty(pg_relation_size('ix_movimiento_titular_fecha')) || ' para una tabla de ' || pg_size_pretty(pg_relation_size('movimiento'));
DROP SCHEMA medicion CASCADE;
