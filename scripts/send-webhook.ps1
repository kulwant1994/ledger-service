<#
  Sends a correctly signed payment notification to the webhook, like the payment provider would.
  (Brief, section 5: "Write a small script ... that builds a correctly signed request and posts it.")

  The signature is the HMAC-SHA256 of the exact body bytes with the shared secret,
  sent as   X-Signature: sha256=<hex>

  Examples (from the project folder, with the service running):
    powershell -ExecutionPolicy Bypass -File scripts\send-webhook.ps1
        -> a new payment: {"status":"PROCESSED","entryId":...}
    powershell -ExecutionPolicy Bypass -File scripts\send-webhook.ps1 -EventId evt_9f2b7c41
        run it twice -> the second time: {"status":"DUPLICATE"}
    powershell -ExecutionPolicy Bypass -File scripts\send-webhook.ps1 -WrongSignature
        -> 401, nothing is saved
#>
param(
    [string]$EventId   = "evt_" + [guid]::NewGuid().ToString("N").Substring(0, 8),
    [string]$TenantId  = "acme-corp",
    [string]$Amount    = "2500.00",
    [string]$Currency  = "INR",
    [string]$SettledAt = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ"),
    [string]$Url       = "http://localhost:8080/api/v1/webhooks/payments",
    # Must match ledger.webhook.secret in application.yaml (WEBHOOK_SECRET, default for local testing).
    [string]$Secret    = $(if ($env:WEBHOOK_SECRET) { $env:WEBHOOK_SECRET } else { "qawsedrfgtyhjuiklop123vf" }),
    [switch]$WrongSignature
)

# 1. The body, exactly the fields in the brief.
$body = '{"eventId":"' + $EventId + '","tenantId":"' + $TenantId + '","amount":"' + $Amount +
        '","currency":"' + $Currency + '","settledAt":"' + $SettledAt + '"}'
$bodyBytes = [System.Text.Encoding]::UTF8.GetBytes($body)

# 2. Sign those exact bytes.
$hmac = New-Object System.Security.Cryptography.HMACSHA256 (,[System.Text.Encoding]::UTF8.GetBytes($Secret))
$hex = -join ($hmac.ComputeHash($bodyBytes) | ForEach-Object { $_.ToString("x2") })
$signature = "sha256=$hex"
if ($WrongSignature) {
    $signature = "sha256=" + ("0" * 64)
}

Write-Host "POST $Url"
Write-Host "Body:        $body"
Write-Host "X-Signature: $signature"

# 3. Send the same bytes that were signed (a byte[] body is sent unchanged).
try {
    $response = Invoke-WebRequest -Uri $Url -Method Post -Body $bodyBytes -ContentType "application/json" `
        -Headers @{ "X-Signature" = $signature } -UseBasicParsing
    Write-Host "HTTP $($response.StatusCode)"
    Write-Host $response.Content
} catch [System.Net.WebException] {
    # Windows PowerShell throws on 4xx/5xx; show the status and the error body anyway.
    $errorResponse = $_.Exception.Response
    if ($null -eq $errorResponse) {
        Write-Host "No response: $($_.Exception.Message) (is the service running?)"
        exit 1
    }
    $reader = New-Object System.IO.StreamReader($errorResponse.GetResponseStream())
    Write-Host "HTTP $([int]$errorResponse.StatusCode)"
    Write-Host $reader.ReadToEnd()
}
