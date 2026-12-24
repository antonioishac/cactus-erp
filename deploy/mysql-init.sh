#!/bin/bash
# Roda só na primeira subida (volume vazio): um schema e um usuário por serviço, cada um enxergando só o seu.
set -euo pipefail

for par in seguranca:seguranca cadastro:cadastro estoque:estoque compras:compras ged:ged bi:bi \
           sincronizacao:sincronizacao vendas:vendas fiscal:fiscal os:os crm:crm loja:loja \
           financeiro:financeiro contabilidade:contabilidade mobile:mobile agentes:agentes producao:producao; do
  banco="cactus_${par%%:*}"
  usuario="cactus_${par##*:}_app"
  MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot <<SQL
CREATE DATABASE IF NOT EXISTS ${banco} CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS '${usuario}'@'%' IDENTIFIED BY '${CACTUS_DB_PASSWORD}';
GRANT ALL PRIVILEGES ON ${banco}.* TO '${usuario}'@'%';
SQL
done
