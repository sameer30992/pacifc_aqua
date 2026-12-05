#!/usr/bin/env bash
# Tunnel prod MySQL to local 127.0.0.1:3307 — leave this running, then connect with TablePlus/DBeaver/mysql.
# No edits needed.
set -euo pipefail

KEY="${HOME}/.ssh/ssh-key-2026-11-29.key"
HOST="130.210.16.168"
USER="ubuntu"
LOCAL_PORT="3307"
CONTAINER="pacific-aqua-mysql"

if [[ ! -f "$KEY" ]]; then
  echo "SSH key not found: $KEY" >&2
  exit 1
fi

echo "Resolving MySQL container IP on ${HOST}…"
MYSQL_IP="$(
  ssh -i "$KEY" -o ConnectTimeout=15 "${USER}@${HOST}" \
    "sudo docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' ${CONTAINER}"
)"

if [[ -z "$MYSQL_IP" ]]; then
  echo "Could not resolve IP for container ${CONTAINER}." >&2
  exit 1
fi

echo "Tunnel ready: 127.0.0.1:${LOCAL_PORT} → ${MYSQL_IP}:3306 (via ${HOST})"
echo "Keep this terminal open. Ctrl+C to stop."
echo
echo "Local connection:"
echo "  Host: 127.0.0.1"
echo "  Port: ${LOCAL_PORT}"
echo "  DB:   pacific_aqua"
echo "  User/pass: from VM /var/www/pacificaqua/.env (MYSQL_USER / MYSQL_PASSWORD)"
echo

ssh -i "$KEY" -N -L "${LOCAL_PORT}:${MYSQL_IP}:3306" "${USER}@${HOST}"
