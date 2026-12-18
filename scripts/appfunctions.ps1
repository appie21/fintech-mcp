# Installs the debug APK on the running emulator and exercises the AppFunctions with adb.
. "$PSScriptRoot\common.ps1"
$apk = Join-Path $Root 'android-app\app\build\outputs\apk\debug\app-debug.apk'
$pkg = 'dev.arpit.fintechai'
$cls = 'dev.arpit.fintechai.appfunctions.BaseFintechAppFunctionService'
$out = Join-Path $Logs 'appfunctions.log'
$avd = if (Test-Path "$HOME\.android\avd\Fintech_API37.ini") { 'Fintech_API37' } else { 'Pixel_9' }
& {
  if (-not ((& $Adb devices) -match 'emulator-\d+\s+device')) {
    "starting emulator $avd"
    # Cold boot: the saved quick-boot snapshot crashes WHPX on this machine.
    $emu = Start-Process "$Sdk\emulator\emulator.exe" -ArgumentList '-avd', $avd, '-no-snapshot', '-no-boot-anim', '-gpu', 'auto' `
      -RedirectStandardOutput "$Logs\emulator.out.log" -RedirectStandardError "$Logs\emulator.err.log" -PassThru
    Save-Pid 'emulator' $emu.Id
    $booted = $false
    for ($i = 0; $i -lt 100; $i++) {
      Start-Sleep -Seconds 3
      if ($emu.HasExited) { "emulator exited with code $($emu.ExitCode)"; break }
      if ((& $Adb shell getprop sys.boot_completed 2>$null) -match '1') { $booted = $true; break }
    }
    "booted: $booted after $([int]($i*3))s"
    if (-not $booted) { return }
    Start-Sleep -Seconds 10
  }
  & $Adb devices
  "sdk: $(& $Adb shell getprop ro.build.version.sdk)"
  & $Adb install -r $apk
  Start-Sleep -Seconds 5
  "### list"
  & $Adb shell cmd app_function list-app-functions --package $pkg
  "### calculateEmi"
  & $Adb shell "cmd app_function execute-app-function --package $pkg --function '$cls#calculateEmi' --parameters '{\`"params\`": {\`"principal\`": 2500000, \`"annualRatePercent\`": 8.5, \`"tenureMonths\`": 240}}'"
  "### validateIban (bad check digits)"
  & $Adb shell "cmd app_function execute-app-function --package $pkg --function '$cls#validateIban' --parameters '{\`"iban\`": \`"AE080331234567890123456\`"}'"
  "### launch app"
  & $Adb shell am start -n "$pkg/.MainActivity"
} *> $out
"DONE appfunctions -> $out"
