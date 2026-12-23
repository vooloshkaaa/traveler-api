#!/usr/bin/env bash
# Виконується один раз при першому старті сервера: створює 4 бази цього вузла.
# Перелік шістнадцяткових символів береться зі змінної SHARD_DBS, наприклад "0 1 2 3" -> db_0 db_1 db_2 db_3
set -euo pipefail
for c in ${SHARD_DBS:?Задайте SHARD_DBS}; do
  echo ">>> CREATE DATABASE db_${c}"
  psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d postgres -c "CREATE DATABASE db_${c} OWNER \"${POSTGRES_USER}\""
done
