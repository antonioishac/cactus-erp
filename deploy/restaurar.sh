#!/usr/bin/env bash
# Volta bancos e arquivos para uma cópia do backup.sh. APAGA o que estiver gravado hoje.
# Uso: ./restaurar.sh /pasta/das/copias 20261215-001312
set -euo pipefail
export MSYS_NO_PATHCONV=1  # Git Bash no Windows: não converter os caminhos de dentro do container
origem="$(cd "${1:?informe a pasta das cópias}" && pwd)"
quando="${2:?informe o carimbo da cópia, ex.: 20261215-001312}"
cd "$(dirname "$0")"
for arquivo in "bancos-$quando.sql.gz" "ged-$quando.tar.gz" "loja-$quando.tar.gz" "produtos-$quando.tar.gz"; do
  gzip -t "$origem/$arquivo" || { echo "Cópia ausente ou corrompida: $arquivo. Nada foi alterado." >&2; exit 1; }
done

read -r -p "Os dados atuais serão substituídos pela cópia $quando. Digite RESTAURAR para continuar: " resposta
[ "$resposta" = "RESTAURAR" ] || { echo "Cancelado."; exit 1; }

docker compose stop
docker compose up -d --wait mysql
# apaga antes: uma tabela criada depois da cópia faria a migration correspondente falhar na próxima subida
docker compose exec -T mysql sh -c 'export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"
  for banco in $(mysql -uroot -N -e "SHOW DATABASES LIKE \"cactus\\_%\""); do mysql -uroot -e "DROP DATABASE $banco"; done'
gzip -dc "$origem/bancos-$quando.sql.gz" | docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot'

restaurar_arquivos() { # serviço, pasta, arquivo
  docker compose run --rm --no-deps -T --entrypoint sh "$1" -c \
    "find /dados/$2 -mindepth 1 -delete && tar -C /dados -xz" < "$origem/$3"
}
restaurar_arquivos gestao-documentos-service ged "ged-$quando.tar.gz"
restaurar_arquivos loja-virtual-service loja "loja-$quando.tar.gz"
restaurar_arquivos cadastro-base-service produto-imagens "produtos-$quando.tar.gz"

docker compose up -d
echo "Restaurado. Os serviços levam alguns minutos para voltar."
