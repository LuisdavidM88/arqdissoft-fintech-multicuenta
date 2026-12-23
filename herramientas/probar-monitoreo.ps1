# Prueba del monitoreo: comprueba que Prometheus lee todos los servicios y provoca dos fallas para ver que las alertas
# avisan por correo y terminan solas cuando el problema se resuelve.
#   Banco B sin responder      → CircuitoDeBancoAbierto; el usuario sigue viendo el último saldo guardado
#   Recomendaciones apagado    → ServicioCaido; las cuentas siguen funcionando
# Uso: .\herramientas\probar-monitoreo.ps1   (con docker compose up -d)
param([int]$EsperaMaxima = 120)

$ErrorActionPreference = 'Continue'
. "$PSScriptRoot\comun.ps1"
$inicio = Get-Date
$PROMETHEUS = 'http://localhost:9090'
$GRAFANA = 'http://localhost:3001'
$MAILPIT = 'http://localhost:8025'

function Consultar([string]$Expresion) {
    $r = Llamar GET "$PROMETHEUS/api/v1/query?query=$([Uri]::EscapeDataString($Expresion))"
    return Lista $r.Cuerpo.data.result
}
function AlertaActiva([string]$Nombre, [string]$Etiqueta) {
    return @(Consultar "ALERTS{alertname=`"$Nombre`",alertstate=`"firing`"}" | Where-Object { $_.metric.name -eq $Etiqueta -or $_.metric.servicio -eq $Etiqueta }).Count -gt 0
}
# Asuntos de los correos que el monitoreo envió desde que empezó la prueba
function Asuntos {
    $r = Llamar GET "$MAILPIT/api/v1/messages?limit=100"
    return @(Lista $r.Cuerpo.messages | Where-Object { $_.From.Address -like 'monitoreo@*' -and ([datetime]$_.Created).ToUniversalTime() -ge $inicio.ToUniversalTime() } | ForEach-Object { $_.Subject })
}
function Sincronizar { [void](Llamar POST "$URL_API/v1/sincronizaciones" @{} (Credencial $usuario)) }
function Trafico {
    foreach ($ruta in 'cuentas', 'movimientos', 'alertas', 'tablero/gastos', 'consentimientos') { [void](Llamar GET "$URL_API/v1/$ruta" $null (Credencial $usuario)) }
}
# Cuenta los asuntos que cumplen un patrón. @() evita que un solo asunto se trate como texto y no como lista
function Avisos([string]$Patron) { return @(@(Asuntos) -like $Patron).Count }
# 1. Los tres componentes y lo que leen
foreach ($c in 'fm-prometheus', 'fm-alertmanager', 'fm-grafana') { Verificar "Salud de $c" (EsperarHasta { Sano $c }) 'healthcheck de Docker' }
$ok = EsperarHasta { @(Consultar 'up == 1').Count -eq 9 }
Verificar 'Prometheus lee los 9 objetivos' $ok ((Consultar 'up' | ForEach-Object { "$($_.metric.servicio)=$($_.value[1])" } | Sort-Object) -join ', ')
$reglas = Lista (Llamar GET "$PROMETHEUS/api/v1/rules?type=alert").Cuerpo.data.groups.rules
Verificar 'Reglas de alerta cargadas' ($reglas.Count -eq 6 -and @($reglas | Where-Object { $_.health -eq 'err' }).Count -eq 0) (($reglas | ForEach-Object { $_.name }) -join ', ')
$t = Llamar GET "$GRAFANA/api/dashboards/uid/plataforma"
Verificar 'Tablero en Grafana' ($t.Estado -eq 200) "$($t.Cuerpo.dashboard.title), $(@($t.Cuerpo.dashboard.panels | Where-Object { $_.type -ne 'row' }).Count) paneles"
$g = Llamar GET "$GRAFANA/api/datasources/proxy/uid/prometheus/api/v1/query?query=up"
Verificar 'Grafana consulta a Prometheus' ($g.Estado -eq 200 -and @(Lista $g.Cuerpo.data.result).Count -eq 9) "HTTP $($g.Estado)"
$puertos = @('fm-prometheus', 'fm-alertmanager', 'fm-grafana' | ForEach-Object { docker port $_ })
Verificar 'Solo se ve desde este equipo' ($puertos.Count -gt 0 -and @($puertos | Where-Object { $_ -notmatch '127\.0\.0\.1' }).Count -eq 0) ($puertos -join ', ')

