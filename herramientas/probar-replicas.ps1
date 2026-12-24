# Prueba de las réplicas y del balanceador, con docker-compose.escala.yml levantado:
#   Reparto        → las peticiones se dividen entre las réplicas de cada servicio
#   Sin sesión     → cualquier réplica atiende a cualquier titular y el límite de peticiones es uno solo para todas
#   Eventos        → con dos consumidores por cola no se repite ni se pierde ninguna alerta
#   Alta disponibilidad → se apagan de golpe un gateway y una réplica de recomendaciones mientras un titular consulta
#   Escalado independiente → una tercera réplica de recomendaciones sin tocar los demás servicios
# Uso: .\herramientas\probar-replicas.ps1   (devuelve 0 si todas las verificaciones pasan)
param([string]$UsuarioRabbit = 'fintech', [string]$ClaveRabbit = 'fintech_dev', [int]$EsperaMaxima = 120)

$ErrorActionPreference = 'Continue'
. "$PSScriptRoot\comun.ps1"
$inicio = Get-Date
$RUTAS = @{ alertas = 'alertas'; recomendaciones = 'tablero/recomendaciones' }

function Correos([string]$Patron) {
    $r = Llamar GET 'http://localhost:8025/api/v1/messages?limit=100'
    return @(Lista $r.Cuerpo.messages | Where-Object { $_.From.Address -like 'monitoreo@*' -and ([datetime]$_.Created).ToUniversalTime() -ge $inicio.ToUniversalTime() -and $_.Subject -like $Patron })
}

# 1. Dos réplicas sanas de cada servicio detrás del balanceador
Verificar 'Salud de fm-balanceador' (EsperarHasta { Sano 'fm-balanceador' }) 'healthcheck de Docker'
$ok = EsperarHasta { TodasSanas 2 }
Verificar 'Dos réplicas de cada servicio' $ok ((@('api-gateway', 'ms-alertas', 'ms-recomendaciones') | ForEach-Object { Replicas $_ }) -join ', ')
$puertos = @(@('api-gateway', 'ms-alertas', 'ms-recomendaciones') | ForEach-Object { Replicas $_ } | ForEach-Object { docker port $_ } | Where-Object { $_ })
Verificar 'Las réplicas no publican puertos' ($puertos.Count -eq 0) 'desde fuera solo se llega por el balanceador (8080)'

# 2. Un titular con cuentas en los bancos A y C; sus eventos los consumen dos réplicas de cada servicio
$usuario = NuevoUsuario ('replicas.' + [guid]::NewGuid().ToString().Substring(0, 8) + '@correo.ec')
foreach ($banco in 'BANCO_A', 'BANCO_C') {
    foreach ($finalidad in 'RECOMENDAR_AHORRO', 'DETECTAR_MOVIMIENTOS_INUSUALES') {
        if ($finalidad -eq 'RECOMENDAR_AHORRO') { $alcance = @('SALDOS', 'MOVIMIENTOS') } else { $alcance = @('MOVIMIENTOS') }
        $cabeceras = Credencial $usuario; $cabeceras['Idempotency-Key'] = [guid]::NewGuid().ToString()
        [void](Llamar POST "$URL_API/v1/consentimientos" @{ bancoId = $banco; finalidad = $finalidad; alcance = $alcance;
            vigenteHasta = (Get-Date).AddMonths(6).ToString('yyyy-MM-dd'); aceptaTerminos = $true } $cabeceras)
    }
}
$vinculadas = 0
foreach ($c in @(@('BANCO_A', '2200456789'), @('BANCO_C', '7788001122'))) {
    if (EsperarHasta { (Llamar POST "$URL_API/v1/cuentas" @{ bancoId = $c[0]; numeroCuenta = $c[1] } (Credencial $usuario)).Estado -eq 201 }) { $vinculadas++ }
}
Start-Sleep -Seconds 3
$s = Llamar POST "$URL_API/v1/sincronizaciones" @{} (Credencial $usuario)
Verificar 'Vincular y sincronizar por el balanceador' ($vinculadas -eq 2 -and $s.Estado -eq 202) "$vinculadas cuentas, sincronización HTTP $($s.Estado)"
$ok = EsperarHasta { @(Lista (Llamar GET "$URL_API/v1/alertas" $null (Credencial $usuario)).Cuerpo).Count -ge 1 -and @(Lista (Llamar GET "$URL_API/v1/tablero/recomendaciones" $null (Credencial $usuario)).Cuerpo).Count -ge 1 }
Start-Sleep -Seconds 4
$cuenta = "$(docker exec fm-postgres psql -U fm_admin -d fm_alertas -tAc "select count(*) || ' ' || count(distinct movimiento_id) from alerta where titular_id = '$($usuario.Id)'")".Trim().Split(' ')
Verificar 'Alertas sin repetir con dos consumidores' ($ok -and $cuenta[0] -eq $cuenta[1] -and [int]$cuenta[0] -ge 1) "$($cuenta[0]) alertas de $($cuenta[1]) movimientos distintos"
$rabbit = 'Basic ' + [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("${UsuarioRabbit}:${ClaveRabbit}"))
$ok = EsperarHasta { $script:colas = Lista (Llamar GET 'http://localhost:15672/api/queues' $null @{ Authorization = $rabbit }).Cuerpo
    @($script:colas | Where-Object { $_.name -in 'alertas.movimiento-inusual', 'recomendaciones.movimiento-nuevo' -and $_.consumers -eq 2 }).Count -eq 2 }
