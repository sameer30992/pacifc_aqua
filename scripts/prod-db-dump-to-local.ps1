# Dump prod MySQL from Oracle VM via SSH and restore into local Docker MySQL.
# Requires: Docker Desktop running, container pacific-aqua-mysql-local healthy,
#           SSH key at $env:USERPROFILE\.ssh\ssh-key-2026-11-29.key
#
# Usage (from repo root):
#   .\scripts\prod-db-dump-to-local.ps1

$ErrorActionPreference = "Stop"

$Key = Join-Path $env:USERPROFILE ".ssh\ssh-key-2026-11-29.key"
$HostName = "130.210.16.168"
$User = "ubuntu"
$DumpDir = Join-Path $PSScriptRoot "..\data"
$DumpFile = Join-Path $DumpDir "pacific_aqua_prod.sql"
$Container = "pacific-aqua-mysql-local"

if (-not (Test-Path $Key)) {
  Write-Error "SSH key not found: $Key`nPlace the Oracle VM key there (see docs/PROD_DB_ACCESS.md)."
}

New-Item -ItemType Directory -Force -Path $DumpDir | Out-Null

Write-Host "Fetching MYSQL_* from VM .env..."
$EnvLines = ssh -i $Key -o ConnectTimeout=20 "${User}@${HostName}" `
  'grep -E "^MYSQL_USER=|^MYSQL_PASSWORD=|^MYSQL_ROOT_PASSWORD=" /var/www/pacificaqua/.env'
$MysqlUser = ($EnvLines | Where-Object { $_ -match '^MYSQL_USER=' }) -replace '^MYSQL_USER=',''
$MysqlPass = ($EnvLines | Where-Object { $_ -match '^MYSQL_PASSWORD=' }) -replace '^MYSQL_PASSWORD=',''

if (-not $MysqlUser -or -not $MysqlPass) {
  Write-Error "Could not read MYSQL_USER / MYSQL_PASSWORD from VM .env"
}

Write-Host "Dumping pacific_aqua from prod container (this may take a while)..."
ssh -i $Key -o ConnectTimeout=20 "${User}@${HostName}" `
  "cd /var/www/pacificaqua && set -a && . ./.env && set +a && sudo docker exec pacific-aqua-mysql mysqldump -u`"`$MYSQL_USER`" -p`"`$MYSQL_PASSWORD`" --single-transaction --routines --triggers --databases pacific_aqua" `
  | Set-Content -Path $DumpFile -Encoding utf8

$Size = (Get-Item $DumpFile).Length
Write-Host "Dump saved: $DumpFile ($([math]::Round($Size/1MB, 2)) MB)"

Write-Host "Waiting for local MySQL container..."
docker exec $Container mysqladmin ping -h 127.0.0.1 -uroot -proot --silent
if ($LASTEXITCODE -ne 0) {
  Write-Error "Local container $Container is not ready. Run: docker compose -f docker-compose.local.yml up -d mysql"
}

Write-Host "Restoring into local Docker MySQL..."
Get-Content -Path $DumpFile -Raw | docker exec -i $Container mysql -uroot -proot
if ($LASTEXITCODE -ne 0) {
  Write-Error "Restore failed"
}

Write-Host "Ensuring local app user can access restored DB..."
docker exec $Container mysql -uroot -proot -e "CREATE USER IF NOT EXISTS 'pacific'@'%' IDENTIFIED BY 'pacific'; GRANT ALL ON pacific_aqua.* TO 'pacific'@'%'; FLUSH PRIVILEGES;"

Write-Host "Done. Local DB: 127.0.0.1:3307 / pacific_aqua / pacific / pacific"
