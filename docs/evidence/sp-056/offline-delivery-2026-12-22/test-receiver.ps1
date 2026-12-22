$ErrorActionPreference='Stop'
$source='D:/CNTT/mobile/tmp/tv4-inbox-send-evidence'
$testRoot=Join-Path 'D:/CNTT/mobile/tmp' ('tv4-receive-test-'+[guid]::NewGuid().ToString('N'))
$null=New-Item -ItemType Directory -Path $testRoot
$repo=Join-Path $testRoot 'recipient'
git clone --quiet --shared --no-checkout $source $repo
if($LASTEXITCODE){throw 'Clone failed'}
$base='17a349ea533aa301da245deed172ea9f0c6cd5c4'
git -C $repo checkout --quiet --detach $base
if($LASTEXITCODE){throw 'Base checkout failed'}
$bundle=Join-Path $testRoot 'work.bundle'
Copy-Item -LiteralPath 'D:/CNTT/mobile/tmp/tv4-source-inputs-7ca07690.bundle' -Destination $bundle
$manifest=Join-Path $testRoot 'manifest.json'
$packet=[ordered]@{schemaVersion=1;baseCommit=$base;targetCommit='7ca07690bc387a8946feab3b12105c4611a27902';importBranch='handoff/tv4-receiver-test';bundle=@{file='work.bundle';sha256=(Get-FileHash $bundle).Hash.ToLowerInvariant()}}
$packet|ConvertTo-Json -Depth 5|Set-Content $manifest -Encoding utf8
$receiver=Join-Path $source 'scripts/Receive-TV4Work.ps1'
$before=@(git -C $repo show-ref) -join "`n"
& $receiver -Manifest $manifest -Repository $repo
if((@(git -C $repo show-ref)-join "`n") -cne $before){throw 'Verify changed refs'}
& $receiver -Manifest $manifest -Repository $repo -Apply
if((git -C $repo rev-parse HEAD) -ne $base){throw 'Import changed current HEAD'}
if(@(git -C $repo status --porcelain).Count){throw 'Import changed worktree'}
$result=@('verify without ref changes','apply exact target','current HEAD unchanged','worktree unchanged')
function Must-Reject([string]$Label,[scriptblock]$Action){
    $rejected=$false
    try { & $Action } catch { $rejected=$true; Write-Output "EXPECTED REJECT $Label : $($_.Exception.Message.Split([Environment]::NewLine)[0])" }
    if(!$rejected){throw "Did not reject: $Label"}
}
Must-Reject 'existing import branch' { & $receiver -Manifest $manifest -Repository $repo -Apply }
$packet.importBranch='handoff/tv4-dirty-test'
$packet|ConvertTo-Json -Depth 5|Set-Content $manifest -Encoding utf8
Set-Content (Join-Path $repo 'recipient-uncommitted.txt') 'preserve this file'
Must-Reject 'dirty worktree' { & $receiver -Manifest $manifest -Repository $repo -Apply }
$packet.bundle.sha256=('0'*64)
$packet|ConvertTo-Json -Depth 5|Set-Content $manifest -Encoding utf8
Must-Reject 'checksum mismatch' { & $receiver -Manifest $manifest -Repository $repo }
$packet.bundle.sha256=(Get-FileHash $bundle).Hash.ToLowerInvariant()
$packet.targetCommit=('0'*40)
$packet|ConvertTo-Json -Depth 5|Set-Content $manifest -Encoding utf8
Must-Reject 'wrong bundle target' { & $receiver -Manifest $manifest -Repository $repo }
$packet.targetCommit='7ca07690bc387a8946feab3b12105c4611a27902'
$packet.baseCommit=('0'*40)
$packet|ConvertTo-Json -Depth 5|Set-Content $manifest -Encoding utf8
Must-Reject 'missing base' { & $receiver -Manifest $manifest -Repository $repo }
$packet.baseCommit=$base
$packet.bundle.file='../work.bundle'
$packet|ConvertTo-Json -Depth 5|Set-Content $manifest -Encoding utf8
Must-Reject 'bundle path outside packet' { & $receiver -Manifest $manifest -Repository $repo }
if((Get-Content (Join-Path $repo 'recipient-uncommitted.txt') -Raw).Trim() -cne 'preserve this file'){throw 'Recipient file changed'}
$summary=[ordered]@{checkedAt=[DateTimeOffset]::Now.ToString('o');testRepository=$repo;positiveChecks=5;negativeCases=6;status='PASS';checks=$result;scope='Local Git receiver only; no GitHub, production build or provider calls'}
$summary|ConvertTo-Json -Depth 5|Set-Content 'D:/CNTT/mobile/tmp/tv4-receiver-validation-20261222.json' -Encoding utf8
Write-Output 'PASS receiver: 5 preservation/import checks and 6 negative cases'
