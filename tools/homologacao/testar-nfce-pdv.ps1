# NFC-e do PDV em HOMOLOGACAO (tpAmb=2), sem tela: venda, autorizar, DANFE, cancelar e inutilizar.
# A senha do certificado e digitada aqui (oculta), fica so na memoria deste processo e nada e gravado em disco.
# Usa o banco de teste cactus_pdv_e2e. Dados da empresa: tools/homologacao/seed.env. Producao fica travada.
# Uso (na raiz do repositorio):
#   .\tools\homologacao\testar-nfce-pdv.ps1 -Certificado "C:\caminho\certificado.pfx"
#   .\tools\homologacao\testar-nfce-pdv.ps1 -Simular     # certificado autoassinado temporario, nada e transmitido
param(
    [string] $Certificado,
    [ValidateRange(0, 889)] [int] $Serie = 2,
    [switch] $Simular
)
$ErrorActionPreference = 'Stop'
$raiz = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path

$seed = Join-Path $PSScriptRoot 'seed.env'
if (-not (Test-Path -LiteralPath $seed)) { throw "Falta $seed (copie de seed.env.exemplo e preencha)." }
$dados = @{}
foreach ($linha in Get-Content -LiteralPath $seed -Encoding UTF8) {
    if ($linha -match '^\s*(CACTUS_HML_[A-Z_]+)=(.*)$') { $dados[$Matches[1]] = $Matches[2].Trim().Trim('"', "'") }
}
if ($dados.CACTUS_HML_TP_AMB -and $dados.CACTUS_HML_TP_AMB -ne '2') { throw 'CACTUS_HML_TP_AMB diferente de 2: recusado, so homologacao.' }
foreach ($nome in 'RAZAO_SOCIAL', 'CNPJ', 'IE', 'UF', 'MUNICIPIO', 'MUNICIPIO_IBGE', 'CRT', 'LOGRADOURO', 'BAIRRO', 'CEP') {
    if (-not $dados["CACTUS_HML_$nome"]) { throw "CACTUS_HML_$nome vazio no seed.env." }
}

# Mesma credencial dos testes de integracao do PDV: DB_PASSWORD (do processo ou do usuario Windows).
if (-not $env:DB_PASSWORD) { $env:DB_PASSWORD = [Environment]::GetEnvironmentVariable('DB_PASSWORD', 'User') }
if (-not $env:DB_PASSWORD) { throw 'Variavel DB_PASSWORD (MySQL local) nao definida.' }

$cadeia = Join-Path $env:USERPROFILE '.cactus\sefaz-homologacao.cacerts'
if (-not (Test-Path -LiteralPath $cadeia)) { throw "Cadeia da SEFAZ de homologacao nao encontrada: $cadeia (ver cactus-pdv/CERTIFICADO_NFCE.md)." }

$evidencias = Join-Path $env:USERPROFILE '.cactus\homologacao'
$temporario = $null
if ($Simular) {
    $evidencias = Join-Path $evidencias 'simulado'
    $temporario = Join-Path ([IO.Path]::GetTempPath()) ("cactus-hml-" + [guid]::NewGuid().ToString('N') + '.p12')
    $texto = [guid]::NewGuid().ToString('N')
    $keytool = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\keytool.exe' } else { 'keytool' }
    & $keytool -genkeypair -alias teste -keyalg RSA -keysize 2048 -dname 'CN=TESTE SEM VALOR' -validity 2 -storetype PKCS12 -keystore $temporario -storepass $texto -keypass $texto | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Falha ao gerar o certificado temporario (keytool).' }
    $Certificado = $temporario
    $segura = ConvertTo-SecureString $texto -AsPlainText -Force
    $texto = $null
} else {
    if (-not $Certificado) { $Certificado = (Read-Host 'Caminho do certificado A1 (.pfx)').Trim('"', ' ') }
    if (-not (Test-Path -LiteralPath $Certificado)) { throw "Arquivo nao encontrado: $Certificado" }
    $Certificado = (Resolve-Path -LiteralPath $Certificado).ProviderPath
    $segura = Read-Host 'Senha do certificado' -AsSecureString
    # Uma unica conferencia local (senha e validade) antes de compilar.
    try {
        $cert = [System.Security.Cryptography.X509Certificates.X509Certificate2]::new($Certificado, $segura,
            [System.Security.Cryptography.X509Certificates.X509KeyStorageFlags]::EphemeralKeySet)
    } catch { throw 'O certificado nao abriu (senha incorreta ou arquivo invalido).' }
    $vencimento = $cert.NotAfter
    $cert.Dispose()
    if ($vencimento -lt (Get-Date)) { throw 'Certificado vencido.' }
    "Certificado valido ate $($vencimento.ToString('dd/MM/yyyy'))."
}

