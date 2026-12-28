param([Parameter(Mandatory)][ValidatePattern('^[a-zA-Z0-9_-]+$')][string]$Run,
      [Parameter(Mandatory)][string]$Bin, [int]$Port = 13411,
      [ValidateSet("Phase1","Phase2","Regression","Upgrade","Comparative","Campaign","Product","FinalIntegration")][string]$Suite = "Phase1",
      [ValidatePattern('^(C0[1-6]|C12|Replan25)-E[0-4]$')][string]$Probe,
      [ValidatePattern('^[a-zA-Z0-9_-]+$')][string]$ReplayOf,
      [int]$ApiPort = 18443, [int]$UiPort = 15443)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot)
if ($Probe -and $Suite -notin @('Comparative','Product')) { throw 'Probe requires Comparative or Product' }
if ($ReplayOf -and $Suite -ne 'Comparative') { throw 'ReplayOf requires Comparative' }
if ($Probe -and $ReplayOf) { throw 'ReplayOf compares complete comparative smoke runs' }
$env:W11_COMPARATIVE_PROBE = $Probe
$env:W11_CAMPAIGN_ROOT = if ($Suite -eq 'Campaign') { $PWD.Path }
$env:W11_PRODUCT_MATRIX = $null
$env:W11_API_PORT = $null
$env:W11_UI = $null
$replayDir = if ($ReplayOf) { (Resolve-Path ".tmp/evidence/w11/$ReplayOf/app_test").Path }
$Bin = (Resolve-Path $Bin).Path
$out = (New-Item -ItemType Directory ".tmp/evidence/w11/$Run").FullName
$tmp = (New-Item -ItemType Directory ".tmp/w11-$Run").FullName
$env:JAVA_TOOL_OPTIONS = "-Duser.timezone=UTC -XX:TieredStopAtLevel=1"
$env:DB_USERNAME = 'fixture'
$env:DB_PASSWORD = [guid]::NewGuid().ToString('N')
$env:JWT_SECRET_BASE64 = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes([guid]::NewGuid().ToString('N')))
$env:PLANNING_STRATEGY = if ($Suite -eq 'Regression') { 'WORKFLOW' } else { 'DETERMINISTIC' }
$env:PLANNING_TRACE_ENABLED = 'false'
$env:PLANNING_PROVIDER = 'disabled'
$env:W6_SPIKE_URL = $null
$env:W10_READ_AUDIT = $null
$env:E30_CAPTURE = $null
$env:BOOTSTRAP_ADMIN_USERNAME = 'w11_admin_disabled'
$env:BOOTSTRAP_ADMIN_PASSWORD = $env:DB_PASSWORD
$env:W11_ROOT = $out
$viteProcess = $null
$backend = 'BE/EduMate/EduMate'
$source = "$backend/src/main"
$tree = git status --porcelain -uall
$hashes = @{}
Get-ChildItem $source,"$backend/src/test/java","$backend/build.gradle.kts",$PSCommandPath -Recurse -File |
    Sort-Object FullName | ForEach-Object {
        $hashes[$_.FullName.Substring($PWD.Path.Length+1)] = (Get-FileHash $_.FullName).Hash
    }
