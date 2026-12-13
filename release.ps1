# Builds TabletMonitor.apk, signed with the release key. keytool and apksigner ask for the password: it is not stored.
$ErrorActionPreference = 'Stop'
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr" }
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
$tools = (Get-ChildItem "$sdk\build-tools" | Sort-Object { [version]$_.Name } | Select-Object -Last 1).FullName
$key = "$HOME\.android\tabletmonitor-release.jks"

if (-not (Test-Path $key)) {
    'No release key yet: choose a password (6 characters or more) and keep it somewhere safe.'
    New-Item -ItemType Directory -Force (Split-Path $key) | Out-Null
    & "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -keystore $key -alias tabletmonitor -keyalg RSA -keysize 4096 -validity 10000 -dname 'CN=GuZe96'
    if ($LASTEXITCODE -ne 0) { throw "keytool: error $LASTEXITCODE" }
}

& "$PSScriptRoot\gradlew.bat" -p $PSScriptRoot testDebugUnitTest assembleRelease -q
if ($LASTEXITCODE -ne 0) { throw "gradle: error $LASTEXITCODE" }
& "$tools\apksigner.bat" sign --ks $key --ks-key-alias tabletmonitor --out "$PSScriptRoot\TabletMonitor.apk" "$PSScriptRoot\app\build\outputs\apk\release\app-release-unsigned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner: error $LASTEXITCODE" }
"Ready: $PSScriptRoot\TabletMonitor.apk"
