param(
    [Parameter(Mandatory)][ValidatePattern('^[a-zA-Z0-9_-]+$')][string]$Run,
    [Parameter(Mandatory)][string]$Bin,
    [Parameter(Mandatory)][string]$Jar,
    [int]$DbPort = 13421,
    [int]$ApiPort = 18421,
    [int]$UiPort = 15421,
    [switch]$Nfr,
    [switch]$Fallback,
    [int]$FaultPort = 19421
)
$ErrorActionPreference = 'Stop'
if ($Nfr -and $Fallback) { throw 'Choose one browser suite' }
Set-Location (Split-Path $PSScriptRoot)
$Bin = (Resolve-Path $Bin).Path
$Jar = (Resolve-Path $Jar).Path
$repo = $PWD.Path
$out = (New-Item -ItemType Directory ".tmp/evidence/w11/$Run").FullName
$scratch = (New-Item -ItemType Directory ".tmp/w11-$Run").FullName
$processes = @()
$env:W11_EVIDENCE = $out
$env:W11_BROWSER_NFR = if ($Nfr) { '1' } else { $null }
$env:W11_BROWSER_FALLBACK = if ($Fallback) { '1' } else { $null }
$env:W11_MYSQL = Join-Path $Bin 'mysql.exe'
$env:W11_DB_PORT = "$DbPort"
$env:W11_UI = "http://127.0.0.1:$UiPort"
$env:W11_CLOCK_FILE = Join-Path $scratch 'offset'
$env:W11_FIXTURE_PASSWORD = [guid]::NewGuid().ToString('N')
$env:DB_USERNAME = 'fixture'
$env:DB_PASSWORD = [guid]::NewGuid().ToString('N')
$env:DB_URL = "jdbc:mysql://127.0.0.1:$DbPort/app_test?allowPublicKeyRetrieval=true&useSSL=false"
$env:JWT_SECRET_BASE64 = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes([guid]::NewGuid().ToString('N')))
$env:JAVA_TOOL_OPTIONS = '-Duser.timezone=UTC -XX:TieredStopAtLevel=1'
$env:JWT_ACCESS_TOKEN_TTL = 'PT30M'
$env:BOOTSTRAP_ADMIN_USERNAME = 'w11_bootstrap_fixture'
$env:BOOTSTRAP_ADMIN_PASSWORD = [guid]::NewGuid().ToString('N')
$env:PLANNING_STRATEGY = 'DETERMINISTIC'
$env:PLANNING_PROVIDER = 'disabled'
$env:PLANNING_TRACE_ENABLED = 'false'
$env:REFRESH_COOKIE_SECURE = 'false'
$env:VITE_STUDYFLOW_MODE = 'api'
$env:VITE_API_BASE_URL = '/api/v1'
$env:W6_API_PROXY_TARGET = "http://127.0.0.1:$ApiPort"
$env:SERVER_PORT = "$ApiPort"
$env:SERVER_ADDRESS = '127.0.0.1'
if ($Fallback) {
    $env:PLANNING_STRATEGY = 'WORKFLOW'
    $env:PLANNING_PROVIDER = 'openai'
    $env:OPENAI_BASE_URL = "http://127.0.0.1:$FaultPort/v1"
    $env:OPENAI_MODEL = 'w11-local-fault'
    $env:OPENAI_API_KEY = 'local-fixture'
    $env:PLANNING_MAX_REPAIRS = '0'
    $env:W11_INVALID_FALLBACK = Join-Path $scratch 'invalid-fallback'
}
$rootPassword = [guid]::NewGuid().ToString('N')
$dbArgs = @('--no-defaults', "--datadir=$scratch/data", '--default-time-zone=+00:00')
$demoPorts = @($DbPort, $ApiPort, $UiPort)
if ($Fallback) { $demoPorts += $FaultPort }
$cleanupFailed = $false

function Wait-Http([string]$Url, $Process) {
    for ($attempt = 0; $attempt -lt 75; $attempt++) {
        if ($Process.HasExited) { throw "Server exited before $Url was ready" }
        try {
            if ((Invoke-WebRequest -UseBasicParsing $Url -TimeoutSec 2).StatusCode -eq 200) { return }
        } catch { Start-Sleep -Milliseconds 800 }
    }
    throw "Server never became ready at $Url"
}

