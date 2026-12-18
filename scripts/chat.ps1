# Usage: chat.ps1 agent|connector
. "$PSScriptRoot\common.ps1"
$mode = if ($args[0]) { $args[0] } else { 'agent' }
$qs = @(
  'What is the EMI on a 25 lakh home loan at 8.5% for 20 years, and how much interest will I pay?',
  'Is AE07 0331 2345 6789 0123 456 a valid IBAN? And check the UPI ID arpit.b@okhdfcbank and IFSC HDFC1001234.'
)
$out = Join-Path $Logs "chat-$mode.log"
& {
  foreach ($q in $qs) {
    "### Q: $q"
    try {
      $body = @{ text = $q; mode = $mode } | ConvertTo-Json
      $r = Invoke-RestMethod http://127.0.0.1:8080/chat -Method Post -ContentType 'application/json' -Body $body -TimeoutSec 180
      $r | ConvertTo-Json -Depth 6
    } catch { "ERROR: $_"; if ($_.ErrorDetails) { $_.ErrorDetails.Message } }
  }
} *> $out
"DONE chat $mode -> $out"
