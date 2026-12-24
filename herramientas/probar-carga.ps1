# Pruebas de carga con k6 (herramientas/carga/libreta.js), con docker-compose.escala.yml levantado:
#   1. dos-replicas  → muchos titulares a la vez contra dos réplicas de gateway, alertas y recomendaciones
#   2. cae-una       → la misma carga, y a mitad de la prueba se apagan de golpe un gateway y una réplica de recomendaciones
#   3. una-replica   → la misma carga contra una sola réplica de cada uno
# Antes hay una carga de calentamiento que no se mide: Java responde más lento hasta que compila el código que más usa. El
# orden permite que todas las réplicas medidas ya estén calientes, porque la tercera prueba usa las que quedaron de la segunda.
# Mientras se mide, cada réplica usa como máximo -Cpu núcleos: así una sola se acerca a su límite con la carga que puede
# generar un computador y se ve qué cambia al agregar otra. Los límites de peticiones por titular siguen activos.
# Uso: .\herramientas\probar-carga.ps1 [-Usuarios 80] [-Segundos 45] [-Cpu 0.5]   (devuelve 0 si se cumplen las metas)
param([int]$Usuarios = 80, [int]$Segundos = 45, [int]$Calentamiento = 20, [string]$Cpu = '0.5',
    [string]$Salida = (Join-Path ([IO.Path]::GetTempPath()) 'carga-multicuenta'), [int]$EsperaMaxima = 180)

$ErrorActionPreference = 'Continue'
. "$PSScriptRoot\comun.ps1"
$inicio = Get-Date
$IMAGEN_K6 = 'grafana/k6:2.1.0'
$SERVICIOS = 'api-gateway', 'ms-alertas', 'ms-recomendaciones'
[void](New-Item -ItemType Directory -Force $Salida)

function LimitarCpu([string]$Nucleos) { foreach ($s in $SERVICIOS) { foreach ($r in (Replicas $s)) { docker update --cpus $Nucleos $r | Out-Null } } }
function PonerReplicas([int]$Cuantas) {
    LimitarCpu '2'
    $mapa = @{}; foreach ($s in $SERVICIOS) { $mapa[$s] = $Cuantas }
    Escalar $mapa
    return EsperarHasta { TodasSanas $Cuantas }
}
# Vacía la caché de saldos y de gastos; el conteo del límite de peticiones no se toca
function VaciarCache {
    foreach ($patron in 'fm:cuentas:saldo:*', 'fm:recomendaciones:gastos:*') {
        docker exec fm-redis sh -c "redis-cli -a `$REDIS_PASSWORD --no-auth-warning --scan --pattern $patron | xargs -r redis-cli -a `$REDIS_PASSWORD --no-auth-warning del" | Out-Null
    }
}
# Cuántas peticiones han recibido los tres bancos simulados
function LlamadasABancos {
    $n = 0; foreach ($puerto in 8091, 8092, 8093) { $n += [int](Llamar GET "http://localhost:$puerto/__admin/requests?limit=1").Cuerpo.meta.total }
    return $n
}
function Cargar([string]$Nombre, [scriptblock]$AMitad = $null, [int]$Mide = $Segundos, [int]$Calienta = $Calentamiento, [string]$Nucleos = $Cpu) {
    $archivo = Join-Path $Salida "$Nombre.json"
    if (Test-Path $archivo) { Remove-Item $archivo }   # el resultado de una corrida anterior no cuenta
    $id = docker run -d --user root --network fintech-multicuenta_aplicacion -v "${PSScriptRoot}/carga:/carga:ro" -v "${Salida}:/resultados" `
        -e ENTRADA=http://balanceador:8080 -e USUARIOS=$Usuarios -e SEGUNDOS=$Mide -e CALENTAMIENTO=$Calienta `
        -e NOMBRE=$Nombre -e CLAVE=$CLAVE_PRUEBAS -e RESULTADOS=/resultados $IMAGEN_K6 run -q --no-usage-report /carga/libreta.js
    $id = "$id".Trim()
    # La preparación y el calentamiento van sin límite de CPU; se limita justo antes de medir
    [void](EsperarHasta { (docker logs $id 2>&1 | Out-String) -match 'preparado|level=error' } 300)
    $reloj = [Diagnostics.Stopwatch]::StartNew()
    Start-Sleep -Seconds $Calienta
    LimitarCpu $Nucleos
    $bancos = LlamadasABancos
    if ($AMitad) {
        Start-Sleep -Seconds ([int]($Mide / 3))
        & $AMitad
    }
    # Terminada la carga, k6 espera unos segundos y compara la caché
    $falta = $Calienta + 2 + $Mide + 4 - $reloj.Elapsed.TotalSeconds
    if ($falta -gt 0) { Start-Sleep -Milliseconds ([int]($falta * 1000)) }
    $bancos = (LlamadasABancos) - $bancos
    VaciarCache
    docker wait $id | Out-Null
    if ($Nombre -ne 'calentamiento') { docker logs $id 2>$null | Write-Host }
    docker rm $id | Out-Null
    if (-not (Test-Path $archivo)) { return $null }
    $r = Get-Content $archivo -Raw -Encoding UTF8 | ConvertFrom-Json
    $r | Add-Member llamadasABancos $bancos
    [IO.File]::WriteAllText($archivo, ($r | ConvertTo-Json -Depth 5), (New-Object Text.UTF8Encoding $false))
    return $r
}
function Metas($R, [double]$MaximoFallidas) { return $null -ne $R -and $R.p95 -lt 1000 -and $R.porcentajeFallidas -le $MaximoFallidas }
function Detalle($R) { if ($null -eq $R) { return 'k6 no entregó resultados' }; return "$($R.porSegundo) peticiones por segundo, p95 $($R.p95) ms, $($R.fallidas) fallidas de $($R.peticiones)" }

