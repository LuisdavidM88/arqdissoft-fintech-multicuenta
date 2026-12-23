#!/bin/bash
# Agrega a un realm que ya existe lo que se sumó después a fintech-realm.json (Keycloak solo importa el archivo la
# primera vez). Se puede repetir: lo que ya existe no se toca.
#   docker exec fm-keycloak bash /opt/keycloak/data/import/actualizar-realm.sh
set -euo pipefail
KC="/opt/keycloak/bin/kcadm.sh"
CONFIG=/tmp/kcadm.config
"$KC" config credentials --config "$CONFIG" --server http://localhost:8080/auth --realm master \
  --user "$KC_BOOTSTRAP_ADMIN_USERNAME" --password "$KC_BOOTSTRAP_ADMIN_PASSWORD" < /dev/null 2> /dev/null

"$KC" update realms/fintech --config "$CONFIG" -s displayName=Multicuenta -s loginTheme=multicuenta \
  -s smtpServer.fromDisplayName=Multicuenta < /dev/null
echo "Inicio de sesión con el tema multicuenta"

existente=$("$KC" get clients --config "$CONFIG" -r fintech -q clientId=ms-consentimiento --fields clientId --format csv --noquotes < /dev/null)
if [ "$existente" = "ms-consentimiento" ]; then
  echo "Cliente ms-consentimiento: ya existe"
else
  "$KC" create clients --config "$CONFIG" -r fintech -f - > /dev/null <<JSON
{
  "clientId": "ms-consentimiento",
  "name": "Servicio de consentimiento",
  "description": "Cuenta de servicio: borra al usuario cuando soporte atiende su solicitud de eliminación (LOPDP)",
  "enabled": true,
  "protocol": "openid-connect",
  "publicClient": false,
  "secret": "${CONSENTIMIENTO_CLIENTE_SECRETO}",
  "standardFlowEnabled": false,
  "implicitFlowEnabled": false,
  "directAccessGrantsEnabled": false,
  "serviceAccountsEnabled": true,
  "fullScopeAllowed": true,
  "redirectUris": [],
  "webOrigins": [],
  "defaultClientScopes": [
    "basic"
  ],
  "optionalClientScopes": [],
  "protocolMappers": [
    {
      "name": "permisos de administración",
      "protocol": "openid-connect",
      "protocolMapper": "oidc-usermodel-client-role-mapper",
      "consentRequired": false,
      "config": {
        "usermodel.clientRoleMapping.clientId": "realm-management",
        "claim.name": "resource_access.realm-management.roles",
        "jsonType.label": "String",
        "multivalued": "true",
        "access.token.claim": "true",
        "id.token.claim": "false",
        "userinfo.token.claim": "false",
        "introspection.token.claim": "true"
      }
    }
  ]
}
JSON
  echo "Cliente ms-consentimiento creado"
fi
# Único permiso: administrar usuarios del realm
"$KC" add-roles --config "$CONFIG" -r fintech --uusername service-account-ms-consentimiento --cclientid realm-management --rolename manage-users < /dev/null
echo "Permiso manage-users asignado a ms-consentimiento"
