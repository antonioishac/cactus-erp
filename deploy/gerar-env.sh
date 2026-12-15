#!/usr/bin/env bash
# Cria deploy/.env e a chave de assinatura dos tokens. Uso: ./gerar-env.sh erp.suaempresa.com.br [email-para-o-certificado]
set -euo pipefail
cd "$(dirname "$0")"

host="${1:?informe o endereço pelo qual os usuários vão acessar (domínio ou IP)}"
tls="${2:-internal}"
if [ -e .env ] || [ -e segredos/jwt.p12 ]; then
  echo "Já existe .env ou segredos/jwt.p12. Nada foi alterado (trocar as senhas de um banco já criado exige alterá-las no MySQL)." >&2
  exit 1
fi

segredo() { openssl rand -hex 24; }
chave=$(segredo)

mkdir -p segredos
# MSYS_NO_PATHCONV: no Git Bash do Windows, impede a conversão dos caminhos de dentro do container
MSYS_NO_PATHCONV=1 docker run --rm -v "$(pwd -W 2>/dev/null || pwd)/segredos:/out" eclipse-temurin:25-jre \
  keytool -genkeypair -alias cactus-jwt -keyalg RSA -keysize 2048 -validity 3650 -dname CN=cactus-erp \
  -storetype PKCS12 -keystore /out/jwt.p12 -storepass "$chave" -keypass "$chave"
# o serviço roda sem ser root dentro do container e precisa ler o arquivo
chmod 644 segredos/jwt.p12

umask 077
cat > .env <<EOF
CACTUS_HOST=$host
CACTUS_TLS=$tls
MYSQL_ROOT_PASSWORD=$(segredo)
CACTUS_DB_PASSWORD=$(segredo)
CACTUS_RABBITMQ_PASSWORD=$(segredo)
CACTUS_SERVICE_CLIENT_SECRET=$(segredo)
CACTUS_LOJA_WEBHOOK_SECRET=$(segredo)
CACTUS_ADMIN_SENHA_INICIAL=$(openssl rand -base64 15)
JWT_KEYSTORE_PASSWORD=$chave
LOJA_SUBDOMINIO=demo
EOF
echo "Pronto. A senha inicial do usuário admin está em deploy/.env (CACTUS_ADMIN_SENHA_INICIAL). Guarde uma cópia desse arquivo."
