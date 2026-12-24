# Funciones que comparten los scripts de prueba. Se cargan con:  . "$PSScriptRoot\comun.ps1"
# Todas las llamadas entran por el API Gateway, con usuarios de Keycloak creados para cada prueba.
$URL_API = 'http://localhost:8080'
$URL_IDENTIDAD = "$URL_API/auth/realms/fintech/protocol/openid-connect"
$CLAVE_PRUEBAS = 'Flujo.Dev2026'
$script:total = 0
$script:fallas = 0

# Llama a una URL y decodifica la respuesta en UTF-8 (Windows PowerShell 5.1 asume otra codificación).
# Los errores HTTP no lanzan excepción: se devuelven con su estado. -Formulario envía el cuerpo como formulario web.
function Llamar([string]$Metodo, [string]$Url, $Cuerpo = $null, [hashtable]$Cabeceras = @{}, [switch]$Formulario) {
    $peticion = [Net.HttpWebRequest]::Create($Url)
    $peticion.Method = $Metodo
    $peticion.AllowAutoRedirect = $false
    $peticion.Timeout = 30000
    $peticion.ServicePoint.Expect100Continue = $false
    foreach ($nombre in $Cabeceras.Keys) { $peticion.Headers[$nombre] = [string]$Cabeceras[$nombre] }
    $r = $null
    try {
        if ($null -ne $Cuerpo) {
            if ($Formulario) {
                $texto = ($Cuerpo.Keys | ForEach-Object { "$_=" + [Uri]::EscapeDataString([string]$Cuerpo[$_]) }) -join '&'
                $peticion.ContentType = 'application/x-www-form-urlencoded'
            } else {
                $texto = ConvertTo-Json -InputObject $Cuerpo -Depth 6 -Compress
                $peticion.ContentType = 'application/json; charset=utf-8'
            }
            $bytes = [Text.Encoding]::UTF8.GetBytes($texto)
            $peticion.ContentLength = $bytes.Length
            $salida = $peticion.GetRequestStream(); $salida.Write($bytes, 0, $bytes.Length); $salida.Close()
        } elseif ($Metodo -ne 'GET') {
            $peticion.ContentLength = 0
        }
        $r = $peticion.GetResponse()
    } catch {
        $error_ = $_.Exception
        while ($error_ -and -not ($error_ -is [Net.WebException])) { $error_ = $error_.InnerException }
        if ($error_) { $r = $error_.Response }
        if ($null -eq $r) {
            return [pscustomobject]@{ Estado = 0; Cuerpo = $null; Encabezados = @{}; Texto = $_.Exception.Message }
        }
    }
    $lector = New-Object IO.StreamReader($r.GetResponseStream(), [Text.Encoding]::UTF8)
    $texto = $lector.ReadToEnd(); $lector.Close()
    $encabezados = @{}
    foreach ($nombre in $r.Headers.AllKeys) { $encabezados[$nombre] = $r.Headers[$nombre] }
    $objeto = $null
    if ($texto) { try { $objeto = $texto | ConvertFrom-Json } catch { $objeto = $null } }
    return [pscustomobject]@{ Estado = [int]$r.StatusCode; Cuerpo = $objeto; Encabezados = $encabezados; Texto = $texto }
}

function Verificar([string]$Paso, [bool]$Ok, [string]$Detalle) {
    $script:total++; if (-not $Ok) { $script:fallas++ }
    Write-Host ("[{0}] {1} - {2}" -f $(if ($Ok) { 'OK   ' } else { 'FALLA' }), $Paso, $Detalle) -ForegroundColor $(if ($Ok) { 'Green' } else { 'Red' })
}

function EsperarHasta([scriptblock]$Condicion, [int]$Segundos = $EsperaMaxima) {
    $fin = (Get-Date).AddSeconds($Segundos)
    while ((Get-Date) -lt $fin) { if (& $Condicion) { return $true }; Start-Sleep -Milliseconds 700 }
    return [bool](& $Condicion)
}

function Lista($valor) {
    if ($null -eq $valor) { return @() }
    return @($valor | ForEach-Object { $_ })
}

function Sano([string]$Contenedor) { return (docker inspect -f '{{.State.Health.Status}}' $Contenedor) -eq 'healthy' }

