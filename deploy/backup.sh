#!/usr/bin/env bash
# Cópia dos bancos e dos arquivos enviados (GED e imagens da loja). Uso: ./backup.sh /caminho/de/destino
set -euo pipefail
destino="$(mkdir -p "${1:?informe a pasta de destino}" && cd "$1" && pwd)"
cd "$(dirname "$0")"
quando=$(date +%Y%m%d-%H%M%S)
umask 077

docker compose exec -T mysql sh -c \
  'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump -uroot --single-transaction --routines --databases $(MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N -e "SHOW DATABASES LIKE \"cactus\\_%\"")' \
  | gzip > "$destino/bancos-$quando.sql.gz"

docker compose exec -T gestao-documentos-service tar -C /dados -cz ged > "$destino/ged-$quando.tar.gz"
docker compose exec -T loja-virtual-service tar -C /dados -cz loja > "$destino/loja-$quando.tar.gz"

echo "Cópia em $destino ($quando). Copie também deploy/.env e deploy/segredos para um lugar seguro."
