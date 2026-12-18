. "$PSScriptRoot\common.ps1"
Push-Location $Root
& .\gradlew.bat --no-daemon test shadowJar *> (Join-Path $Logs 'build.log')
"server build exit: $LASTEXITCODE" | Tee-Object -Append (Join-Path $Logs 'build.log')
Pop-Location
if ($args -contains 'android') {
  Push-Location (Join-Path $Root 'android-app')
  & .\gradlew.bat --no-daemon :app:assembleDebug *> (Join-Path $Logs 'android-build.log')
  "android build exit: $LASTEXITCODE" | Tee-Object -Append (Join-Path $Logs 'android-build.log')
  Pop-Location
}
"DONE build"
