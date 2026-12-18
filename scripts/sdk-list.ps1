. "$PSScriptRoot\common.ps1"
$env:JAVA_HOME | Out-Null
& "$Sdk\cmdline-tools\latest\bin\sdkmanager.bat" --list --channel=0 *> (Join-Path $Logs 'sdk-list.log')
"DONE"