$fallidos = (@($script:colas | Where-Object { $_.name -like '*.dlq' }) | Measure-Object messages -Sum).Sum
Verificar 'Dos consumidores por cola y ningún mensaje fallido' ($ok -and [int]$fallidos -eq 0) "alertas.movimiento-inusual y recomendaciones.movimiento-nuevo; $([int]$fallidos) en las colas .dlq"

# 3. Reparto: 40 consultas de cada tipo
foreach ($grupo in 'alertas', 'recomendaciones') {
    $antes = Atendidas $grupo; $gatewayAntes = Atendidas 'gateway'
    foreach ($i in 1..40) { [void](Llamar GET "$URL_API/v1/$($RUTAS[$grupo])" $null (Credencial $usuario)); Start-Sleep -Milliseconds 80 }
    $despues = Atendidas $grupo; $gatewayDespues = Atendidas 'gateway'
    $partes = @($despues.Keys | Sort-Object | ForEach-Object { [pscustomobject]@{ Replica = $_; Cuantas = $despues[$_] - [int]$antes[$_] } } | Where-Object { $_.Cuantas -gt 0 })
    $entrada = @($gatewayDespues.Keys | Sort-Object | ForEach-Object { [pscustomobject]@{ Replica = $_; Cuantas = $gatewayDespues[$_] - [int]$gatewayAntes[$_] } } | Where-Object { $_.Cuantas -gt 0 })
    $parejo = $partes.Count -eq 2 -and [math]::Abs($partes[0].Cuantas - $partes[1].Cuantas) -le 4 -and $entrada.Count -eq 2 -and [math]::Abs($entrada[0].Cuantas - $entrada[1].Cuantas) -le 4
    Verificar "Reparto de $grupo" $parejo ((@($entrada) + @($partes) | ForEach-Object { "$($_.Replica)=$($_.Cuantas)" }) -join ', ')
}

# 4. El límite por titular vive en Redis: con dos gateways sigue siendo uno solo
Start-Sleep -Seconds 5
$limite = 0
foreach ($i in 1..200) { if ((Llamar GET "$URL_API/v1/alertas" $null (Credencial $usuario)).Estado -eq 429) { $limite = $i; break } }
Verificar 'Un solo límite de peticiones para las dos réplicas' ($limite -gt 40) "HTTP 429 en la petición $limite seguida (ráfaga de 40 y 10 por segundo)"
Start-Sleep -Seconds 5

# 5. Dos réplicas caen de golpe mientras el titular consulta
$caidas = @((Replicas 'api-gateway')[-1], (Replicas 'ms-recomendaciones')[-1])
try {
    $estados = @(); $peor = 0
    foreach ($i in 1..60) {
        if ($i -eq 10) { docker kill @caidas | Out-Null }
        $reloj = [Diagnostics.Stopwatch]::StartNew()
        $estados += (Llamar GET "$URL_API/v1/tablero/recomendaciones" $null (Credencial $usuario)).Estado
        $peor = [math]::Max($peor, $reloj.ElapsedMilliseconds)
        Start-Sleep -Milliseconds 120
    }
    $malas = @($estados | Where-Object { $_ -ne 200 }).Count
    Verificar 'El titular no nota la caída de dos réplicas' ($malas -eq 0) "se apagaron $($caidas -join ' y '): $($estados.Count - $malas) de $($estados.Count) consultas correctas, la más lenta $peor ms"
    Verificar 'El balanceador deja de usarlas' (EsperarHasta { (Sanas 'gateway') -eq 1 -and (Sanas 'recomendaciones') -eq 1 }) "gateway $(Sanas 'gateway'), recomendaciones $(Sanas 'recomendaciones'), alertas $(Sanas 'alertas')"
    $ok = EsperarHasta { @(Correos 'Alerta: Queda una sola réplica sana*').Count -ge 2 }
    Verificar 'El monitoreo avisa que no hay respaldo' $ok ((Correos 'Alerta: Queda*' | ForEach-Object { $_.Subject } | Sort-Object -Unique) -join ' | ')
} finally {
    docker start @caidas | Out-Null
}
$vuelta = Get-Date
$ok = EsperarHasta { TodasSanas 2 }
Verificar 'Al volver se incluyen solas' $ok "$([math]::Round(((Get-Date) - $vuelta).TotalSeconds)) s después de encenderlas"

# 6. Escalar un solo servicio
Escalar @{ 'ms-recomendaciones' = 3 }
$ok = EsperarHasta { (Sanas 'recomendaciones') -eq 3 }
Verificar 'Tercera réplica solo de recomendaciones' ($ok -and (Sanas 'alertas') -eq 2 -and (Sanas 'gateway') -eq 2) "recomendaciones $(Sanas 'recomendaciones'), alertas $(Sanas 'alertas'), gateway $(Sanas 'gateway'); el balanceador la encontró sin reiniciarse"
$antes = Atendidas 'recomendaciones'
foreach ($i in 1..30) { [void](Llamar GET "$URL_API/v1/tablero/recomendaciones" $null (Credencial $usuario)); Start-Sleep -Milliseconds 100 }
$despues = Atendidas 'recomendaciones'
$partes = @($despues.Keys | Sort-Object | ForEach-Object { [pscustomobject]@{ Replica = $_; Cuantas = $despues[$_] - [int]$antes[$_] } } | Where-Object { $_.Cuantas -gt 0 })
Verificar 'Las tres atienden' ($partes.Count -eq 3) (($partes | ForEach-Object { "$($_.Replica)=$($_.Cuantas)" }) -join ', ')
Escalar @{ 'ms-recomendaciones' = 2 }
Verificar 'Volver a dos réplicas' (EsperarHasta { TodasSanas 2 }) 'gateway 2, alertas 2, recomendaciones 2'

Resumen $inicio
exit $script:fallas
