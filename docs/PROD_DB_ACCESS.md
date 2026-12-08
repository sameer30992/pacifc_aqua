# Prod Oracle VM — health, logs, MySQL (copy-paste)

Fixed for this project’s Oracle VM. No placeholders.

| | |
|---|---|
| Host | `130.210.16.168` |
| SSH user | `ubuntu` |
| SSH key | `~/.ssh/ssh-key-2026-11-29.key` |
| App dir on VM | `/var/www/pacificaqua` |
| API container | `pacific-aqua-api` |
| Web container | `pacific-aqua-web` |
| MySQL container | `pacific-aqua-mysql` |
| Database | `pacific_aqua` |
| Local tunnel port | `3307` |

MySQL is **not** published on the public internet. Use SSH, then either a tunnel or `docker exec`.

---

## 1) Login to the VM

```bash
ssh -i ~/.ssh/ssh-key-2026-11-29.key ubuntu@130.210.16.168
```

Or from the repo root:

```bash
./scripts/prod-ssh.sh
```

---

## 2) Is the server up? (health checks)

### From your Mac (no SSH)

```bash
# Web / Caddy
curl -s -o /dev/null -w "%{http_code}\n" http://130.210.16.168/

# API via public edge (200 or 401 usually means API is reachable)
curl -s -o /dev/null -w "%{http_code}\n" http://130.210.16.168/auth/me
```

Connection refused / timeout → host or containers down.

### On the VM

```bash
cd /var/www/pacificaqua

# Are containers running?
sudo docker ps

# Only Pacific Aqua stack
sudo docker ps --filter name=pacific-aqua

# MySQL healthy?
set -a && . ./.env && set +a
sudo docker exec pacific-aqua-mysql mysqladmin ping -h 127.0.0.1 -uroot -p"$MYSQL_ROOT_PASSWORD"
```

### One-liners from Mac

```bash
ssh -i ~/.ssh/ssh-key-2026-11-29.key ubuntu@130.210.16.168 \
  'sudo docker ps --filter name=pacific-aqua --format "table {{.Names}}\t{{.Status}}"'

ssh -i ~/.ssh/ssh-key-2026-11-29.key ubuntu@130.210.16.168 \
  'sudo docker logs --tail 80 pacific-aqua-api'
```

---

## 3) Logs (API / web)

### On the VM

```bash
cd /var/www/pacificaqua

# Live API logs
sudo docker logs -f --tail 100 pacific-aqua-api

# Last errors / startup / FCM
sudo docker logs --tail 200 pacific-aqua-api 2>&1 | grep -E 'ERROR|Exception|Started PacificAqua|FCM '

# Web (Caddy) logs
sudo docker logs -f --tail 50 pacific-aqua-web
```

### From your Mac

```bash
ssh -i ~/.ssh/ssh-key-2026-11-29.key ubuntu@130.210.16.168 \
  'sudo docker logs -f --tail 100 pacific-aqua-api'
```

**FCM note:** local Mac `export APP_FCM_*` does **not** affect Oracle. Prod push needs `APP_FCM_ENABLED` / credentials in `/var/www/pacificaqua/.env` and a redeployed API image that includes FCM support.

---

## 4) Open a local DB tunnel (TablePlus / DBeaver / local mysql)

From your Mac, in the repo root:

```bash
./scripts/prod-db-tunnel.sh
```

Leave that terminal open. Then connect locally:

| Field | Value |
|---|---|
| Host | `127.0.0.1` |
| Port | `3307` |
| Database | `pacific_aqua` |
| User | from VM `/var/www/pacificaqua/.env` → `MYSQL_USER` |
| Password | from VM `/var/www/pacificaqua/.env` → `MYSQL_PASSWORD` |

Print user/password (run on your Mac):

```bash
ssh -i ~/.ssh/ssh-key-2026-11-29.key ubuntu@130.210.16.168 'grep -E "^MYSQL_USER=|^MYSQL_PASSWORD=" /var/www/pacificaqua/.env'
```

