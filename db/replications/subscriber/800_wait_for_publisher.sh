#!/usr/bin/env bash
# Чекаємо, поки publisher не лише запуститься, а й створить публікацію
# (простий pg_isready цього не гарантує: він успішний і під час ініціалізації)
set -euo pipefail
echo "Очікуємо publisher ${PUBLISHER_HOST} та публікацію ${PUB_NAME}..."
until PGPASSWORD="$REPL_PASSWORD" psql "host=${PUBLISHER_HOST} port=5432 dbname=${POSTGRES_DB} user=${REPL_USER}" \
        -tAc "SELECT 1 FROM pg_publication WHERE pubname='${PUB_NAME}'" 2>/dev/null | grep -q 1; do
  echo "Publisher ще не готовий, чекаємо..."
  sleep 2
done
echo "Publisher готовий."
