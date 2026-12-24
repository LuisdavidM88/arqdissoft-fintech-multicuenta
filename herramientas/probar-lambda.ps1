# Prueba la función detectora en el emulador oficial de AWS Lambda: la invoca como la nube, sin RabbitMQ ni bases de datos,
# y comprueba que decide igual que en Docker. Mide además el arranque en frío y las invocaciones siguientes.
# Uso: .\herramientas\probar-lambda.ps1   (devuelve 0 si todas las verificaciones pasan)
param([int]$EsperaMaxima = 60)

$ErrorActionPreference = 'Continue'
. "$PSScriptRoot\comun.ps1"
$URL_LAMBDA = 'http://localhost:9000/2015-03-31/functions/function/invocations'
$LAMBDA = 'compose', '-f', "$RAIZ/docker-compose.yml", '--profile', 'lambda'
$inicio = Get-Date

# MovimientoNuevo como lo publica el servicio de cuentas; por defecto, el débito de 1.850,00 USD a las 02:17
function Movimiento([hashtable]$Cambios = @{}) {
    $m = @{ idEvento = '11111111-1111-4111-8111-111111111111'; tipoEvento = 'MovimientoNuevo'; version = 1; ocurridoEn = '2026-12-16T12:00:00Z';
        titularId = [guid]::NewGuid().ToString(); cuentaId = [guid]::NewGuid().ToString(); bancoId = 'BANCO_A'; movimientoId = [guid]::NewGuid().ToString();
        fecha = '2026-12-14T07:17:00Z'; tipo = 'DEBITO'; monto = 1850.00; moneda = 'USD'; descripcion = 'TECNO IMPORT'; comercio = 'Tecno Import';
        contexto = @{ cantidadDebitos30Dias = 8; promedioDebito30Dias = 28.16 } }
    foreach ($campo in $Cambios.Keys) { $m[$campo] = $Cambios[$campo] }
    return $m
}
function Invocar($Evento) {
    $reloj = [Diagnostics.Stopwatch]::StartNew()
    $r = Llamar POST $URL_LAMBDA $Evento
    $r | Add-Member Ms $reloj.Elapsed.TotalMilliseconds
    return $r
}

docker @LAMBDA up -d --build --force-recreate --no-deps fn-detector-lambda
Verificar 'Emulador de AWS Lambda' ($LASTEXITCODE -eq 0) 'imagen de la función con el emulador, solo en la red pública'
$null = EsperarHasta { try { $c = New-Object Net.Sockets.TcpClient('127.0.0.1', 9000); $c.Close(); $true } catch { $false } }
Start-Sleep -Seconds 1

$frio = Invocar (Movimiento)
$senales = (Lista $frio.Cuerpo.evento.senales) -join ', '
Verificar 'Débito de 1.850,00 USD' ($frio.Cuerpo.inusual -eq $true -and $senales -eq 'MONTO_ATIPICO, HORARIO_NOCTURNO, MONTO_ELEVADO') "inusual: $senales, $($frio.Cuerpo.evento.vecesPromedio) veces el promedio"
$otra = Invocar (Movimiento)
Verificar 'Mismo evento, mismo identificador' ($null -ne $otra.Cuerpo.evento.idEvento -and $otra.Cuerpo.evento.idEvento -eq $frio.Cuerpo.evento.idEvento) 'un reintento no crea otra alerta'
$r = Invocar (Movimiento @{ monto = 20.00; fecha = '2026-12-14T20:00:00Z' })
Verificar 'Débito habitual de 20,00 USD' ($r.Estado -eq 200 -and $r.Cuerpo.inusual -eq $false) 'no es inusual'
$r = Invocar (Movimiento @{ tipo = 'CREDITO' })
Verificar 'Un ingreso' ($r.Estado -eq 200 -and $r.Cuerpo.inusual -eq $false) 'no se evalúa'
$r = Invocar @{ tipoEvento = 'MovimientoNuevo' }
Verificar 'Evento incompleto' ($r.Cuerpo.errorType -eq 'IllegalArgumentException') "Lambda recibe el error: $($r.Cuerpo.errorMessage)"

$tiempos = @(1..30 | ForEach-Object { (Invocar (Movimiento)).Ms } | Sort-Object)
$mediana = [math]::Round($tiempos[15], 1)
$cobrado = @(docker logs fm-fn-detector-lambda 2>&1 | ForEach-Object { if ("$_" -match 'Billed Duration: (\d+) ms') { [int]$Matches[1] } })
$porInvocacion = @($cobrado | Select-Object -Last 30 | Sort-Object)[15]
Verificar 'Arranque en frío' ($frio.Ms -lt 15000) "$([math]::Round($frio.Ms / 1000, 1)) s la primera invocación"
Verificar 'Con la función ya activa' ($mediana -lt 500) "mediana de $mediana ms en 30 invocaciones, $porInvocacion ms cobrados por Lambda"

docker @LAMBDA rm -s -f fn-detector-lambda 2>$null | Out-Null
Resumen $inicio
exit $script:fallas
