# Prod VM + MySQL access (copy-paste)

Fixed for this project’s Oracle VM. No placeholders.

| | |
|---|---|
| Host | `130.210.16.168` |
| SSH user | `ubuntu` |
| SSH key | `~/.ssh/ssh-key-2026-11-29.key` |
| App dir on VM | `/var/www/pacificaqua` |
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

## 2) Open a local DB tunnel (TablePlus / DBeaver / local mysql)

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

## 3) MySQL shell on the VM (no tunnel)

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

## 4) One-shot query from your Mac

```bash
ssh -i ~/.ssh/ssh-key-2026-11-29.key ubuntu@130.210.16.168 'cd /var/www/pacificaqua && set -a && . ./.env && set +a && sudo docker exec -i pacific-aqua-mysql mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" pacific_aqua -e "SHOW TABLES;"'
```

---

## Notes

- Do **not** open `3306` on the Oracle firewall.
- Do **not** commit `/var/www/pacificaqua/.env` or passwords into git.
- Pointing local Spring at prod via the tunnel is possible (`127.0.0.1:3307`) — only do that intentionally; day-to-day local still uses Docker MySQL on `3306`.
