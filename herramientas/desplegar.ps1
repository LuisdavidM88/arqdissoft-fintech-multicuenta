# Despliega la plataforma con las imágenes publicadas en Docker Hub por la integración continua y comprueba que responde.
# Uso: .\herramientas\desplegar.ps1                         (último cambio de main)
#      .\herramientas\desplegar.ps1 -Version sha-03235f6     (el que se indique, también para volver atrás)
param([string]$Version = 'latest', [int]$EsperaMaxima = 420)

$ErrorActionPreference = 'Continue'
. "$PSScriptRoot\comun.ps1"
$inicio = Get-Date
$env:VERSION_IMAGENES = $Version
$DESPLIEGUE = 'compose', '-f', "$RAIZ/docker-compose.yml", '-f', "$RAIZ/docker-compose.hub.yml"
$PIEZAS = 'api-gateway', 'ms-cuentas', 'ms-consentimiento', 'ms-alertas', 'ms-recomendaciones', 'fn-detector', 'fn-notificador', 'web'

docker @DESPLIEGUE pull @PIEZAS
Verificar 'Descarga de Docker Hub' ($LASTEXITCODE -eq 0) "$($PIEZAS.Count) imágenes, versión $Version"
# --remove-orphans retira el balanceador del modo con réplicas, que ocupa el mismo puerto de entrada
docker @DESPLIEGUE up -d --no-build --remove-orphans --wait --wait-timeout $EsperaMaxima
Verificar 'Arranque' ($LASTEXITCODE -eq 0) 'todos los contenedores responden su revisión de salud'

foreach ($pieza in $PIEZAS) {
    $contenedor = @(docker inspect "fm-$pieza" | Out-String | ConvertFrom-Json)[0].Config
    $imagen = [string]$contenedor.Image
    $commit = [string]$contenedor.Labels.'org.opencontainers.image.revision'
    Verificar "fm-$pieza" ($imagen -like '*/fintech-*' -and $commit -match '^[0-9a-f]{40}$') "$imagen, commit $(if ($commit.Length -ge 7) { $commit.Substring(0, 7) })"
}
$api = Llamar GET "$URL_API/v1/cuentas"
Verificar 'API Gateway' ($api.Estado -eq 401) "sin token responde HTTP $($api.Estado)"
$web = Llamar GET 'http://localhost:3000/salud'
Verificar 'Sitio web' ($web.Estado -eq 200) "HTTP $($web.Estado)"

Resumen $inicio
exit $(if ($script:fallas) { 1 } else { 0 })
