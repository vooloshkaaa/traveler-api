#!/usr/bin/env bash
# Викликається entrypoint'ом офіційного образу postgres ОДИН раз: при першій ініціалізації порожнього тому.
# Спочатку застосовує схему БД (файли Flyway), потім сценарії реплікації з /docker-entrypoint-replications.
set -euo pipefail

# Параметри за замовчуванням (на кроці Security вони переносяться в .env)
export REPL_USER="${REPL_USER:-repuser}"
export REPL_PASSWORD="${REPL_PASSWORD:-rep_pass}"
export PUBLISHER_HOST="${PUBLISHER_HOST:-postgres}"
export PUB_NAME="${PUB_NAME:-tp_pub}"
export SUB_NAME="${SUB_NAME:-tp_sub}"
export SUB_SLOT="${SUB_SLOT:-${SUB_NAME}_slot}"

# Під час ініціалізації не чекаємо на підтвердження від реплік (синхронна реплікація ще не працює)
export PGOPTIONS="-c synchronous_commit=local"

run_dir() {
  local dir="$1"
  [ -d "$dir" ] || return 0
  # Усі файли каталогу в алфавітному порядку: .sql і .sh разом, щоб порядок визначали номери (000, 010, 800, 900)
  find "${dir%/}/" -maxdepth 1 -type f \( -name '*.sql' -o -name '*.sh' \) | sort | while read -r f; do
    case "$f" in
      *.sql)
        echo ">>> Applying SQL: $f"
        psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" \
          -v dbname="$POSTGRES_DB" \
          -v repuser="$REPL_USER" -v reppass="$REPL_PASSWORD" \
          -v pubname="$PUB_NAME" -v subname="$SUB_NAME" -v slotname="$SUB_SLOT" \
          -v conninfo="host=${PUBLISHER_HOST} port=5432 dbname=${POSTGRES_DB} user=${REPL_USER} password=${REPL_PASSWORD}" \
          -f "$f"
        ;;
      *.sh)
        echo ">>> Running SH: $f"
        bash "$f"
        ;;
    esac
  done
}

run_dir /docker-entrypoint-migrations
run_dir /docker-entrypoint-replications
