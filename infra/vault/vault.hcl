# Vault con almacenamiento en disco: las claves sobreviven a un reinicio (el modo "dev" las perdería).
# Sin TLS porque solo se usa dentro de la red interna de Docker; en el despliegue se publica con TLS.
storage "file" {
  path = "/vault/file"
}

listener "tcp" {
  address     = "0.0.0.0:8200"
  tls_disable = true
}

api_addr      = "http://vault:8200"
disable_mlock = true
ui            = false
