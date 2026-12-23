#!/bin/sh
# Crea una versión nueva de la clave que cifra los números de cuenta. Lo ya cifrado se sigue pudiendo leer.
# Uso: docker exec fm-vault sh /vault/arranque/rotar-clave.sh
set -eu
export VAULT_ADDR=http://127.0.0.1:8200
VAULT_TOKEN=$(tr -d ' \n' < /vault/file/inicio-dev.json | sed 's/.*"root_token":"\([^"]*\)".*/\1/')
export VAULT_TOKEN
vault write -f transit/keys/cuentas-numero/rotate > /dev/null
echo "Versión vigente: $(vault read -field=latest_version transit/keys/cuentas-numero)"
