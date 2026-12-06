param(
    [string]$BaseUrl = 'http://127.0.0.1:8080',
    [string]$ApiKey = ''
)
$ErrorActionPreference = 'Stop'
$BaseUrl = $BaseUrl.TrimEnd('/')
Write-Host "Checking $BaseUrl/api/health ..." -ForegroundColor Cyan
$health = Invoke-RestMethod -Uri "$BaseUrl/api/health" -Method Get -TimeoutSec 10
$health | Format-List
if ($health.status -ne 'UP' -or $health.database -ne 'UP') {
    throw 'API or database health check failed.'
}
if ([string]::IsNullOrWhiteSpace($ApiKey)) {
    $ApiKey = Read-Host 'API key from the API console'
}
$headers = @{ 'X-API-Key' = $ApiKey }
Write-Host 'Checking protected metrics summary ...' -ForegroundColor Cyan
$summary = Invoke-RestMethod -Uri "$BaseUrl/api/v1/metrics/summary?profileId=default" -Headers $headers -Method Get -TimeoutSec 15
$summary | Format-List
Write-Host 'WatchFit API, DB and authenticated read endpoint are working.' -ForegroundColor Green
