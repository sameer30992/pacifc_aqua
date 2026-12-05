#!/usr/bin/env bash
# Interactive MySQL on prod (via docker exec on the VM) — no edits needed.
set -euo pipefail

KEY="${HOME}/.ssh/ssh-key-2026-11-29.key"
HOST="130.210.16.168"
USER="ubuntu"

ssh -t -i "$KEY" "${USER}@${HOST}" \
  'cd /var/www/pacificaqua && set -a && . ./.env && set +a && sudo docker exec -it pacific-aqua-mysql mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" pacific_aqua'
