#requires -Version 5.1
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$ProjectRoot = Split-Path -Parent $PSScriptRoot
Set-Location $ProjectRoot

# Do not inherit settings from an earlier terminal/session.
Remove-Item Env:DB_URL, Env:DB_USERNAME, Env:DB_PASSWORD, Env:WATCHFIT_API_KEY, Env:SPRING_PROFILES_ACTIVE, Env:SERVER_PORT, Env:SPRING_DATASOURCE_URL, Env:SPRING_DATASOURCE_USERNAME, Env:SPRING_DATASOURCE_PASSWORD -ErrorAction SilentlyContinue

function Write-Section([string]$Text) {
    Write-Host ''
    Write-Host ('==== ' + $Text + ' ====') -ForegroundColor Cyan
}

function Get-MavenCommand {
    $candidates = @(
        (Join-Path $ProjectRoot 'tools\apache-maven-3.10.2\bin\mvn.cmd'),
        (Join-Path $ProjectRoot 'tools\apache-maven-3.9.16\bin\mvn.cmd')
    )
    foreach ($candidate in $candidates) {
        if (Test-Path $candidate) { return $candidate }
    }
    $inPath = Get-Command mvn.cmd -ErrorAction SilentlyContinue
    if ($inPath) { return $inPath.Source }

    Write-Host 'Maven is not installed in this folder. Downloading official Maven 3.10.2 locally...' -ForegroundColor Yellow
    $tools = Join-Path $ProjectRoot 'tools'
    New-Item -ItemType Directory -Force -Path $tools | Out-Null
    $version = '3.10.2'
    $zipName = "apache-maven-$version-bin.zip"
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $url = "https://dlcdn.apache.org/maven/maven-3/$version/binaries/$zipName"
    $zipPath = Join-Path $tools $zipName
    $expectedSha512 = 'a24007fbf26eb885de8ba07c54fa05bb12e97082d16bfcd37283708b9db60232768435a0165ef0ed7c1309af843c11bf797f9959b9ca0a7343b055a165d8761c'
    Invoke-WebRequest -UseBasicParsing -Uri $url -OutFile $zipPath
    try {
        $actualSha512 = (Get-FileHash -Algorithm SHA512 -Path $zipPath).Hash.ToLowerInvariant()
        if ($actualSha512 -ne $expectedSha512) {
            throw 'Maven archive SHA-512 does not match the published Apache checksum.'
        }
    } catch {
        Remove-Item $zipPath -Force -ErrorAction SilentlyContinue
        throw "Maven download checksum verification failed: $($_.Exception.Message)"
    }
    Expand-Archive -LiteralPath $zipPath -DestinationPath $tools -Force
    Remove-Item $zipPath -Force -ErrorAction SilentlyContinue
    return (Join-Path $tools "apache-maven-$version\bin\mvn.cmd")
}

