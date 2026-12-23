# Prueba de punta a punta con todos los contenedores levantados (docker compose up -d).
# Recorre el flujo completo por las colas de RabbitMQ con un titular nuevo:
#   consentimientos → vincular y sincronizar → MovimientoNuevo → función detectora → alerta → push y correo
#                                            → servicio de recomendaciones → recomendaciones y gastos (caché Redis)
#   revocación del banco B → borrado en cuentas → DatosEliminados → alertas, recomendaciones y auditoría
# El banco B solo se autoriza para recomendar ahorro: su movimiento inusual no debe generar alerta (finalidad, LOPDP).
# Uso: .\herramientas\probar-flujo-completo.ps1   (devuelve 0 si todas las verificaciones pasan)
param(
    [string]$UsuarioRabbit = 'fintech',
    [string]$ClaveRabbit = 'fintech_dev',
    [int]$EsperaMaxima = 40
)

$ErrorActionPreference = 'Stop'
$URL_CUENTAS = 'http://localhost:8081'
$URL_CONSENTIMIENTO = 'http://localhost:8082'
$URL_ALERTAS = 'http://localhost:8083'
$URL_DETECTOR = 'http://localhost:8084'
$URL_NOTIFICADOR = 'http://localhost:8085'
$URL_RECOMENDACIONES = 'http://localhost:8086'
$URL_PUSH = 'http://localhost:8095'
$URL_CORREO = 'http://localhost:8025'
$URL_RABBIT = 'http://localhost:15672'

$titular = [guid]::NewGuid().ToString()
$corto = $titular.Substring(0, 8)
$correoTitular = "flujo.$corto@correo.ec"
$token = "ExponentPushToken[flujo-$corto]"
$cliente = @{ 'X-Titular-Id' = $titular; 'X-Rol' = 'cliente' }
$resultados = New-Object System.Collections.ArrayList

# Llama a la API y decodifica la respuesta en UTF-8 (Windows PowerShell 5.1 asume otra codificación).
function Llamar([string]$Metodo, [string]$Url, $Cuerpo = $null, [hashtable]$Cabeceras = @{}) {
    $parametros = @{ Method = $Metodo; Uri = $Url; Headers = $Cabeceras; UseBasicParsing = $true; TimeoutSec = 20 }
    if ($null -ne $Cuerpo) {
        $json = ConvertTo-Json -InputObject $Cuerpo -Depth 6 -Compress
        $parametros.Body = [Text.Encoding]::UTF8.GetBytes($json)
        $parametros.ContentType = 'application/json; charset=utf-8'
    }
    $estado = 0; $texto = ''; $encabezados = @{}
    try {
        $r = Invoke-WebRequest @parametros
        $estado = [int]$r.StatusCode
        $texto = [Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray())
        $encabezados = $r.Headers
    } catch {
        $respuesta = $_.Exception.Response
        if ($null -eq $respuesta) {
            return [pscustomobject]@{ Estado = 0; Cuerpo = $null; Encabezados = @{}; Texto = $_.Exception.Message }
        }
        $estado = [int]$respuesta.StatusCode
        if ($respuesta.GetType().FullName -eq 'System.Net.Http.HttpResponseMessage') {   # PowerShell 7
            $texto = $respuesta.Content.ReadAsStringAsync().Result
        } else {
            $lector = New-Object IO.StreamReader($respuesta.GetResponseStream(), [Text.Encoding]::UTF8)
            $texto = $lector.ReadToEnd()
        }
    }
    $objeto = $null
    if ($texto) { try { $objeto = $texto | ConvertFrom-Json } catch { $objeto = $null } }
    return [pscustomobject]@{ Estado = $estado; Cuerpo = $objeto; Encabezados = $encabezados; Texto = $texto }
}

function Verificar([string]$Paso, [bool]$Ok, [string]$Detalle) {
    $marca = $(if ($Ok) { 'OK   ' } else { 'FALLA' })
    [void]$resultados.Add([pscustomobject]@{ Paso = $Paso; Resultado = $marca.Trim(); Detalle = $Detalle })
    $color = $(if ($Ok) { 'Green' } else { 'Red' })
    Write-Host ("[{0}] {1} - {2}" -f $marca, $Paso, $Detalle) -ForegroundColor $color
}

