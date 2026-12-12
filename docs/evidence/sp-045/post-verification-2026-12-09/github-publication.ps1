param([ValidateSet('read','body','ci')][string]$Mode='read')
$ErrorActionPreference='Stop'
$workspace='D:\CNTT\mobile'
$rows=@(
    @{number=119;repo="$workspace/Social_Pilot-SP045-production";body='docs/sp-045-post-verification-pr-body.md'},
    @{number=127;repo="$workspace/Social_Pilot-SP046-production";body='docs/sp-046-p2-pr-body.md'}
)
$rows=@($rows | Where-Object number -eq 119)
$lines="protocol=https`nhost=github.com`n`n"|git -C $rows[0].repo credential fill
$credential=@{}
foreach($line in $lines){if($line -match '^([^=]+)=(.*)$'){$credential[$Matches[1]]=$Matches[2]}}
if(!$credential.password){throw 'No GitHub credential'}
$headers=@{Authorization="Bearer $($credential.password)";Accept='application/vnd.github+json';'X-GitHub-Api-Version'='2022-11-28'}
$base='https://api.github.com/repos/nigPeter2503/Social_Pilot'
$main=Invoke-RestMethod "$base/git/ref/heads/main" -Headers $headers
$results=@{observedAt=[DateTimeOffset]::UtcNow.ToString('o');main=$main.object.sha;pulls=@()}
foreach($row in $rows){
    $head=((& git -C $row.repo rev-parse HEAD)-join '').Trim()
    $pr=Invoke-RestMethod "$base/pulls/$($row.number)" -Headers $headers
    if($pr.state -ne 'open'){throw "PR $($row.number) is not open"}
    if($Mode -ne 'read' -and $pr.head.sha -ne $head){throw "PR $($row.number) head differs from local; refusing stale body/CI"}
    if($Mode -eq 'body'){
        $draft=[IO.File]::ReadAllText((Join-Path $row.repo $row.body))
        $evidenceDoc=if($row.number -eq 119){'docs/sp-045-post-verification-2026-12-09.md'}else{'docs/sp-046-p2-continuation-2026-12-08.md'}
        $verification=if($row.number -eq 119){'docs/sp-045-current-verification.json'}else{'docs/sp-046-current-verification.json'}
        $blob="https://github.com/nigPeter2503/Social_Pilot/blob/$head"
        $ciStatement='CI phải đọc theo publication head trên.'
        $receipt=Get-Content "$PSScriptRoot/publication-ci.json" -Raw | ConvertFrom-Json
        $verified=$receipt.pulls | Where-Object { $_.number -eq $row.number -and $_.head -eq $head }
        if($verified -and $verified.checks.Count -eq 4 -and @($verified.checks | Where-Object {$_.status -ne 'completed' -or $_.conclusion -ne 'success'}).Count -eq 0){
            $ciStatement="CI publication head **4/4 PASS** (2 Android + 2 backend, push và PR events), đọc $($receipt.observedAt)."
        }
        $body="Publication head: $head`n`n$draft`n[Root cause và evidence]($blob/$evidenceDoc) · [Current verification]($blob/$verification).`n`n$ciStatement Review cũ không là approval cho source mới."
        $payload=@{body=$body}|ConvertTo-Json -Compress
        $null=Invoke-RestMethod "$base/pulls/$($row.number)" -Headers $headers -Method Patch -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($payload))
        $pr=Invoke-RestMethod "$base/pulls/$($row.number)" -Headers $headers
        if($pr.body -cne $body -or $pr.head.sha -ne $head){throw 'Body/head readback mismatch'}
    }
    $checks=Invoke-RestMethod "$base/commits/$($pr.head.sha)/check-runs?per_page=100" -Headers $headers
    $item=@{number=$row.number;head=$pr.head.sha;localHead=$head;base=$pr.base.sha;draft=$pr.draft;state=$pr.state;body=$pr.body;checks=@($checks.check_runs|Select-Object name,status,conclusion,html_url)}
    $results.pulls+=$item
    [pscustomobject]@{pr=$row.number;head=$pr.head.sha;checks=$item.checks;bodyReadback=($Mode -eq 'body')}|ConvertTo-Json -Depth 8
}
$results|ConvertTo-Json -Depth 20|Set-Content "$PSScriptRoot/publication-$Mode.json"
"MAIN $($main.object.sha)"
