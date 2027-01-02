param([switch]$IncludeRelease)

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'build-common.ps1')

$project = Split-Path -Parent $PSScriptRoot
$build = New-DoubaoBuildCopy $project
try {
    $env:JAVA_HOME = Get-DoubaoJavaHome
    $gradle = Get-DoubaoGradleBat $build.Path
    $tasks = @(':app:testDebugUnitTest', ':app:lintRelease')
    if ($IncludeRelease) { $tasks += ':app:assembleRelease' }
    & $gradle -p $build.Path @tasks --no-daemon --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Verification failed ($LASTEXITCODE)" }
} finally {
    Remove-DoubaoBuildCopy $build
}
