# Mostra a validade de um ou mais certificados A1 (.pfx/.p12).
# A senha e digitada na hora, nao e gravada e o certificado nao e instalado no Windows.
param(
    [Parameter(Mandatory = $true, ValueFromRemainingArguments = $true)]
    [string[]] $Certificado
)

foreach ($caminho in $Certificado) {
    $nome = Split-Path $caminho -Leaf
    if (-not (Test-Path -LiteralPath $caminho)) {
        Write-Host "$nome : arquivo nao encontrado" -ForegroundColor Red
        continue
    }
    $senha = Read-Host "Senha de '$nome'" -AsSecureString
    try {
        $arquivo = (Resolve-Path -LiteralPath $caminho).ProviderPath
        $flags = [System.Security.Cryptography.X509Certificates.X509KeyStorageFlags]::EphemeralKeySet
        $cert = [System.Security.Cryptography.X509Certificates.X509Certificate2]::new($arquivo, $senha, $flags)
    } catch {
        Write-Host "$nome : nao abriu (senha incorreta ou arquivo invalido)" -ForegroundColor Red
        continue
    }
    $agora = Get-Date
    $dias = [int][math]::Floor(($cert.NotAfter - $agora).TotalDays)
    $periodo = "de {0:dd/MM/yyyy} ate {1:dd/MM/yyyy}" -f $cert.NotBefore, $cert.NotAfter
    if ($agora -gt $cert.NotAfter) {
        Write-Host "$nome : VENCIDO ($periodo)" -ForegroundColor Red
    } elseif ($agora -lt $cert.NotBefore) {
        Write-Host "$nome : ainda nao vigente ($periodo)" -ForegroundColor Yellow
    } else {
        Write-Host "$nome : VALIDO, faltam $dias dias ($periodo)" -ForegroundColor Green
    }
    $cert.Dispose()
}
