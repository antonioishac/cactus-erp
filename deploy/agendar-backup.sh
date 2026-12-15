#!/usr/bin/env bash
# Agenda a cópia diária no cron do usuário atual. Uso: ./agendar-backup.sh /caminho/de/destino [hora]  (hora 0-23, padrão 2)
set -euo pipefail
destino="$(mkdir -p "${1:?informe a pasta de destino}" && cd "$1" && pwd)"
hora="${2:-2}"
pasta="$(cd "$(dirname "$0")" && pwd)"
linha="0 $hora * * * cd $pasta && ./backup.sh $destino >> $destino/backup.log 2>&1 # cactus-backup"
( crontab -l 2>/dev/null | grep -v '# cactus-backup' || true; echo "$linha" ) | crontab -
echo "Agendado todo dia às ${hora}h: $linha"
echo "Retenção: 14 dias (mude com MANTER_DIAS=30 na linha do cron; 0 guarda tudo)."
