param([string]$Phase,[string]$Name,[string]$Class='MetricLiveInstrumentedTest',[string[]]$Extra=@())
$ErrorActionPreference='Stop'
$adb='C:/Users/ASUS/AppData/Local/Android/Sdk/platform-tools/adb.exe';$pkg='com.socialpilot.app.manualqa'
& $adb -s emulator-5592 shell am force-stop $pkg
& $adb -s emulator-5592 shell am force-stop "$pkg.test"
& $adb -s emulator-5592 shell run-as $pkg rm -f files/sp045-live-report.json files/sp045-prepare-report.json
$argsList=@('-s','emulator-5592','shell','am','instrument','-w','-r','-e','class',"com.socialpilot.app.core.$Class",'-e','sp045Live','true','-e','metricPhase',$Phase)+$Extra+@("$pkg.test/com.socialpilot.app.core.MetricLiveRunner")
& $adb @argsList | Set-Content "$PSScriptRoot/$Name-instrumentation.txt"
$log=Get-Content "$PSScriptRoot/$Name-instrumentation.txt" -Raw
if($log -notmatch 'OK \(1 test\)' -or $log -match 'FAILURES!!!|Process crashed|INSTRUMENTATION_FAILED'){throw 'Instrumentation failed'}
$file=if($Class -eq 'MetricPreparationInstrumentedTest'){'sp045-prepare-report.json'}else{'sp045-live-report.json'}
$raw=(& $adb -s emulator-5592 shell run-as $pkg cat "files/$file")-join ''
if($LASTEXITCODE -ne 0){throw 'Missing fresh report'}
[IO.File]::WriteAllText("$PSScriptRoot/$Name.json",$raw+"`n")
& $adb -s emulator-5592 shell am force-stop $pkg
$raw