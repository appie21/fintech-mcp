. "$PSScriptRoot\common.ps1"
$img = 'system-images;android-37.0;google_apis;x86_64'
$out = Join-Path $Logs 'sdk-image.log'
& {
  "stopping running emulator"; & $Adb emu kill 2>&1
  "installing $img (no license auto-accept)"
  $sdkm = "$Sdk\cmdline-tools\latest\bin\sdkmanager.bat"
  # stdin is empty, so a license prompt fails instead of being accepted
  $null | & $sdkm --install "`"$img`"" 2>&1
  "install exit: $LASTEXITCODE"
  if (Test-Path "$Sdk\system-images\android-37.0\google_apis\x86_64\system.img") {
    "creating AVD Fintech_API37"
    'no' | & "$Sdk\cmdline-tools\latest\bin\avdmanager.bat" create avd -n Fintech_API37 -k "`"$img`"" -d pixel_9 --force 2>&1
    "avd exit: $LASTEXITCODE"
  } else { "system image not present after install" }
} *> $out
"DONE"
