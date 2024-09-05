param([ValidateSet('evidence','target')][string]$Capture='evidence')
$ErrorActionPreference='Stop'
$run=[guid]::NewGuid().ToString('N')
$env:JAVA_TOOL_OPTIONS="-Dnotice.probe=true -Dnotice.testId=$run"
$env:NOTICE_DEMO_PASSWORD=[guid]::NewGuid().ToString('N')
$id=[guid]::NewGuid().ToString()
foreach($round in 1,2){
 $start=Get-Date
 $log="evidence\$run-$round.log"
 $psi=New-Object System.Diagnostics.ProcessStartInfo
 $psi.FileName=$env:ComSpec
 $psi.Arguments="/d /c run.bat > $log 2>&1"
 $psi.WorkingDirectory=$pwd.Path
 $psi.UseShellExecute=$false
 $psi.CreateNoWindow=$true
 $proc=[Diagnostics.Process]::Start($psi)
 $signal=$null
 try {
  for($i=0;$i -lt 180;$i++){
   if($proc.HasExited){Get-Content $log -Tail 20; throw 'Launcher exited'}
   $signal=Get-ChildItem .runtime -Filter "probe-$run-*" | Where-Object {$_.LastWriteTime -gt $start -and $_.Name -match '^probe-[a-f0-9]+-\d+$' -and $_.Length} | Select-Object -First 1
   if($signal){break}
   Start-Sleep -Milliseconds 500
  }
  if(!$signal){throw 'Startup timeout'}
  $url="http://127.0.0.1:$(Get-Content $signal.FullName)"
  function Send-Notice($uuid,$fault){
    Invoke-RestMethod "$url/api/events" -Method Post -ContentType application/json -Headers @{'X-Lab'='local'} -Body (@{id=$uuid;item='Parcel 42';template='READY';fault=$fault}|ConvertTo-Json)
  }
  $config=Invoke-RestMethod "$url/.well-known/openid-configuration"
  if($config.issuer -ne $url){throw 'OIDC issuer'}
  try{Invoke-RestMethod "$url/export" -Headers @{Accept='application/json'};throw 'expected unauthorized'}catch{if([int]$_.Exception.Response.StatusCode -ne 401){throw}}
  if($round -eq 1){
   Send-Notice $id NONE|Out-Null
   Send-Notice ([guid]::NewGuid().ToString()) ONCE|Out-Null
   Send-Notice ([guid]::NewGuid().ToString()) ALWAYS|Out-Null
   try{Send-Notice $id BAD;throw 'malformed payload accepted'}catch{if([int]$_.Exception.Response.StatusCode -ne 400){throw}}
  }
  if((Send-Notice $id NONE).created){throw 'Duplicate accepted'}
  for($i=0;$i -lt 60;$i++){
   $d=(Invoke-RestMethod "$url/api/state").delivery
   if(@($d.entries|Where-Object status -eq 'DEAD').Count -eq 2){break}
   Start-Sleep -Milliseconds 500
  }
  if($d.entries.Count -ne 6 -or $d.attempts.Count -ne 12 -or @($d.entries|Where-Object status -eq 'DELIVERED').Count -ne 4){throw 'unexpected routing'}
  & "$env:JAVA_HOME/bin/java.exe" LoginCheck.java $url
  if($LASTEXITCODE){throw 'OIDC failed'}
  Write-Output "Round $round 4 receipts 2 dead letters 12 attempts"
  if($round -eq 2){
   foreach($mode in 'light','dark'){
    $edge='C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
    $argsList="--headless --disable-gpu --disable-background-networking --no-first-run --user-data-dir=""$pwd\.runtime\$run-$mode"" --window-size=1400,950 --virtual-time-budget=3000 --screenshot=""$pwd\$Capture\$mode.png"" $url/#$mode"
    $browser=Start-Process -FilePath $edge -WindowStyle Hidden -ArgumentList $argsList -PassThru
    if(!$browser.WaitForExit(30000) -or !(Test-Path "$Capture/$mode.png")){throw 'Capture failed'}
   }
  }
 } finally {
  if($signal){New-Item -ItemType File ($signal.FullName+'.stop') | Out-Null}
  if(!$proc.WaitForExit(30000)){throw 'Shutdown timeout'}
  Write-Output "Launcher exit $($proc.ExitCode) in $(((Get-Date)-$start).TotalSeconds)s $log"
  if($proc.ExitCode -ne 0){throw 'Launcher failed'}
 }
}
