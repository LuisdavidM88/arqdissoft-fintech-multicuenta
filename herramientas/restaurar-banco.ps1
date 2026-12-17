# Quita la caída simulada de un banco.
# Uso: .\herramientas\restaurar-banco.ps1 -Banco b
param([ValidateSet('a', 'b', 'c')][string]$Banco = 'b')
$puertos = @{ a = 8091; b = 8092; c = 8093 }
$id = "00000000-0000-4000-8000-0000000000c$Banco"
$codigo = curl.exe -s -o NUL -w "%{http_code}" -X DELETE "http://localhost:$($puertos[$Banco])/__admin/mappings/$id"
Write-Host "Banco $($Banco.ToUpper()) restaurado (HTTP $codigo)."
