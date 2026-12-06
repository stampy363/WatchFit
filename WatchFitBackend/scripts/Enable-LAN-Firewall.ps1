#requires -RunAsAdministrator
$ErrorActionPreference = 'Stop'
$ruleName = 'WatchFit API TCP 8080 (Local subnet)'
$existing = Get-NetFirewallRule -DisplayName $ruleName -ErrorAction SilentlyContinue
if (-not $existing) {
    New-NetFirewallRule -DisplayName $ruleName `
        -Description 'Allow WatchFit Android app to reach the API from the same local subnet only.' `
        -Direction Inbound -Action Allow -Protocol TCP -LocalPort 8080 `
        -RemoteAddress LocalSubnet -Profile Any | Out-Null
    Write-Host 'Windows Firewall rule created: TCP 8080, LocalSubnet only.' -ForegroundColor Green
} else {
    Write-Host 'Windows Firewall rule already exists.' -ForegroundColor Green
}
