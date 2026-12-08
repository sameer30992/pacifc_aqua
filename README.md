# Pacific Aqua — Admin Control

Admin web app (Vue 3) + API (Spring Boot 3) + MySQL 8 for Pacific Aqua sales ledger.

## Stack

- **admin-web/** — Vue 3 + Vite + Pinia + Vue Router
- **server/** — Spring Boot 3, JWT auth, Flyway, WebSocket (STOMP)
- **docker-compose.yml** — MySQL 8

REST paths have **no `/api` prefix** (e.g. `POST /auth/login`, `GET /visits`).

## Prerequisites

- Java 17+ (`JAVA_HOME` set)
- Maven 3.8+
- Node 20+
- Docker Desktop (for MySQL)

## Backend tests (required before prod)

Unit tests + **≥90% JaCoCo line coverage** gate (business logic; entities/DTOs/repos excluded).

```bash
# From repo root — fails if tests fail or coverage < 90%
./scripts/verify-backend.sh

# Or directly:
cd server && mvn verify
```

Coverage HTML report: `server/target/site/jacoco/index.html`.

## Run

```bash
# 1) Database
docker compose up -d

# 2) API
cd server
export JAVA_HOME=/opt/homebrew/Cellar/openjdk/19.0.1/libexec/openjdk.jdk/Contents/Home   # adjust if needed
mvn spring-boot:run

# 3) Admin UI
cd ../admin-web
npm install
npm run dev
```

- Admin UI: http://127.0.0.1:5173  
- Field UI (Mac browser): http://127.0.0.1:5174 — `cd admin-web && npm run dev:field`  
- API: http://127.0.0.1:8080  

Field Android APK (Capacitor, no Play Store): see [docs/FIELD_APP.md](docs/FIELD_APP.md).

### Seed login

| Field | Value |
| --- | --- |
| Phone | `9999999999` |
| Password | `admin123` |

Helpers: Tikesh / Himanshu / Deepak — phone `9000000001`…`3`, password `helper123`.

## Modules (live)

Login · SUM UP · P&S · BILL · Orders · Customers · Plant trips · Products · Employees

Orders notify helpers via **WebSocket** (`/topic/helpers/{id}/orders`) with **HTTP poll** fallback (`GET /orders/mine`).

## Import Excel data

With MySQL running and products seeded (start API once):

```bash
python3 scripts/import_excel.py
```

Loads customers from the **Customers** sheet, helpers from **ATT.**, and visits from the **BILL** sheet.

## Production (free VM + Docker + HTTPS)

Recommended: one always-free Oracle Cloud ARM VM. Caddy terminates HTTPS, serves the Vue SPA, and reverse-proxies the API on the same origin (HttpOnly cookies work). MySQL and Spring stay off the public internet.

### 1) Server prep

- Open firewall **22**, **80**, **443** only.
- Install Docker + Compose plugin.
- Point a DNS **A/AAAA** record at the VM (needed for Let's Encrypt).

### 2) Configure secrets

```bash
cp .env.example .env
# Edit APP_DOMAIN, CADDY_EMAIL, MYSQL_* passwords, APP_JWT_SECRET (openssl rand -base64 48)
# Set APP_CORS_ORIGINS=https://YOUR_DOMAIN and APP_COOKIE_SECURE=true
```

### 3) Launch (tests + coverage gate first)

Prod Docker build runs `mvn verify` (tests + 90% coverage). Prefer the gated deploy script:

```bash
# Runs verify-backend.sh, then compose up --build. Aborts if coverage < 90%.
./scripts/deploy-prod.sh
```

Or manually:

```bash
./scripts/verify-backend.sh
docker compose -f docker-compose.prod.yml -f docker-compose.prod.override.yml up -d --build
```

Open `https://YOUR_DOMAIN`. Change the seed owner password (`9999999999` / `admin123`) immediately.

### Security notes

- Never publish MySQL `3306` or API `8080` on the host.
- Secrets live in `.env` (gitignored), not in `application.yml`.
- Local day-to-day still uses `docker compose up -d` (MySQL only) + `mvn` + `npm run dev`.

## Mockups

Static HTML mockups remain at repo root: `backend.html`, `mobile.html`, `styles.css`.
