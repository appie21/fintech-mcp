. "$PSScriptRoot\common.ps1"
& {
  "fingerprint: $(& $Adb shell getprop ro.build.fingerprint)"
  "release: $(& $Adb shell getprop ro.build.version.release_or_codename)  sdk_full: $(& $Adb shell getprop ro.build.version.sdk_full)"
  "### services matching app_function:"; & $Adb shell service list | Select-String -Pattern 'app_?function'
  "### cmd -l matching app:"; & $Adb shell cmd -l | Select-String -Pattern 'app'
  "### package service entry:"; & $Adb shell dumpsys package dev.arpit.fintechai | Select-String -Pattern 'AppFunction|BIND_APP_FUNCTION' -Context 0,2
  "### dumpsys app_function:"; & $Adb shell dumpsys app_function 2>&1 | Select-Object -First 40
  "### installed system images:"; Get-ChildItem "$Sdk\system-images" -Recurse -Depth 2 -Directory | ForEach-Object FullName
  "### available API 36.1/37 images:"; & "$Sdk\cmdline-tools\latest\bin\sdkmanager.bat" --list 2>$null | Select-String -Pattern 'system-images;android-(36\.1|37|CANARY)[^|]*(google_apis|playstore)[^|]*x86_64' | Select-Object -First 10
} *> (Join-Path $Logs 'af-probe.log')
"DONE"
