#!/bin/bash
# Crea una base de datos y un usuario propio por microservicio.
# Cada servicio solo tiene permisos sobre su base (base de datos por servicio). PostgreSQL lo ejecuta al crear el volumen;
# si después se agrega un servicio, se puede volver a ejecutar: lo que ya existe no se toca.
#   docker exec fm-postgres bash /docker-entrypoint-initdb.d/01-bases-por-servicio.sh
set -euo pipefail

crear_base() {
  local base="$1"
  local usuario="$2"
  local clave="$3"
  if [ "$(psql --username "$POSTGRES_USER" --dbname postgres -tAc "SELECT 1 FROM pg_database WHERE datname = '${base}'")" = "1" ]; then
    echo "Base ${base}: ya existe"
    return
  fi
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres <<-SQL
	CREATE USER ${usuario} WITH PASSWORD '${clave}';
	CREATE DATABASE ${base} OWNER ${usuario} ENCODING 'UTF8' TEMPLATE template0;
	REVOKE ALL ON DATABASE ${base} FROM PUBLIC;
	GRANT CONNECT, TEMPORARY ON DATABASE ${base} TO ${usuario};
SQL
  # El esquema public queda solo para el dueño de la base
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "${base}" <<-SQL
	REVOKE ALL ON SCHEMA public FROM PUBLIC;
	ALTER SCHEMA public OWNER TO ${usuario};
	CREATE EXTENSION IF NOT EXISTS pgcrypto;
SQL
  echo "Base ${base} creada para el usuario ${usuario}"
}

crear_base fm_cuentas          svc_cuentas          "${CUENTAS_DB_PASSWORD}"
crear_base fm_consentimiento   svc_consentimiento   "${CONSENTIMIENTO_DB_PASSWORD}"
crear_base fm_alertas          svc_alertas          "${ALERTAS_DB_PASSWORD}"
crear_base fm_recomendaciones  svc_recomendaciones  "${RECOMENDACIONES_DB_PASSWORD}"
crear_base fm_identidad        svc_identidad        "${IDENTIDAD_DB_PASSWORD}"
