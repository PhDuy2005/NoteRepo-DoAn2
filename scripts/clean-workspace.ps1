#requires -Version 5.1
<#
.SYNOPSIS
Preview ignored build artifacts and scratch files. Only -Apply deletes files.
.DESCRIPTION
Targets Java class files and compiler state, selected Gradle caches, TypeScript
build info, Python bytecode and simple *.tmp files directly in .tmp/scratch.
Reserve .tmp/scratch for disposable files. Keep reports under .tmp/evidence.
File selection is based on paths, not a scan of file contents.

Stop builds and local apps first. An exclusive open detects locked files, but a
running app can still depend on files it has closed. Use -Verbose for each path.
The age filter uses last write time in UTC. No directory is removed.
.PARAMETER SkipBackendBuild
Keep the backend's build directory when EduMate is running from compiled classes.
.EXAMPLE
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\scripts\clean-workspace.ps1
.EXAMPLE
.\scripts\clean-workspace.ps1 -OlderThanDays 7
.EXAMPLE
.\scripts\clean-workspace.ps1 -OlderThanDays 7 -Apply
#>
[CmdletBinding(SupportsShouldProcess)]
param(
    [switch] $Apply,
    [switch] $SkipBackendBuild,
    [ValidateRange(0, 36500)] [int] $OlderThanDays = 0
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$root = [IO.Directory]::GetParent($PSScriptRoot).FullName
if ($env:GIT_DIR -or $env:GIT_WORK_TREE -or $env:GIT_INDEX_FILE) {
    throw 'Unset Git directory, worktree and index overrides before cleaning.'
}
$top = git -C $root rev-parse --show-toplevel
if ($LASTEXITCODE -ne 0 -or [IO.Path]::GetFullPath($top) -ne $root) {
    throw 'The parent of scripts must be the Git checkout root.'
}

# Never cross a junction, symbolic link, nested repository or worktree.
$checkedDirectories = @{}
function Test-CleanupDirectory([string] $Directory) {
    $start = $Directory
    while ($Directory -ne $root) {
        if (-not $Directory -or -not [IO.Directory]::Exists($Directory)) { return $false }
        if (!$Apply -and $checkedDirectories.ContainsKey($Directory)) { break }
        if ([IO.File]::GetAttributes($Directory) -band [IO.FileAttributes]::ReparsePoint) { return $false }
        $marker = [IO.Path]::Combine($Directory, '.git')
        if ([IO.File]::Exists($marker) -or [IO.Directory]::Exists($marker)) { return $false }
        $Directory = [IO.Path]::GetDirectoryName($Directory)
    }
    if (!$Apply) { $checkedDirectories[$start] = $true }
    return $true
}

# Each scope has an anchored, relative filename pattern. Do not infer safety
# from the age of a directory, its Git ignore status or a generic .bin suffix.
$build = '^(classes/java/(main|test)/([\w$]+/)*[\w$]+\.class|tmp/compile(Test)?Java/previous-compilation-data\.bin)$'
$cache = '^\d+(\.\d+)+/(executionHistory/executionHistory|fileChanges/last-build|fileHashes/(fileHashes|resourceHashesCache))\.bin$'
$bytecode = '^[\w-]+\.cpython-\d+(\.opt-\d+)?\.pyc$'
$backend = 'BE/EduMate/EduMate'
$rules = @{
    "$backend/build" = $build
    "$backend/build-w4-verify" = $build
    "$backend/.gradle" = $cache
    "$backend/.tmp/multi-agent-test-cache" = $cache
    'FE/node_modules/.tmp' = '^tsconfig\.(app|node)\.tsbuildinfo$'
    '.tmp/scratch' = '^[\w-]+\.tmp$'
}
if ($SkipBackendBuild) {
    $rules.Remove("$backend/build")
    Write-Output "Excluded: $backend/build"
}
foreach ($parent in '.tmp', 'scripts', 'FE/scripts', "$backend/scripts", "$backend/.tmp") {
    $rules["$parent/__pycache__"] = $bytecode
}
$tempRoot = Join-Path $root '.tmp'
if (Test-CleanupDirectory $tempRoot) {
    foreach ($dir in Get-ChildItem -LiteralPath $tempRoot -Directory) {
        if ($dir.Name -notmatch '^w\d+(-[a-z0-9]+)+$' -or
            $dir.Name -match 'evidence|mysql|database|backup|trace|secret|credential|password|local-data|-db-') { continue }
        $scope = ".tmp/$($dir.Name)"
        if ($dir.Name -match '-build(-role-limit)?$') { $rules[$scope] = $build }
        elseif ($dir.Name -eq 'w63-integration-separate-cache') {
            $rules["$scope/build"] = $build
            $rules["$scope/project-cache"] = $cache
        }
        elseif ($dir.Name -match '-cache$') { $rules[$scope] = $cache }
    }
}

$scopes = @($rules.Keys | Where-Object { Test-CleanupDirectory (Join-Path $root $_) })
if (!$scopes.Count) { Write-Output 'No cleanup scopes found.'; return }
# Ask Git for ignored AND untracked files. Discard quoted/escaped output.
$paths = git -C $root --literal-pathspecs ls-files --others --ignored --exclude-standard -- @scopes
if ($LASTEXITCODE -ne 0) { throw 'Cannot verify ignored files. Cleanup cancelled.' }

# Gradle can keep a separate lock open while the data file is closed.
$busy = @{}
foreach ($path in $paths) {
    if ($path -notmatch '^([\w./-]+)/(\d+(\.\d+)+/[\w-]+|buildOutputCleanup)/[\w-]+\.lock$') { continue }
    $scope = $Matches[1]
    if ($rules[$scope] -ne $cache) { continue }
    $lock = [IO.FileInfo]::new([IO.Path]::Combine($root, $path))
    try {
        if (!(Test-CleanupDirectory $lock.DirectoryName) -or ($lock.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
            $busy[$scope] = $true
            continue
        }
        $lock.Open([IO.FileMode]::Open, [IO.FileAccess]::Read, [IO.FileShare]::None).Dispose()
    } catch {
        $busy[$scope] = $true
    }
}

$cutoff = [datetime]::UtcNow.AddDays(-$OlderThanDays)
$mode = if ($Apply -and !$WhatIfPreference) { 'Removed' } else { 'Preview' }
$stats = @{}
$skipped = 0
$recent = 0
foreach ($path in $paths) {
    if ($path -notmatch '^[a-zA-Z0-9_.$/-]+$' -or $path -match '(^|/)\.\.?(/|$)') { continue }
    $scope = $path
    while ($scope.Contains('/') -and !$rules.ContainsKey($scope)) {
        $scope = $scope.Substring(0, $scope.LastIndexOf('/'))
    }
    if (!$rules.ContainsKey($scope) -or $path.Length -le $scope.Length) { continue }
    $name = $path.Substring($scope.Length + 1)
    if ($name -notmatch $rules[$scope] -or
        $name -match '(^|/)(evidence|local-data|credentials?|secrets?|database|mysql|backup|db)/' -or
        ($scope -eq '.tmp/scratch' -and $name -match 'env|pass|cred|auth|cookie|secret|token|key|backup|evidence|database|sql|db|dump')) { continue }

    try {
        if ($busy.ContainsKey($scope)) { $skipped++; continue }
        $file = [IO.FileInfo]::new([IO.Path]::Combine($root, $path))
        if (!(Test-CleanupDirectory $file.DirectoryName)) { $skipped++; continue }
        if (!$file.Exists -or ($file.Attributes -band [IO.FileAttributes]'ReparsePoint, ReadOnly, Hidden, System')) {
            $skipped++
            continue
        }
        if ($OlderThanDays -and $file.LastWriteTimeUtc -ge $cutoff) { $recent++; continue }
        $bytes = $file.Length
        $stream = $file.Open([IO.FileMode]::Open, [IO.FileAccess]::Read, [IO.FileShare]::None)
        $stream.Dispose()
        if ($Apply -and $PSCmdlet.ShouldProcess($file.FullName, 'Remove generated file')) {
            Remove-Item -LiteralPath $file.FullName -Confirm:$false
        } elseif ($mode -eq 'Removed') {
            $skipped++
            continue
        }
    } catch {
        $skipped++
        Write-Warning "Skipped $path ($($_.Exception.Message))"
        continue
    }
    Write-Verbose "$mode $path ($bytes bytes)"
    if (!$stats.ContainsKey($scope)) { $stats[$scope] = @{ Files = 0; Bytes = 0L } }
    $stats[$scope].Files++
    $stats[$scope].Bytes += $bytes
}

$count = 0
$size = 0L
foreach ($scope in $stats.Keys | Sort-Object) {
    $count += $stats[$scope].Files
    $size += $stats[$scope].Bytes
    '{0,6} files  {1,9:N2} MiB  {2}' -f $stats[$scope].Files, ($stats[$scope].Bytes / 1MB), $scope
}
'{0}: {1} files ({2:N2} MiB). Too recent: {3}. Skipped: {4}.' -f $mode, $count, ($size / 1MB), $recent, $skipped
if (!$Apply) { 'No files changed. Use -Verbose to inspect paths or -Apply to delete.' }