$mvn = 'C:\Apache\maven\bin\mvn.cmd'
if (-not (Test-Path -LiteralPath $mvn)) { $mvn = 'mvn' }
$pom = Join-Path $raiz 'cactus-pdv\pom.xml'
'Compilando o PDV...'
& $mvn -q -f $pom test-compile
if ($LASTEXITCODE -ne 0) { throw 'Falha ao compilar o PDV.' }

$antes = Get-Date
$definidas = @()
try {
    $variaveis = @{
        CACTUS_HML_NFCE = '1'
        CACTUS_HML_SIMULAR = $(if ($Simular) { '1' } else { '0' })
        CACTUS_HML_SERIE_PDV = "$Serie"
        CACTUS_HML_EVIDENCIAS = $evidencias
        CACTUS_PDV_FISCAL_PERMITIRPRODUCAO = 'false'
        CACTUS_PDV_FISCAL_CERTIFICADO_ARQUIVO = $Certificado
        CACTUS_PDV_FISCAL_CADEIACERTIFICADOS_HOMOLOGACAO_ARQUIVO = $cadeia
        CACTUS_PDV_FISCAL_CADEIACERTIFICADOS_HOMOLOGACAO_SENHA = 'changeit'
    }
    foreach ($par in $dados.GetEnumerator()) { $variaveis[$par.Key] = $par.Value }
    foreach ($par in $variaveis.GetEnumerator()) {
        Set-Item "Env:$($par.Key)" $par.Value
        $definidas += $par.Key
    }
    $definidas += 'CACTUS_PDV_FISCAL_CERTIFICADO_SENHA'
    $env:CACTUS_PDV_FISCAL_CERTIFICADO_SENHA = [System.Net.NetworkCredential]::new('', $segura).Password

    'Executando venda, autorizacao, DANFE, cancelamento e inutilizacao...'
    & $mvn -q -f $pom test '-Dtest=HomologacaoNfceIT' '-DargLine=-Xmx768m -Djava.awt.headless=true'
    $codigo = $LASTEXITCODE
} finally {
    foreach ($nome in $definidas) { Remove-Item "Env:$nome" -ErrorAction SilentlyContinue }
    if ($temporario) { Remove-Item -LiteralPath $temporario -ErrorAction SilentlyContinue }
}

''
'===== RESULTADO ====='
$arquivo = Get-ChildItem -LiteralPath $evidencias -Filter 'nfce-pdv-*.jsonl' -ErrorAction SilentlyContinue |
    Where-Object { $_.LastWriteTime -ge $antes } | Sort-Object LastWriteTime | Select-Object -Last 1
if ($arquivo) {
    Get-Content -LiteralPath $arquivo.FullName -Encoding UTF8 | ForEach-Object {
        $p = $_ | ConvertFrom-Json
        '{0,-15} {1,-20} {2} {3}' -f $p.passo, $p.resultado, $p.cStat, $p.motivo
    }
    "Evidencias (sem dados do emitente): $($arquivo.FullName)"
    "XML e DANFE (contem dados da empresa): $(Join-Path $evidencias ('privado\' + $arquivo.BaseName))"
}
if ($codigo -ne 0) { Write-Host 'FALHOU. Ver a saida acima e as evidencias.' -ForegroundColor Red; exit 1 }
if (-not $arquivo) { throw 'O teste nao rodou (nenhuma evidencia gerada).' }
if ($Simular) { 'SIMULACAO concluida: nada foi transmitido a SEFAZ.' } else { 'Homologacao concluida com sucesso.' }
