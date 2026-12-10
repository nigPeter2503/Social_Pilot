param([ValidateSet(23,36)][int]$Api)
$ErrorActionPreference='Stop'
$work='D:\CNTT\mobile\tmp\sp045-post-verification'
$adb='C:\Users\ASUS\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$emulator='C:\Users\ASUS\AppData\Local\Android\Sdk\emulator\emulator.exe'
$env:ANDROID_AVD_HOME='D:\CNTT\mobile\.reviews\sp041-devices'
$env:TEMP="$work\avd-temp"
$env:TMP=$env:TEMP
New-Item -ItemType Directory -Force $env:TEMP | Out-Null
$port=if($Api -eq 23){5590}else{5582}
$serial="emulator-$port"
$ram=if($Api -eq 23){1536}else{2048}
$already=(& $adb devices)-join "`n"
if($already -match $serial){throw 'QA serial already occupied; do not replace another session'}
if(Get-NetTCPConnection -LocalPort 18898 -State Listen -ErrorAction SilentlyContinue){throw 'QA dead proxy port is listening'}
$arguments=@('-avd',"sp041-$Api",'-port',"$port",'-read-only','-no-snapshot','-no-window','-no-audio',
    '-gpu','swiftshader_indirect','-memory',"$ram",'-http-proxy','http://127.0.0.1:18898')
if($Api -eq 36){$arguments+=@('-feature','-Vulkan')}
$process=Start-Process -FilePath $emulator -ArgumentList $arguments -WindowStyle Hidden -PassThru -RedirectStandardOutput "$work/qa$Api.log" -RedirectStandardError "$work/qa$Api.err"
try {
    $deadline=(Get-Date).AddSeconds(180)
    do {
        Start-Sleep -Seconds 3
        $boot=((& $adb -s $serial shell getprop sys.boot_completed 2>$null)-join '').Trim()
        if($boot -eq '1'){break}
    } while((Get-Date) -lt $deadline)
    if($boot -ne '1'){throw 'QA emulator did not boot'}
    $actual=((& $adb -s $serial shell getprop ro.build.version.sdk)-join '').Trim()
    if($actual -ne "$Api"){throw 'Unexpected QA API'}
    & $adb -s $serial install -r "$work/app.apk" | Out-Null
    if($LASTEXITCODE){throw 'app install failed'}
    & $adb -s $serial install -r "$work/normal-test.apk" | Out-Null
    if($LASTEXITCODE){throw 'test install failed'}
    & $adb -s $serial shell am instrument -w -r -e class com.socialpilot.app.data.repository.metrics.PublishedPostMetricBindingDeviceTest,com.socialpilot.app.data.repository.metrics.PostVerificationDeviceTest com.socialpilot.app.test/androidx.test.runner.AndroidJUnitRunner *> "$work/focus-api$Api.txt"
    $focus=Get-Content "$work/focus-api$Api.txt" -Raw
    if($focus -notmatch 'OK \(35 tests\)' -or $focus -match 'FAILURES!!!|Process crashed|INSTRUMENTATION_FAILED'){throw 'POST focus failed'}
    & "$work/run-device.ps1" -Serial $serial
    & "$work/run-isolation.ps1" -Serial $serial
    "PASS API$Api focus35 + production100 invocations; FAKE/0 Meta"
} finally {
    & $adb -s $serial emu kill | Out-Null
    $process.WaitForExit(15000) | Out-Null
}
