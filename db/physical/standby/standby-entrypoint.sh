#!/usr/bin/env bash
# Замінює стандартний entrypoint для standby: при першому запуску знімає копію primary (pg_basebackup)
# і лише потім запускає postgres у режимі hot standby.
set -euo pipefail

PGDATA="${PGDATA:-/var/lib/postgresql/data}"
PRIMARY_HOST="${PRIMARY_HOST:-postgres}"
STANDBY_NAME="${STANDBY_NAME:-standby1}"
SLOT="${STANDBY_SLOT:-${STANDBY_NAME}_slot}"

if [ ! -s "${PGDATA}/PG_VERSION" ]; then
  echo ">>> Standby: порожній каталог даних, знімаємо копію з ${PRIMARY_HOST}"
  until pg_isready -h "${PRIMARY_HOST}" -p 5432 -q; do
    echo "Primary ще не готовий, чекаємо..."; sleep 2
  done

  mkdir -p "${PGDATA}"
  chown postgres:postgres "${PGDATA}"
  chmod 700 "${PGDATA}"

  # -X stream: WAL передається потоком під час копіювання; -C -S: створити постійний слот реплікації
  su-exec postgres env PGPASSWORD="${REPL_PASSWORD}" \
    pg_basebackup -h "${PRIMARY_HOST}" -p 5432 -U "${REPL_USER}" \
                  -D "${PGDATA}" -X stream -C -S "${SLOT}" -P

  # standby.signal вмикає режим відновлення (standby); параметри підключення пишемо самі,
  # щоб пароль і application_name (потрібен для синхронної реплікації) були гарантовано присутні
  touch "${PGDATA}/standby.signal"
  cat >> "${PGDATA}/postgresql.auto.conf" <<CONF
primary_conninfo = 'host=${PRIMARY_HOST} port=5432 user=${REPL_USER} password=${REPL_PASSWORD} application_name=${STANDBY_NAME}'
primary_slot_name = '${SLOT}'
CONF
  chown -R postgres:postgres "${PGDATA}"
  echo ">>> Standby: копію знято, запускаємо postgres"
fi

exec docker-entrypoint.sh "$@"
