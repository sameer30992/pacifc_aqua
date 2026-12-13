$ErrorActionPreference = "Stop"
$key = "C:\Users\samee\Documents\project\ssh-key-2026-11-29.key"
$hostName = "ubuntu@130.210.16.168"
$remote = "/var/www/pacificaqua"
$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
Set-Location $root

Write-Host "==> Syncing admin-web sources to prod..."
scp -o BatchMode=yes -i $key `
  "admin-web/package.json" `
  "admin-web/package-lock.json" `
  "${hostName}:${remote}/admin-web/"

scp -o BatchMode=yes -i $key -r `
  "admin-web/src" `
  "${hostName}:${remote}/admin-web/"

Write-Host "==> Rebuilding prod web image..."
$remoteCmd = @'
set -euo pipefail
cd /var/www/pacificaqua
sudo docker compose -f docker-compose.prod.yml -f docker-compose.prod.override.yml build web
sudo docker compose -f docker-compose.prod.yml -f docker-compose.prod.override.yml up -d web
sleep 3
sudo docker ps --filter name=pacific-aqua-web --format 'table {{.Names}}\t{{.Status}}\t{{.Ports}}'
curl -sS -o /dev/null -w 'web_home=%{http_code}\n' http://127.0.0.1/
curl -sS -o /dev/null -w 'get_field_app=%{http_code}\n' http://127.0.0.1/get-field-app
curl -sS http://127.0.0.1/app/updates/android; echo
'@
$remoteCmd = $remoteCmd -replace "`r`n", "`n"
$tmpSh = Join-Path $env:TEMP "pa-deploy-web.sh"
[System.IO.File]::WriteAllText($tmpSh, $remoteCmd)
scp -o BatchMode=yes -i $key $tmpSh "${hostName}:/tmp/pa-deploy-web.sh"
ssh -o BatchMode=yes -i $key $hostName "bash /tmp/pa-deploy-web.sh"
Remove-Item $tmpSh -ErrorAction SilentlyContinue

Write-Host "==> Done"
Write-Host "Admin Field app: http://130.210.16.168/admin/field-app"
Write-Host "Public install:  http://130.210.16.168/get-field-app"
