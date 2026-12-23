# Abre la aplicación móvil en un teléfono con Expo Go. El teléfono y la computadora deben estar en la misma red Wi-Fi.
#   Busca la dirección de la computadora en la red → la plataforma empieza a responder en esa dirección
#   Comprueba que Keycloak acepta volver a la aplicación → muestra el código QR
# Uso: .\herramientas\abrir-movil.ps1            (con docker compose up -d)
#      .\herramientas\abrir-movil.ps1 -Cerrar    (al terminar: todo vuelve a responder en localhost)
param([switch]$Cerrar, [string]$Ip, [int]$EsperaMaxima = 180)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\comun.ps1"
Set-Location (Split-Path $PSScriptRoot)
$inicio = Get-Date

# docker escribe su avance en la salida de errores; con 'Stop', PowerShell 5.1 lo tomaría como una falla
function Compose { $ErrorActionPreference = 'Continue'; docker compose @args 2>&1 | ForEach-Object { "$_" } | Out-Host; if ($LASTEXITCODE) { throw "docker compose $args terminó con código $LASTEXITCODE" } }

# Muestra en el navegador de esta computadora la página de Expo y espera a que vuelva con la sesión iniciada
function EntrarExpo {
    $ErrorActionPreference = 'Continue'
    docker exec -e CI=0 -e NODE_OPTIONS='--require /app/entrar-expo.js' fm-movil npx expo login --browser 2>&1 | ForEach-Object {
        if ("$_" -match 'https://\S+/login\?\S+') { Write-Host 'Continúa en el navegador...'; Start-Process $Matches[0] }
        elseif ("$_" -match 'Logged in|[Ee]rror') { Write-Host "$_" }
    }
}

function ActualizarRealm {
    $ErrorActionPreference = 'Continue'
    docker exec fm-keycloak bash /opt/keycloak/data/import/actualizar-realm.sh 2>&1 | ForEach-Object { "$_" } | Out-Host
}

if ($Cerrar) {
    Remove-Item Env:URL_PUBLICA, Env:IP_COMPUTADORA -ErrorAction SilentlyContinue
    Compose --profile movil stop movil
    Compose up -d
    Verificar 'La plataforma responde otra vez en localhost' (EsperarHasta { (Llamar GET "$URL_API/auth/realms/fintech/.well-known/openid-configuration").Cuerpo.issuer -eq "$URL_API/auth/realms/fintech" }) $URL_API
    Resumen $inicio
    exit $script:fallas
}

if (-not $Ip) {
    $red = Get-NetIPConfiguration | Where-Object { $_.IPv4DefaultGateway -and $_.NetAdapter.Status -eq 'Up' } | Select-Object -First 1
    if (-not $red) { throw 'La computadora no está conectada a una red. Conéctala al Wi-Fi e intenta otra vez.' }
    $Ip = @($red.IPv4Address)[0].IPAddress
}
$env:IP_COMPUTADORA = $Ip
$env:URL_PUBLICA = "http://${Ip}:8080"
Write-Host "Dirección de esta computadora en la red: $Ip`n"

Compose --profile movil up -d --build movil
Compose up -d
$emisor = "$env:URL_PUBLICA/auth/realms/fintech"
$ok = EsperarHasta { (Llamar GET "$emisor/.well-known/openid-configuration").Cuerpo.issuer -eq $emisor }
Verificar 'Inicio de sesión en la dirección de la red' $ok $emisor
Verificar 'El gateway responde y pide un token' (EsperarHasta { (Llamar GET "$env:URL_PUBLICA/v1/cuentas").Estado -eq 401 }) "$env:URL_PUBLICA/v1/cuentas"

$reto = [Convert]::ToBase64String([Security.Cryptography.SHA256]::Create().ComputeHash([Text.Encoding]::ASCII.GetBytes('prueba'))).TrimEnd('=').Replace('+', '-').Replace('/', '_')
$autorizar = "$emisor/protocol/openid-connect/auth?client_id=movil-fintech&response_type=code&scope=openid&code_challenge=$reto&code_challenge_method=S256&redirect_uri="
$propia = Llamar GET ($autorizar + [Uri]::EscapeDataString("exp://${Ip}:8088/--/sesion"))
$ajena = Llamar GET ($autorizar + [Uri]::EscapeDataString('https://otro-sitio.com/sesion'))
# Un realm creado antes del tema se actualiza aquí; Keycloak solo importa su archivo la primera vez
if ($propia.Estado -eq 200 -and $propia.Texto -notmatch 'css/multicuenta\.css') {
    ActualizarRealm
    $propia = Llamar GET ($autorizar + [Uri]::EscapeDataString("exp://${Ip}:8088/--/sesion"))
}
Verificar 'Inicio de sesión con el aspecto de Multicuenta' ($propia.Texto -match 'css/multicuenta\.css') 'tema de Keycloak'
Verificar 'Keycloak solo vuelve a la aplicación móvil' ($propia.Estado -eq 200 -and $ajena.Estado -eq 400) "aplicación HTTP $($propia.Estado), otro sitio HTTP $($ajena.Estado)"

Verificar 'Salud de fm-movil' (EsperarHasta { Sano 'fm-movil' }) 'servidor de Expo'
$manifiesto = Llamar GET "http://${Ip}:8088/" $null @{ 'expo-platform' = 'ios' }

# En un iPhone, Expo Go solo abre el proyecto si la computadora y el teléfono usan la misma cuenta de Expo. Se inicia
# sesión en el navegador una sola vez: queda guardada en un volumen de Docker.
if ($manifiesto.Texto -notmatch '"username":"([^"]+)"') {
    Write-Host "`nPara abrirla en un iPhone hace falta una cuenta gratuita de Expo (https://expo.dev/signup)."
    if ((Read-Host 'Presiona Enter para iniciar sesión en Expo, o escribe N si tu teléfono es Android') -notmatch '^[nN]') {
        EntrarExpo
        $manifiesto = Llamar GET "http://${Ip}:8088/" $null @{ 'expo-platform' = 'ios' }
        Verificar 'La computadora inició sesión en Expo' ($manifiesto.Texto -match '"username":"([^"]+)"') 'cuenta de Expo'
    }
}
if ($manifiesto.Texto -match '"username":"([^"]+)"') { $cuentaExpo = $Matches[1] }
Verificar 'La aplicación se entrega con la dirección de la red' ($manifiesto.Texto -match [regex]::Escape("http://${Ip}:8088/")) "exp://${Ip}:8088"

$pagina = Join-Path $env:TEMP 'multicuenta-qr.html'
[IO.File]::WriteAllLines($pagina, [string[]](docker exec fm-movil node qr.js))
Start-Process $pagina

$perfil = (Get-NetConnectionProfile | Where-Object { $_.IPv4Connectivity -ne 'Disconnected' } | Select-Object -First 1).NetworkCategory
if ($perfil -eq 'Public') {
    Write-Host "`nWindows tiene esta red como pública y puede bloquear al teléfono. Si la aplicación no carga, márcala como privada" -ForegroundColor Yellow
    Write-Host 'en Configuración > Red e Internet > Wi-Fi > propiedades de la red.' -ForegroundColor Yellow
}
if ($cuentaExpo) { Write-Host "`nEn el iPhone, inicia sesión en Expo Go con la misma cuenta: $cuentaExpo" -ForegroundColor Cyan }
Write-Host "`nEscanea el código QR que se abrió en el navegador. Usuario de prueba: ana.cliente@correo.ec, clave Cliente.Dev2026"
Write-Host 'Al terminar: .\herramientas\abrir-movil.ps1 -Cerrar'
Resumen $inicio
exit $script:fallas
