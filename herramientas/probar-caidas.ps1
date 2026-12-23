# Prueba de disponibilidad: apaga contenedores mientras la plataforma trabaja y comprueba que no se pierde nada y que
# lo demás sigue funcionando. Todas las llamadas entran por el API Gateway.
#   RabbitMQ apagado → la sincronización responde, los eventos esperan en la bandeja de salida y salen al volver
#   Vault apagado    → se sigue viendo el último saldo, vincular responde 503 y al volver las claves siguen ahí
#   Keycloak apagado → quien ya inició sesión sigue mientras dure su token (el gateway tiene las claves públicas en memoria)
#   Redis apagado    → se atiende igual, sin caché y sin límite de peticiones
#   Un microservicio → su parte responde 503 y las demás siguen
# Uso: .\herramientas\probar-caidas.ps1   (con docker compose up -d; devuelve 0 si todas las verificaciones pasan)
param([int]$EsperaMaxima = 120)

$ErrorActionPreference = 'Continue'
. "$PSScriptRoot\comun.ps1"
$inicio = Get-Date
$usuario = NuevoUsuario ('caidas.' + [guid]::NewGuid().ToString().Substring(0, 8) + '@correo.ec')
$titular = $usuario.Id

function Pendientes { return [int](docker exec fm-postgres psql -U fm_admin -d fm_cuentas -tAc "select count(*) from evento_saliente where carga like '%$titular%'") }
function Vincular([string]$Banco, [string]$Numero) { return Llamar POST "$URL_API/v1/cuentas" @{ bancoId = $Banco; numeroCuenta = $Numero } (Credencial $usuario) }

Write-Host "Titular de prueba: $titular" -ForegroundColor Cyan
foreach ($p in @(@('BANCO_A', 'RECOMENDAR_AHORRO'), @('BANCO_A', 'DETECTAR_MOVIMIENTOS_INUSUALES'), @('BANCO_C', 'RECOMENDAR_AHORRO'))) {
    $cabeceras = Credencial $usuario; $cabeceras['Idempotency-Key'] = [guid]::NewGuid().ToString()
    [void](Llamar POST "$URL_API/v1/consentimientos" @{ bancoId = $p[0]; finalidad = $p[1]; alcance = @('SALDOS', 'MOVIMIENTOS');
        vigenteHasta = (Get-Date).AddMonths(6).ToString('yyyy-MM-dd'); aceptaTerminos = $true } $cabeceras)
}
$ok = EsperarHasta { (Vincular 'BANCO_A' '2200456789').Estado -eq 201 }
Verificar 'Preparar el titular' $ok 'consentimientos otorgados y cuenta del banco A vinculada'
Start-Sleep -Seconds 4   # los demás servicios terminan de recibir los consentimientos

