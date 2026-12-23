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
# Sin marca BOM: Windows PowerShell 5.1 la agrega con Set-Content y el banco simulado rechaza el archivo
[IO.File]::WriteAllText($archivo.FullName, $falla, (New-Object Text.UTF8Encoding $false))
$codigo = curl.exe -s -o NUL -w "%{http_code}" -X POST "http://localhost:$($puertos[$Banco])/__admin/mappings" -H "Content-Type: application/json" --data-binary "@$archivo"
Remove-Item $archivo
if ($codigo -ne '201') { Write-Host "No se pudo simular la caída del banco $($Banco.ToUpper()) (HTTP $codigo)." -ForegroundColor Red; exit 1 }
Write-Host "Banco $($Banco.ToUpper()) en caída simulada. Para restaurarlo: .\herramientas\restaurar-banco.ps1 -Banco $Banco"
