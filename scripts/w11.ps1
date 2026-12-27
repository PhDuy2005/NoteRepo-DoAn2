param([Parameter(Mandatory)][ValidatePattern('^[a-zA-Z0-9_-]+$')][string]$Run,
      [Parameter(Mandatory)][string]$Bin, [int]$Port = 13411)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot)
$Bin = (Resolve-Path $Bin).Path
$out = (New-Item -ItemType Directory ".tmp/evidence/w11/$Run").FullName
$tmp = (New-Item -ItemType Directory ".tmp/w11-$Run").FullName
$env:JAVA_TOOL_OPTIONS = "-Duser.timezone=UTC -XX:TieredStopAtLevel=1"
$env:DB_USERNAME = 'fixture'
$env:DB_PASSWORD = [guid]::NewGuid().ToString('N')
$env:JWT_SECRET_BASE64 = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes([guid]::NewGuid().ToString('N')))
$env:PLANNING_STRATEGY = 'DETERMINISTIC'
$env:PLANNING_TRACE_ENABLED = 'false'
$env:W11_ROOT = $out
$backend = 'BE/EduMate/EduMate'
$source = "$backend/src/main"
$tree = git status --porcelain -uall
$hashes = @{}
Get-ChildItem $source,"$backend/src/test/java","$backend/build.gradle.kts",$PSCommandPath -Recurse -File |
    Sort-Object FullName | ForEach-Object {
        $hashes[$_.FullName.Substring($PWD.Path.Length+1)] = (Get-FileHash $_.FullName).Hash
    }
@{base=(git rev-parse HEAD); changes=@($tree); sources=$hashes; cpu=$env:PROCESSOR_IDENTIFIER
  os=[Environment]::OSVersion.VersionString; mysql=(& "$Bin/mysqld.exe" --no-defaults --version)
  network='loopback only'; browser='NOT RUN'; model='none / scripted parity only'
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
GRANT ALL ON edumate_test.* TO 'fixture'@'127.0.0.1';
"@ | Set-Content "$tmp/init.sql" -Encoding ASCII
$server = Start-Process "$Bin/mysqld.exe" -WindowStyle Hidden -PassThru -ArgumentList ($base + @(
    "--port=$Port",'--bind-address=127.0.0.1','--mysqlx=OFF',"--init-file=$tmp/init.sql","--log-error=$tmp/server.log"))
try {
    $verified = $false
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
        systemProperty 'java.io.tmpdir', System.getenv("W11_DIR")
        reports.junitXml.outputLocation.set(file(System.getenv("W11_DIR") + "/xml"))
    }
}
"@ | Set-Content "$tmp/w11.gradle" -Encoding ASCII
    $failed = @()
    foreach ($schema in 'app_test','edumate_test') {
        $env:DB_URL = "jdbc:mysql://127.0.0.1:$Port/$schema"+'?connectionTimeZone=UTC&allowPublicKeyRetrieval=true&useSSL=false'
        $env:W11_DIR = (New-Item -ItemType Directory "$out/$schema").FullName
        Push-Location $backend
        try {
            $filters = @('--tests','*W11*')
            if ($schema -eq 'app_test') {
                $filters += @('--tests','*MultiAgentPlanningStrategyTest.*OverlapAtTransport*',
                    '--tests','*MultiAgentPlanningStrategyTest.shutdownDuringChildRequestCannotRegisterLateCandidate*','--tests','*MultiAgentExecutorRejectionTest',
                    '--tests','*PlanningBudgetPlannerTest','--tests','*PlanningEngineTest')
            }
            & .\gradlew.bat --offline --no-daemon --console=plain --init-script "$tmp/w11.gradle" test @filters |
                Tee-Object "$env:W11_DIR/gradle.log"
            if ($LASTEXITCODE) { $failed += $schema }
            if (!(Test-Path "$env:W11_DIR/xml/*.xml")) { throw "Missing XML $schema" }
            $checks = foreach ($file in Get-ChildItem "$env:W11_DIR/xml/*.xml") {
                $suite = ([xml](Get-Content $file.FullName -Raw -Encoding UTF8)).testsuite
                foreach ($case in $suite.testcase) {
                    $status = if ($case.failure -or $case.error) { 'FAIL' }
                              elseif ($null -ne $case.skipped) { 'NOT RUN' } else { 'PASS' }
                    [pscustomobject]@{suite=$suite.name; check=$case.name; status=$status}
                }
            }
            $checks | Export-Csv "$env:W11_DIR/results.csv" -NoTypeInformation -Encoding UTF8
            if (@($checks | Where-Object suite -like '*W11IntegrationTest').Count -ne 12) {
                throw "Missing W11 cases $schema"
            }
        } finally { Pop-Location }
    }
    foreach ($file in $hashes.Keys) {
        if ((Get-FileHash -LiteralPath $file).Hash -ne $hashes[$file]) { throw "Source changed $file" }
    }
    if ($failed) { throw "Failed checks $failed" }
} finally {
    if (!$server.HasExited -and $verified) {
        $env:MYSQL_PWD = $root
        & "$Bin/mysqladmin.exe" --no-defaults --host=127.0.0.1 "--port=$Port" --user=root shutdown
        $env:MYSQL_PWD = $null
    }
    Clear-Content "$tmp/init.sql"
}
