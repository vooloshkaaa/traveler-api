$script = @'
#!/bin/sh
set -eu

if [ -z "$(ls -A "$PGDATA" 2>/dev/null)" ]; then
  echo "Standby: порожній каталог даних, знімаємо копію з postgres..."
  PGPASSWORD="$REPL_PASSWORD" pg_basebackup \
    -h "$PRIMARY_HOST" \
    -p "$PRIMARY_PORT" \
    -U "$REPL_USER" \
    -D "$PGDATA" \
    -Fp -Xs -R -S "$REPL_SLOT" --no-sync
  chmod 700 "$PGDATA"
  echo "копію знято, запускаємо postgres"
fi

exec "$@"
'@ -replace "`r`n", "`n"

[System.IO.File]::WriteAllText(
  "C:\Users\Hanna\traveler-api\db\physical\standby-entrypoint.sh",
  $script,
  (New-Object System.Text.UTF8Encoding($false))
)