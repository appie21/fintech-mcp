# Registers the stdio server in Claude Desktop (backs up the config first).
. "$PSScriptRoot\common.ps1"
$cfg = "$env:APPDATA\Claude\claude_desktop_config.json"
New-Item -ItemType Directory -Force -Path (Split-Path $cfg) | Out-Null
if (Test-Path $cfg) { Copy-Item $cfg "$cfg.bak-$(Get-Date -Format yyyyMMddHHmmss)"; $j = Get-Content $cfg -Raw | ConvertFrom-Json } else { $j = [pscustomobject]@{} }
if (-not $j.PSObject.Properties['mcpServers']) { $j | Add-Member -NotePropertyName mcpServers -NotePropertyValue ([pscustomobject]@{}) }
$entry = [pscustomobject]@{ command = "$env:JAVA_HOME\bin\java.exe"; args = @('-jar', "$Root\mcp-server\build\libs\fintech-mcp.jar") }
$j.mcpServers | Add-Member -NotePropertyName fintech -NotePropertyValue $entry -Force
$j | ConvertTo-Json -Depth 10 | Set-Content $cfg -Encoding UTF8
"DONE claude-desktop -> $cfg" | Tee-Object (Join-Path $Logs 'claude-desktop.log')
