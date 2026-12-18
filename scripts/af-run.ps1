# Re-runs the AppFunctions calls on the already-running emulator (no reboot).
. "$PSScriptRoot\common.ps1"
$pkg = 'dev.arpit.fintechai'
$cls = 'dev.arpit.fintechai.appfunctions.BaseFintechAppFunctionService'
& {
  "installing"
  & $Adb install -r (Join-Path $Root 'android-app\app\build\outputs\apk\debug\app-debug.apk') 2>&1
  "unlocking"
  & $Adb shell input keyevent 224   # wake
  & $Adb shell wm dismiss-keyguard
  & $Adb shell input keyevent 82    # menu = unlock when no PIN
  for ($i = 0; $i -lt 30; $i++) { if ((& $Adb shell getprop sys.user.0.ce_available) -match 'true') { break }; Start-Sleep -Seconds 2 }
  "ce_available: $(& $Adb shell getprop sys.user.0.ce_available)"
  & $Adb shell am start -n "$pkg/.MainActivity" | Out-Null
  Start-Sleep -Seconds 8
  "### help"; & $Adb shell cmd app_function help 2>&1 | Select-Object -First 30
  "### list"; & $Adb shell cmd app_function list-app-functions --package $pkg 2>&1
  "### calculateEmi"
  & $Adb shell "cmd app_function execute-app-function --package $pkg --function '$cls#calculateEmi' --parameters '{\`"principal\`": 2500000.0, \`"annualRatePercent\`": 8.5, \`"tenureMonths\`": 240}'" 2>&1
  "### validateIban (bad check digits)"
  & $Adb shell "cmd app_function execute-app-function --package $pkg --function '$cls#validateIban' --parameters '{\`"iban\`": \`"AE080331234567890123456\`"}'" 2>&1
  "### validateIban (valid UAE IBAN)"
  & $Adb shell "cmd app_function execute-app-function --package $pkg --function '$cls#validateIban' --parameters '{\`"iban\`": \`"AE070331234567890123456\`"}'" 2>&1
} *> (Join-Path $Logs 'af-run.log')
"DONE"
