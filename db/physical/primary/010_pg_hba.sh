#!/usr/bin/env bash
set -euo pipefail
# Рядок "host all all all" у pg_hba.conf НЕ охоплює підключення реплікації:
# для них потрібен окремий рядок зі словом replication
echo "host replication ${REPL_USER} all scram-sha-256" >> "${PGDATA}/pg_hba.conf"
