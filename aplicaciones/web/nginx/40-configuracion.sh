#!/bin/sh
# Genera config.js con la dirección del API Gateway, así la misma imagen sirve en cualquier entorno.
set -eu
printf "window.CONFIGURACION = { urlApi: '%s' };\n" "$URL_API" > /usr/share/nginx/html/config.js
