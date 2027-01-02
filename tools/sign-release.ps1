$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'build-common.ps1')

$project = Split-Path -Parent $PSScriptRoot
$gradleText = Get-Content -LiteralPath (Join-Path $project 'app/build.gradle') -Raw -Encoding UTF8
if ($gradleText -notmatch "versionName +'([^']+)'") { throw 'versionName not found' }
$version = $Matches[1]
$build = New-DoubaoBuildCopy $project
$aligned = $null
$oldStorePassword = $env:DOUBAO_STORE_PASS
$oldKeyPassword = $env:DOUBAO_KEY_PASS

try {
    $javaHome = Get-DoubaoJavaHome
    $sdk = Get-DoubaoAndroidSdk
    $buildTools = Get-DoubaoBuildTools $sdk
    $gradle = Get-DoubaoGradleBat $build.Path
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
    & $gradle -p $build.Path :app:testDebugUnitTest :app:lintRelease :app:assembleRelease `
        --no-daemon --console=plain
    if ($LASTEXITCODE -ne 0) { throw 'Release build failed' }

    $unsigned = Join-Path $project "dist\DoubaoGestureLSP-$version-unsigned.apk"
    $signed = Join-Path $project "dist\DoubaoGestureLSP-$version.apk"
    $aligned = "$signed.unaligned"
    Copy-Item -LiteralPath (Join-Path $build.Path 'app\build\outputs\apk\release\app-release-unsigned.apk') `
        -Destination $unsigned -Force
    & "$buildTools\zipalign.exe" -f -p 4 $unsigned $aligned
    if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }
    $env:DOUBAO_STORE_PASS = $config.storePassword
    $env:DOUBAO_KEY_PASS = $config.keyPassword
    & "$buildTools\apksigner.bat" sign --ks $keystore --ks-key-alias $config.keyAlias `
        --ks-pass env:DOUBAO_STORE_PASS --key-pass env:DOUBAO_KEY_PASS `
        --out $signed $aligned
    if ($LASTEXITCODE -ne 0) { throw 'APK signing failed' }
    Remove-Item -LiteralPath $aligned -Force
    $aligned = $null
    & "$buildTools\apksigner.bat" verify --verbose --print-certs $signed
    if ($LASTEXITCODE -ne 0) { throw 'APK verification failed' }
    & "$buildTools\zipalign.exe" -c -v 4 $signed
    if ($LASTEXITCODE -ne 0) { throw 'zipalign verification failed' }
    Get-FileHash -Algorithm SHA256 $signed
} finally {
    if ($aligned -and (Test-Path -LiteralPath $aligned)) {
        Remove-Item -LiteralPath $aligned -Force
    }
    $env:DOUBAO_STORE_PASS = $oldStorePassword
    $env:DOUBAO_KEY_PASS = $oldKeyPassword
    Remove-DoubaoBuildCopy $build
}
