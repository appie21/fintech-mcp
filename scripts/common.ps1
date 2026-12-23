# Shared setup for all scripts. Logs go to ..\logs so they can be read back.
$ErrorActionPreference = 'Continue'
$Root = Split-Path -Parent $PSScriptRoot
$Logs = Join-Path $Root 'logs'
New-Item -ItemType Directory -Force -Path $Logs | Out-Null
$Secrets = Join-Path $Root 'local.secrets.ps1'
if (Test-Path $Secrets) { . $Secrets }

# Java: prefer Android Studio's bundled JBR, then the newest JDK under ~\.jdks
if (-not $env:JAVA_HOME -or -not (Test-Path "$env:JAVA_HOME\bin\java.exe")) {
  $cands = @("$env:ProgramFiles\Android\Android Studio\jbr", "$env:LOCALAPPDATA\Programs\Android Studio\jbr") +
           (Get-ChildItem "$HOME\.jdks" -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending | ForEach-Object FullName)
  foreach ($c in $cands) { if (Test-Path "$c\bin\java.exe") { $env:JAVA_HOME = $c; break } }
}
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$Sdk = "$env:LOCALAPPDATA\Android\Sdk"
$Adb = "$Sdk\platform-tools\adb.exe"

function Get-ApiKey {
  foreach ($scope in 'Process','User','Machine') {
    $v = [Environment]::GetEnvironmentVariable('ANTHROPIC_API_KEY', $scope)
    if ($v) { return $v }
  }
  return $null
}
function Save-Secret([string]$name, [string]$value) {
  $lines = @(); if (Test-Path $Secrets) { $lines = @(Get-Content $Secrets | Where-Object { $_ -notmatch "^\`$env:$name\s*=" }) }
  $lines += "`$env:$name = '$value'"
  Set-Content -Path $Secrets -Value $lines
  Set-Item -Path "env:$name" -Value $value
}
function Save-Pid([string]$name, [int]$procId) { Add-Content (Join-Path $Logs 'pids.txt') "$name=$procId" }