function EsperarHasta([scriptblock]$Condicion) {
    $fin = (Get-Date).AddSeconds($EsperaMaxima)
    while ((Get-Date) -lt $fin) {
        if (& $Condicion) { return $true }
        Start-Sleep -Milliseconds 500
    }
    return [bool](& $Condicion)
}

function Lista($valor) {
    if ($null -eq $valor) { return @() }
    return @($valor | ForEach-Object { $_ })
}

$autenticacion = 'Basic ' + [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("${UsuarioRabbit}:${ClaveRabbit}"))
function Colas() { return Lista (Llamar GET "$URL_RABBIT/api/queues" $null @{ Authorization = $autenticacion }).Cuerpo }

$inicio = Get-Date
Write-Host "Titular de prueba: $titular" -ForegroundColor Cyan

# 1. Todos los servicios responden
$servicios = [ordered]@{ 'cuentas' = $URL_CUENTAS; 'consentimiento' = $URL_CONSENTIMIENTO; 'alertas' = $URL_ALERTAS;
    'funcion detectora' = $URL_DETECTOR; 'funcion notificadora' = $URL_NOTIFICADOR; 'recomendaciones' = $URL_RECOMENDACIONES }
foreach ($nombre in $servicios.Keys) {
    $salud = Llamar GET "$($servicios[$nombre])/actuator/health"
    Verificar "Salud de $nombre" ($salud.Estado -eq 200) "HTTP $($salud.Estado)"
}

# 2. Datos del titular, dispositivo y consentimientos
$r = Llamar PATCH "$URL_CONSENTIMIENTO/v1/titular/datos" @{ nombre = 'Prueba Flujo'; correo = $correoTitular } $cliente
Verificar 'Registrar el correo del titular' ($r.Estado -eq 200) "HTTP $($r.Estado)"
$r = Llamar POST "$URL_ALERTAS/v1/alertas/dispositivos" @{ plataforma = 'android'; tokenPush = $token } $cliente
Verificar 'Registrar el dispositivo para push' ($r.Estado -eq 201) "HTTP $($r.Estado)"

$consentimientos = @{}
$finalidades = @{ 'BANCO_A' = @('RECOMENDAR_AHORRO', 'DETECTAR_MOVIMIENTOS_INUSUALES'); 'BANCO_B' = @('RECOMENDAR_AHORRO');
    'BANCO_C' = @('RECOMENDAR_AHORRO', 'DETECTAR_MOVIMIENTOS_INUSUALES') }
foreach ($banco in 'BANCO_A', 'BANCO_B', 'BANCO_C') {
    foreach ($finalidad in $finalidades[$banco]) {
        # Sin $( ): una subexpresión convertiría el arreglo de un elemento en texto y el JSON no tendría la lista
        if ($finalidad -eq 'RECOMENDAR_AHORRO') { $alcance = @('SALDOS', 'MOVIMIENTOS') } else { $alcance = @('MOVIMIENTOS') }
        $cabeceras = $cliente.Clone(); $cabeceras['Idempotency-Key'] = [guid]::NewGuid().ToString()
        $r = Llamar POST "$URL_CONSENTIMIENTO/v1/consentimientos" @{ bancoId = $banco; finalidad = $finalidad;
            alcance = $alcance; vigenteHasta = (Get-Date).AddMonths(6).ToString('yyyy-MM-dd'); aceptaTerminos = $true } $cabeceras
        $consentimientos["$banco/$finalidad"] = $r.Cuerpo.id
    }
}
Verificar 'Otorgar 5 consentimientos' (@($consentimientos.Values | Where-Object { $_ }).Count -eq 5) 'A y C para recomendar y detectar; B solo para recomendar'

