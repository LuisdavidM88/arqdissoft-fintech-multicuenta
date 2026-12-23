# Prueba de disponibilidad: apaga RabbitMQ y Vault mientras la plataforma trabaja y comprueba que no se pierde nada.
#   RabbitMQ apagado → la sincronización responde, los eventos esperan en la bandeja de salida y salen al volver
#   Vault apagado    → se sigue viendo el último saldo, vincular responde 503 y al volver las claves siguen ahí
# Uso: .\herramientas\probar-caidas.ps1   (con docker compose up -d; devuelve 0 si todas las verificaciones pasan)
param([int]$EsperaMaxima = 90)

$ErrorActionPreference = 'Continue'
$URL_CUENTAS = 'http://localhost:8081'
$titular = [guid]::NewGuid().ToString()
$cliente = @{ 'X-Titular-Id' = $titular; 'X-Rol' = 'cliente' }
$script:total = 0; $script:fallas = 0

function Llamar([string]$Metodo, [string]$Url, $Cuerpo = $null, [hashtable]$Cabeceras = @{}) {
    $parametros = @{ Method = $Metodo; Uri = $Url; Headers = $Cabeceras; UseBasicParsing = $true; TimeoutSec = 30; ErrorAction = 'Stop' }
    if ($null -ne $Cuerpo) {
        $parametros.Body = [Text.Encoding]::UTF8.GetBytes((ConvertTo-Json -InputObject $Cuerpo -Depth 6 -Compress))
        $parametros.ContentType = 'application/json; charset=utf-8'
    }
    try {
        $r = Invoke-WebRequest @parametros
        $texto = [Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray())
        return [pscustomobject]@{ Estado = [int]$r.StatusCode; Cuerpo = $(if ($texto) { $texto | ConvertFrom-Json }) }
    } catch {
        $estado = $(if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 0 })
        return [pscustomobject]@{ Estado = $estado; Cuerpo = $null }
    }
}

function Verificar([string]$Paso, [bool]$Ok, [string]$Detalle) {
    $script:total++; if (-not $Ok) { $script:fallas++ }
    Write-Host ("[{0}] {1} - {2}" -f $(if ($Ok) { 'OK   ' } else { 'FALLA' }), $Paso, $Detalle) -ForegroundColor $(if ($Ok) { 'Green' } else { 'Red' })
}

function EsperarHasta([scriptblock]$Condicion) {
    $fin = (Get-Date).AddSeconds($EsperaMaxima)
    while ((Get-Date) -lt $fin) { if (& $Condicion) { return $true }; Start-Sleep -Milliseconds 700 }
    return [bool](& $Condicion)
}

function Sano([string]$Contenedor) { return (docker inspect -f '{{.State.Health.Status}}' $Contenedor) -eq 'healthy' }
function Pendientes { return [int](docker exec fm-postgres psql -U fm_admin -d fm_cuentas -tAc "select count(*) from evento_saliente where carga like '%$titular%'") }
function Vincular([string]$Banco, [string]$Numero) { return Llamar POST "$URL_CUENTAS/v1/cuentas" @{ bancoId = $Banco; numeroCuenta = $Numero } $cliente }

Write-Host "Titular de prueba: $titular" -ForegroundColor Cyan
foreach ($p in @(@('BANCO_A', 'RECOMENDAR_AHORRO'), @('BANCO_A', 'DETECTAR_MOVIMIENTOS_INUSUALES'), @('BANCO_C', 'RECOMENDAR_AHORRO'))) {
    $cabeceras = $cliente.Clone(); $cabeceras['Idempotency-Key'] = [guid]::NewGuid().ToString()
    [void](Llamar POST 'http://localhost:8082/v1/consentimientos' @{ bancoId = $p[0]; finalidad = $p[1]; alcance = @('SALDOS', 'MOVIMIENTOS');
        vigenteHasta = (Get-Date).AddMonths(6).ToString('yyyy-MM-dd'); aceptaTerminos = $true } $cabeceras)
}
$ok = EsperarHasta { (Vincular 'BANCO_A' '2200456789').Estado -eq 201 }
Verificar 'Preparar el titular' $ok 'consentimientos otorgados y cuenta del banco A vinculada'
Start-Sleep -Seconds 4   # los demás servicios terminan de recibir los consentimientos

try {
    # 1. RabbitMQ apagado
    docker stop fm-rabbitmq | Out-Null
    $s = Llamar POST "$URL_CUENTAS/v1/sincronizaciones" @{} $cliente
    Verificar 'Sincronizar con RabbitMQ apagado' ($s.Estado -eq 202) "HTTP $($s.Estado)"
    Start-Sleep -Seconds 3
    $n = Pendientes
    Verificar 'Los eventos esperan en la bandeja de salida' ($n -eq 10) "$n eventos MovimientoNuevo pendientes en evento_saliente"
    docker start fm-rabbitmq | Out-Null
    $ok = (EsperarHasta { Sano 'fm-rabbitmq' }) -and (EsperarHasta { (Pendientes) -eq 0 })
    Verificar 'Al volver RabbitMQ se publican todos' $ok 'bandeja de salida vacía'
    $ok = EsperarHasta { @((Llamar GET 'http://localhost:8083/v1/alertas' $null $cliente).Cuerpo | ForEach-Object { $_ } | Where-Object { $_.importe.monto -eq 1850 }).Count -eq 1 }
    Verificar 'La alerta llega igual' $ok 'débito de 1850 USD detectado después de la caída'

    # 2. Vault apagado
    docker stop fm-vault | Out-Null
    $c = Llamar GET "$URL_CUENTAS/v1/cuentas" $null $cliente
    Verificar 'Consultar saldos con Vault apagado' ($c.Estado -eq 200 -and @($c.Cuerpo.cuentas).Count -eq 1) "HTTP $($c.Estado)"
    $v = Vincular 'BANCO_C' '7788001122'
    Verificar 'Vincular con Vault apagado se rechaza' ($v.Estado -eq 503) "HTTP $($v.Estado): nunca se guarda un número sin cifrar"
    docker start fm-vault | Out-Null
    $ok = EsperarHasta { Sano 'fm-vault' }
    Verificar 'Vault vuelve y se desbloquea' $ok 'contenedor healthy'
    $vuelta = Get-Date
    $ok = EsperarHasta { $script:s = Llamar POST "$URL_CUENTAS/v1/sincronizaciones" @{} $cliente; "$($script:s.Cuerpo.estado)" -eq 'COMPLETADA' }
    $demora = [math]::Round(((Get-Date) - $vuelta).TotalSeconds, 1)
    Verificar 'Las claves sobreviven al reinicio' $ok "sincronización $($script:s.Cuerpo.estado) con el número descifrado, $demora s después de que volvió Vault"
    $v = Vincular 'BANCO_C' '7788001122'
    Verificar 'Vincular vuelve a funcionar' ($v.Estado -eq 201) "HTTP $($v.Estado)"
} finally {
    docker start fm-rabbitmq fm-vault | Out-Null
}

Write-Host ''
Write-Host ("{0} de {1} verificaciones correctas" -f ($script:total - $script:fallas), $script:total) -ForegroundColor $(if ($script:fallas) { 'Red' } else { 'Green' })
exit $script:fallas
