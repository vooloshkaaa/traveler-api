#!/usr/bin/env bash
set -euo pipefail
# Синхронна реплікація вмикається, лише якщо в .env задано PG_SYNC_NAMES.
# Свідомо НЕ передаємо ці параметри через "command:" у compose: тимчасовий сервер ініціалізації
# отримує ті самі параметри, і його власні команди (CREATE DATABASE...) зависли б в очікуванні репліки.
# ALTER SYSTEM записує значення у postgresql.auto.conf, воно діє після перезапуску сервера
# (а PG_SYNC_NAMES можна змінити й на ходу, див. інструкцію).
if [ -n "${PG_SYNC_NAMES:-}" ]; then
  echo ">>> Вмикаємо синхронну реплікацію: ${PG_SYNC_NAMES} (synchronous_commit=${PG_SYNC_COMMIT:-on})"
  psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" \
       -v names="$PG_SYNC_NAMES" -v sc="${PG_SYNC_COMMIT:-on}" <<'SQL'
ALTER SYSTEM SET synchronous_standby_names = :'names';
ALTER SYSTEM SET synchronous_commit = :'sc';
SQL
fi