Stop the tunnel with `Ctrl+C`.

---

## 5) MySQL shell on the VM (no tunnel)

```bash
./scripts/prod-db-shell.sh
```

Or after SSH login:

```bash
cd /var/www/pacificaqua
set -a && . ./.env && set +a
sudo docker exec -it pacific-aqua-mysql mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" pacific_aqua
```

---

## 6) One-shot query from your Mac

```bash
ssh -i ~/.ssh/ssh-key-2026-11-29.key ubuntu@130.210.16.168 'cd /var/www/pacificaqua && set -a && . ./.env && set +a && sudo docker exec -i pacific-aqua-mysql mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" pacific_aqua -e "SHOW TABLES;"'
```

---

## 7) Daily MySQL backups

The API runs `mysqldump` daily at **02:00 Asia/Kolkata**, writes gzipped SQL to the `pacific_aqua_backups` volume (`/app/data/backups` in the API container), and keeps the **latest 3** files. Admins can list / download / run-now from **Admin → Backups** (`/admin/backups`).

Env knobs (VM `.env`): `APP_BACKUP_ENABLED`, `APP_BACKUP_RETAIN_COUNT` (see `.env.example`).

**Local Windows note:** if the API runs on the host (not in Docker) and `mysqldump` is not installed, the job auto-falls back to `docker exec pacific-aqua-mysql-local mysqldump …` when JDBC points at loopback. Or set `APP_BACKUP_DOCKER_CONTAINER=pacific-aqua-mysql-local`.

### Restore into local Docker (after UI download)

Local MySQL must be up (`docker compose -f docker-compose.local.yml up -d mysql`). Dump includes `CREATE DATABASE` / `USE` (`--databases`).

```bash
gunzip -c pacific_aqua_YYYY-MM-DD_HHmmss.sql.gz \
  | docker exec -i pacific-aqua-mysql-local mysql -uroot -proot

docker exec pacific-aqua-mysql-local mysql -uroot -proot -e \
  "CREATE USER IF NOT EXISTS 'pacific'@'%' IDENTIFIED BY 'pacific'; GRANT ALL ON pacific_aqua.* TO 'pacific'@'%'; FLUSH PRIVILEGES;"
```

PowerShell (no `gunzip`):

```powershell
$in = ".\pacific_aqua_YYYY-MM-DD_HHmmss.sql.gz"
$out = ".\pacific_aqua_restore.sql"
$fs = [IO.File]::OpenRead($in)
$gz = New-Object IO.Compression.GzipStream($fs, [IO.Compression.CompressionMode]::Decompress)
$os = [IO.File]::Create($out)
$gz.CopyTo($os); $os.Close(); $gz.Close(); $fs.Close()
Get-Content $out -Raw | docker exec -i pacific-aqua-mysql-local mysql -uroot -proot
```

### Restore into prod (disaster only — overwrites live data)

1. Prefer verifying the dump on local first.
2. Stop writers, restore, start API:

```bash
cd /var/www/pacificaqua
set -a && . ./.env && set +a
sudo docker stop pacific-aqua-api
# Copy dump onto the VM if needed, then:
gunzip -c /path/to/pacific_aqua_YYYY-MM-DD_HHmmss.sql.gz \
  | sudo docker exec -i pacific-aqua-mysql mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD"
sudo docker start pacific-aqua-api
```

3. Verify with `SHOW TABLES;` / a recent visit or order.

Download backups periodically to another machine for offsite safety.

---

## Notes

- Do **not** open `3306` on the Oracle firewall.
- Do **not** commit `/var/www/pacificaqua/.env` or passwords into git.
- Pointing local Spring at prod via the tunnel is possible (`127.0.0.1:3307`) — only do that intentionally; day-to-day local still uses Docker MySQL on `3306`.