try {
    $fixtureFiles = @('scripts/w11-browser.ps1','scripts/w11-browser/BrowserClock.java','FE/scripts/w11-browser.cjs')
    if ($Nfr) { $fixtureFiles += @('FE/scripts/w11-nfr-browser.cjs', 'FE/scripts/w11-nfr-metrics.cjs') }
    if ($Fallback) { $fixtureFiles += @('FE/scripts/w11-fallback-browser.cjs',
        'scripts/w11-browser/FallbackFault.java', 'scripts/w11-browser/provider-429.cjs') }
    $hashes = @{}
    foreach ($file in $fixtureFiles) { $hashes[$file] = (Get-FileHash $file).Hash }
    $changedFe = @{}
    foreach ($file in (git diff --name-only --diff-filter=ACMR HEAD -- FE)) {
        $changedFe[$file] = (Get-FileHash $file).Hash
    }
    @{
        base = (git rev-parse HEAD); changes = @(git status --porcelain); harness = $hashes
        backendJar = (Get-FileHash $Jar).Hash; feTree = (git rev-parse HEAD:FE); changedFe = $changedFe
        mysql = (& "$Bin/mysqld.exe" --no-defaults --version)
        provider = if ($Fallback) { 'openai-compatible loopback HTTP 429' } else { 'disabled' }
        strategy = $env:PLANNING_STRATEGY; timezone = 'Asia/Ho_Chi_Minh'
        initialClock = if ($Fallback) { 'System UTC' } else {
            '2026-12-27T23:55:00Z, advancing with wall time; security uses system UTC'
        }
        network = 'loopback'; live = 'NOT RUN'
        suite = if ($Fallback) { 'T08' } elseif ($Nfr) { 'T05' } else { 'T04' }
        samples = if ($Fallback) { @('Generate valid fallback', 'Replan invalid fallback') } elseif ($Nfr) {
            @('See cohort manifest.json')
        } else { @('generated first session','generated second session before edit','manual second session','replan first new session') }
        cpu = (Get-CimInstance Win32_Processor | Select-Object -ExpandProperty Name)
        memoryBytes = (Get-CimInstance Win32_ComputerSystem).TotalPhysicalMemory
        java = (& java --version | Select-Object -First 1)
        node = (& node --version)
        localhostPorts = $demoPorts
        viewport = '1366x1000'; os = [Environment]::OSVersion.VersionString
    } | ConvertTo-Json -Depth 4 | Set-Content "$out/environment.json" -Encoding UTF8
    $target = [DateTimeOffset]::Parse('2026-12-27T23:55:00Z').ToUnixTimeMilliseconds()
    ($target - [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()) | Set-Content $env:W11_CLOCK_FILE -Encoding ASCII
    $archive = Join-Path $scratch 'jar'
    New-Item -ItemType Directory $archive, "$scratch/classes" | Out-Null
    Push-Location $archive
    try {
        & jar xf $Jar BOOT-INF/lib
        if ($LASTEXITCODE) { throw 'Could not extract compile dependencies' }
    } finally { Pop-Location }
    $fixtureJava = if ($Fallback) { 'FallbackFault' } else { 'BrowserClock' }
    $compileClasspath = "$archive/BOOT-INF/lib/*"
    if ($Fallback) {
        Push-Location $archive
        try {
            & jar xf $Jar BOOT-INF/classes
            if ($LASTEXITCODE) { throw 'Could not extract application classes for the test adapter' }
        } finally { Pop-Location }
        $compileClasspath += ";$archive/BOOT-INF/classes"
    }
    & javac -cp $compileClasspath -d "$scratch/classes" "scripts/w11-browser/$fixtureJava.java"
    if ($LASTEXITCODE) { throw 'Browser fixture compilation failed' }
    if ($Fallback) {
        $faultArgs = @('scripts/w11-browser/provider-429.cjs', $FaultPort)
        $fault = Start-Process node -WindowStyle Hidden -PassThru -ArgumentList $faultArgs `
            -RedirectStandardOutput "$out/provider.jsonl" -RedirectStandardError "$scratch/provider.err"
        $processes += $fault
        Wait-Http "http://127.0.0.1:$FaultPort/health" $fault
    }

    & "$Bin/mysqld.exe" @dbArgs --initialize-insecure "--log-error=$scratch/mysql-init.log"
    if ($LASTEXITCODE) { throw 'MySQL initialization failed' }
    @"
ALTER USER 'root'@'localhost' IDENTIFIED BY '$rootPassword';
CREATE DATABASE app_test;
CREATE USER 'fixture'@'127.0.0.1' IDENTIFIED BY '$env:DB_PASSWORD';
GRANT ALL ON app_test.* TO 'fixture'@'127.0.0.1';
"@ | Set-Content "$scratch/init.sql" -Encoding ASCII
    $db = Start-Process "$Bin/mysqld.exe" -WindowStyle Hidden -PassThru -ArgumentList ($dbArgs + @(
        "--port=$DbPort", '--bind-address=127.0.0.1', '--no-monitor', '--mysqlx=OFF',
        "--init-file=$scratch/init.sql", "--log-error=$scratch/mysql.log"))
    $processes += $db
    $env:MYSQL_PWD = $rootPassword
    $dataPath = $null
    for ($attempt = 0; $attempt -lt 60; $attempt++) {
        if ($db.HasExited) { throw 'MySQL exited' }
        $ErrorActionPreference = 'Continue'
        $dataPath = & $env:W11_MYSQL --no-defaults --host=127.0.0.1 "--port=$DbPort" --user=root -N -e 'SELECT @@datadir' 2>$null
        $ErrorActionPreference = 'Stop'
        if (!$LASTEXITCODE -and $dataPath) { break }
        Start-Sleep -Milliseconds 500
    }
    if (!$dataPath -or (Resolve-Path $dataPath).Path.TrimEnd('\') -ne "$scratch\data") { throw 'Wrong MySQL data directory' }
    Clear-Content "$scratch/init.sql"
    $env:MYSQL_PWD = $env:DB_PASSWORD
    $be = Start-Process java -WindowStyle Hidden -PassThru -ArgumentList @(
        "-Dloader.path=$scratch/classes/", '-cp', $Jar, 'org.springframework.boot.loader.launch.PropertiesLauncher',
        "--spring.main.sources=w11.$fixtureJava") -RedirectStandardOutput "$scratch/be.log" -RedirectStandardError "$scratch/be.err"
    $processes += $be
    $vite = "$repo/FE/node_modules/vite/dist/node/index.js".Replace('\','/')
    $viteCache = "$scratch/vite-cache".Replace('\','/')
    @"
import { createServer } from 'file:///$vite';
const server = await createServer({
  configLoader: 'runner',
  cacheDir: '$viteCache',
  server: { host: '127.0.0.1', port: $UiPort, strictPort: true }
});
await server.listen();
server.printUrls();
"@ | Set-Content "$scratch/vite.mjs" -Encoding UTF8
    $fe = Start-Process node -WorkingDirectory "$repo/FE" -WindowStyle Hidden -PassThru -ArgumentList "$scratch/vite.mjs" `
        -RedirectStandardOutput "$scratch/fe.log" -RedirectStandardError "$scratch/fe.err"
    $processes += $fe
    Wait-Http "$env:W6_API_PROXY_TARGET/actuator/health" $be
    Wait-Http "$env:W11_UI/actuator/health" $fe
    & node FE/scripts/w11-browser.cjs
    if ($LASTEXITCODE) { throw 'W11 browser checks failed; see evidence directory' }
} finally {
    foreach ($process in $processes) {
        if (!$process.HasExited) {
            Stop-Process -Id $process.Id
            $null = $process.WaitForExit(5000)
        }
    }
    if ($Fallback) {
        if (Test-Path -LiteralPath $env:W11_INVALID_FALLBACK) {
            Remove-Item -LiteralPath $env:W11_INVALID_FALLBACK
        }
        $faultMarkerRemoved = !(Test-Path -LiteralPath $env:W11_INVALID_FALLBACK)
        $stillRunning = @($processes | Where-Object { !$_.HasExited })
        $listeners = @(Get-NetTCPConnection -State Listen | Where-Object LocalPort -in $demoPorts)
        @{
            processesStarted = $processes.Count; processesStillRunning = $stillRunning.Count
            listeningPorts = @($listeners | Select-Object -ExpandProperty LocalPort)
            faultMarkerRemoved = $faultMarkerRemoved; overrides = 'Child PowerShell and its fixture processes only'
        } | ConvertTo-Json | Set-Content "$out/cleanup.json" -Encoding UTF8
        $cleanupFailed = !$faultMarkerRemoved -or $stillRunning.Count -or $listeners.Count
    }
    $digests = Get-ChildItem -LiteralPath $out -File | Sort-Object Name | ForEach-Object {
        '{0}  {1}' -f (Get-FileHash $_.FullName).Hash, $_.Name
    }
    $digests | Set-Content "$out/SHA256SUMS" -Encoding ASCII
    if ($cleanupFailed) { throw 'T08 fixture cleanup failed' }
}
