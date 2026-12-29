# Makes the key that signs the TV app, and android/keystore.properties. The password is asked for and never shown.
# Usage: .\android\new-key.ps1 [-Replace] [-Folder D:\keys]
param([switch]$Replace, [string]$Folder = "D:\keys")
$ErrorActionPreference = "Stop"
$key = Join-Path $Folder "airtime-release.jks"
$new = Join-Path $Folder "airtime-release-new.jks"
if ((Test-Path $key) -and -not $Replace) { throw "There is a key already: $key. Use -Replace to delete it and make a new one." }
if (Test-Path $new) { throw "An unfinished key is in the way. Look at it, then delete it: $new" }
New-Item -ItemType Directory -Force $Folder | Out-Null

function Read-Password([string]$ask) { (New-Object Net.NetworkCredential("", (Read-Host $ask -AsSecureString))).Password }
Write-Host ""
Write-Host "A new signing key for Airtime. Choose a password of 8 or more letters, digits and signs."
Write-Host "The password stays hidden while you type."
while ($true) {
    $password = Read-Password "New password"
    if ($password -cnotmatch '^[\x21-\x7e]{8,}$') { Write-Host "Use 8 or more plain letters, digits and signs, without spaces."; continue }
    if ($password -ceq (Read-Password "The same password again")) { break }
    Write-Host "The two are not the same. Try again."
}

$env:AIRTIME_NEW_PASSWORD = $password
try {
    $ErrorActionPreference = "Continue" # keytool writes its messages to the error stream.
    & keytool -genkeypair -keystore $new -storetype PKCS12 -alias airtime -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Airtime" -storepass:env AIRTIME_NEW_PASSWORD
    if ($LASTEXITCODE -ne 0) { throw "The key could not be made. Nothing was changed." }
    & keytool -list -keystore $new -alias airtime -storepass:env AIRTIME_NEW_PASSWORD | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "The new key could not be opened. Nothing was changed." }
} finally { Remove-Item Env:AIRTIME_NEW_PASSWORD; $ErrorActionPreference = "Stop" }

if (Test-Path $key) { Remove-Item $key }
Move-Item $new $key
$escaped = $password.Replace("\", "\\")
$lines = "storeFile=$($key.Replace('\', '/'))", "storePassword=$escaped", "keyAlias=airtime", "keyPassword=$escaped"
[IO.File]::WriteAllLines((Join-Path $PSScriptRoot "keystore.properties"), $lines)
Write-Host ""
Write-Host "KEY READY: $key"
Write-Host "Keep a copy of this file and its password in a safe place."