# 3. Vincular las tres cuentas (el servicio de cuentas conoce los consentimientos por eventos) y sincronizar
$numeros = @{ 'BANCO_A' = '2200456789'; 'BANCO_B' = '0457812390'; 'BANCO_C' = '7788001122' }
$vinculadas = 0
foreach ($banco in 'BANCO_A', 'BANCO_B', 'BANCO_C') {
    $ok = EsperarHasta {
        $script:v = Llamar POST "$URL_CUENTAS/v1/cuentas" @{ bancoId = $banco; numeroCuenta = $numeros[$banco] } $cliente
        $script:v.Estado -eq 201
    }
    if ($ok) { $vinculadas++ }
}
Verificar 'Vincular las cuentas de los bancos A, B y C' ($vinculadas -eq 3) "$vinculadas de 3 cuentas"
$cifradas = docker exec fm-postgres psql -U fm_admin -d fm_cuentas -tAc "select count(*) from cuenta_vinculada where titular_id = '$titular' and numero_cifrado like 'vault:v%' and numero_huella like 'vault:v1:%'"
Verificar 'Números de cuenta cifrados por Vault' ([int]$cifradas -eq 3) "$cifradas de 3 en fm_cuentas empiezan con vault:v"
$s = Llamar POST "$URL_CUENTAS/v1/sincronizaciones" @{} $cliente
$nuevos = 0; foreach ($b in (Lista $s.Cuerpo.bancos)) { $nuevos += [int]$b.movimientosNuevos }
Verificar 'Sincronizar movimientos' ($s.Estado -eq 202 -and $nuevos -eq 25) "$nuevos movimientos nuevos publicados en fm.movimientos"

# 4. Rama de alertas: función detectora → servicio de alertas → función notificadora → push y correo
$ok = EsperarHasta { @(Lista (Llamar GET "$URL_ALERTAS/v1/alertas" $null $cliente).Cuerpo | Where-Object { $_.importe.monto -eq 1850 }).Count -eq 1 }
Start-Sleep -Seconds 3   # tiempo para que llegue también el movimiento inusual del banco B, si se colara
$alertas = Lista (Llamar GET "$URL_ALERTAS/v1/alertas" $null $cliente).Cuerpo
Verificar 'Alerta del débito de 1850 USD' $ok "$(@($alertas).Count) alertas del titular"
$deB = @($alertas | Where-Object { $_.bancoId -eq 'BANCO_B' }).Count
Verificar 'Sin alertas del banco B (no autorizó detectar)' ($deB -eq 0) 'el débito de 112,40 USD del banco B se descartó en el servicio de alertas'
$ok = EsperarHasta { (Llamar GET "$URL_PUSH/__admin/requests?limit=200").Texto -like "*flujo-$corto*" }
Verificar 'Push enviado al servicio de Expo simulado' $ok $token
$ok = EsperarHasta { @(Lista (Llamar GET "$URL_CORREO/api/v1/messages?limit=200").Cuerpo.messages | Where-Object { $_.To[0].Address -eq $correoTitular }).Count -ge 1 }
Verificar 'Correo de alerta en Mailpit' $ok $correoTitular

# 5. Rama de recomendaciones: recálculo por lotes y caché de gastos en Redis
$ok = EsperarHasta { @(Lista (Llamar GET "$URL_RECOMENDACIONES/v1/tablero/recomendaciones" $null $cliente).Cuerpo).Count -eq 4 }
$vigentes = Lista (Llamar GET "$URL_RECOMENDACIONES/v1/tablero/recomendaciones" $null $cliente).Cuerpo
Verificar 'Cuatro recomendaciones de ahorro' $ok (($vigentes | ForEach-Object { $_.titulo }) -join ' | ')
$duplicadas = @($vigentes | Where-Object { $_.estrategia -eq 'SUSCRIPCION_DUPLICADA' }).Count
Verificar 'Suscripciones duplicadas entre bancos' ($duplicadas -eq 2) 'Netflix (A y B) y Spotify (A y C)'
$g1 = Llamar GET "$URL_RECOMENDACIONES/v1/tablero/gastos?mes=2026-12" $null $cliente
$g2 = Llamar GET "$URL_RECOMENDACIONES/v1/tablero/gastos?mes=2026-12" $null $cliente
Verificar 'Gastos de diciembre por categoría' ($g1.Cuerpo.total.monto -eq 2805.43) "total $($g1.Cuerpo.total.monto) USD en $(@($g1.Cuerpo.categorias).Count) categorías"
Verificar 'Caché de gastos en Redis' ("$($g1.Encabezados['X-Cache'])" -eq 'MISS' -and "$($g2.Encabezados['X-Cache'])" -eq 'HIT') "primera MISS, segunda $($g2.Encabezados['X-Cache'])"

