$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$gradleText = Get-Content -LiteralPath (Join-Path $project 'app/build.gradle') -Raw -Encoding UTF8
if ($gradleText -notmatch "versionName +'([^']+)'") { throw 'versionName not found' }
$version = $Matches[1]
# Build in a fresh ASCII-only directory. Leave the original signing files and older releases in place.
$buildProject = $project
if ($project.ToCharArray().Where({[int]$_ -gt 127}).Count -gt 0) {
    $buildProject = Join-Path 'D:/DSH-gongzuo' ("DoubaoGestureLSP-" + [Guid]::NewGuid().ToString('N'))
    Write-Host "Building in $buildProject"
    robocopy $project $buildProject /E /XD .git build .gradle dist keystore __pycache__ /NFL /NDL /NJH /NJS /NP | Out-Null
    if ($LASTEXITCODE -ge 8) { throw 'Failed to copy sources to ASCII build directory' }
}
$javaHome = 'D:\tools\jdk\jdk-21.0.13.1+2'
if (-not (Test-Path -LiteralPath $javaHome)) {
    $javaHome = 'D:\Android\Android Studio\jbr'
}
$sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$buildTools = Join-Path $sdk 'build-tools\37.0.0'
$gradle = 'D:\tools\gradle\gradle-9.3.0\bin\gradle.bat'
if (-not (Test-Path -LiteralPath $gradle)) {
    $gradle = 'D:\DSH-gongzuo\toolchain\gradle\gradle-9.3.0\bin\gradle.bat'
}
if (-not (Test-Path -LiteralPath $gradle)) { throw 'Gradle 9.3.0 not found (expected D:\tools\gradle or D:\DSH-gongzuo\toolchain)' }
$keyDir = Join-Path $project 'keystore'
$keystore = Join-Path $keyDir 'doubao-gesture-release.jks'
$properties = Join-Path $keyDir 'keystore.properties'
New-Item -ItemType Directory -Force $keyDir, (Join-Path $project 'dist') | Out-Null

if (-not (Test-Path -LiteralPath $keystore)) {
    $password = [Guid]::NewGuid().ToString('N')
    "storePassword=$password`nkeyPassword=$password`nkeyAlias=doubao-gesture" |
        Set-Content -LiteralPath $properties -Encoding ASCII
    & "$javaHome\bin\keytool.exe" -genkeypair -v -keystore $keystore -alias doubao-gesture `
        -keyalg RSA -keysize 3072 -validity 10000 -storepass $password -keypass $password `
        -dname 'CN=Doubao Gesture LSP Module, OU=Local, O=Local, L=Local, ST=Local, C=CN'
    if ($LASTEXITCODE -ne 0) { throw 'Keystore generation failed' }
}

$config = @{}
Get-Content -LiteralPath $properties | ForEach-Object {
    $key, $value = $_ -split '=', 2
    $config[$key] = $value
}
$env:JAVA_HOME = $javaHome
& $gradle -p $buildProject :app:testDebugUnitTest :app:lintRelease :app:assembleRelease --no-daemon --console=plain
if ($LASTEXITCODE -ne 0) { throw 'Release build failed' }

$unsigned = Join-Path $project "dist\DoubaoGestureLSP-$version-unsigned.apk"
$signed = Join-Path $project "dist\DoubaoGestureLSP-$version.apk"
$aligned = "$signed.unaligned"
Copy-Item -LiteralPath (Join-Path $buildProject 'app\build\outputs\apk\release\app-release-unsigned.apk') `
    -Destination $unsigned -Force
& "$buildTools\zipalign.exe" -f -p 4 $unsigned $aligned
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }
try {
    $env:DOUBAO_STORE_PASS = $config.storePassword
    $env:DOUBAO_KEY_PASS = $config.keyPassword
    & "$buildTools/apksigner.bat" sign --ks $keystore --ks-key-alias $config.keyAlias `
        --ks-pass env:DOUBAO_STORE_PASS --key-pass env:DOUBAO_KEY_PASS `
        --out $signed $aligned
    if ($LASTEXITCODE -ne 0) { throw 'APK signing failed' }
} finally {
    $env:DOUBAO_STORE_PASS = $null
    $env:DOUBAO_KEY_PASS = $null
}
Remove-Item -LiteralPath $aligned -Force
& "$buildTools\apksigner.bat" verify --verbose --print-certs $signed
if ($LASTEXITCODE -ne 0) { throw 'APK verification failed' }
& "$buildTools\zipalign.exe" -c -v 4 $signed
if ($LASTEXITCODE -ne 0) { throw 'zipalign verification failed' }
Get-FileHash -Algorithm SHA256 $signed

