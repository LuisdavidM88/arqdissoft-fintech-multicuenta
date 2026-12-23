# Verifica que las capas de datos, Vault, la mensajería, Keycloak, el API Gateway y los tres bancos simulados respondan.
# Uso: .\herramientas\verificar-infra.ps1   (desde la raíz del repositorio, con docker compose up -d)
$ErrorActionPreference = 'Continue'
$resultados = @()

function Registrar($componente, $prueba, $ok, $detalle) {
    $script:resultados += [pscustomobject]@{ Componente = $componente; Prueba = $prueba; Resultado = $(if ($ok) { 'OK' } else { 'FALLA' }); Detalle = $detalle }
}

# PostgreSQL: una base por microservicio
$bases = docker exec fm-postgres psql -U fm_admin -d postgres -tAc "SELECT string_agg(datname, ', ' ORDER BY datname) FROM pg_database WHERE datname LIKE 'fm_%'"
Registrar 'PostgreSQL' 'Bases por servicio' ($bases -match 'fm_cuentas' -and $bases -match 'fm_recomendaciones' -and $bases -match 'fm_identidad') $bases

# Redis
$pong = docker exec fm-redis redis-cli -a redis_dev --no-auth-warning ping
Registrar 'Redis' 'PING' ($pong -eq 'PONG') $pong

# Vault: desbloqueado y con el motor Transit configurado
$vault = docker exec fm-vault sh -c "test -f /tmp/vault-listo && vault status -format=json" | ConvertFrom-Json
Registrar 'Vault' 'Desbloqueado y configurado' ($vault.initialized -and -not $vault.sealed) "version $($vault.version), almacenamiento $($vault.storage_type)"

# RabbitMQ: colas y DLQ cargadas desde definitions.json
$colas = curl.exe -s -u fintech:fintech_dev http://localhost:15672/api/queues | ConvertFrom-Json
$nombres = ($colas | ForEach-Object { $_.name }) -join ', '
Registrar 'RabbitMQ' 'Colas y DLQ' ($colas.Count -ge 26) "$($colas.Count) colas: $nombres"

# Keycloak, a través del gateway: el emisor debe ser la dirección pública
$oidc = curl.exe -s http://localhost:8080/auth/realms/fintech/.well-known/openid-configuration | ConvertFrom-Json
Registrar 'Keycloak' 'Realm fintech' ($oidc.issuer -eq 'http://localhost:8080/auth/realms/fintech') "emisor $($oidc.issuer)"

# API Gateway: sin token no se llega a ningún servicio
$sinSesion = curl.exe -s -o NUL -w "%{http_code}" http://localhost:8080/v1/cuentas
Registrar 'API Gateway' 'Sin token' ($sinSesion -eq '401') "HTTP $sinSesion"

# Banco A: token OAuth2 y saldo en JSON
$token = curl.exe -s -X POST http://localhost:8091/oauth/token -d "grant_type=client_credentials&client_id=fintech-multicuenta&client_secret=secreto-banco-a" | ConvertFrom-Json
$saldoA = curl.exe -s http://localhost:8091/api/v2/accounts/2200456789/balance -H "Authorization: Bearer $($token.access_token)" | ConvertFrom-Json
Registrar 'Banco A (JSON)' 'Token y saldo' ($saldoA.availableBalance -gt 0) "saldo $($saldoA.availableBalance) $($saldoA.currency)"
$sinToken = curl.exe -s -o NUL -w "%{http_code}" http://localhost:8091/api/v2/accounts/2200456789/balance
Registrar 'Banco A (JSON)' 'Sin token' ($sinToken -eq '401') "HTTP $sinToken"

# Banco B: XML con clave de API
$saldoB = curl.exe -s "http://localhost:8092/bancob/servicios/saldo?cuenta=0457812390" -H "X-Api-Key: clave-banco-b"
Registrar 'Banco B (XML)' 'Saldo' ($saldoB -match '<SaldoDisponible') (($saldoB -split "`n" | Select-String 'SaldoDisponible').ToString().Trim())
$sinClave = curl.exe -s -o NUL -w "%{http_code}" "http://localhost:8092/bancob/servicios/saldo?cuenta=0457812390"
Registrar 'Banco B (XML)' 'Sin clave' ($sinClave -eq '403') "HTTP $sinClave"

# Banco C: extracto CSV con autenticación básica
$csv = curl.exe -s -u fintech:clave-banco-c http://localhost:8093/extractos/7788001122.csv
$filas = ($csv -split "`n" | Where-Object { $_ -ne '' }).Count
Registrar 'Banco C (CSV)' 'Extracto' ($csv -match '^fecha;descripcion') "$($filas - 1) filas"
$sinCred = curl.exe -s -o NUL -w "%{http_code}" http://localhost:8093/extractos/7788001122.csv
Registrar 'Banco C (CSV)' 'Sin credenciales' ($sinCred -eq '401') "HTTP $sinCred"

$resultados | Format-Table -AutoSize
