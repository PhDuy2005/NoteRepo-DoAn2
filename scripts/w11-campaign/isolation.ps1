param(
    [Parameter(Mandatory = $true)]
    [string] $Image,
    [string] $JavaImage,
    [string] $JavaRunRoot
)

$ErrorActionPreference = 'Stop'
$suffix = [guid]::NewGuid().ToString('N').Substring(0, 12)
$network = "w11-l02-$suffix"
$proxy = "$network-proxy"
$caller = "$network-caller"
$mount = "type=bind,source=$PSScriptRoot,target=/harness,readonly"
if ([bool]$JavaImage -ne [bool]$JavaRunRoot) { throw 'Specify both JavaImage and JavaRunRoot' }

function Invoke-Docker {
    docker @args
    if ($LASTEXITCODE -ne 0) { throw "Docker command failed ($LASTEXITCODE): $args" }
}

try {
    $null = Invoke-Docker network create --internal --ipv6=false --opt com.docker.network.bridge.gateway_mode_ipv4=isolated $network
    $null = Invoke-Docker run --detach --pull never --name $proxy --network $network --cap-drop ALL --security-opt no-new-privileges --read-only --user 1000:1000 --mount $mount $Image node /harness/isolation.cjs serve
    $ready = $false
    for ($i = 0; $i -lt 40; $i++) {
        if ((Invoke-Docker logs $proxy) -match '"event":"ready"') {
            $ready = $true
            break
        }
        Start-Sleep -Milliseconds 250
    }
    if (!$ready) { throw 'Campaign proxy did not start' }
    $hostAddress = Invoke-Docker inspect --format '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' $proxy
    $callerArgs = @('run','--rm','--pull','never','--name',$caller,'--network',$network,
        '--cap-drop','ALL','--security-opt','no-new-privileges','--read-only','--user','1000:1000')
    if ($JavaImage) {
        $runRoot = (Resolve-Path -LiteralPath $JavaRunRoot).Path
        $downloadCache = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $env:USERPROFILE '.gradle' }
        $cache = (Resolve-Path -LiteralPath (Join-Path $downloadCache 'caches/modules-2/files-2.1')).Path
        $classesPrefix = "$($runRoot.Replace('\','/'))/build/"
        $cachePrefix = "$($cache.Replace('\','/'))/"
        $workerArgs = (Get-Content -LiteralPath "$runRoot/app_test/worker.args" -Raw).Trim()
        if (!$workerArgs.StartsWith('-cp "') -or !$workerArgs.EndsWith('"')) { throw 'Unexpected Java classpath format' }
        $entries = $workerArgs.Substring(5, $workerArgs.Length - 6).Split(';')
        $classPath = foreach ($entry in $entries) {
            if ($entry.StartsWith($classesPrefix, [StringComparison]::OrdinalIgnoreCase)) {
                '/java-build/' + $entry.Substring($classesPrefix.Length)
            } elseif ($entry.StartsWith($cachePrefix, [StringComparison]::OrdinalIgnoreCase)) {
                '/java-deps/' + $entry.Substring($cachePrefix.Length)
            } else {
                throw "Classpath entry outside the test build or dependency cache"
            }
        }
        ('-cp "' + ($classPath -join ':') + '"') | Set-Content -LiteralPath "$runRoot/java-docker.args" -Encoding ASCII
        $callerArgs += @('--mount', "type=bind,source=$runRoot/build,target=/java-build,readonly",
            '--mount', "type=bind,source=$cache,target=/java-deps,readonly",
            '--mount', "type=bind,source=$runRoot/java-docker.args,target=/java-docker.args,readonly",
            '--entrypoint', 'java', $JavaImage, '@/java-docker.args',
            'com.uit.se.doan2.edumate.planning.provider.W11CampaignIsolationProbe', $hostAddress)
    } else {
        $callerArgs += @('--mount', $mount, $Image, 'node', '/harness/isolation.cjs', 'probe', $hostAddress)
    }
    $callerOutput = Invoke-Docker @callerArgs
    $serverOutput = Invoke-Docker logs $proxy
    $callerOutput
    $serverOutput

    $callerRecords = @($callerOutput | Where-Object { $_ -match '"event":"caller"' })
    if ($callerRecords.Count -ne 1) { throw 'Missing unique caller evidence' }
    $expected = $callerRecords[0] | ConvertFrom-Json
    $observed = @($serverOutput | ForEach-Object { $_ | ConvertFrom-Json })
    $ingress = @($observed | Where-Object event -eq 'ingress')
    $upstream = @($observed | Where-Object event -eq 'upstream')
    $stops = @($observed | Where-Object event -eq 'stop')
    if ($ingress.Count -ne 1 -or $upstream.Count -ne 1 -or $ingress[0].id -ne $expected.id -or
        $upstream[0].id -ne $expected.id -or $upstream[0].path -ne $expected.expectedUpstreamPath -or
        $upstream[0].counters.campaign -ne 1 -or $upstream[0].gatewayCredentialMatches -ne $true) {
        throw 'Unexpected physical dispatch count, dispatch ID, route or gateway credential'
    }
    if ($stops.Count -ne 1 -or $stops[0].reason -ne 'UNEXPECTED_PROVIDER_ERROR' -or
        $stops[0].resources.campaign.input -ne '2' -or $stops[0].resources.campaign.output -ne '1' -or
        $stops[0].dispatches -ne 1) {
        throw 'Unexpected provider fault did not stop the campaign after recording usage'
    }
    'PASS isolated egress and unexpected provider error stop'
}
finally {
    docker rm -f $proxy 2>$null | Out-Null
    docker network rm $network 2>$null | Out-Null
}