# 2. Un usuario con una cuenta en el banco B
$usuario = NuevoUsuario ('monitoreo.' + [guid]::NewGuid().ToString().Substring(0, 8) + '@correo.ec')
$cabeceras = Credencial $usuario; $cabeceras['Idempotency-Key'] = [guid]::NewGuid().ToString()
[void](Llamar POST "$URL_API/v1/consentimientos" @{ bancoId = 'BANCO_B'; finalidad = 'RECOMENDAR_AHORRO'; alcance = @('SALDOS', 'MOVIMIENTOS');
    vigenteHasta = (Get-Date).AddMonths(6).ToString('yyyy-MM-dd'); aceptaTerminos = $true } $cabeceras)
$ok = EsperarHasta { (Llamar POST "$URL_API/v1/cuentas" @{ bancoId = 'BANCO_B'; numeroCuenta = '0457812390' } (Credencial $usuario)).Estado -eq 201 }
Verificar 'Preparar el titular' $ok 'cuenta del banco B vinculada'
Sincronizar
foreach ($i in 1..15) { Trafico; Start-Sleep -Milliseconds 700 }
$ok = EsperarHasta { @(Consultar 'histogram_quantile(0.95, sum by (routeId, le) (rate(spring_cloud_gateway_requests_seconds_bucket[2m]))) >= 0').Count -ge 4 }
Verificar 'Tiempo de respuesta por ruta' $ok ((Consultar 'histogram_quantile(0.95, sum by (routeId, le) (rate(spring_cloud_gateway_requests_seconds_bucket[2m]))) >= 0' | ForEach-Object { "$($_.metric.routeId) $([math]::Round([double]::Parse($_.value[1], [Globalization.CultureInfo]::InvariantCulture) * 1000)) ms" }) -join ', ')

try {
    # 3. Dos fallas a la vez: el banco B deja de responder y se apaga un servicio
    & "$PSScriptRoot\simular-caida-banco.ps1" -Banco b
    docker stop fm-ms-recomendaciones | Out-Null
    $ok = EsperarHasta { Sincronizar; AlertaActiva 'CircuitoDeBancoAbierto' 'banco-b' }
    Verificar 'Alerta: el circuito del banco B se abrió' $ok 'CircuitoDeBancoAbierto'
    $r = Llamar GET "$URL_API/v1/cuentas" $null (Credencial $usuario)
    Verificar 'El usuario sigue viendo su saldo' ($r.Estado -eq 200 -and @(Lista $r.Cuerpo.cuentas).Count -eq 1) "HTTP $($r.Estado)"
    $ok = EsperarHasta { Trafico; AlertaActiva 'ServicioCaido' 'ms-recomendaciones' }
    Verificar 'Alerta: un servicio no responde' $ok 'ServicioCaido de ms-recomendaciones'
    $ok = EsperarHasta { (Avisos 'Alerta:*banco-b*') -ge 1 -and (Avisos 'Alerta:*ms-recomendaciones*') -ge 1 }
    Verificar 'Los dos avisos llegan por correo' $ok ((Asuntos) -join ' | ')
} finally {
    & "$PSScriptRoot\restaurar-banco.ps1" -Banco b
    docker start fm-ms-recomendaciones | Out-Null
}

# 4. Al resolverse, las alertas terminan solas
$ok = EsperarHasta { Sincronizar; Start-Sleep 2; -not (AlertaActiva 'CircuitoDeBancoAbierto' 'banco-b') }
Verificar 'El circuito del banco B se cierra solo' $ok 'la alerta terminó'
$ok = EsperarHasta { Trafico; -not (AlertaActiva 'ServicioCaido' 'ms-recomendaciones') }
Verificar 'El servicio vuelve' $ok 'la alerta terminó'
$ok = EsperarHasta { Trafico; (Avisos 'Resuelta:*banco-b*') -ge 1 -and (Avisos 'Resuelta:*ms-recomendaciones*') -ge 1 }
Verificar 'El correo avisa que se resolvieron' $ok ((Asuntos | Where-Object { $_ -like 'Resuelta:*' }) -join ' | ')

Resumen $inicio
exit $script:fallas
