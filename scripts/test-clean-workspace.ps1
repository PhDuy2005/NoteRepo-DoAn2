#requires -Version 5.1
# Run the real cleaner only in a new, disposable Git checkout.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
if ($env:GIT_DIR -or $env:GIT_WORK_TREE -or $env:GIT_INDEX_FILE) { throw 'Unexpected Git environment.' }
$root = [IO.Directory]::GetParent($PSScriptRoot).FullName
$temp = [IO.Directory]::CreateDirectory((Join-Path $root '.tmp'))
if ($temp.Attributes -band [IO.FileAttributes]::ReparsePoint) { throw 'Unexpected .tmp link.' }
$name = 'clean-workspace-test-' + [guid]::NewGuid().ToString('N')
$fixture = Join-Path $temp.FullName $name
$repo = Join-Path $fixture 'repo'
$cleaner = Join-Path $repo 'scripts/clean-workspace.ps1'
$junction = Join-Path $repo '.tmp/w8-link-build'

function Assert-FixtureFiles([string[]] $Names, [bool] $Expected) {
    foreach ($item in $Names) {
        if ([IO.File]::Exists((Join-Path $repo $item)) -ne $Expected) {
            throw "Unexpected file state for $item (expected exists = $Expected)"
        }
    }
}

$old = @(
    '.tmp/scratch/old.tmp', '.tmp/__pycache__/probe.cpython-312.pyc',
    '.tmp/w7-qa-build/classes/java/test/com/example/Check$Inner.class',
    '.tmp/w7-qa-build/tmp/compileJava/previous-compilation-data.bin',
    '.tmp/w7-qa-cache/9.9.3/fileHashes/fileHashes.bin',
    'FE/node_modules/.tmp/tsconfig.app.tsbuildinfo'
)
$fresh = '.tmp/scratch/fresh.tmp'
$locked = '.tmp/scratch/locked.tmp'
$lock = '.tmp/w8-qa-cache/9.9.3/fileHashes/fileHashes.lock'
$cache = '.tmp/w8-qa-cache/9.9.3/fileHashes/fileHashes.bin'
$live = 'BE/EduMate/EduMate/build/classes/java/main/Live.class'
$keep = @(
    '.tmp/scratch/tracked.tmp', '.tmp/scratch/.env.tmp', '.tmp/scratch/password.tmp',
    '.tmp/scratch/key.tmp', '.tmp/scratch/notes.txt', '.tmp/unknown.tmp',
    '.tmp/evidence/W10/run/output.tmp', '.tmp/w7-qa-build/reports/report.xml',
    '.tmp/w7-qa-build/trace-evidence/record.json', '.tmp/w7-qa-build/libs/app.jar',
    '.tmp/w7-qa-build/classes/java/main/evidence/Keep.class',
    '.tmp/w8-db-build/classes/java/test/Keep.class',
    '.tmp/w8-worktree-build/.git', '.tmp/w8-worktree-build/classes/java/main/Keep.class',
    '.tmp/w8-qa-build/classes/java/test/nested/.git', '.tmp/w8-qa-build/classes/java/test/nested/Keep.class',
    '.tmp/data.sql', 'local-data/mysql/ibdata1', 'BE/EduMate/EduMate/.env.w6-worker-verify',
    'BE/EduMate/EduMate/build/classes/java/main/Unignored.class', $lock
)
$handle = $gradle = $null
[void](New-Item -ItemType Directory -Path $fixture)
try {
    git init --quiet $repo
    if ($LASTEXITCODE) { throw 'Fixture git init failed.' }
    [IO.File]::WriteAllLines((Join-Path $repo '.gitignore'), [string[]]@('.tmp/', 'node_modules/', 'local-data/', '.env*', $live))
    $all = $old + $keep + $fresh + $locked + $cache + $live
    foreach ($item in $all) {
        $path = Join-Path $repo $item
        [void][IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($path))
        [IO.File]::WriteAllText($path, 'sample')
        if ($item -ne $fresh) { [IO.File]::SetLastWriteTimeUtc($path, [datetime]::UtcNow.AddDays(-10)) }
    }
    [void][IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($cleaner))
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'clean-workspace.ps1') -Destination $cleaner
    git -C $repo add -f -- .tmp/scratch/tracked.tmp
    if ($LASTEXITCODE) { throw 'Could not stage the tracked fixture.' }

    $outside = Join-Path $fixture 'outside'
    $sentinel = Join-Path $outside 'classes/java/main/Outside.class'
    [void][IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($sentinel))
    [IO.File]::WriteAllText($sentinel, 'outside')
    [void](New-Item -ItemType Junction -Path $junction -Target $outside)
    $handle = [IO.File]::Open((Join-Path $repo $locked), 'Open', 'Read', 'None')
    $gradle = [IO.File]::Open((Join-Path $repo $lock), 'Open', 'Read', 'None')

    $preview = & $cleaner -WarningAction SilentlyContinue
    if (!($preview -match '^Preview: 8 files ')) { throw "Preview mismatch: $preview" }
    Assert-FixtureFiles $all $true
    $null = & $cleaner -Apply -WhatIf -WarningAction SilentlyContinue
    Assert-FixtureFiles $all $true
    $null = & $cleaner -Apply -SkipBackendBuild -OlderThanDays 7 -WarningAction SilentlyContinue
    Assert-FixtureFiles $old $false
    Assert-FixtureFiles ($keep + $fresh + $locked + $cache + $live) $true
    $handle.Dispose()
    $gradle.Dispose()
    $null = & $cleaner -Apply
    Assert-FixtureFiles ($old + $fresh + $locked + $cache + $live) $false
    Assert-FixtureFiles $keep $true
    if ([IO.File]::ReadAllText($sentinel) -ne 'outside') { throw 'Junction target changed.' }
    if (!((& $cleaner -Apply) -match '^Removed: 0 files ')) { throw 'Second cleanup should be empty.' }
    'PASS: preview, WhatIf, age filter, apply, locks, Git, protected paths, SkipBackendBuild, junction and repeat run.'
} finally {
    if ($handle) { $handle.Dispose() }
    if ($gradle) { $gradle.Dispose() }
    if ([IO.Directory]::Exists($junction)) { [IO.Directory]::Delete($junction) }
    $resolved = (Resolve-Path -LiteralPath $fixture).ProviderPath
    if ($resolved -ne [IO.Path]::Combine($root, '.tmp', $name)) { throw 'Unexpected fixture path.' }
    Remove-Item -LiteralPath $resolved -Recurse -Force
}
