# Prueba de la entrada a la plataforma: inicio de sesión de la web (Authorization Code con PKCE), validación del token,
# roles, límite de peticiones y que nada interno quede accesible desde fuera.
# Uso: .\herramientas\probar-seguridad.ps1   (con docker compose up -d; devuelve 0 si todas las verificaciones pasan)
param([int]$EsperaMaxima = 40)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\comun.ps1"
$REGRESO = 'http://localhost:5173/sesion'
$inicio = Get-Date

function Base64Url([byte[]]$Bytes) { return [Convert]::ToBase64String($Bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_') }

# Recorre las mismas pantallas que el navegador y devuelve los tokens de la aplicación web.
function EntrarComoWeb([string]$Correo, [string]$Clave) {
    $verificador = Base64Url ([Text.Encoding]::ASCII.GetBytes([guid]::NewGuid().ToString() + [guid]::NewGuid().ToString()))
    $reto = Base64Url ([Security.Cryptography.SHA256]::Create().ComputeHash([Text.Encoding]::ASCII.GetBytes($verificador)))
    $pagina = Llamar GET ("$URL_IDENTIDAD/auth?client_id=web-fintech&response_type=code&scope=openid&state=prueba&redirect_uri=" +
        [Uri]::EscapeDataString($REGRESO) + "&code_challenge=$reto&code_challenge_method=S256")
    if ($pagina.Texto -notmatch 'action="([^"]*login-actions/authenticate[^"]*)"') { return [pscustomobject]@{ Pagina = $pagina.Estado; Tokens = $null } }
    $accion = $Matches[1].Replace('&amp;', '&')
    $galletas = ([regex]::Matches("$($pagina.Encabezados['Set-Cookie'])", '(?:^|,)\s*([A-Z_]+=[^;,]*)') | ForEach-Object { $_.Groups[1].Value }) -join '; '
    $entrada = Llamar POST $accion @{ username = $Correo; password = $Clave } @{ Cookie = $galletas } -Formulario
    if ("$($entrada.Encabezados['Location'])" -notmatch '[?&]code=([^&]+)') { return [pscustomobject]@{ Pagina = $pagina.Estado; Tokens = $null } }
    $tokens = Llamar POST "$URL_IDENTIDAD/token" @{ grant_type = 'authorization_code'; client_id = 'web-fintech'; code = $Matches[1];
        redirect_uri = $REGRESO; code_verifier = $verificador } @{ Origin = 'http://localhost:5173' } -Formulario
    return [pscustomobject]@{ Pagina = $pagina.Estado; Tokens = $tokens }
}

# 1. Nada interno publicado
$publicados = @('fm-ms-cuentas', 'fm-ms-consentimiento', 'fm-ms-alertas', 'fm-ms-recomendaciones', 'fm-fn-detector', 'fm-fn-notificador', 'fm-vault', 'fm-keycloak' | Where-Object { docker port $_ })
Verificar 'Servicios internos sin puertos publicados' ($publicados.Count -eq 0) $(if ($publicados) { $publicados -join ', ' } else { 'solo se llega por el gateway (8080)' })
$r = Llamar GET "$URL_API/auth/admin/master/console/"
Verificar 'Administración de Keycloak no accesible' ($r.Estado -eq 401) "HTTP $($r.Estado)"
$r = Llamar GET "$URL_API/internal/v1/titulares/$([guid]::NewGuid())/contacto"
Verificar 'Rutas internas no accesibles' ($r.Estado -eq 401) "HTTP $($r.Estado)"

# 2. Inicio de sesión de la aplicación web
$sinPkce = Llamar GET "$URL_IDENTIDAD/auth?client_id=web-fintech&response_type=code&scope=openid&redirect_uri=$([Uri]::EscapeDataString($REGRESO))"
Verificar 'La web no puede iniciar sesión sin PKCE' ("$($sinPkce.Encabezados['Location'])" -match 'error=invalid_request') 'Keycloak exige code_challenge'
$ana = EntrarComoWeb 'ana.cliente@correo.ec' 'Cliente.Dev2026'
$acceso = $ana.Tokens.Cuerpo.access_token
Verificar 'Iniciar sesión con Authorization Code y PKCE' ($ana.Pagina -eq 200 -and $ana.Tokens.Estado -eq 200) "página HTTP $($ana.Pagina), token HTTP $($ana.Tokens.Estado)"
if ($acceso) {
    $c = LeerToken $acceso
    Verificar 'Token de 5 minutos para esta API' (($c.exp - $c.iat) -eq 300 -and $c.aud -contains 'api-fintech' -and "$($c.scope)" -match 'cuentas' -and "$($c.scope)" -match 'titular') "aud $($c.aud), scope $($c.scope)"
    Verificar 'El token de acceso no lleva nombre ni correo' (-not $c.email -and -not $c.name -and -not $c.preferred_username) 'solo el identificador y los roles (minimización)'
    $renovado = Llamar POST "$URL_IDENTIDAD/token" @{ grant_type = 'refresh_token'; client_id = 'web-fintech'; refresh_token = $ana.Tokens.Cuerpo.refresh_token } @{} -Formulario
    $repetido = Llamar POST "$URL_IDENTIDAD/token" @{ grant_type = 'refresh_token'; client_id = 'web-fintech'; refresh_token = $ana.Tokens.Cuerpo.refresh_token } @{} -Formulario
    Verificar 'El token de refresco sirve una sola vez' ($renovado.Estado -eq 200 -and $repetido.Estado -eq 400) "primera HTTP $($renovado.Estado), repetido HTTP $($repetido.Estado)"
}

# 3. Validación del token e identidad
$usuario = NuevoUsuario ('seguridad.' + [guid]::NewGuid().ToString().Substring(0, 8) + '@correo.ec')
$r = Llamar GET "$URL_API/v1/cuentas"
Verificar 'Sin token' ($r.Estado -eq 401 -and $r.Cuerpo.codigo -eq 'NO_AUTENTICADO') "HTTP $($r.Estado) $($r.Cuerpo.codigo)"
$partes = (Credencial $usuario).Authorization.Split('.')
$cuerpoFalso = $partes[1].Substring(0, 20) + $(if ($partes[1][20] -eq 'A') { 'B' } else { 'A' }) + $partes[1].Substring(21)
$r = Llamar GET "$URL_API/v1/cuentas" $null @{ Authorization = "$($partes[0]).$cuerpoFalso.$($partes[2])" }
Verificar 'Token alterado' ($r.Estado -eq 401) "HTTP $($r.Estado): la firma ya no coincide"
$otro = [guid]::NewGuid().ToString()
$cabeceras = Credencial $usuario; $cabeceras['X-Titular-Id'] = $otro; $cabeceras['X-Rol'] = 'soporte'
$r = Llamar GET "$URL_API/v1/titular/datos" $null $cabeceras
Verificar 'No se puede suplantar a otro titular' ($r.Estado -eq 200 -and $r.Cuerpo.titularId -eq $usuario.Id) 'se ignora X-Titular-Id del cliente y se usa el del token'

# 4. Roles
$sara = [pscustomobject]@{ Id = $null; Correo = 'sara.soporte@fintech.local'; Clave = 'Soporte.Dev2026'; Token = $null; Vence = [datetime]::MinValue }
$cabeceras = Credencial $usuario; $cabeceras['Idempotency-Key'] = [guid]::NewGuid().ToString()
$solicitud = Llamar POST "$URL_API/v1/titular/solicitudes" @{ tipo = 'OPOSICION'; motivo = 'Prueba de seguridad' } $cabeceras
$propia = Llamar PATCH "$URL_API/v1/titular/solicitudes/$($solicitud.Cuerpo.id)" @{ estado = 'ATENDIDA'; respuesta = 'Prueba' } (Credencial $usuario)
Verificar 'El cliente no puede atender solicitudes' ($solicitud.Estado -eq 202 -and $propia.Estado -eq 403) "crear HTTP $($solicitud.Estado), atender HTTP $($propia.Estado)"
$atendida = Llamar PATCH "$URL_API/v1/titular/solicitudes/$($solicitud.Cuerpo.id)" @{ estado = 'ATENDIDA'; respuesta = 'Prueba' } (Credencial $sara)
Verificar 'El analista de soporte sí' ($atendida.Estado -eq 200) "HTTP $($atendida.Estado)"
$r = Llamar GET "$URL_API/v1/cuentas" $null (Credencial $sara)
Verificar 'Soporte no ve las cuentas de los clientes' ($r.Estado -eq 403 -and $r.Cuerpo.codigo -eq 'SIN_PERMISO') "HTTP $($r.Estado) $($r.Cuerpo.codigo)"

# 5. Límites
$limitada = $null
for ($i = 0; $i -lt 30 -and -not $limitada; $i++) {
    $r = Llamar POST "$URL_API/v1/sincronizaciones" @{} (Credencial $usuario)
    if ($r.Estado -eq 429) { $limitada = $r }
}
Verificar 'Límite de sincronizaciones por usuario' ($limitada -and $limitada.Encabezados['Retry-After'] -and $limitada.Cuerpo.codigo -eq 'LIMITE_SUPERADO') "HTTP 429 en la petición $i, Retry-After $($limitada.Encabezados['Retry-After']) s"
$bloqueado = NuevoUsuario ('bloqueo.' + [guid]::NewGuid().ToString().Substring(0, 8) + '@correo.ec')
for ($i = 0; $i -lt 6; $i++) { [void](PedirToken $bloqueado.Correo 'Clave.Equivocada1') }
$r = PedirToken $bloqueado.Correo $bloqueado.Clave
Verificar 'Bloqueo temporal por claves equivocadas' ($r.Estado -ne 200) "después de 6 intentos ni la clave correcta entra (HTTP $($r.Estado))"

# 6. CORS
$r = Llamar OPTIONS "$URL_API/v1/cuentas" $null @{ Origin = 'http://localhost:5173'; 'Access-Control-Request-Method' = 'GET' }
$x = Llamar OPTIONS "$URL_API/v1/cuentas" $null @{ Origin = 'https://otro-sitio.com'; 'Access-Control-Request-Method' = 'GET' }
Verificar 'Solo la aplicación web puede llamar desde el navegador' ($r.Estado -eq 200 -and $x.Estado -eq 403) "web HTTP $($r.Estado), otro sitio HTTP $($x.Estado)"

Resumen $inicio
exit $script:fallas
