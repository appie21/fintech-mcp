# Downloads cloudflared (official GitHub release), opens a temporary quick tunnel to the MCP server,
# then restarts the backend with MCP_PUBLIC_URL so connector mode works. stop.ps1 closes everything.
. "$PSScriptRoot\common.ps1"
$tools = Join-Path $Root 'tools'; New-Item -ItemType Directory -Force -Path $tools | Out-Null
$cf = Join-Path $tools 'cloudflared.exe'
if (-not (Test-Path $cf)) {
  Invoke-WebRequest 'https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-windows-amd64.exe' -OutFile $cf
}
& $cf --version *> "$Logs\tunnel.version.log"
Remove-Item "$Logs\tunnel.err.log" -ErrorAction SilentlyContinue
$t = Start-Process $cf -ArgumentList 'tunnel', '--no-autoupdate', '--url', 'http://127.0.0.1:3001' `
  -RedirectStandardOutput "$Logs\tunnel.out.log" -RedirectStandardError "$Logs\tunnel.err.log" -WindowStyle Hidden -PassThru
Save-Pid 'tunnel' $t.Id
$url = $null
for ($i = 0; $i -lt 40 -and -not $url; $i++) {
  Start-Sleep -Seconds 1
  $m = Select-String -Path "$Logs\tunnel.err.log" -Pattern 'https://[a-z0-9-]+\.trycloudflare\.com' -ErrorAction SilentlyContinue | Select-Object -First 1
  if ($m) { $url = $m.Matches[0].Value }
}
if (-not $url) { "ERROR: no tunnel URL"; exit 1 }
Save-Secret 'MCP_PUBLIC_URL' "$url/mcp"
Start-Sleep -Seconds 8
# Restart only the backend with the public URL.
$pids = Get-Content "$Logs\pids.txt"
$beLine = $pids | Where-Object { $_ -like 'backend=*' }
if ($beLine) { Stop-Process -Id ($beLine -split '=')[1] -Force -ErrorAction SilentlyContinue; Set-Content "$Logs\pids.txt" ($pids | Where-Object { $_ -notlike 'backend=*' }) }
$env:ANTHROPIC_API_KEY = Get-ApiKey
$be = Start-Process "$env:JAVA_HOME\bin\java.exe" -ArgumentList '-jar', "`"$Root\backend\build\libs\fintech-backend.jar`"" `
  -RedirectStandardOutput "$Logs\backend.out.log" -RedirectStandardError "$Logs\backend.err.log" -WindowStyle Hidden -PassThru
Save-Pid 'backend' $be.Id
Start-Sleep -Seconds 6
# Prove the token is enforced: no token -> 401
& { try { Invoke-WebRequest "$url/mcp" -Method Post -Body '{}' -ContentType 'application/json' -TimeoutSec 15 | Out-Null; "no-token check: NOT rejected" } catch { "no-token check: $($_.Exception.Response.StatusCode.value__)" } } *> "$Logs\tunnel.check.log"
"DONE tunnel $url"
