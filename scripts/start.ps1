# Starts the HTTP MCP server (port 3001, token-protected) and the agent backend (port 8080).
. "$PSScriptRoot\common.ps1"
& "$PSScriptRoot\stop.ps1" | Out-Null
if (-not $env:MCP_TOKEN) { Save-Secret 'MCP_TOKEN' ([guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')) }
$key = Get-ApiKey
if (-not $key) { "ANTHROPIC_API_KEY NOT SET" | Set-Content (Join-Path $Logs 'start.log'); "ERROR: ANTHROPIC_API_KEY not set"; exit 1 }
$env:ANTHROPIC_API_KEY = $key
$java = "$env:JAVA_HOME\bin\java.exe"
$mcp = Start-Process $java -ArgumentList '-jar', "`"$Root\mcp-server\build\libs\fintech-mcp.jar`"", '--http', '3001' `
  -RedirectStandardOutput "$Logs\mcp.out.log" -RedirectStandardError "$Logs\mcp.err.log" -WindowStyle Hidden -PassThru
Save-Pid 'mcp' $mcp.Id
Start-Sleep -Seconds 4
$be = Start-Process $java -ArgumentList '-jar', "`"$Root\backend\build\libs\fintech-backend.jar`"" `
  -RedirectStandardOutput "$Logs\backend.out.log" -RedirectStandardError "$Logs\backend.err.log" -WindowStyle Hidden -PassThru
Save-Pid 'backend' $be.Id
Start-Sleep -Seconds 6
try { $h = Invoke-RestMethod http://127.0.0.1:8080/health -TimeoutSec 10; "health: $($h | ConvertTo-Json -Compress)" } catch { "health failed: $_" }
"DONE start (mcp pid $($mcp.Id), backend pid $($be.Id))"
