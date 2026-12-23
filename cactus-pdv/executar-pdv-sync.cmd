@echo off
setlocal EnableDelayedExpansion
rem Sobe o PDV com a sincronizacao com o ERP ligada, lendo as variaveis de um arquivo local "sync.env"
rem (formato CHAVE=valor, ao lado deste script; nunca versionado). As variaveis valem so para este processo
rem e o segredo NUNCA e exibido. Mesmas flags de JVM do executar-pdv.cmd.
set "ENVFILE=%~dp0sync.env"
if not exist "%ENVFILE%" (
  echo [ERRO] Arquivo sync.env nao encontrado em %~dp0
  echo        Copie sync.env.exemplo para sync.env e preencha. Passo a passo: PDV.md / CLAUDE.md, secao "Sincronizacao com o ERP".
  exit /b 1
)
for /f "usebackq eol=# tokens=1,* delims==" %%A in ("%ENVFILE%") do (
  if not "%%A"=="" set "%%A=%%B"
)
set "FALTA="
if /i not "%CACTUS_SYNC_HABILITADO%"=="true" set "FALTA=!FALTA! CACTUS_SYNC_HABILITADO=true"
if "%CACTUS_SYNC_LOJA_ID%"=="" set "FALTA=!FALTA! CACTUS_SYNC_LOJA_ID"
if "%CACTUS_SYNC_CLIENT_ID%"=="" set "FALTA=!FALTA! CACTUS_SYNC_CLIENT_ID"
if "%CACTUS_SYNC_CLIENT_SECRET%"=="" set "FALTA=!FALTA! CACTUS_SYNC_CLIENT_SECRET"
if not "!FALTA!"=="" (
  echo [ERRO] Faltam no sync.env:!FALTA!
  exit /b 1
)
if "%CACTUS_SYNC_ERP_URL%"=="" echo [AVISO] CACTUS_SYNC_ERP_URL ausente: usando o padrao http://localhost:8087
if "%CACTUS_SYNC_TOKEN_URL%"=="" echo [AVISO] CACTUS_SYNC_TOKEN_URL ausente: usando o padrao http://localhost:8082/oauth2/token
echo Sincronizacao ligada para a loja %CACTUS_SYNC_LOJA_ID% (client %CACTUS_SYNC_CLIENT_ID%, segredo oculto).
set "JAR=%~dp0target\cactus-pdv-1.0-SNAPSHOT.jar"
java %PDV_JAVA_OPTS% -XX:TieredStopAtLevel=1 -XX:+UseSerialGC -Xshare:auto -jar "%JAR%" %*