if ($Suite -eq 'Product') {
    foreach ($file in (Get-ChildItem FE/scripts -Filter 'w11-*.cjs')) {
        $hashes["FE/scripts/$($file.Name)"] = (Get-FileHash $file.FullName).Hash
    }
}
@{base=(git rev-parse HEAD); feTree=(git rev-parse HEAD:FE); changes=@($tree); sources=$hashes; cpu=$env:PROCESSOR_IDENTIFIER
  os=[Environment]::OSVersion.VersionString; mysql=(& "$Bin/mysqld.exe" --no-defaults --version)
  network='loopback only'; browser=$(if ($Suite -eq 'Product') { 'Chromium C12' } else { 'NOT RUN' }); suite=$Suite; strategy=$env:PLANNING_STRATEGY; model='none / scripted offline'
  policy=(git rev-parse "HEAD:$source/java/com/uit/se/doan2/edumate/planning")
  computeSeconds=55; totalSeconds=60; matched='NOT VERIFIED'; live='NOT RUN'
} | ConvertTo-Json -Depth 4 | Set-Content "$out/environment.json" -Encoding UTF8
(Get-FileHash "$out/environment.json").Hash | Set-Content "$out/environment.sha256" -Encoding ASCII
$base = @('--no-defaults',"--datadir=$tmp/data",'--default-time-zone=+00:00')
& "$Bin/mysqld.exe" @base --initialize-insecure "--log-error=$tmp/init.log"
if ($LASTEXITCODE) { throw 'MySQL init' }
# Install a random password before opening the listener.
$root = [guid]::NewGuid().ToString('N')
@"
ALTER USER 'root'@'localhost' IDENTIFIED BY '$root';
CREATE DATABASE app_test;
CREATE DATABASE edumate_test;
CREATE USER 'fixture'@'127.0.0.1' IDENTIFIED BY '$env:DB_PASSWORD';
GRANT ALL ON app_test.* TO 'fixture'@'127.0.0.1';
GRANT SELECT ON performance_schema.data_locks TO 'fixture'@'127.0.0.1';
GRANT SELECT ON performance_schema.data_lock_waits TO 'fixture'@'127.0.0.1';
GRANT ALL ON edumate_test.* TO 'fixture'@'127.0.0.1';
"@ | Set-Content "$tmp/init.sql" -Encoding ASCII
$server = Start-Process "$Bin/mysqld.exe" -WindowStyle Hidden -PassThru -ArgumentList ($base + @(
    "--port=$Port",'--bind-address=127.0.0.1','--mysqlx=OFF',"--init-file=$tmp/init.sql","--log-error=$tmp/server.log"))