# Crea un usuario en Keycloak con su herramienta de administración, desde dentro del contenedor: la administración no
# está publicada. Como cualquiera que se registra, recibe el rol cliente.
function NuevoUsuario([string]$Correo) {
    $ErrorActionPreference = 'Continue'
    $usuario = @{ username = $Correo; email = $Correo; emailVerified = $true; enabled = $true; firstName = 'Prueba';
        lastName = 'Flujo'; credentials = @(@{ type = 'password'; value = $CLAVE_PRUEBAS; temporary = $false }) }
    # En base64 para que ninguna consola cambie las comillas ni agregue caracteres
    $datos = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes((ConvertTo-Json -InputObject $usuario -Depth 4 -Compress)))
    $id = docker exec -e "DATOS=$datos" fm-keycloak bash -c 'echo $DATOS | base64 -d | /opt/keycloak/bin/kcadm.sh create users -r fintech -f - -i --no-config --server http://localhost:8080/auth --realm master --user $KC_BOOTSTRAP_ADMIN_USERNAME --password $KC_BOOTSTRAP_ADMIN_PASSWORD 2>/tmp/kcadm.log || cat /tmp/kcadm.log'
    $id = "$id".Trim()
    if ($id -notmatch '^[0-9a-f-]{36}$') { throw "No se pudo crear el usuario ${Correo} en Keycloak: $id" }
    return [pscustomobject]@{ Id = $id; Correo = $Correo; Clave = $CLAVE_PRUEBAS; Token = $null; Vence = [datetime]::MinValue }
}

function PedirToken([string]$Correo, [string]$Clave) {
    return Llamar POST "$URL_IDENTIDAD/token" @{ grant_type = 'password'; client_id = 'pruebas-locales'; scope = 'openid';
        username = $Correo; password = $Clave } -Formulario
}

# Cabeceras con un token vigente del usuario; el token dura 5 minutos y se pide otro antes de que venza.
function Credencial($Usuario) {
    if ((Get-Date) -gt $Usuario.Vence) {
        $r = PedirToken $Usuario.Correo $Usuario.Clave
        if ($r.Estado -ne 200) { throw "Keycloak no entregó el token de $($Usuario.Correo): HTTP $($r.Estado) $($r.Texto)" }
        $Usuario.Token = $r.Cuerpo.access_token
        $Usuario.Vence = (Get-Date).AddSeconds([int]$r.Cuerpo.expires_in - 60)
    }
    return @{ Authorization = "Bearer $($Usuario.Token)" }
}

# Contenido (claims) de un token, sin validar la firma: solo para mostrarlo en las pruebas.
function LeerToken([string]$Token) {
    $parte = $Token.Split('.')[1].Replace('-', '+').Replace('_', '/')
    while ($parte.Length % 4) { $parte += '=' }
    return [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($parte)) | ConvertFrom-Json
}

# Réplicas (docker-compose.escala.yml). El balanceador publica cuántas de cada grupo están sanas
$RAIZ = Split-Path $PSScriptRoot
$COMPOSE = 'compose', '-f', "$RAIZ/docker-compose.yml", '-f', "$RAIZ/docker-compose.escala.yml"
$URL_BALANCEADOR = 'http://localhost:8404'
function Replicas([string]$Servicio) {
    return @(docker ps --filter 'label=com.docker.compose.project=fintech-multicuenta' --filter "label=com.docker.compose.service=$Servicio" --format '{{.Names}}' | Sort-Object)
}
function Sanas([string]$Grupo) {
    $texto = (Llamar GET "$URL_BALANCEADOR/metrics").Texto
    if ($texto -match "haproxy_backend_active_servers\{proxy=`"$Grupo`"\} (\d+)") { return [int]$Matches[1] }
    return 0
}
function TodasSanas([int]$Cuantas) { return ((Sanas 'gateway') -eq $Cuantas) -and ((Sanas 'alertas') -eq $Cuantas) -and ((Sanas 'recomendaciones') -eq $Cuantas) }
# Respuestas que dio cada réplica de un grupo desde que arrancó el balanceador
function Atendidas([string]$Grupo) {
    $cuenta = @{}
    foreach ($m in [regex]::Matches((Llamar GET "$URL_BALANCEADOR/metrics").Texto, "haproxy_server_http_responses_total\{proxy=`"$Grupo`",server=`"([^`"]+)`",code=`"2xx`"\} (\d+)")) { $cuenta[$m.Groups[1].Value] = [int]$m.Groups[2].Value }
    return $cuenta
}
# Cambia cuántas réplicas hay de cada servicio sin tocar las que ya están: Escalar @{ 'ms-alertas' = 3 }
function Escalar([hashtable]$Cuantas) {
    $escala = @(); foreach ($s in $Cuantas.Keys) { $escala += '--scale'; $escala += "$s=$($Cuantas[$s])" }
    $servicios = @($Cuantas.Keys)
    docker @COMPOSE up -d --no-recreate --no-deps --wait --wait-timeout 240 @escala @servicios 2>$null | Out-Null
}

function Resumen([datetime]$Inicio) {
    $segundos = [math]::Round(((Get-Date) - $Inicio).TotalSeconds, 1)
    Write-Host ''
    Write-Host ("{0} de {1} verificaciones correctas en {2} s" -f ($script:total - $script:fallas), $script:total, $segundos) -ForegroundColor $(if ($script:fallas) { 'Red' } else { 'Green' })
}
