# Prueba de punta a punta con todos los contenedores levantados (docker compose up -d).
# Crea un usuario en Keycloak y recorre el flujo completo entrando siempre por el API Gateway, como la web y el móvil:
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
. "$PSScriptRoot\comun.ps1"
$URL_PUSH = 'http://localhost:8095'
$URL_CORREO = 'http://localhost:8025'
$URL_RABBIT = 'http://localhost:15672'

$autenticacion = 'Basic ' + [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("${UsuarioRabbit}:${ClaveRabbit}"))
function Colas() { return Lista (Llamar GET "$URL_RABBIT/api/queues" $null @{ Authorization = $autenticacion }).Cuerpo }

$inicio = Get-Date

# 1. Todos los contenedores sanos y un usuario nuevo con su token
$contenedores = 'fm-keycloak', 'fm-api-gateway', 'fm-ms-cuentas', 'fm-ms-consentimiento', 'fm-ms-alertas', 'fm-ms-recomendaciones', 'fm-fn-detector', 'fm-fn-notificador'
foreach ($contenedor in $contenedores) { Verificar "Salud de $contenedor" (Sano $contenedor) 'healthcheck de Docker' }
$correoTitular = 'flujo.' + [guid]::NewGuid().ToString().Substring(0, 8) + '@correo.ec'
$usuario = NuevoUsuario $correoTitular
$titular = $usuario.Id
$corto = $titular.Substring(0, 8)
$token = "ExponentPushToken[flujo-$corto]"
$contenido = LeerToken (Credencial $usuario).Authorization.Substring(7)
Verificar 'Iniciar sesión en Keycloak' ($contenido.sub -eq $titular -and $contenido.realm_access.roles -contains 'cliente') "titular $titular, rol cliente"

# 2. Datos del titular, dispositivo y consentimientos
$r = Llamar PATCH "$URL_API/v1/titular/datos" @{ nombre = 'Prueba Flujo'; correo = $correoTitular } (Credencial $usuario)
Verificar 'Registrar el correo del titular' ($r.Estado -eq 200) "HTTP $($r.Estado)"
$r = Llamar POST "$URL_API/v1/alertas/dispositivos" @{ plataforma = 'android'; tokenPush = $token } (Credencial $usuario)
Verificar 'Registrar el dispositivo para push' ($r.Estado -eq 201) "HTTP $($r.Estado)"

$consentimientos = @{}
$finalidades = @{ 'BANCO_A' = @('RECOMENDAR_AHORRO', 'DETECTAR_MOVIMIENTOS_INUSUALES'); 'BANCO_B' = @('RECOMENDAR_AHORRO');
    'BANCO_C' = @('RECOMENDAR_AHORRO', 'DETECTAR_MOVIMIENTOS_INUSUALES') }
