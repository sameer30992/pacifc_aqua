$ErrorActionPreference = "Stop"

# Reset local SUPERADMIN password to demo123
$gen = @'
import os, bcrypt
print(bcrypt.hashpw(os.environ["NEW_PASS"].encode(), bcrypt.gensalt(rounds=12)).decode())
'@
$genPath = Join-Path $env:TEMP "pa_bcrypt_gen.py"
Set-Content -Path $genPath -Value $gen -Encoding utf8
$hash = docker run --rm -e NEW_PASS=demo123 -v "${genPath}:/gen.py:ro" python:3.12-slim bash -c "pip -q install bcrypt >/dev/null && python /gen.py"
if (-not $hash) { throw "Failed to generate bcrypt hash" }
Write-Host "Resetting 9999999999 password..."
cmd /c "docker exec pacific-aqua-mysql-local mysql -upacific -ppacific pacific_aqua -e `"UPDATE users SET password_hash='$hash' WHERE phone='9999999999';`" 2>nul"

$apk = Resolve-Path "admin-web\android\app\build\outputs\apk\debug\app-debug.apk"
Write-Host "APK: $apk ($((Get-Item $apk).Length) bytes)"

$loginBody = @{
  phoneOrEmail = "9999999999"
  password     = "demo123"
  appMode      = "ADMIN"
  returnTokens = $true
} | ConvertTo-Json

$login = Invoke-RestMethod -Uri "http://127.0.0.1:8080/auth/login" -Method POST -ContentType "application/json" -Headers @{
  "X-Requested-With" = "XMLHttpRequest"
} -Body $loginBody

if (-not $login.accessToken) { throw "Login failed" }
Write-Host "Logged in as $($login.user.name) ($($login.user.role))"

$tmpJson = [IO.Path]::GetTempFileName()
try {
  $args = @(
    "-sS", "-X", "POST", "http://127.0.0.1:8080/admin/app-releases",
    "-H", "Authorization: Bearer $($login.accessToken)",
    "-H", "X-Requested-With: XMLHttpRequest",
    "-F", "versionCode=99",
    "-F", "versionName=local-dummy-test",
    "-F", "forceUpdate=false",
    "-F", "releaseNotes=Local dummy APK for QR/download testing",
    "-F", "apk=@$($apk.Path);type=application/vnd.android.package-archive",
    "-o", $tmpJson, "-w", "%{http_code}"
  )
  $code = & curl.exe @args
  Write-Host "Publish HTTP $code"
  Get-Content $tmpJson -Raw
  if ($code -ne "200" -and $code -ne "201") { throw "Publish failed" }
} finally {
  Remove-Item $tmpJson -ErrorAction SilentlyContinue
}

Write-Host "`nPublic check:"
curl.exe -sS "http://127.0.0.1:8080/app/updates/android"
Write-Host ""
Write-Host "Install page: http://127.0.0.1:5173/get-field-app"
Write-Host "Admin Field app: http://127.0.0.1:5173/admin/field-app"