# Titulares de prueba en Keycloak, en una sola importación (si ya existen se dejan como están)
$lista = foreach ($n in 1..$Usuarios) {
    $correo = 'carga.{0:000}@correo.ec' -f $n
    @{ username = $correo; email = $correo; emailVerified = $true; enabled = $true; firstName = 'Prueba'; lastName = 'Carga'; realmRoles = @('default-roles-fintech');
        credentials = @(@{ type = 'password'; value = $CLAVE_PRUEBAS; temporary = $false }) }
}
$temporal = Join-Path $Salida 'titulares.json'
[IO.File]::WriteAllText($temporal, (ConvertTo-Json -InputObject @{ ifResourceExists = 'SKIP'; users = @($lista) } -Depth 6 -Compress), (New-Object Text.UTF8Encoding $false))
docker cp $temporal fm-keycloak:/tmp/titulares.json 2>$null | Out-Null
$r = docker exec fm-keycloak bash -c '/opt/keycloak/bin/kcadm.sh create partialImport -r fintech -o -f /tmp/titulares.json --no-config --server http://localhost:8080/auth --realm master --user $KC_BOOTSTRAP_ADMIN_USERNAME --password $KC_BOOTSTRAP_ADMIN_PASSWORD 2>/dev/null'
$r = ($r | Out-String) | ConvertFrom-Json
Remove-Item $temporal
Verificar 'Titulares de prueba' ($r.added + $r.skipped -eq $Usuarios) "$($r.added) nuevos y $($r.skipped) que ya existían"

$resultados = @()
try {
    $ok = PonerReplicas 2
    [void](Cargar 'calentamiento' -Mide 5 -Calienta 75 -Nucleos '2')

    $dos = Cargar 'dos-replicas'; $resultados += $dos
    Verificar 'Dos réplicas: metas de respuesta y errores' ($ok -and (Metas $dos 1)) (Detalle $dos)
    if ($dos) {
        $c = $dos.cache
        Verificar 'La caché acorta la consulta de saldos' ($c.saldosDeRedis -lt $c.saldosDeLosBancos) "sin carga: $($c.saldosDeLosBancos) ms preguntando a los tres bancos y $($c.saldosDeRedis) ms desde Redis"
        $sinCache = $dos.libretas * 3
        Verificar 'La caché evita llamadas a los bancos' ($dos.llamadasABancos -lt $sinCache / 4) "$($dos.libretas) libretas abiertas y $($dos.llamadasABancos) llamadas a los bancos; sin caché serían $sinCache"
    }

    $caidas = @((Replicas 'api-gateway')[-1], (Replicas 'ms-recomendaciones')[-1])
    $cae = Cargar 'cae-una' { docker kill @caidas | Out-Null; Write-Host "  (se apagaron $($caidas -join ' y ') en plena carga)" }
    $resultados += $cae
    Verificar 'Caída de dos réplicas en plena carga' ($null -ne $cae -and $cae.porcentajeFallidas -le 1) (Detalle $cae)

    $ok = PonerReplicas 1
    $una = Cargar 'una-replica'; $resultados += $una
    Verificar 'Una réplica: sin errores' ($ok -and $null -ne $una -and $una.porcentajeFallidas -le 1) (Detalle $una)
    if ($una -and $dos) {
        Verificar 'Con dos réplicas responde más rápido' ($dos.p95 -lt $una.p95) "p95 de $($una.p95) ms con una y $($dos.p95) ms con dos; $($una.porSegundo) y $($dos.porSegundo) peticiones por segundo"
    }
} finally {
    $ok = PonerReplicas 2
    LimitarCpu '1'
}
Verificar 'La plataforma queda con dos réplicas sanas' $ok 'gateway, alertas y recomendaciones'

Write-Host ''
Write-Host ('{0,-14}{1,12}{2,13}{3,12}{4,10}{5,10}{6,16}' -f 'Prueba', 'Peticiones', 'Por segundo', 'Mediana ms', 'p95 ms', 'p99 ms', 'Fallidas')
foreach ($x in $resultados) { if ($x) { Write-Host ('{0,-14}{1,12}{2,13}{3,12}{4,10}{5,10}{6,16}' -f $x.nombre, $x.peticiones, $x.porSegundo, $x.mediana, $x.p95, $x.p99, "$($x.fallidas) ($($x.porcentajeFallidas) %)") } }
Resumen $inicio
exit $script:fallas
