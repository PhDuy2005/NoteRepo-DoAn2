param(
    [Parameter(Mandatory = $true)][string] $EvidenceDirectory,
    [int] $ProxyPort = 19380,
    [int] $DatabasePort = 19381,
    [int] $DeniedPort = 19382
)
$ErrorActionPreference = 'Stop'
if (@($ProxyPort, $DatabasePort, $DeniedPort | Select-Object -Unique).Count -ne 3) {
    throw 'Probe ports must be distinct'
}
$workspace = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$evidenceRoot = (Resolve-Path (Join-Path $workspace '.tmp/evidence/w11')).Path
$output = [System.IO.Path]::GetFullPath((Join-Path $workspace $EvidenceDirectory))
if (!$output.StartsWith($evidenceRoot + [System.IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) {
    throw 'Evidence directory must be inside .tmp/evidence/w11'
}
if (Test-Path -LiteralPath $output) { throw 'Evidence directory must be fresh' }
New-Item -ItemType Directory -Path $output | Out-Null
$source = Join-Path $PSScriptRoot 'native-isolation'
$ErrorActionPreference = 'Continue'
& javac -d $output (Join-Path $source 'W11NetworkGuard.java') (Join-Path $source 'W11NetworkGuardProbe.java') 2>&1 |
    Tee-Object -FilePath (Join-Path $output 'compile.log')
$ErrorActionPreference = 'Stop'
if ($LASTEXITCODE -ne 0) { throw 'JVM guard compilation failed' }
$listeners = @()
try {
    foreach ($port in @($ProxyPort, $DatabasePort, $DeniedPort)) {
        $listener = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback, $port)
        $listener.Start()
        $listeners += $listener
    }
    $ErrorActionPreference = 'Continue'
    & java "-Xbootclasspath/a:$output" '-Djava.security.manager=W11NetworkGuard' "-Dw11.proxy.port=$ProxyPort" `
        "-Dw11.database.port=$DatabasePort" -cp $output W11NetworkGuardProbe $ProxyPort $DatabasePort $DeniedPort 2>&1 |
        Tee-Object -FilePath (Join-Path $output 'probe.log')
    $ErrorActionPreference = 'Stop'
    if ($LASTEXITCODE -ne 0) { throw 'JVM guard probe failed' }
} finally {
    foreach ($listener in $listeners) { $listener.Stop() }
}
Write-Output 'JVM-only rehearsal check passed; OS egress isolation remains unverified.'
