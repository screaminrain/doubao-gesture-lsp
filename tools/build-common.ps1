function Get-DoubaoJavaHome {
    $candidates = @($env:JAVA_HOME, 'D:\tools\jdk\jdk-21.0.13.1+2',
        'D:\Android\Android Studio\jbr',
        (Join-Path $env:LOCALAPPDATA 'Programs\Android Studio\jbr'))
    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path -LiteralPath (Join-Path $candidate 'bin\java.exe'))) {
            return $candidate
        }
    }
    throw 'JDK 17+ not found; set JAVA_HOME'
}

function Get-DoubaoAndroidSdk {
    $candidates = @($env:ANDROID_SDK_ROOT, $env:ANDROID_HOME,
        (Join-Path $env:LOCALAPPDATA 'Android\Sdk'))
    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path -LiteralPath $candidate)) {
            return $candidate
        }
    }
    throw 'Android SDK not found; set ANDROID_HOME'
}

function Get-DoubaoBuildTools {
    param([Parameter(Mandatory = $true)][string]$Sdk)
    $root = Join-Path $Sdk 'build-tools'
    $version = Get-ChildItem -LiteralPath $root -Directory |
        Where-Object { $_.Name -match '^\d+(\.\d+)+$' } |
        Sort-Object { [version]$_.Name } -Descending |
        Select-Object -First 1
    if (-not $version) { throw "No Android build-tools found under $root" }
    return $version.FullName
}

function Get-DoubaoGradleBat {
    param([Parameter(Mandatory = $true)][string]$Project)
    $wrapper = Join-Path $Project 'gradlew.bat'
    if (Test-Path -LiteralPath $wrapper) { return $wrapper }
    $candidates = @(
        $(if ($env:GRADLE_HOME) { Join-Path $env:GRADLE_HOME 'bin\gradle.bat' }),
        'D:\tools\gradle\gradle-9.3.0\bin\gradle.bat',
        'D:\DSH-gongzuo\toolchain\gradle\gradle-9.3.0\bin\gradle.bat')
    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path -LiteralPath $candidate)) { return $candidate }
    }
    throw 'Gradle wrapper not found; restore gradlew.bat or set GRADLE_HOME'
}

function New-DoubaoBuildCopy {
    param([Parameter(Mandatory = $true)][string]$Project)
    $hasNonAscii = $Project.ToCharArray().Where({ [int]$_ -gt 127 }).Count -gt 0
    if (-not $hasNonAscii) {
        return [pscustomobject]@{ Path = $Project; Root = $null; Temporary = $false }
    }
    $roots = @($env:DOUBAO_ASCII_BUILD_ROOT,
        $(if ($env:PUBLIC) { Join-Path $env:PUBLIC 'DoubaoGestureLSP-build' }),
        (Join-Path $env:SystemDrive 'DoubaoGestureLSP-build'))
    $root = $null
    foreach ($candidate in $roots) {
        if (-not $candidate) { continue }
        if ($candidate.ToCharArray().Where({ [int]$_ -gt 127 }).Count -gt 0) { continue }
        try {
            New-Item -ItemType Directory -Force -Path $candidate | Out-Null
            $root = (Resolve-Path -LiteralPath $candidate).Path
            break
        } catch {
        }
    }
    if (-not $root) {
        throw 'No writable ASCII build root; set DOUBAO_ASCII_BUILD_ROOT'
    }
    $copy = Join-Path $root ('DoubaoGestureLSP-' + [Guid]::NewGuid().ToString('N'))
    Write-Host "Staging build in $copy"
    robocopy $Project $copy /E /XD .git build .gradle dist keystore __pycache__ /NFL /NDL /NJH /NJS /NP | Out-Null
    if ($LASTEXITCODE -ge 8) { throw 'Failed to copy sources to ASCII build directory' }
    return [pscustomobject]@{ Path = $copy; Root = $root; Temporary = $true }
}

function Remove-DoubaoBuildCopy {
    param($Build)
    if (-not $Build -or -not $Build.Temporary) { return }
    $root = [IO.Path]::GetFullPath($Build.Root).TrimEnd('\') + '\'
    $copy = [IO.Path]::GetFullPath($Build.Path)
    $leaf = Split-Path -Leaf $copy
    if ($copy.StartsWith($root, [StringComparison]::OrdinalIgnoreCase) -and
        $leaf -match '^DoubaoGestureLSP-[0-9a-f]{32}$') {
        Remove-Item -LiteralPath $copy -Recurse -Force
    }
}