function Get-PlainText([Security.SecureString]$SecureValue) {
    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($SecureValue)
    try { return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
}

function New-ApiKey {
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    $bytes = New-Object byte[] 32
    try { $rng.GetBytes($bytes) }
    finally { $rng.Dispose() }
    return [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+','-').Replace('/','_')
}

function Ensure-FirewallRule {
    $ruleName = 'WatchFit API TCP 8080 (Local subnet)'
    if (Get-NetFirewallRule -DisplayName $ruleName -ErrorAction SilentlyContinue) { return }
    $firewallScript = Join-Path $PSScriptRoot 'Enable-LAN-Firewall.ps1'
    $identity = [Security.Principal.WindowsIdentity]::GetCurrent()
    $principal = New-Object Security.Principal.WindowsPrincipal($identity)
    $isAdmin = $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
    try {
        if ($isAdmin) {
            & $firewallScript
        } else {
            Write-Host 'Requesting administrator permission once to allow TCP 8080 from the local subnet...' -ForegroundColor Yellow
            $arg = '-NoProfile -ExecutionPolicy Bypass -File "' + $firewallScript + '"'
            $elevated = Start-Process -FilePath 'powershell.exe' -ArgumentList $arg -Verb RunAs -Wait -PassThru
            if ($elevated.ExitCode -ne 0) { throw 'Firewall rule was not created.' }
        }
    } catch {
        Write-Warning 'Windows Firewall rule was not installed. The API will still run locally, but other devices may not reach it. Ask the PC administrator to allow inbound TCP 8080 from the local subnet.'
    }
}

Write-Section 'WatchFit portable launcher'
$existingListener = Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
if ($existingListener) { throw ('TCP port 8080 is already in use by PID {0}. Stop that application or configure it to use another port before starting WatchFit.' -f $existingListener.OwningProcess) }
$java = Get-Command java.exe -ErrorAction SilentlyContinue
if (-not $java) { throw 'Java 17+ is required. Install a JDK (not JRE only), then run this launcher again.' }
$javac = Get-Command javac.exe -ErrorAction SilentlyContinue
if (-not $javac) { throw 'A JDK with javac is required to build WatchFit on this computer. Install JDK 17 or newer.' }
$maven = Get-MavenCommand
if (-not (Test-Path $maven)) { throw "Maven executable not found: $maven" }

Write-Section 'Select database'
Write-Host '1. College SQL Server: 192.168.0.59:1433 / WatchFitDb / SQL Authentication'
Write-Host '2. Another SQL Server: enter host, port or instance, database and SQL login'
Write-Host '3. Local H2 demo database (stored in .\data on this computer)'
$dbChoice = Read-Host 'Choice [1]'
if ([string]::IsNullOrWhiteSpace($dbChoice)) { $dbChoice = '1' }

$profile = 'dev'
$dbUrl = $null
$dbUsername = $null
$dbPassword = $null

if ($dbChoice -eq '1') {
    $dbHost = '192.168.0.59'
    $dbPortText = Read-Host 'College SQL Server TCP port [1433]'
    if ([string]::IsNullOrWhiteSpace($dbPortText)) { $dbPortText = '1433' }
    $dbPort = [int]$dbPortText
    $dbName = 'WatchFitDb'
    Write-Host "Checking $dbHost TCP $dbPort ..."
    $tcp = Test-NetConnection -ComputerName $dbHost -Port $dbPort -InformationLevel Quiet -WarningAction SilentlyContinue
    if (-not $tcp) {
        throw "Cannot reach SQL Server $dbHost`:$dbPort. Check that the PC is on the college LAN, SQL Server TCP/IP is enabled, port 1433 is listening, and the server firewall permits the API PC."
    }
    $dbUser = Read-Host 'SQL Server login (SQL Authentication)'
    if ([string]::IsNullOrWhiteSpace($dbUser)) { throw 'SQL Server login cannot be empty.' }
    $securePassword = Read-Host 'SQL Server password' -AsSecureString
    if ($securePassword.Length -eq 0) { throw 'SQL Server password cannot be empty.' }
    $dbPassword = Get-PlainText $securePassword
    $dbUrl = "jdbc:sqlserver://${dbHost}:${dbPort};databaseName=${dbName};encrypt=true;trustServerCertificate=true;loginTimeout=15;applicationName=WatchFit"
    $dbUsername = $dbUser
    $profile = 'mssql'
} elseif ($dbChoice -eq '2') {
    $dbHost = Read-Host 'SQL Server host/IP (example: localhost or 192.168.1.20)'
    if ([string]::IsNullOrWhiteSpace($dbHost)) { throw 'SQL Server host cannot be empty.' }
    $instance = Read-Host 'Named instance (leave empty for default instance/port)'
    $dbPortText = '1433'
    if ([string]::IsNullOrWhiteSpace($instance)) {
        $dbPortText = Read-Host 'TCP port [1433]'
        if ([string]::IsNullOrWhiteSpace($dbPortText)) { $dbPortText = '1433' }
        $tcp = Test-NetConnection -ComputerName $dbHost -Port ([int]$dbPortText) -InformationLevel Quiet -WarningAction SilentlyContinue
        if (-not $tcp) { throw "Cannot reach SQL Server $dbHost`:$dbPortText over TCP." }
        $serverPart = "${dbHost}:$dbPortText"
    } else {
        $serverPart = $dbHost
        Write-Warning 'Named-instance discovery uses SQL Server Browser (UDP 1434). A fixed TCP port is more reliable; configure one if discovery fails.'
    }
    $dbName = Read-Host 'Database name [WatchFitDb]'
    if ([string]::IsNullOrWhiteSpace($dbName)) { $dbName = 'WatchFitDb' }
    if ([string]::IsNullOrWhiteSpace($instance)) {
        $dbUrl = "jdbc:sqlserver://${serverPart};databaseName=${dbName};encrypt=true;trustServerCertificate=true;loginTimeout=15;applicationName=WatchFit"
    } else {
        $dbUrl = "jdbc:sqlserver://${serverPart};instanceName=${instance};databaseName=${dbName};encrypt=true;trustServerCertificate=true;loginTimeout=15;applicationName=WatchFit"
    }
    $dbUser = Read-Host 'SQL Server login (SQL Authentication)'
    if ([string]::IsNullOrWhiteSpace($dbUser)) { throw 'SQL Server login cannot be empty.' }
    $securePassword = Read-Host 'SQL Server password' -AsSecureString
    if ($securePassword.Length -eq 0) { throw 'SQL Server password cannot be empty.' }
    $dbPassword = Get-PlainText $securePassword
    $dbUsername = $dbUser
    $profile = 'mssql'
} elseif ($dbChoice -eq '3') {
    $profile = 'dev'
    New-Item -ItemType Directory -Force -Path (Join-Path $ProjectRoot 'data') | Out-Null
    Write-Host 'Using the persistent local H2 database at .\data\watchfitdb.' -ForegroundColor Yellow
} else {
    throw 'Unknown database choice. Run the launcher again and choose 1, 2 or 3.'
}

Write-Section 'Create API key'
$configDir = Join-Path $ProjectRoot 'config'
New-Item -ItemType Directory -Force -Path $configDir | Out-Null
$keyPath = Join-Path $configDir 'api-key.txt'
$apiKey = $null
if (Test-Path $keyPath) { $apiKey = (Get-Content $keyPath -Raw).Trim() }
if ([string]::IsNullOrWhiteSpace($apiKey) -or $apiKey -eq 'local-demo-key-change-me' -or $apiKey.Length -lt 32) {
    $apiKey = New-ApiKey
    [IO.File]::WriteAllText($keyPath, $apiKey, [Text.Encoding]::ASCII)
}
Write-Section 'Allow local-network access'
Ensure-FirewallRule

Write-Section 'Build and run tests'
Write-Host 'Running: mvn clean test package'
& $maven -f (Join-Path $ProjectRoot 'pom.xml') clean test package
if ($LASTEXITCODE -ne 0) { throw "Maven build/test failed with exit code $LASTEXITCODE. See the error above." }

$env:WATCHFIT_API_KEY = $apiKey
$env:SPRING_PROFILES_ACTIVE = $profile
$env:SERVER_PORT = '8080'
if ($profile -eq 'mssql') {
    $env:DB_URL = $dbUrl
    $env:DB_USERNAME = $dbUsername
    $env:DB_PASSWORD = $dbPassword
}
# Drop script-level copies as soon as the child process environment is prepared.
$dbPassword = $null
$securePassword = $null

$jarPath = Join-Path $ProjectRoot 'target\watchfit-api-1.0.0.jar'
if (-not (Test-Path $jarPath)) { throw "Build completed but executable JAR was not found: $jarPath" }

Write-Section 'Network addresses'
Write-Host 'Database profile:' $profile -ForegroundColor Green
Write-Host 'API port: 8080'
Write-Host 'Local PC address:' -ForegroundColor Yellow
$addresses = Get-NetIPAddress -AddressFamily IPv4 -AddressState Preferred -ErrorAction SilentlyContinue |
    Where-Object { $_.IPAddress -notlike '127.*' -and $_.IPAddress -notlike '169.254.*' } |
    Sort-Object InterfaceIndex
if ($addresses) {
    foreach ($address in $addresses) {
        Write-Host ("  http://{0}:8080  ({1})" -f $address.IPAddress, $address.InterfaceAlias) -ForegroundColor Green
    }
} else {
    Write-Warning 'No LAN IPv4 address was detected. You can still use http://127.0.0.1:8080 on this PC.'
}
Write-Host 'Local PC only: http://127.0.0.1:8080'
Write-Host 'API health: /api/health'
Write-Host 'Enter one of the LAN URLs above into the WatchFit Android app.' -ForegroundColor Yellow
Write-Host ''
Write-Host 'WATCHFIT API KEY (keep private; do not post it in chats):' -ForegroundColor Yellow
Write-Host $apiKey -ForegroundColor Green
Write-Host ''
Write-Host 'Important: the phone must be able to route to the PC LAN address. Same Wi-Fi/LAN is the normal no-service setup.' -ForegroundColor Yellow
Write-Host 'Press Ctrl+C here to stop the API.' -ForegroundColor Cyan
Write-Host ''

try {
    & $java.Source -jar $jarPath
    if ($LASTEXITCODE -ne 0) { Write-Warning "WatchFit API exited with code $LASTEXITCODE." }
} finally {
    Remove-Item Env:DB_PASSWORD -ErrorAction SilentlyContinue
    Remove-Item Env:WATCHFIT_API_KEY, Env:DB_USERNAME, Env:DB_URL, Env:DB_PASSWORD, Env:SPRING_PROFILES_ACTIVE, Env:SERVER_PORT, Env:SPRING_DATASOURCE_URL, Env:SPRING_DATASOURCE_USERNAME, Env:SPRING_DATASOURCE_PASSWORD -ErrorAction SilentlyContinue
}
