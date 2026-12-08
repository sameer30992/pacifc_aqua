# Pacific Aqua — Field app (Mac → Android)

Field staff UI already lives in `admin-web` (`/helper`). We package the **same Vue app** as a private Android APK with Capacitor (no Play Store).

## 1. Run on Mac (browser) — do this first

Terminal A — API + MySQL (from repo root):

```bash
docker compose up -d
cd server && mvn spring-boot:run
```

Terminal B — Field UI:

```bash
cd admin-web
npm install
npm run dev:field
```

Open **http://127.0.0.1:5174**

- Login as helper: `9000000001` / `helper123` (or your seeded staff)
- Chrome DevTools → device toolbar → Samsung size
- Offline: Network → Offline → save a visit → Online → sync pill uploads

Admin Control stays on **http://127.0.0.1:5173** (`npm run dev`).

## 2. Android APK (after Android Studio is installed)

The `admin-web/android/` project is already generated. One-time on this Mac:

1. Install [Android Studio](https://developer.android.com/studio)
2. SDK + a device/emulator; enable **USB debugging** on your Samsung
3. JDK 17+ (`brew install openjdk@17` if needed)

Then:

```bash
cd admin-web
npm run android:sync         # rebuild field web assets + copy into Android
npm run android:open         # opens Android Studio
```

In Android Studio: **Run ▶** on your phone (USB) or emulator.

### API endpoint: local vs field workers

Capacitor bakes `VITE_API_BASE` into the APK at sync/build time.

| Audience | Command | Env file | API |
| --- | --- | --- | --- |
| Your phone on home Wi‑Fi | `npm run android:sync` | `.env.field` + `.env.field.local` | `http://YOUR_LAN_IP:8080` |
| Field staff (shared APK) | `npm run android:sync:prod` | `.env.field.production` | `http://130.210.16.168` |

`.env.field.local` is gitignored (`*.local`). Update the LAN IP if your Mac’s Wi‑Fi address changes (`ipconfig getifaddr en0`).

CORS must allow Capacitor origin `https://localhost` (already in default `application.yml`). Android cleartext HTTP is enabled for these endpoints.

## 3. Private install for staff (no Play Store)

Android Studio → **Build → Build Bundle(s) / APK(s) → Build APK(s)**  
First install: share the APK once (Drive/WhatsApp). Staff enable **Install unknown apps** once.

Later releases: use **in-app update** (section 4) so you do not need to redistribute the APK every time.

## 4. Publish a new field APK (self-update)

The API stores the latest Android release in `app_releases`. The field app calls `GET /app/updates/android` on launch (and from **More → Check for updates**). If `versionCode` is higher and an APK URL is set, staff tap **Update**, download, and install.

### Steps

1. **Bump** native version in [`admin-web/android/app/build.gradle`](../admin-web/android/app/build.gradle):
   - raise `versionCode` (integer; must be higher than the previous publish)
   - set `versionName` (e.g. `1.2.0-prod`)
2. **Build** the prod-pointing APK:

```bash
cd admin-web
npm run android:sync:prod
# Android Studio → Build → Build APK(s)
```

3. **Publish** to prod (upload APK + activate DB row). From a machine that can reach the API with an admin login cookie/Bearer:

```bash
# Replace TOKEN, path, and version fields
curl -X POST "http://130.210.16.168/admin/app-releases" \
  -H "Authorization: Bearer TOKEN" \
  -H "X-Requested-With: XMLHttpRequest" \
  -F "versionCode=4" \
  -F "versionName=1.2.0-prod" \
  -F "forceUpdate=false" \
  -F "releaseNotes=Bug fixes and faster visits" \
  -F "apk=@/path/to/app-debug.apk"
```

`forceUpdate=true` hides **Later** so staff must update.

4. Staff open the field app → update sheet → **Update** → install the downloaded APK (same package id `com.pacificaqua.field`, so data is kept).

Public check (no auth):

```bash
curl -s http://130.210.16.168/app/updates/android
```

## Auth note

Browser (Vite proxy): HttpOnly cookies (same as admin).  
Native APK: login sends `returnTokens: true` and uses `Authorization: Bearer …`.

## 5. Free push notifications (FCM) — new order to helper

When an admin creates/assigns an order to a helper, the server still sends STOMP (in-app toast) **and** an Android push via Firebase Cloud Messaging (free tier).

### One-time Firebase setup

1. Open [Firebase Console](https://console.firebase.google.com/) → create project (or use existing).
2. Add an **Android** app with package name **`com.pacificaqua.field`**.
3. Download **`google-services.json`** → put it at  
   `admin-web/android/app/google-services.json`  
   (see `google-services.json.example`).
4. Project settings → **Service accounts** → Generate new private key → save JSON as  
   `secrets/firebase-adminsdk.json` (gitignored).

### Enable on the API

```bash
# from repo root / server process env
export APP_FCM_ENABLED=true
export APP_FCM_CREDENTIALS=/absolute/path/to/pacifc_aqua/secrets/firebase-adminsdk.json
```

Restart Spring Boot. Logs should show `FCM initialized`.

### Rebuild & install the field APK

```bash
cd admin-web
npm run android:sync
# then assembleDebug / Android Studio Run
```

On the phone: open the app → allow **Notifications** when prompted → stay logged in as the helper.  
Assign a new order to that helper from Admin → phone should get a system notification even if the app is in the background.

Without `google-services.json` / FCM credentials, the APK still builds; push simply will not fire (STOMP/toast still works when the app is open).

### Prod (Oracle) field APK

```bash
cd admin-web
npm run android:sync:prod   # VITE_API_BASE → http://130.210.16.168
# then assembleDebug / Android Studio Run
```

On the Oracle VM, FCM needs:

- `/var/www/pacificaqua/secrets/firebase-adminsdk.json`
- `.env`: `APP_FCM_ENABLED=true` and `APP_FCM_CREDENTIALS=/app/secrets/firebase-adminsdk.json`
- API rebuilt: `sudo docker compose -f docker-compose.prod.yml up -d --build api`

Check: `sudo docker logs pacific-aqua-api 2>&1 | grep FCM` → should show `FCM initialized`.
