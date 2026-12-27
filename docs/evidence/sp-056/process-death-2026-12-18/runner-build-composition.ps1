$ErrorActionPreference='Continue'
$env:JAVA_HOME='D:\CNTT\mobile\.reviews\pr70-tools\jdk-21.0.13+9'
$env:ANDROID_HOME='C:\Users\ASUS\AppData\Local\Android\Sdk'
Push-Location (Join-Path $PSScriptRoot 'composition/android')
try { & .\gradlew.bat --offline --no-daemon --max-workers=2 '-PsocialpilotQaSuffix=.qa.composition' :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest *> (Join-Path $PSScriptRoot 'composition-build.log'); $code=$LASTEXITCODE; Get-Content (Join-Path $PSScriptRoot 'composition-build.log') -Tail 25; exit $code } finally { Pop-Location }
