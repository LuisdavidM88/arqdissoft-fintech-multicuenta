#!/bin/sh
# Arranca Vault, lo inicializa la primera vez, lo desbloquea y deja listo el motor Transit para ms-cuentas.
# Se puede ejecutar muchas veces: lo que ya existe no se toca.
# Desarrollo local: la llave de desbloqueo queda en el volumen vault-datos. En la nube la guarda un KMS (auto-unseal).
set -eu
umask 077

ARRANQUE=/vault/arranque
INICIO=/vault/file/inicio-dev.json
LISTO=/tmp/vault-listo
export VAULT_ADDR=http://127.0.0.1:8200
rm -f "$LISTO"

vault server -config="$ARRANQUE/vault.hcl" &
SERVIDOR=$!
trap 'kill -TERM "$SERVIDOR"; wait "$SERVIDOR"; exit 0' TERM INT

# "vault status" devuelve 0 si está desbloqueado, 2 si está bloqueado y 1 si aún no responde
while true; do
  estado=0
  vault status > /dev/null 2>&1 || estado=$?
  [ "$estado" -ne 1 ] && break
  kill -0 "$SERVIDOR" || exit 1
  sleep 1
done

if [ ! -s "$INICIO" ]; then
  vault operator init -key-shares=1 -key-threshold=1 -format=json > "$INICIO"
fi
valor() { tr -d ' \n' < "$INICIO" | sed "s/.*\"$1\":\[*\"\([^\"]*\)\".*/\1/"; }
vault operator unseal "$(valor unseal_keys_b64)" > /dev/null
VAULT_TOKEN=$(valor root_token)
export VAULT_TOKEN
until vault token lookup > /dev/null 2>&1; do sleep 1; done

# Auditoría de Vault: cada uso de una clave queda registrado (los valores se guardan como HMAC)
vault audit list 2> /dev/null | grep -q '^file/' || vault audit enable file file_path=stdout > /dev/null

# Motor Transit: cifra y descifra sin entregar la clave. Una clave para cifrar y otra para la huella
vault secrets list | grep -q '^transit/' || vault secrets enable transit > /dev/null
for clave in cuentas-numero cuentas-huella; do
  vault read "transit/keys/$clave" > /dev/null 2>&1 \
    || vault write -f "transit/keys/$clave" type=aes256-gcm96 > /dev/null
done

# AppRole: identidad propia del servicio, con token de una hora
vault policy write ms-cuentas "$ARRANQUE/politica-ms-cuentas.hcl" > /dev/null
vault auth list | grep -q '^approle/' || vault auth enable approle > /dev/null
ROL=auth/approle/role/ms-cuentas
vault write "$ROL" token_policies=ms-cuentas token_ttl=1h token_max_ttl=4h > /dev/null
vault write "$ROL/role-id" role_id="$CUENTAS_VAULT_ROLE_ID" > /dev/null
# Buscar una credencial que no existe no es un error para Vault: responde vacío, por eso se revisa el contenido
vault write -format=json "$ROL/secret-id/lookup" secret_id="$CUENTAS_VAULT_SECRET_ID" 2> /dev/null \
  | grep -q secret_id_accessor \
  || vault write "$ROL/custom-secret-id" secret_id="$CUENTAS_VAULT_SECRET_ID" > /dev/null

# Antes de declararse listo comprueba que ms-cuentas puede entrar y cifrar con su propia identidad
VAULT_TOKEN=$(vault write -field=token auth/approle/login \
  role_id="$CUENTAS_VAULT_ROLE_ID" secret_id="$CUENTAS_VAULT_SECRET_ID")
vault write -field=ciphertext transit/encrypt/cuentas-numero plaintext=cHJ1ZWJh > /dev/null
unset VAULT_TOKEN
touch "$LISTO"
echo "Vault listo: motor transit y AppRole ms-cuentas configurados"
wait "$SERVIDOR"
