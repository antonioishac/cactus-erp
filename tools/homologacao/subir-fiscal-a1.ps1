# Sobe o fiscal-service com um certificado A1 (.pfx), SOMENTE EM HOMOLOGACAO.
# A senha e digitada aqui (oculta), vive apenas na memoria deste processo e do servico: nada e gravado em disco.
# Uso (no PowerShell, na raiz do repositorio):
#   .\tools\homologacao\subir-fiscal-a1.ps1 -Certificado "C:\caminho\certificado.pfx"
param([Parameter(Mandatory = $true)][string]$Certificado)

$ErrorActionPreference = 'Stop'
if (-not (Test-Path -LiteralPath $Certificado)) { throw "Arquivo nao encontrado: $Certificado" }
$caminho = (Resolve-Path -LiteralPath $Certificado).Path
# O resto usa caminhos relativos a raiz do repositorio, de onde quer que o script seja chamado.
Set-Location (Join-Path $PSScriptRoot '..\..')
$segura = Read-Host "Senha do certificado" -AsSecureString

# Uma unica tentativa local, para conferir a senha e a validade antes de subir o servico.
$cert = [System.Security.Cryptography.X509Certificates.X509Certificate2]::new($caminho, $segura)
"Titular : $($cert.GetNameInfo('SimpleName', $false))"
"Validade: $($cert.NotBefore.ToString('dd/MM/yyyy')) a $($cert.NotAfter.ToString('dd/MM/yyyy'))"
if ($cert.NotAfter -lt (Get-Date)) { throw "Certificado vencido." }
$cert.Dispose()

# Cadeia TLS da SEFAZ de homologacao (certificados publicos), gerada por GeradorCadeiaCertificados.
$cadeia = Join-Path $env:USERPROFILE '.cactus\sefaz-homologacao.cacerts'
if (-not (Test-Path -LiteralPath $cadeia)) { throw "Cadeia da SEFAZ nao encontrada: $cadeia (ver GeradorCadeiaCertificados)" }
$env:CACTUS_FISCAL_CADEIA_HOMOLOGACAO_ARQUIVO = 'file:' + ($cadeia -replace '\\', '/')
$env:CACTUS_FISCAL_CADEIA_HOMOLOGACAO_SENHA = 'changeit'
$env:CACTUS_FISCAL_PERMITIR_PRODUCAO = 'false'
$env:CACTUS_FISCAL_CERTIFICADOS_HOMOLOG_TIPO = 'A1_ARQUIVO'
$env:CACTUS_FISCAL_CERTIFICADOS_HOMOLOG_ARQUIVO = 'file:' + ($caminho -replace '\\', '/')
$env:CACTUS_FISCAL_CERTIFICADOS_HOMOLOG_SOMENTEHOMOLOGACAO = 'true'
# Para o servico (o jar fica travado enquanto roda) e reconstroi com o codigo atual antes de subir,
# antes de colocar a senha no ambiente.
python tools/massa-demo/stack.py derrubar fiscal-service
"Reconstruindo o fiscal-service..."
$mvn = 'C:\Apache\maven\bin\mvn.cmd'
if (-not (Test-Path -LiteralPath $mvn)) { $mvn = 'mvn' }
& $mvn -q -o -f cactus-erp-sistema/pom.xml -DskipTests -pl fiscal-service -am clean package
if ($LASTEXITCODE -ne 0) { throw "Falha ao compilar o fiscal-service." }
try {
    $env:CACTUS_FISCAL_CERTIFICADOS_HOMOLOG_SENHA = [System.Net.NetworkCredential]::new('', $segura).Password
    python tools/massa-demo/stack.py subir fiscal-service
} finally {
    Remove-Item Env:CACTUS_FISCAL_CERTIFICADOS_HOMOLOG_SENHA -ErrorAction SilentlyContinue
}
"Pronto. Alias do certificado: homolog (somente homologacao)."
