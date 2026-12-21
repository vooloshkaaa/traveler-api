#!/usr/bin/env bash
set -euo pipefail
# Роль із правом REPLICATION: лише для потокового копіювання WAL (до таблиць доступу немає)
psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" \
     -v repuser="$REPL_USER" -v reppass="$REPL_PASSWORD" <<'SQL'
CREATE ROLE :"repuser" WITH LOGIN REPLICATION PASSWORD :'reppass';
SQL
