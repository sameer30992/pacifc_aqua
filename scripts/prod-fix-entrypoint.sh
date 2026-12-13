#!/usr/bin/env bash
set -euo pipefail
cd /var/www/pacificaqua
sudo sed -i 's/\r$//' server/docker-entrypoint.sh
file server/docker-entrypoint.sh
# force rebuild last layers so entrypoint is LF
sudo docker compose -f docker-compose.prod.yml -f docker-compose.prod.override.yml build api
sudo docker compose -f docker-compose.prod.yml -f docker-compose.prod.override.yml up -d api web
sleep 12
sudo docker ps --filter name=pacific-aqua
echo '--- updates ---'
curl -sS http://127.0.0.1/app/updates/android || true
echo
curl -sS -o /dev/null -w 'web=%{http_code}\n' http://127.0.0.1/
curl -sS -o /dev/null -w 'apk4=%{http_code}\n' http://127.0.0.1/uploads/apks/pacific-aqua-field-4.apk
sudo docker logs --tail 30 pacific-aqua-api 2>&1 || true
