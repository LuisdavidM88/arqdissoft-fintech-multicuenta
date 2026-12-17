# Simula que un banco deja de responder a tiempo (5 s de espera y 503) para probar el Circuit Breaker.
# Uso: .\herramientas\simular-caida-banco.ps1 -Banco b
param([ValidateSet('a', 'b', 'c')][string]$Banco = 'b')
$puertos = @{ a = 8091; b = 8092; c = 8093 }
$rutas = @{ a = '/api/v2/.*'; b = '/bancob/.*'; c = '/extractos/.*' }
$id = "00000000-0000-4000-8000-0000000000c$Banco"
$falla = @{
    id       = $id
    name     = "Caida simulada del banco $($Banco.ToUpper())"
    priority = 1
    request  = @{ method = 'ANY'; urlPathPattern = $rutas[$Banco] }
    response = @{ status = 503; fixedDelayMilliseconds = 5000; body = 'Servicio no disponible' }
} | ConvertTo-Json -Depth 5
$archivo = New-TemporaryFile
Set-Content -Path $archivo -Value $falla -Encoding utf8
curl.exe -s -X POST "http://localhost:$($puertos[$Banco])/__admin/mappings" -H "Content-Type: application/json" --data-binary "@$archivo" | Out-Null
Remove-Item $archivo
Write-Host "Banco $($Banco.ToUpper()) en caída simulada. Para restaurarlo: .\herramientas\restaurar-banco.ps1 -Banco $Banco"
