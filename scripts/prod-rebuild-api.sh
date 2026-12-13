#!/usr/bin/env bash
set -euo pipefail
cd /var/www/pacificaqua
# ensure LF
sudo sed -i 's/\r$//' server/docker-entrypoint.sh
# bust cache
sudo touch server/docker-entrypoint.sh
sudo docker compose -f docker-compose.prod.yml -f docker-compose.prod.override.yml build --no-cache api
sudo docker compose -f docker-compose.prod.yml -f docker-compose.prod.override.yml up -d api
sleep 20
sudo docker ps --filter name=pacific-aqua-api
sudo docker logs --tail 40 pacific-aqua-api 2>&1
curl -sS http://127.0.0.1/app/updates/android; echo
curl -sS -o /dev/null -w 'auth_me=%{http_code}\n' http://127.0.0.1/auth/me