foreach ($banco in 'BANCO_A', 'BANCO_B', 'BANCO_C') {
    foreach ($finalidad in $finalidades[$banco]) {
        # Sin $( ): una subexpresión convertiría el arreglo de un elemento en texto y el JSON no tendría la lista
        if ($finalidad -eq 'RECOMENDAR_AHORRO') { $alcance = @('SALDOS', 'MOVIMIENTOS') } else { $alcance = @('MOVIMIENTOS') }
        $cabeceras = Credencial $usuario; $cabeceras['Idempotency-Key'] = [guid]::NewGuid().ToString()
        $r = Llamar POST "$URL_API/v1/consentimientos" @{ bancoId = $banco; finalidad = $finalidad;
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
        $script:v = Llamar POST "$URL_API/v1/cuentas" @{ bancoId = $banco; numeroCuenta = $numeros[$banco] } (Credencial $usuario)
        $script:v.Estado -eq 201
    }
    if ($ok) { $vinculadas++ }
}
Verificar 'Vincular las cuentas de los bancos A, B y C' ($vinculadas -eq 3) "$vinculadas de 3 cuentas"
$cifradas = docker exec fm-postgres psql -U fm_admin -d fm_cuentas -tAc "select count(*) from cuenta_vinculada where titular_id = '$titular' and numero_cifrado like 'vault:v%' and numero_huella like 'vault:v1:%'"
Verificar 'Números de cuenta cifrados por Vault' ([int]$cifradas -eq 3) "$cifradas de 3 en fm_cuentas empiezan con vault:v"
$s = Llamar POST "$URL_API/v1/sincronizaciones" @{} (Credencial $usuario)
$nuevos = 0; foreach ($b in (Lista $s.Cuerpo.bancos)) { $nuevos += [int]$b.movimientosNuevos }
Verificar 'Sincronizar movimientos' ($s.Estado -eq 202 -and $nuevos -eq 25) "$nuevos movimientos nuevos publicados en fm.movimientos"

# 4. Rama de alertas: función detectora → servicio de alertas → función notificadora → push y correo
$ok = EsperarHasta { @(Lista (Llamar GET "$URL_API/v1/alertas" $null (Credencial $usuario)).Cuerpo | Where-Object { $_.importe.monto -eq 1850 }).Count -eq 1 }
Start-Sleep -Seconds 3   # tiempo para que llegue también el movimiento inusual del banco B, si se colara
$alertas = Lista (Llamar GET "$URL_API/v1/alertas" $null (Credencial $usuario)).Cuerpo
Verificar 'Alerta del débito de 1850 USD' $ok "$(@($alertas).Count) alertas del titular"
$deB = @($alertas | Where-Object { $_.bancoId -eq 'BANCO_B' }).Count
Verificar 'Sin alertas del banco B (no autorizó detectar)' ($deB -eq 0) 'el débito de 112,40 USD del banco B se descartó en el servicio de alertas'
$ok = EsperarHasta { (Llamar GET "$URL_PUSH/__admin/requests?limit=200").Texto -like "*flujo-$corto*" }
Verificar 'Push enviado al servicio de Expo simulado' $ok $token
$ok = EsperarHasta { @(Lista (Llamar GET "$URL_CORREO/api/v1/messages?limit=200").Cuerpo.messages | Where-Object { $_.To[0].Address -eq $correoTitular }).Count -ge 1 }
Verificar 'Correo de alerta en Mailpit' $ok $correoTitular

# 5. Rama de recomendaciones: recálculo por lotes y caché de gastos en Redis
$ok = EsperarHasta { @(Lista (Llamar GET "$URL_API/v1/tablero/recomendaciones" $null (Credencial $usuario)).Cuerpo).Count -eq 4 }
$vigentes = Lista (Llamar GET "$URL_API/v1/tablero/recomendaciones" $null (Credencial $usuario)).Cuerpo
Verificar 'Cuatro recomendaciones de ahorro' $ok (($vigentes | ForEach-Object { $_.titulo }) -join ' | ')
$duplicadas = @($vigentes | Where-Object { $_.estrategia -eq 'SUSCRIPCION_DUPLICADA' }).Count
Verificar 'Suscripciones duplicadas entre bancos' ($duplicadas -eq 2) 'Netflix (A y B) y Spotify (A y C)'
$g1 = Llamar GET "$URL_API/v1/tablero/gastos?mes=2026-12" $null (Credencial $usuario)
$g2 = Llamar GET "$URL_API/v1/tablero/gastos?mes=2026-12" $null (Credencial $usuario)
Verificar 'Gastos de diciembre por categoría' ($g1.Cuerpo.total.monto -eq 2805.43) "total $($g1.Cuerpo.total.monto) USD en $(@($g1.Cuerpo.categorias).Count) categorías"
Verificar 'Caché de gastos en Redis' ("$($g1.Encabezados['X-Cache'])" -eq 'MISS' -and "$($g2.Encabezados['X-Cache'])" -eq 'HIT') "primera MISS, segunda $($g2.Encabezados['X-Cache'])"

# 6. Revocación del banco B: cada servicio borra lo suyo por eventos
$r = Llamar DELETE "$URL_API/v1/consentimientos/$($consentimientos['BANCO_B/RECOMENDAR_AHORRO'])" $null (Credencial $usuario)
Verificar 'Revocar el consentimiento del banco B' ($r.Estado -eq 202) "HTTP $($r.Estado)"
$ok = EsperarHasta { @(Lista (Llamar GET "$URL_API/v1/cuentas" $null (Credencial $usuario)).Cuerpo.cuentas | Where-Object { $_.bancoId -eq 'BANCO_B' }).Count -eq 0 }
Verificar 'Servicio de cuentas borró la cuenta del banco B' $ok 'consentimiento.revocado → cuentas.consentimiento-revocado'
$ok = EsperarHasta { @(Lista (Llamar GET "$URL_API/v1/tablero/recomendaciones" $null (Credencial $usuario)).Cuerpo).Count -eq 2 }
$vigentes = Lista (Llamar GET "$URL_API/v1/tablero/recomendaciones" $null (Credencial $usuario)).Cuerpo
Verificar 'Recomendaciones recalculadas sin el banco B' $ok (($vigentes | ForEach-Object { $_.titulo }) -join ' | ')
$ok = EsperarHasta { (Llamar GET "$URL_API/v1/tablero/gastos?mes=2026-12" $null (Credencial $usuario)).Cuerpo.total.monto -eq 2537.32 }
Verificar 'Gastos sin el banco B y caché invalidada' $ok 'total 2537.32 USD'
$ok = EsperarHasta { @(Lista (Llamar GET "$URL_API/v1/titular/auditoria" $null (Credencial $usuario)).Cuerpo | Where-Object { $_.accion -eq 'ELIMINACION' -and $_.actor -eq 'servicio-cuentas' }).Count -ge 1 }
Verificar 'Auditoría registra el borrado (DatosEliminados)' $ok 'actor servicio-cuentas'

# 7. Colas vacías y ningún mensaje en las colas de fallidos
$ok = EsperarHasta { @(Colas | Where-Object { $_.name -notlike '*.dlq' -and $_.name -notlike 'prueba*' -and [int]$_.messages_unacknowledged -gt 0 }).Count -eq 0 }
Verificar 'Consumidores al día (sin mensajes en proceso)' $ok 'messages_unacknowledged = 0'
$fallidos = @(Colas | Where-Object { $_.name -like '*.dlq' -and [int]$_.messages -gt 0 })
Verificar 'Colas de fallidos (.dlq) vacías' ($fallidos.Count -eq 0) $(if ($fallidos.Count) { ($fallidos | ForEach-Object { "$($_.name)=$($_.messages)" }) -join ', ' } else { "$(@(Colas | Where-Object { $_.name -like '*.dlq' }).Count) colas .dlq sin mensajes" })

Resumen $inicio
exit $script:fallas
