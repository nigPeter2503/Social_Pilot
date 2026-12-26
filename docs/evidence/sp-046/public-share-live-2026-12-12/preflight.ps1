$ErrorActionPreference='Stop';$d=$PSScriptRoot
$adb='C:/Users/ASUS/AppData/Local/Android/Sdk/platform-tools/adb.exe'
if(((& $adb -s emulator-5592 emu avd name)-join '') -notmatch '^SP045_Live'){throw 'Wrong clone STOP'}
if(((& $adb -s emulator-5592 shell getprop sys.boot_completed)-join '').Trim() -ne '1'){throw 'Boot pending; no request'}
if(((Get-Content "$d/boot.txt","$d/boot.err" -Raw)-join '') -match 'Proxy will be ignored'){throw 'Boot proxy ignored STOP'}
$proxy=((& $adb -s emulator-5592 shell settings get global http_proxy)-join '').Trim()
if($proxy -ne '10.0.2.2:18888'){throw 'Proxy mismatch STOP'}
& $adb -s emulator-5592 shell cmd connectivity airplane-mode disable
& $adb -s emulator-5592 shell svc wifi enable
$deadline=[DateTime]::UtcNow.AddSeconds(40)
do{
 $routes=(& $adb -s emulator-5592 shell ip -4 route show table all)-join "`n"
 $active=((& $adb -s emulator-5592 shell dumpsys connectivity)|Select-String 'Active default network:')-join ''
 if($routes -match 'default via 10.0.2.2 dev wlan0' -and $active -match 'Active default network: \d+'){break}
 Start-Sleep -Seconds 2
}while([DateTime]::UtcNow -lt $deadline)
if($routes -notmatch 'default via 10.0.2.2 dev wlan0' -or $active -notmatch 'Active default network: \d+'){throw 'Route unavailable STOP'}
@{boot='READY';avd='SP045_Live';proxy=$proxy;policyRoute='default via 10.0.2.2 dev wlan0';activeNetwork=$active.Trim();bootProxyIgnored=$false;priorUsedGet=8;newUsedGet=0;graphArm=(Get-Content "$d/arm.json" -Raw)}|ConvertTo-Json|Set-Content "$d/boot-ready.json"
$hashes=@()
foreach($pkg in @('com.socialpilot.app.manualqa','com.socialpilot.app.manualqa.test')){
 $location=(& $adb -s emulator-5592 shell pm path $pkg)-join '';if($location -notmatch '^package:(/[^\r\n]+)'){throw 'Package missing STOP'}
 $sum=(& $adb -s emulator-5592 shell sha256sum $Matches[1].Trim())-join '';$hash=($sum -split '\s+')[0]
 $expected=if($pkg.EndsWith('.test')){'eb56d50ef671e13a80120416b24d4928b497ce617940f7ced1bb8cac9a65149f'}else{'ae89aad6a47471f9246a35e12cd249575aec54fdaa7ff2763490021ea26d5ed7'}
 if($hash -cne $expected){throw 'Installed baseline mismatch STOP'}
 $hashes+=@{package=$pkg;sha256=$hash}
}
$hashes|ConvertTo-Json|Set-Content "$d/installed-baseline.json"
& $adb -s emulator-5592 install -r D:/CNTT/mobile/SP045-Live-AVD/sp046-public-share-manualqa-test.apk
if($LASTEXITCODE){throw 'Test APK install failed STOP'}
$null=& "$d/local.ps1" -Phase postPrepare -Name current-grants
$fresh=Get-Content "$d/current-grants.json" -Raw|ConvertFrom-Json
$baseline=Get-Content "$d/baseline-grants.json" -Raw|ConvertFrom-Json
foreach($key in @('currentGrants','channelsAfter','rootCountsAfter')){
 if(($fresh.$key|ConvertTo-Json -Depth 20 -Compress) -cne ($baseline.$key|ConvertTo-Json -Depth 20 -Compress)){throw "Grant/inventory mismatch $key STOP"}
}
& "$d/local046.ps1" -Phase PREFLIGHT -Name preflight
New-Item "$d/private" -ItemType Directory -Force > $null
& $adb -s emulator-5592 exec-out run-as com.socialpilot.app.manualqa tar -cf - databases > "$d/private/db-before.tar"
if($LASTEXITCODE){throw 'DB archive failed STOP'}
node "$d/baseline-compare.cjs"
if($LASTEXITCODE){throw 'Baseline comparison failed STOP'}
