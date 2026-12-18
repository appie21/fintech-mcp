. "$PSScriptRoot\common.ps1"
$f = Join-Path $Logs 'pids.txt'
if (Test-Path $f) {
  Get-Content $f | ForEach-Object { $p = ($_ -split '=')[1]; Stop-Process -Id $p -Force -ErrorAction SilentlyContinue }
  Remove-Item $f -ErrorAction SilentlyContinue
}
"DONE stop"