try {
    # 1. RabbitMQ apagado
    docker stop fm-rabbitmq | Out-Null
    $s = Llamar POST "$URL_API/v1/sincronizaciones" @{} (Credencial $usuario)
    Verificar 'Sincronizar con RabbitMQ apagado' ($s.Estado -eq 202) "HTTP $($s.Estado)"
    Start-Sleep -Seconds 3
    $n = Pendientes
    Verificar 'Los eventos esperan en la bandeja de salida' ($n -eq 10) "$n eventos MovimientoNuevo pendientes en evento_saliente"
    docker start fm-rabbitmq | Out-Null
    $ok = (EsperarHasta { Sano 'fm-rabbitmq' }) -and (EsperarHasta { (Pendientes) -eq 0 })
    Verificar 'Al volver RabbitMQ se publican todos' $ok 'bandeja de salida vacía'
    $ok = EsperarHasta { @((Llamar GET "$URL_API/v1/alertas" $null (Credencial $usuario)).Cuerpo | ForEach-Object { $_ } | Where-Object { $_.importe.monto -eq 1850 }).Count -eq 1 }
    Verificar 'La alerta llega igual' $ok 'débito de 1850 USD detectado después de la caída'

    # 2. Vault apagado
    docker stop fm-vault | Out-Null
    $c = Llamar GET "$URL_API/v1/cuentas" $null (Credencial $usuario)
    Verificar 'Consultar saldos con Vault apagado' ($c.Estado -eq 200 -and @($c.Cuerpo.cuentas).Count -eq 1) "HTTP $($c.Estado)"
    $v = Vincular 'BANCO_C' '7788001122'
    Verificar 'Vincular con Vault apagado se rechaza' ($v.Estado -eq 503) "HTTP $($v.Estado): nunca se guarda un número sin cifrar"
    docker start fm-vault | Out-Null
    $ok = EsperarHasta { Sano 'fm-vault' }
    Verificar 'Vault vuelve y se desbloquea' $ok 'contenedor healthy'
    $vuelta = Get-Date
    $ok = EsperarHasta { $script:s = Llamar POST "$URL_API/v1/sincronizaciones" @{} (Credencial $usuario); "$($script:s.Cuerpo.estado)" -eq 'COMPLETADA' }
    $demora = [math]::Round(((Get-Date) - $vuelta).TotalSeconds, 1)
    Verificar 'Las claves sobreviven al reinicio' $ok "sincronización $($script:s.Cuerpo.estado) con el número descifrado, $demora s después de que volvió Vault"
    $v = Vincular 'BANCO_C' '7788001122'
    Verificar 'Vincular vuelve a funcionar' ($v.Estado -eq 201) "HTTP $($v.Estado)"

    # 3. Keycloak apagado: el token ya emitido sigue sirviendo
    $sesion = Credencial $usuario
    docker stop fm-keycloak | Out-Null
    $c = Llamar GET "$URL_API/v1/cuentas" $null $sesion
    Verificar 'Usar la plataforma con Keycloak apagado' ($c.Estado -eq 200) "HTTP $($c.Estado) con la sesión ya iniciada"
    docker start fm-keycloak | Out-Null
    $ok = (EsperarHasta { Sano 'fm-keycloak' }) -and (EsperarHasta { (PedirToken $usuario.Correo $usuario.Clave).Estado -eq 200 })
    Verificar 'Keycloak vuelve con sus usuarios' $ok 'los usuarios están en PostgreSQL (fm_identidad)'

    # 4. Redis apagado: no hay caché ni límite, pero se atiende
    docker stop fm-redis | Out-Null
    $c = Llamar GET "$URL_API/v1/cuentas" $null (Credencial $usuario)
    Verificar 'Consultar saldos con Redis apagado' ($c.Estado -eq 200 -and @($c.Cuerpo.cuentas).Count -eq 2) "HTTP $($c.Estado), $(@($c.Cuerpo.cuentas).Count) cuentas"
    docker start fm-redis | Out-Null
    $ok = (EsperarHasta { Sano 'fm-redis' }) -and (EsperarHasta { (Llamar GET "$URL_API/v1/cuentas" $null (Credencial $usuario)).Encabezados['X-RateLimit-Remaining'] })
    Verificar 'Redis vuelve y el límite se aplica otra vez' $ok 'cabecera X-RateLimit-Remaining'

    # 5. Un microservicio apagado: se aísla la falla
    docker stop fm-ms-recomendaciones | Out-Null
    $t = Llamar GET "$URL_API/v1/tablero/recomendaciones" $null (Credencial $usuario)
    Verificar 'Tablero sin el servicio de recomendaciones' ($t.Estado -eq 503 -and $t.Cuerpo.codigo -eq 'SERVICIO_NO_DISPONIBLE') "HTTP $($t.Estado): $($t.Cuerpo.mensaje)"
    $c = Llamar GET "$URL_API/v1/cuentas" $null (Credencial $usuario)
    $a = Llamar GET "$URL_API/v1/alertas" $null (Credencial $usuario)
    Verificar 'Cuentas y alertas siguen funcionando' ($c.Estado -eq 200 -and $a.Estado -eq 200) "HTTP $($c.Estado) y $($a.Estado)"
    docker start fm-ms-recomendaciones | Out-Null
    $ok = EsperarHasta { (Llamar GET "$URL_API/v1/tablero/recomendaciones" $null (Credencial $usuario)).Estado -eq 200 }
    Verificar 'El tablero vuelve solo' $ok 'el gateway lo vuelve a usar sin reiniciarse'
} finally {
    docker start fm-rabbitmq fm-vault fm-keycloak fm-redis fm-ms-recomendaciones | Out-Null
}

Resumen $inicio
exit $script:fallas
