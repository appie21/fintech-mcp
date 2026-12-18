. "$PSScriptRoot\common.ps1"
$out = Join-Path $Logs 'emulator-diag.log'
& {
  "accel-check:"; & "$Sdk\emulator\emulator.exe" -accel-check 2>&1
  "emulator processes:"; Get-Process -Name 'emulator*','qemu*' -ErrorAction SilentlyContinue | Select-Object Name, Id, StartTime | Format-Table -AutoSize | Out-String
  & $Adb kill-server 2>&1; & $Adb start-server 2>&1
  $p = Start-Process "$Sdk\emulator\emulator.exe" -ArgumentList '-avd','Pixel_9','-no-snapshot-save','-no-boot-anim' `
        -RedirectStandardOutput "$Logs\emulator.out.log" -RedirectStandardError "$Logs\emulator.err.log" -PassThru
  Save-Pid 'emulator' $p.Id
  Start-Sleep -Seconds 50
  "exited: $($p.HasExited)  code: $(if ($p.HasExited) { $p.ExitCode })"
  & $Adb devices 2>&1
} *> $out
"DONE"
