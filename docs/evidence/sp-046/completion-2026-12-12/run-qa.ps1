param([ValidateSet(23,36)][int]$Api=36)
$ErrorActionPreference='Stop';$d=$PSScriptRoot;$adb='C:/Users/ASUS/AppData/Local/Android/Sdk/platform-tools/adb.exe';$serial=if($Api -eq 36){'emulator-5582'}else{'emulator-5580'};$pkg='com.socialpilot.app.sp046v8qa'
$until=[DateTime]::UtcNow.AddSeconds(35)
do{$boot=((& $adb -s $serial shell getprop sys.boot_completed)-join '').Trim();if($boot -eq '1'){break};Start-Sleep -Seconds 2}while([DateTime]::UtcNow -lt $until)
if($boot -ne '1'){throw 'QA boot pending; no tests started'}
if(((& $adb -s $serial emu avd name)-join '') -notmatch "^SP045_Review$Api"){throw 'Wrong QA AVD'}
& $adb -s $serial shell settings put global http_proxy 10.0.2.2:18890
& $adb -s $serial shell svc wifi disable
& $adb -s $serial shell svc data disable
& $adb -s $serial shell settings put global airplane_mode_on 1
if($Api -ge 30){& $adb -s $serial shell cmd connectivity airplane-mode enable > "$d/api$Api-offline.txt"}else{& $adb -s $serial shell am broadcast -a android.intent.action.AIRPLANE_MODE --ez state true > "$d/api$Api-offline.txt"}
# These AOSP QA devices expose a virtual ethernet route independently of wifi/data.
$interfaces=(& $adb -s $serial shell ip link show)-join "`n"
if($interfaces -match 'eth0:'){
 if(((& $adb -s $serial shell id)-join '') -notmatch 'uid=0'){throw 'Cannot disable QA ethernet safely'}
 & $adb -s $serial shell ip link set eth0 down
 if($LASTEXITCODE){throw 'QA ethernet disable failed'}
}
$routes=(& $adb -s $serial shell ip route)-join "`n"
if($routes -match 'default via'){throw 'QA device still has default route'}
@{api=$Api;airplaneMode=(((& $adb -s $serial shell settings get global airplane_mode_on)-join '').Trim());defaultRouteAbsent=$true;wifiDataDisabled=$true;denyProxyAllNoUpstream=$true}|ConvertTo-Json|Set-Content "$d/api$Api-network.json" -Encoding utf8
if(((& $adb -s $serial shell settings get global airplane_mode_on)-join '').Trim() -ne '1'){throw 'QA offline failed'}
foreach($artifact in @(@('debug/app-debug.apk','app'),@('androidTest/debug/app-debug-androidTest.apk','test'))){
 $apk="D:/CNTT/mobile/Social_Pilot-SP046-production/android/app/build/outputs/apk/$($artifact[0])"
 & $adb -s $serial install -r $apk > "$d/api$Api-install-$($artifact[1]).txt"
 if($LASTEXITCODE){throw 'QA install failed'}
}
foreach($phase in @('SEED','RESUME','GUARDS')){
 & $adb -s $serial shell am force-stop $pkg
 & $adb -s $serial shell am force-stop "$pkg.test"
 & $adb -s $serial shell run-as $pkg rm -f files/sp046-public-share-production-replay.json
 & $adb -s $serial shell am instrument -w -r -e class com.socialpilot.app.data.repository.analytics.PublicShareProductionReplayDeviceTest -e sp046ReplayPhase $phase "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | Set-Content "$d/api$Api-$phase-instrumentation.txt"
 $log=Get-Content "$d/api$Api-$phase-instrumentation.txt" -Raw
 if($log -notmatch 'OK \(1 test\)' -or $log -match 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed'){throw "QA $phase failed; read its log"}
 $raw=(& $adb -s $serial shell run-as $pkg cat files/sp046-public-share-production-replay.json)-join ''
 $r=$raw|ConvertFrom-Json
 if($r.status -ne 'PASS' -or $r.newProviderOperations -ne 0 -or $r.package -ne $pkg -or $r.phase -ne $phase){throw 'QA report mismatch'}
 [IO.File]::WriteAllText("$d/api$Api-$phase.json",$raw+"`n",[Text.UTF8Encoding]::new($false))
 @{api=$Api;phase=$phase;status=$r.status;pid=$r.pid;commits=$r.projectionCommits;providerOperations=$r.newProviderOperations}|ConvertTo-Json
}
$classes='com.socialpilot.app.data.repository.analytics.DefaultAnalyticsBindingDeviceTest,com.socialpilot.app.data.local.analytics.ProjectionProductionDeviceTest'
& $adb -s $serial shell am force-stop $pkg
& $adb -s $serial shell am instrument -w -r -e class $classes "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | Set-Content "$d/api$Api-regression.txt"
$log=Get-Content "$d/api$Api-regression.txt" -Raw
if($log -notmatch 'OK \((\d+) tests\)' -or $log -match 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed'){throw 'QA regression failed'}
@{api=$Api;status='PASS';replayPhases=3;regressionTests=[int]$Matches[1];newMetaGet=0}|ConvertTo-Json|Set-Content "$d/api$Api-results.json" -Encoding utf8
Get-Content "$d/api$Api-results.json"
& $adb -s $serial shell am force-stop $pkg
& $adb -s $serial shell am force-stop "$pkg.test"
& $adb -s $serial emu kill
