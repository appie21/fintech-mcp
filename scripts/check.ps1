. "$PSScriptRoot\common.ps1"
$out = Join-Path $Logs 'check.log'
& {
  "time: $(Get-Date -Format s)"
  "JAVA_HOME: $env:JAVA_HOME"
  & java -version 2>&1 | Select-Object -First 1
  "adb: $(Test-Path $Adb)"
  if (Test-Path $Adb) { & $Adb version 2>&1 | Select-Object -First 1; & $Adb devices 2>&1 }
  "emulator: $(Test-Path "$Sdk\emulator\emulator.exe")"
  if (Test-Path "$Sdk\emulator\emulator.exe") { "avds:"; & "$Sdk\emulator\emulator.exe" -list-avds 2>&1 }
  "avd configs:"; Get-ChildItem "$HOME\.android\avd\*.ini" -ErrorAction SilentlyContinue | ForEach-Object { $_.Name + ' -> ' + ((Get-Content $_.FullName | Select-String 'target=') -join ',') }
  Get-ChildItem "$HOME\.android\avd\*.avd\config.ini" -ErrorAction SilentlyContinue | ForEach-Object { $_.Directory.Name + ': ' + ((Get-Content $_.FullName | Select-String 'image.sysdir.1|abi.type') -join ' | ') }
  "system-images:"; Get-ChildItem "$Sdk\system-images" -Recurse -Depth 2 -Directory -ErrorAction SilentlyContinue | ForEach-Object FullName
  "platforms:"; Get-ChildItem "$Sdk\platforms" -Directory -ErrorAction SilentlyContinue | ForEach-Object Name
  "cmdline-tools:"; Get-ChildItem "$Sdk\cmdline-tools" -Directory -ErrorAction SilentlyContinue | ForEach-Object Name
  $k = Get-ApiKey; "ANTHROPIC_API_KEY: $(if ($k) { 'set (' + $k.Length + ' chars)' } else { 'NOT SET' })"
  "cloudflared: $(Test-Path (Join-Path $Root 'tools\cloudflared.exe'))  onPath: $([bool](Get-Command cloudflared -ErrorAction SilentlyContinue))"
  "claude desktop config: $(Test-Path "$env:APPDATA\Claude\claude_desktop_config.json")"
  "node: $([bool](Get-Command node -ErrorAction SilentlyContinue))  npx: $([bool](Get-Command npx -ErrorAction SilentlyContinue))"
  "ports in use 3001/8080: $((Get-NetTCPConnection -LocalPort 3001,8080 -State Listen -ErrorAction SilentlyContinue | ForEach-Object LocalPort) -join ',')"
} *> $out
"DONE check -> $out"
