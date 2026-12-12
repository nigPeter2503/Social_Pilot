param([ValidateSet(23,36)][int]$Api=36)
$ErrorActionPreference='Stop';$d=$PSScriptRoot
$adb='C:/Users/ASUS/AppData/Local/Android/Sdk/platform-tools/adb.exe'
$avdRoot='D:/CNTT/mobile/tmp/sp045-prereview-20261211/avds'
$expectedName="SP045_Review$Api";$expectedPath="$avdRoot/$expectedName.avd"
if([IO.Path]::GetFullPath($expectedPath) -notlike 'D:\CNTT\mobile\tmp\sp045-prereview-20261211\avds\*'){throw 'QA AVD outside named directory'}
if([IO.File]::ReadAllText("$avdRoot/$expectedName.ini") -notmatch [regex]::Escape("path=$expectedPath")){throw 'QA AVD mapping mismatch'}
if(((& $adb devices)-join '') -match 'emulator-'){throw 'Unexpected running emulator'}
if(!(Test-Path "$d/qa-deny.pid")){
 if(@(Get-NetTCPConnection -State Listen -LocalPort 18890 -ErrorAction SilentlyContinue).Count){throw 'Unexpected proxy listener'}
 $listener=Start-Process (Get-Command node).Source -ArgumentList "$d/qa-deny.cjs" -WindowStyle Hidden -PassThru -RedirectStandardOutput "$d/qa-deny.out" -RedirectStandardError "$d/qa-deny.err"
 $listener.Id|Set-Content "$d/qa-deny.pid"
 Start-Sleep -Milliseconds 500
}
$proxy=@(Get-NetTCPConnection -State Listen -LocalPort 18890 -ErrorAction SilentlyContinue)
if($proxy.Count -ne 1 -or $proxy[0].OwningProcess -ne [int](Get-Content "$d/qa-deny.pid" -Raw)){throw 'Deny proxy identity mismatch'}
$original=Get-Item C:/Users/ASUS/.android/avd/Pixel_9.avd/userdata-qemu.img.qcow2
$live=Get-Item D:/CNTT/mobile/SP045-Live-AVD/SP045_Live.avd/userdata-qemu.img.qcow2
if(!(Test-Path "$d/avd-before.json")){@{original=@{length=$original.Length;mtime=$original.LastWriteTimeUtc.ToString('o')};live=@{length=$live.Length;mtime=$live.LastWriteTimeUtc.ToString('o')}}|ConvertTo-Json -Depth 5|Set-Content "$d/avd-before.json" -Encoding utf8}
$env:ANDROID_AVD_HOME=$avdRoot
$port=if($Api -eq 36){5582}else{5580}
$process=Start-Process C:/Users/ASUS/AppData/Local/Android/Sdk/emulator/emulator.exe -ArgumentList @('-avd',$expectedName,'-port',"$port",'-no-snapshot-load','-no-snapshot-save','-no-boot-anim','-no-window','-no-audio','-gpu','swiftshader_indirect','-http-proxy','http://127.0.0.1:18890') -WindowStyle Hidden -PassThru -RedirectStandardOutput "$d/api$Api-boot.out" -RedirectStandardError "$d/api$Api-boot.err"
@{api=$Api;pid=$process.Id;avd=$expectedName;path=$expectedPath;serial="emulator-$port";liveCloneBooted=$false;originalAvdBooted=$false;denyProxyBeforeBoot=$true;newMetaGet=0}|ConvertTo-Json|Set-Content "$d/api$Api-boot.json" -Encoding utf8
Get-Content "$d/api$Api-boot.json"
