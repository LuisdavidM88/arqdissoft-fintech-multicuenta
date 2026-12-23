# Mínimo privilegio: el servicio de cuentas puede usar las claves, pero no leerlas, rotarlas ni borrarlas.
path "transit/encrypt/cuentas-numero" {
  capabilities = ["update"]
}

path "transit/decrypt/cuentas-numero" {
  capabilities = ["update"]
}

path "transit/hmac/cuentas-huella/*" {
  capabilities = ["update"]
}
