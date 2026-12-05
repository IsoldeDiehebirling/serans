# Run with JDK 17, Android SDK Platform 34, Build Tools 34.0.0 and Python 3.
# To update an installed serans-ate, sign it with the same -Keystore as the installed APK.
[CmdletBinding()]
param(
    [string]$AndroidSdk = $env:ANDROID_HOME,
    [string]$JdkPath = $env:JAVA_HOME,
    [string]$PythonPath = 'python',
    [string]$Keystore,
    [string]$KeystoreAlias = 'captureprobe',
    [string]$StorePass = 'android',
    [string]$KeyPass = 'android',
    [ValidateRange(1, 2100000000)][int]$VersionCode,
    [ValidateNotNullOrEmpty()][string]$VersionName
)

$ErrorActionPreference = 'Stop'
if (!$AndroidSdk) { $AndroidSdk = $env:ANDROID_SDK_ROOT }
if (!$AndroidSdk) { $AndroidSdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$AndroidSdk = (Resolve-Path -LiteralPath $AndroidSdk).Path
$buildTools = Join-Path $AndroidSdk 'build-tools\34.0.0'
$androidJar = Join-Path $AndroidSdk 'platforms\android-34\android.jar'
if (!(Test-Path -LiteralPath $buildTools)) { $buildTools = Join-Path $AndroidSdk 'android-14' }
if (!(Test-Path -LiteralPath $androidJar)) { $androidJar = Join-Path $AndroidSdk 'android-34-ext12\android.jar' }
if (!$JdkPath) {
    $JdkPath = Get-ChildItem -LiteralPath $AndroidSdk -Directory -Filter 'jdk-17*' |
        Select-Object -First 1 -ExpandProperty FullName
}
if (!$JdkPath) { throw 'Specify -JdkPath or set JAVA_HOME to your JDK 17 directory.' }
$JdkPath = (Resolve-Path -LiteralPath $JdkPath).Path
foreach ($file in @($androidJar, "$JdkPath\bin\javac.exe", "$buildTools\aapt2.exe",
        "$buildTools\d8.bat", "$buildTools\zipalign.exe", "$buildTools\apksigner.bat")) {
    if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw "Build tool or SDK file missing: $file" }
}

function Invoke-BuildTool($tool) {
    & $tool @args
    if ($LASTEXITCODE -ne 0) { throw "$(Split-Path -Leaf $tool) failed (exit $LASTEXITCODE)." }
}

$generateKey = !$Keystore
if ($generateKey) { $Keystore = Join-Path $PSScriptRoot 'probe.jks' }
elseif (!(Test-Path -LiteralPath $Keystore -PathType Leaf)) { throw "Signing keystore missing: $Keystore" }
else { $Keystore = (Resolve-Path -LiteralPath $Keystore).Path }

$output = (New-Item -ItemType Directory -Force -Path "$PSScriptRoot\build").FullName
$stage = (New-Item -ItemType Directory -Path (Join-Path $output ([Guid]::NewGuid().ToString('N')))).FullName
$dependencyRoot = Join-Path $PSScriptRoot 'dependencies'
$jars = @(Get-ChildItem -LiteralPath $dependencyRoot -Recurse -File -Filter '*.jar' |
    Sort-Object FullName | Select-Object -ExpandProperty FullName)
$nativeLibraries = Join-Path $dependencyRoot 'wireless\lib'
if (!$jars.Count -or !(Test-Path -LiteralPath $nativeLibraries -PathType Container)) {
    throw 'Missing bundled wireless debugging or Shizuku dependencies.'
}
$classpath = (@($androidJar) + $jars) -join [IO.Path]::PathSeparator
$previousJavaHome = $env:JAVA_HOME
try {
    $env:JAVA_HOME = $JdkPath
    $classes = (New-Item -ItemType Directory -Path "$stage\classes").FullName
    $dex = (New-Item -ItemType Directory -Path "$stage\dex").FullName
    $sources = @(Get-ChildItem -LiteralPath "$PSScriptRoot\src" -Recurse -File -Filter '*.java' |
        Sort-Object FullName | Select-Object -ExpandProperty FullName)
    Invoke-BuildTool "$JdkPath\bin\javac.exe" -encoding UTF-8 --release 8 -cp $classpath -d $classes @sources
    Invoke-BuildTool "$JdkPath\bin\jar.exe" cf "$stage\classes.jar" -C $classes .
    Invoke-BuildTool "$buildTools\d8.bat" --lib $androidJar --min-api 31 --output $dex "$stage\classes.jar" @jars
    Invoke-BuildTool "$buildTools\aapt2.exe" compile --dir "$PSScriptRoot\res" -o "$stage\resources.zip"
    $unsigned = "$stage\unsigned.apk"
    $versionOptions = @()
    if ($PSBoundParameters.ContainsKey('VersionCode')) {
        $versionOptions += @('--version-code', $VersionCode)
    }
    if ($PSBoundParameters.ContainsKey('VersionName')) {
        $versionOptions += @('--version-name', $VersionName)
    }
    if ($versionOptions.Count) { $versionOptions += '--replace-version' }
    Invoke-BuildTool "$buildTools\aapt2.exe" link -I $androidJar --manifest "$PSScriptRoot\AndroidManifest.xml" `
        -o $unsigned "$stage\resources.zip" -A "$PSScriptRoot\assets" @versionOptions
    foreach ($file in Get-ChildItem -LiteralPath $dex -File -Filter '*.dex') {
        Invoke-BuildTool "$JdkPath\bin\jar.exe" uf $unsigned -C $dex $file.Name
    }
    Invoke-BuildTool "$JdkPath\bin\jar.exe" uf $unsigned -C (Split-Path -Parent $nativeLibraries) lib
    # AAPT2 on Windows can put backslashes in nested asset paths.
    Invoke-BuildTool $PythonPath "$PSScriptRoot\fixzip.py" $unsigned
    $aligned = "$stage\aligned.apk"
    Invoke-BuildTool "$buildTools\zipalign.exe" -p -f 4 $unsigned $aligned
    if ($generateKey -and !(Test-Path -LiteralPath $Keystore -PathType Leaf)) {
        Invoke-BuildTool "$JdkPath\bin\keytool.exe" -genkeypair -keystore $Keystore -storepass android `
            -keypass android -alias captureprobe -dname 'CN=Local Capture Probe' -keyalg RSA -validity 365
    }
    $signed = "$stage\serans-ate.apk"
    Invoke-BuildTool "$buildTools\apksigner.bat" sign --ks $Keystore --ks-key-alias $KeystoreAlias `
        --ks-pass "pass:$StorePass" --key-pass "pass:$KeyPass" --out $signed $aligned
    Invoke-BuildTool "$buildTools\apksigner.bat" verify $signed
    $apk = Join-Path $output 'serans-ate.apk'
    Move-Item -LiteralPath $signed -Destination $apk -Force
    Write-Output $apk
} finally {
    $env:JAVA_HOME = $previousJavaHome
    $resolvedStage = (Resolve-Path -LiteralPath $stage).Path
    if ((Split-Path -Parent $resolvedStage) -eq $output) {
        Remove-Item -LiteralPath $resolvedStage -Recurse -Force
    }
}
