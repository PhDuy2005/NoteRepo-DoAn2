param(
    [Parameter(Mandatory = $true)]
    [string] $Image
)

$ErrorActionPreference = 'Stop'
$suffix = [guid]::NewGuid().ToString('N').Substring(0, 12)
$network = "w11-l02-$suffix"
$proxy = "$network-proxy"
$caller = "$network-caller"
$mount = "type=bind,source=$PSScriptRoot,target=/harness,readonly"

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
    $callerOutput = Invoke-Docker run --rm --pull never --name $caller --network $network --cap-drop ALL --security-opt no-new-privileges --read-only --user 1000:1000 --mount $mount $Image node /harness/isolation.cjs probe $hostAddress
    $serverOutput = Invoke-Docker logs $proxy
    $callerOutput
    $serverOutput

    $expected = $callerOutput | ConvertFrom-Json
    $observed = @($serverOutput | ForEach-Object { $_ | ConvertFrom-Json })
    $ingress = @($observed | Where-Object event -eq 'ingress')
    $upstream = @($observed | Where-Object event -eq 'upstream')
    if ($ingress.Count -ne 1 -or $upstream.Count -ne 1 -or $ingress[0].id -ne $expected.id -or
        $upstream[0].id -ne $expected.id -or $upstream[0].path -ne $expected.expectedUpstreamPath -or
        $upstream[0].counters.campaign -ne 1) {
        throw 'Unexpected physical dispatch count, dispatch ID or route'
    }
    'PASS C-T02 isolated egress'
}
finally {
    docker rm -f $proxy 2>$null | Out-Null
    docker network rm $network 2>$null | Out-Null
}
