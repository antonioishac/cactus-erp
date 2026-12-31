# Sobe o PDV com o certificado A1 sem gravar senha: as senhas sao pedidas aqui (sem eco), ficam so nas variaveis de
# ambiente deste processo (herdadas pelo PDV) e sao apagadas quando ele fecha. Ver CERTIFICADO_NFCE.md.
# Uso: powershell -ExecutionPolicy Bypass -File executar-pdv-nfce.ps1 -Certificado C:\cactus\certificado\loja.pfx
param(
    [Parameter(Mandatory)] [string] $Certificado,
    [string] $CadeiaHomologacao = 'C:\cactus\certificado\homologacao.cacerts'
)
$ErrorActionPreference = 'Stop'
foreach ($arquivo in $Certificado, $CadeiaHomologacao) {
    if (-not (Test-Path $arquivo)) { throw "Arquivo nao encontrado: $arquivo" }
}
function Read-Senha([string] $texto) {
    [System.Net.NetworkCredential]::new('', (Read-Host $texto -AsSecureString)).Password
}
$nomes = 'CACTUS_PDV_FISCAL_CERTIFICADO_ARQUIVO', 'CACTUS_PDV_FISCAL_CERTIFICADO_SENHA',
         'CACTUS_PDV_FISCAL_CADEIACERTIFICADOS_HOMOLOGACAO_ARQUIVO', 'CACTUS_PDV_FISCAL_CADEIACERTIFICADOS_HOMOLOGACAO_SENHA'
try {
    $env:CACTUS_PDV_FISCAL_CERTIFICADO_ARQUIVO = $Certificado
    $env:CACTUS_PDV_FISCAL_CERTIFICADO_SENHA = Read-Senha 'Senha do certificado'
    $env:CACTUS_PDV_FISCAL_CADEIACERTIFICADOS_HOMOLOGACAO_ARQUIVO = $CadeiaHomologacao
    $env:CACTUS_PDV_FISCAL_CADEIACERTIFICADOS_HOMOLOGACAO_SENHA = Read-Senha 'Senha da cadeia (keystore) de homologacao'
    & "$PSScriptRoot\executar-pdv.cmd"
} finally {
    foreach ($nome in $nomes) { Remove-Item "Env:$nome" -ErrorAction SilentlyContinue }
}
