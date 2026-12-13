param(
  [string]$ApkPath = "admin-web\android\app\build\outputs\apk\debug\app-debug.apk",
  [string]$Base = "http://130.210.16.168",
  [string]$Phone = "7803055280",
  [string]$Pass = "TempPass123!",
  [int]$VersionCode = 7,
  [string]$VersionName = "1.3.2-prod",
  [string]$Notes = "Fix session logout — refresh token on /auth/me"
)

$ErrorActionPreference = "Stop"
$fullApk = Resolve-Path $ApkPath
Write-Host "APK: $fullApk ($((Get-Item $fullApk).Length) bytes)"

$loginBody = @{
  phoneOrEmail = $Phone
  password     = $Pass
  appMode      = "ADMIN"
  returnTokens = $true
} | ConvertTo-Json

$login = Invoke-RestMethod -Uri "$Base/auth/login" -Method POST -ContentType "application/json" -Headers @{
  "X-Requested-With" = "XMLHttpRequest"
} -Body $loginBody

if (-not $login.accessToken) { throw "Login failed — no accessToken" }
Write-Host "Logged in as $($login.user.name) ($($login.user.role))"

$tmpJson = [IO.Path]::GetTempFileName()
try {
  $args = @(
    "-sS", "-X", "POST", "$Base/admin/app-releases",
    "-H", "Authorization: Bearer $($login.accessToken)",
    "-H", "X-Requested-With: XMLHttpRequest",
    "-F", "versionCode=$VersionCode",
    "-F", "versionName=$VersionName",
    "-F", "forceUpdate=false",
    "-F", "releaseNotes=$Notes",
    "-F", "apk=@$($fullApk.Path);type=application/vnd.android.package-archive",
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
curl.exe -sS "$Base/app/updates/android"
Write-Host ""
