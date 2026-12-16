#!/usr/bin/env bash
# Gera o par de chaves VAPID (P-256) do aviso por push e imprime as duas linhas para o deploy/.env.
# Uso: ./gerar-vapid.sh >> .env   (a chave privada é segredo: não publique nem versione o .env)
set -euo pipefail
tmp=$(mktemp)
trap 'rm -f "$tmp"' EXIT
openssl ecparam -name prime256v1 -genkey -noout -out "$tmp"
b64url() { openssl base64 -A | tr '+/' '-_' | tr -d '='; }
# SEC1: o escalar privado (32 bytes) fica logo depois do cabeçalho de 7 bytes; a pública são os últimos 65 bytes
privada=$(openssl ec -in "$tmp" -outform DER 2>/dev/null | head -c 39 | tail -c 32 | b64url)
publica=$(openssl ec -in "$tmp" -pubout -outform DER 2>/dev/null | tail -c 65 | b64url)
echo "CACTUS_MOBILE_VAPID_PUBLICA=$publica"
echo "CACTUS_MOBILE_VAPID_PRIVADA=$privada"
