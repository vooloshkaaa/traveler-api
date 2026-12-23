<#
 Застосовує SQL-скрипти до всіх 16 баз з хоста (PowerShell). Приклади:
   .\tools\shard-sql.ps1 -File src\main\resources\db\migration\V3__add_column.sql -Track
   .\tools\shard-sql.ps1 -Dir  src\main\resources\db\migration -Track -TwoPhase
   .\tools\shard-sql.ps1 -File scripts\fix.sql          # разовий DML без обліку версій
 Користувач і пароль беруться зі змінних SHARD_DB_USER / SHARD_DB_PASSWORD або з файлу .env
#>
param(
  [string]$File,
  [string]$Dir,
  [string]$Mapping = "mapping/mapping.local.json",
  [switch]$Track,
  [switch]$TwoPhase
)
$ErrorActionPreference = "Stop"
if (-not $File -and -not $Dir) { throw "Вкажіть -File <скрипт.sql> або -Dir <каталог>" }

# Підхоплюємо SHARD_DB_USER/PASSWORD із .env, якщо змінні не задані
if (Test-Path .env) {
  Get-Content .env | Where-Object { $_ -match '^\s*(SHARD_DB_USER|SHARD_DB_PASSWORD)\s*=' } | ForEach-Object {
    $k, $v = $_ -split '=', 2
    if (-not [Environment]::GetEnvironmentVariable($k.Trim())) { [Environment]::SetEnvironmentVariable($k.Trim(), $v.Trim()) }
  }
}

# Компіляція і залежності (jar pgjdbc та Jackson) копіюються у target/dependency
mvn -q -DskipTests compile dependency:copy-dependencies "-DoutputDirectory=target/dependency" "-DincludeScope=runtime"

$cli = @("--mapping", $Mapping)
if ($File) { $cli += @("--file", $File) }
if ($Dir) { $cli += @("--dir", $Dir) }
if ($Track) { $cli += "--track" }
if ($TwoPhase) { $cli += "--two-phase" }

java "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" -cp "target/classes;target/dependency/*" `
  ua.sumdu.traveler.shard.cli.ShardSqlTool @cli
exit $LASTEXITCODE
