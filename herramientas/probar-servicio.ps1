# Compila un servicio y ejecuta todas sus pruebas dentro de Docker (Maven + Java 21), sin instalar nada en el equipo.
# Uso: .\herramientas\probar-servicio.ps1 -Servicio ms-cuentas   (o una función: -Servicio fn-detector)
param([string]$Servicio = 'ms-cuentas')
$raiz = Split-Path -Parent $PSScriptRoot
$carpeta = if (Test-Path (Join-Path $raiz "funciones/$Servicio")) { "funciones" } else { "services" }
docker run --rm `
    -v "${raiz}:/workspace" `
    -v fm-maven-cache:/root/.m2 `
    -v /var/run/docker.sock:/var/run/docker.sock `
    -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal `
    -e TESTCONTAINERS_RYUK_DISABLED=true `
    -w "/workspace/$carpeta/$Servicio" `
    maven:3.9-eclipse-temurin-21 mvn -B -ntp verify
exit $LASTEXITCODE
