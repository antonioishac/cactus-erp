#!/usr/bin/env bash
# Cópia dos bancos e dos arquivos enviados (GED, imagens da loja e fotos de produto). Uso: ./backup.sh /caminho/de/destino
set -euo pipefail
export MSYS_NO_PATHCONV=1  # Git Bash no Windows: não converter os caminhos de dentro do container
destino="$(mkdir -p "${1:?informe a pasta de destino}" && cd "$1" && pwd)"
cd "$(dirname "$0")"
quando=$(date +%Y%m%d-%H%M%S)
umask 077

docker compose exec -T mysql sh -c \
  'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump -uroot --single-transaction --routines --databases $(MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N -e "SHOW DATABASES LIKE \"cactus\\_%\"")' \
  | gzip > "$destino/bancos-$quando.sql.gz"

docker compose exec -T gestao-documentos-service tar -C /dados -cz ged > "$destino/ged-$quando.tar.gz"
docker compose exec -T loja-virtual-service tar -C /dados -cz loja > "$destino/loja-$quando.tar.gz"
docker compose exec -T cadastro-base-service tar -C /dados -cz produto-imagens > "$destino/produtos-$quando.tar.gz"

# Retenção: apaga cópias com mais de MANTER_DIAS dias (padrão 14; 0 = guarda tudo). Só mexe nos nossos arquivos.
dias="${MANTER_DIAS:-14}"
if [ "$dias" -gt 0 ]; then
  find "$destino" -maxdepth 1 -type f \( -name 'bancos-*.sql.gz' -o -name 'ged-*.tar.gz' -o -name 'loja-*.tar.gz' -o -name 'produtos-*.tar.gz' \) -mtime "+$dias" -print -delete \
    | sed 's/^/Removida cópia antiga: /'
fi

echo "Cópia em $destino ($quando). Copie também deploy/.env e deploy/segredos para um lugar seguro."