try {
    $verified = $false
    if ($Suite -eq 'Product') {
        $env:W11_PRODUCT_MATRIX = '1'
        $env:W11_API_PORT = "$ApiPort"
        $env:W11_UI = "http://127.0.0.1:$UiPort"
        $env:W6_API_PROXY_TARGET = "http://127.0.0.1:$ApiPort"
        $env:VITE_STUDYFLOW_MODE = 'api'
        $env:VITE_API_BASE_URL = '/api/v1'
        $env:REFRESH_COOKIE_SECURE = 'false'
        $vite = "$PWD/FE/node_modules/vite/dist/node/index.js".Replace('\','/')
        $viteCache = "$tmp/vite-cache".Replace('\','/')
        @"
import { createServer } from 'file:///$vite';
const server = await createServer({
  configLoader: 'runner', cacheDir: '$viteCache',
  server: { host: '127.0.0.1', port: $UiPort, strictPort: true }
});
await server.listen();
"@ | Set-Content "$tmp/vite.mjs" -Encoding UTF8
        $viteProcess = Start-Process node -WorkingDirectory "$PWD/FE" -WindowStyle Hidden -PassThru `
            -ArgumentList "$tmp/vite.mjs" -RedirectStandardOutput "$out/vite.log" -RedirectStandardError "$out/vite.err"
    }
    $env:MYSQL_PWD = $root
    for ($i=0; $i -lt 60; $i++) {
        Start-Sleep -Milliseconds 500
        if ($server.HasExited) { throw 'MySQL startup' }
        $ErrorActionPreference = "Continue"
        $path = & "$Bin/mysql.exe" --no-defaults --host=127.0.0.1 "--port=$Port" --user=root --raw -N -e 'select @@datadir' 2>$null
        $ErrorActionPreference = "Stop"
        if (!$LASTEXITCODE -and $path) { break }
    }
    if (!$path -or (Resolve-Path $path).Path.TrimEnd('\') -ne "$tmp\data") { throw 'Wrong server' }
    $verified = $true
    $env:MYSQL_PWD = $null
    Clear-Content "$tmp/init.sql"
    @"
allprojects {
    layout.buildDirectory.set(file(System.getenv("W11_ROOT") + "/build"))
    tasks.withType(Test).configureEach {
        outputs.upToDateWhen { false }
        if (System.getenv('W11_OFFLINE_JVM_GUARD_DIR')) {
            jvmArgs '-Xbootclasspath/a:' + System.getenv('W11_OFFLINE_JVM_GUARD_DIR'),
                    '-Djava.security.manager=allow',
                    '-Dw11.proxy.port=' + System.getenv('W11_OFFLINE_PROXY_PORT'),
                    '-Dw11.database.port=' + System.getenv('W11_OFFLINE_DATABASE_PORT')
        }
        doFirst {
            def argsFile = file(System.getenv("W11_DIR") + "/worker.args")
            argsFile.text = '-cp "' + classpath.asPath.replace('\\','/') + '"'
        }
        systemProperty 'java.io.tmpdir', System.getenv("W11_DIR")
        reports.junitXml.outputLocation.set(file(System.getenv("W11_DIR") + "/xml"))
    }
}
"@ | Set-Content "$tmp/w11.gradle" -Encoding ASCII
    $failed = @()
    $schemas = @('app_test')
    if ($Suite -eq 'Phase1') { $schemas += 'edumate_test' }
    foreach ($schema in $schemas) {
        $env:DB_URL = "jdbc:mysql://127.0.0.1:$Port/$schema"+'?connectionTimeZone=UTC&allowPublicKeyRetrieval=true&useSSL=false'
        $env:W11_DIR = (New-Item -ItemType Directory "$out/$schema").FullName
        Push-Location $backend
        try {
            $filters = @('--tests','*W11IntegrationTest','--tests','*W11OracleTest')
            if ($Suite -eq 'Upgrade') {
                $env:W8_UPGRADE_DB_URL = $env:DB_URL
                $filters = @('--tests','*ProgressMigrationIntegrationTest')
            } elseif ($Suite -eq 'Phase2') {
                $filters = @('--tests','*W11Phase2*')
            } elseif ($Suite -eq 'FinalIntegration') {
                $filters = @('--tests','*W11FinalIntegrationTest')
            } elseif ($Suite -in @('Comparative','Campaign','Product')) {
                $filters = @('--tests','*W11ComparativeTest','--tests','*W11OracleTest',
                    '--tests','*MultiAgentToolIsolationTest','--tests','*MultiAgentTransportCancellationTest',
                    '--tests','*MultiAgentExecutorRejectionTest',
                    '--tests','*MultiAgentPlanningStrategyTest.shutdownDuringChildRequestCannotRegisterLateCandidate*',
                    '--tests','*MultiAgentPlanningStrategyTest.rejectsMalformedNativeBatchBeforeAnyDelegation')
                if ($env:W11_INSTALL_REHEARSAL_GUARD -eq '1') {
                    $filters = @('--tests','*W11ComparativeTest')
                }
            } elseif ($Suite -eq 'Regression') {
                $filters = @()
                foreach ($name in @('PlanningApplyConcurrencyIntegrationTest','PlanningWorkerIntegrationTest',
                    'PlanningWorkerRaceIntegrationTest','PlanningQueueConsistencyIntegrationTest',
                    'ReplanApplyIntegrationTest','ProgressCommandIntegrationTest','ManualIdempotencyIntegrationTest',
                    'ArchivePreparationIntegrationTest','ArchiveReceiptFaultIntegrationTest','TaskAccessIntegrationTest',
                    'TaskApiIntegrationTest','ReplanRunApiIntegrationTest','IsolatedTestDatasourceTest',
                    'PlanningWorkerDeadlineTest','MultiAgentCriticFailureTest','MultiAgentTransportCancellationTest',
                    'MultiAgentPlanningStrategyTest','MultiAgentToolIsolationTest','SingleAgent*Test',
                    'PlanningProviderTraceTest','PlanningProviderTransportDeadlineTest','TraceRecorderTests',
                    'PlanningTraceCorrelationIntegrationTest','PlanningEngineTest','W11OracleTest')) {
                    $filters += @('--tests',"*$name")
                }
            } elseif ($schema -eq 'app_test') {
                $filters += @('--tests','*MultiAgentPlanningStrategyTest.*OverlapAtTransport*',
                    '--tests','*MultiAgentPlanningStrategyTest.shutdownDuringChildRequestCannotRegisterLateCandidate*','--tests','*MultiAgentExecutorRejectionTest',
                    '--tests','*PlanningBudgetPlannerTest','--tests','*PlanningEngineTest')
            }
            & .\gradlew.bat --offline --no-daemon --console=plain --init-script "$tmp/w11.gradle" test @filters |
                Tee-Object "$env:W11_DIR/gradle.log"
            if ($LASTEXITCODE) { $failed += $schema }
            if (!(Test-Path "$env:W11_DIR/xml/*.xml")) { throw "Missing XML $schema" }
            $checks = foreach ($file in Get-ChildItem "$env:W11_DIR/xml/*.xml") {
                $xmlSuite = ([xml](Get-Content $file.FullName -Raw -Encoding UTF8)).testsuite
                foreach ($case in $xmlSuite.testcase) {
                    $status = if ($case.failure -or $case.error) { 'FAIL' }
                              elseif ($null -ne $case.skipped) { 'NOT RUN' } else { 'PASS' }
                    [pscustomobject]@{suite=$xmlSuite.name; check=$case.name; status=$status}
                }
            }
            $checks | Export-Csv "$env:W11_DIR/results.csv" -NoTypeInformation -Encoding UTF8
            if (@($checks | Where-Object status -eq 'NOT RUN').Count) { $failed += "skipped-$schema" }
            if ($Suite -eq 'Product' -and !$Probe) {
                $cells = @($checks | Where-Object { $_.suite -like '*W11ComparativeTest' -and $_.status -eq 'PASS' })
                if ($cells.Count -ne 120) { $failed += "incomplete-product-$schema" }
                $reportScript = Join-Path (Split-Path $PSScriptRoot) 'FE/scripts/w11-product-report.cjs'
                & node $reportScript "$env:W11_DIR" "$out/report"
                if ($LASTEXITCODE) { $failed += "product-report-$schema" }
            }
            if ($Suite -in @('Comparative','Campaign') -or ($Suite -eq 'Product' -and $Probe)) {
                $probeCount = if ($Probe) { 1 } else { 12 }
                $passed = @($checks | Where-Object { $_.suite -like '*W11ComparativeTest' -and $_.status -eq 'PASS' })
                if ($passed.Count -ne $probeCount) { throw "Incomplete comparative probes $schema" }
                if ($ReplayOf) {
                    $current = @(Get-ChildItem "$env:W11_DIR/*.sha256" | Sort-Object Name)
                    $baseline = @(Get-ChildItem "$replayDir/*.sha256" | Sort-Object Name)
                    if ($current.Count -ne 50 -or (Compare-Object $current.Name $baseline.Name)) {
                        throw 'Different comparative lock inventory'
                    }
                    foreach ($file in $current) {
                        $artifact = $file.FullName -replace '\.sha256$', '.json'
                        $hash = (Get-FileHash $artifact).Hash
                        $baselineArtifact = Join-Path $replayDir (Split-Path $artifact -Leaf)
                        if ($hash -ne (Get-Content $file.FullName) -or
                            $hash -ne (Get-Content (Join-Path $replayDir $file.Name)) -or
                            $hash -ne (Get-FileHash $baselineArtifact).Hash) {
                            throw "Comparative replay mismatch $($file.Name)"
                        }
                    }
                    @{baseline=$ReplayOf; replay=$Run; locks=$current.Count; status='PASS'} |
                        ConvertTo-Json | Set-Content "$env:W11_DIR/comparative-replay.json" -Encoding UTF8
                }
            }
            if ($Suite -eq 'Phase2' -and @($checks | Where-Object suite -like '*W11Phase2*Test').Count -ne 31) {
                throw "Incomplete Phase 2 $schema"
            }
            if ($Suite -eq 'FinalIntegration' -and @($checks | Where-Object suite -like '*W11FinalIntegrationTest').Count -ne 3) {
                throw "Incomplete T09 focused integration $schema"
            }
            if ($Suite -eq 'Phase1' -and @($checks | Where-Object suite -like '*W11IntegrationTest').Count -ne 12) {
                throw "Missing W11 cases $schema"
            }
        } finally { Pop-Location }
    }
    foreach ($file in $hashes.Keys) {
        if ((Get-FileHash -LiteralPath $file).Hash -ne $hashes[$file]) { throw "Source changed $file" }
    }
    if ($failed) { throw "Failed checks $failed" }
} finally {
    if ($viteProcess -and !$viteProcess.HasExited) {
        Stop-Process -Id $viteProcess.Id
        $null = $viteProcess.WaitForExit(5000)
    }
    if (!$server.HasExited -and $verified) {
        $env:MYSQL_PWD = $root
        & "$Bin/mysqladmin.exe" --no-defaults --host=127.0.0.1 "--port=$Port" --user=root shutdown
        $env:MYSQL_PWD = $null
    }
    Clear-Content "$tmp/init.sql"
}