# 6. Revocación del banco B: cada servicio borra lo suyo por eventos
$r = Llamar DELETE "$URL_CONSENTIMIENTO/v1/consentimientos/$($consentimientos['BANCO_B/RECOMENDAR_AHORRO'])" $null $cliente
Verificar 'Revocar el consentimiento del banco B' ($r.Estado -eq 202) "HTTP $($r.Estado)"
$ok = EsperarHasta { @(Lista (Llamar GET "$URL_CUENTAS/v1/cuentas" $null $cliente).Cuerpo.cuentas | Where-Object { $_.bancoId -eq 'BANCO_B' }).Count -eq 0 }
Verificar 'Servicio de cuentas borró la cuenta del banco B' $ok 'consentimiento.revocado → cuentas.consentimiento-revocado'
$ok = EsperarHasta { @(Lista (Llamar GET "$URL_RECOMENDACIONES/v1/tablero/recomendaciones" $null $cliente).Cuerpo).Count -eq 2 }
$vigentes = Lista (Llamar GET "$URL_RECOMENDACIONES/v1/tablero/recomendaciones" $null $cliente).Cuerpo
Verificar 'Recomendaciones recalculadas sin el banco B' $ok (($vigentes | ForEach-Object { $_.titulo }) -join ' | ')
$ok = EsperarHasta { (Llamar GET "$URL_RECOMENDACIONES/v1/tablero/gastos?mes=2026-12" $null $cliente).Cuerpo.total.monto -eq 2537.32 }
Verificar 'Gastos sin el banco B y caché invalidada' $ok 'total 2537.32 USD'
$ok = EsperarHasta { @(Lista (Llamar GET "$URL_CONSENTIMIENTO/v1/titular/auditoria" $null $cliente).Cuerpo | Where-Object { $_.accion -eq 'ELIMINACION' -and $_.actor -eq 'servicio-cuentas' }).Count -ge 1 }
Verificar 'Auditoría registra el borrado (DatosEliminados)' $ok 'actor servicio-cuentas'

# 7. Colas vacías y ningún mensaje en las colas de fallidos
$ok = EsperarHasta { @(Colas | Where-Object { $_.name -notlike '*.dlq' -and $_.name -notlike 'prueba*' -and [int]$_.messages_unacknowledged -gt 0 }).Count -eq 0 }
Verificar 'Consumidores al día (sin mensajes en proceso)' $ok 'messages_unacknowledged = 0'
$fallidos = @(Colas | Where-Object { $_.name -like '*.dlq' -and [int]$_.messages -gt 0 })
Verificar 'Colas de fallidos (.dlq) vacías' ($fallidos.Count -eq 0) $(if ($fallidos.Count) { ($fallidos | ForEach-Object { "$($_.name)=$($_.messages)" }) -join ', ' } else { "$(@(Colas | Where-Object { $_.name -like '*.dlq' }).Count) colas .dlq sin mensajes" })

$fallas = @($resultados | Where-Object { $_.Resultado -ne 'OK' }).Count
$segundos = [math]::Round(((Get-Date) - $inicio).TotalSeconds, 1)
Write-Host ''
Write-Host ("{0} de {1} verificaciones correctas en {2} s" -f ($resultados.Count - $fallas), $resultados.Count, $segundos) -ForegroundColor $(if ($fallas) { 'Red' } else { 'Green' })
exit $fallas
