# Prueba de la aplicación web publicada y del derecho de eliminación completo con Keycloak real.
#   La página, su configuración y sus cabeceras de seguridad → el inicio de sesión acepta volver a la web
#   Repetir una petición con la misma llave no duplica        → una eliminación atendida borra también al usuario
# Uso: .\herramientas\probar-web.ps1   (con docker compose up -d; devuelve 0 si todas las verificaciones pasan)
param([int]$EsperaMaxima = 40)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\comun.ps1"
$URL_WEB = 'http://localhost:3000'
$inicio = Get-Date

# 1. La aplicación publicada
Verificar 'Salud de fm-web' (Sano 'fm-web') 'healthcheck de Docker'
$pagina = Llamar GET $URL_WEB
Verificar 'Página principal' ($pagina.Estado -eq 200 -and $pagina.Texto -match '<div id="raiz">') "HTTP $($pagina.Estado)"
$politica = "$($pagina.Encabezados['Content-Security-Policy'])"
Verificar 'Política de seguridad del contenido (CSP)' ($politica -match "default-src 'self'" -and $politica -match 'http://localhost:8080' -and $politica -match "frame-ancestors 'none'") 'solo ejecuta su propio código y solo llama al gateway'
$configuracion = Llamar GET "$URL_WEB/config.js"
Verificar 'Dirección del gateway configurada' ($configuracion.Texto -match "urlApi: 'http://localhost:8080'") $configuracion.Texto.Trim()
$ruta = Llamar GET "$URL_WEB/bancos/conectar"
$falta = Llamar GET "$URL_WEB/assets/no-existe.js"
Verificar 'Rutas de la aplicación' ($ruta.Texto -match '<div id="raiz">' -and $falta.Estado -eq 404) "una ruta interna abre la aplicación; un archivo que no existe responde $($falta.Estado)"
$reto = [Convert]::ToBase64String([Security.Cryptography.SHA256]::Create().ComputeHash([Text.Encoding]::ASCII.GetBytes('prueba'))).TrimEnd('=').Replace('+', '-').Replace('/', '_')
$sesion = Llamar GET ("$URL_IDENTIDAD/auth?client_id=web-fintech&response_type=code&scope=openid&code_challenge=$reto&code_challenge_method=S256&redirect_uri=" + [Uri]::EscapeDataString("$URL_WEB/sesion"))
$ajena = Llamar GET ("$URL_IDENTIDAD/auth?client_id=web-fintech&response_type=code&scope=openid&code_challenge=$reto&code_challenge_method=S256&redirect_uri=" + [Uri]::EscapeDataString('https://otro-sitio.com/sesion'))
Verificar 'Keycloak solo vuelve a la web autorizada' ($sesion.Estado -eq 200 -and $ajena.Estado -eq 400) "web HTTP $($sesion.Estado), otro sitio HTTP $($ajena.Estado)"
$cors = Llamar OPTIONS "$URL_API/v1/cuentas" $null @{ Origin = $URL_WEB; 'Access-Control-Request-Method' = 'POST'; 'Access-Control-Request-Headers' = 'authorization,content-type,idempotency-key' }
Verificar 'El gateway acepta a la web' ($cors.Estado -eq 200 -and $cors.Encabezados['Access-Control-Allow-Origin'] -eq $URL_WEB) "HTTP $($cors.Estado)"

# 2. Reintentos sin duplicar
$usuario = NuevoUsuario ('web.' + [guid]::NewGuid().ToString().Substring(0, 8) + '@correo.ec')
[void](Llamar PATCH "$URL_API/v1/titular/datos" @{ nombre = 'Prueba Web'; correo = $usuario.Correo } (Credencial $usuario))
[void](Llamar POST "$URL_API/v1/consentimientos" @{ bancoId = 'BANCO_A'; finalidad = 'CONSOLIDAR_SALDOS'; alcance = @('SALDOS', 'MOVIMIENTOS');
    vigenteHasta = (Get-Date).AddMonths(6).ToString('yyyy-MM-dd'); aceptaTerminos = $true } (Credencial $usuario))
$cabeceras = Credencial $usuario; $cabeceras['Idempotency-Key'] = [guid]::NewGuid().ToString()
$cuenta = @{ bancoId = 'BANCO_A'; numeroCuenta = '2200456789' }
$ok = EsperarHasta { $script:primera = Llamar POST "$URL_API/v1/cuentas" $cuenta $cabeceras; $script:primera.Estado -eq 201 }
$segunda = Llamar POST "$URL_API/v1/cuentas" $cuenta $cabeceras
Verificar 'Vincular dos veces con la misma llave' ($ok -and $segunda.Estado -eq 201 -and $segunda.Cuerpo.id -eq $script:primera.Cuerpo.id) 'devuelve la misma cuenta'

# 3. Derecho de eliminación completo
$sara = [pscustomobject]@{ Id = $null; Correo = 'sara.soporte@fintech.local'; Clave = 'Soporte.Dev2026'; Token = $null; Vence = [datetime]::MinValue }
$solicitud = Llamar POST "$URL_API/v1/titular/solicitudes" @{ tipo = 'ELIMINACION'; motivo = 'Prueba de la web' } (Credencial $usuario)
$atendida = Llamar PATCH "$URL_API/v1/titular/solicitudes/$($solicitud.Cuerpo.id)" @{ estado = 'ATENDIDA'; respuesta = 'Datos eliminados' } (Credencial $sara)
Verificar 'Soporte atiende la eliminación' ($solicitud.Estado -eq 202 -and $atendida.Estado -eq 200) "HTTP $($atendida.Estado)"
$ok = EsperarHasta { (PedirToken $usuario.Correo $usuario.Clave).Estado -ne 200 }
Verificar 'El usuario ya no puede iniciar sesión' $ok 'su usuario se borró de Keycloak'
$ok = EsperarHasta { @(Lista (Llamar GET "$URL_API/v1/titular/auditoria?titularId=$($usuario.Id)" $null (Credencial $sara)).Cuerpo | Where-Object { $_.recurso -eq 'titular/cuenta-de-acceso' -and $_.accion -eq 'ELIMINACION' }).Count -eq 1 }
Verificar 'El borrado queda en la auditoría' $ok 'titular/cuenta-de-acceso, actor sistema'
$restos = docker exec fm-postgres psql -U fm_admin -d fm_cuentas -tAc "select count(*) from movimiento m join cuenta_vinculada c on c.id = m.cuenta_id where c.titular_id = '$($usuario.Id)'"
Verificar 'No quedan movimientos del titular' ([int]$restos -eq 0) "$restos en fm_cuentas"

Resumen $inicio
exit $script:fallas
