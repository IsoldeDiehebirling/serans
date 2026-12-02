$ErrorActionPreference='Stop'
$tools="C:/Users/IsoldeDieling/Documents/Codex/2026-11-29/app/work/android-tools"
$jdk=(Get-ChildItem $tools -Directory -Filter 'jdk-*' | Select-Object -First 1).FullName
$bt=Join-Path $tools 'android-14'
$jar=Join-Path $tools 'android-34-ext12\android.jar'
$env:JAVA_HOME=$jdk
$env:PATH="$jdk\bin;$env:PATH"
Set-Location $PSScriptRoot
New-Item -ItemType Directory -Force classes,dex | Out-Null
Get-ChildItem -LiteralPath classes -Recurse -Filter '*.class' -File | Remove-Item
function Check { if ($LASTEXITCODE -ne 0) {throw "Build command failed ($LASTEXITCODE)"} }
$sources=(Get-ChildItem 'src\local\captureprobe' -Filter *.java).FullName
$dependencies=@(Get-ChildItem 'dependencies' -Filter '*.jar' -File -ErrorAction SilentlyContinue | Sort-Object Name | ForEach-Object FullName)
$classpath=(@($jar) + $dependencies) -join [IO.Path]::PathSeparator
& "$jdk\bin\javac.exe" -encoding UTF-8 --release 8 -cp $classpath -d classes $sources
Check
& "$jdk\bin\jar.exe" cf classes.jar -C classes .
Check
& "$bt\d8.bat" --lib $jar --min-api 31 --output dex classes.jar @dependencies
Check
& "$bt\aapt2.exe" compile --dir res -o resources.zip
Check
$assets=if(Test-Path -LiteralPath assets){ @('-A','assets') }else{ @() }
& "$bt\aapt2.exe" link -I $jar --manifest AndroidManifest.xml -o unsigned.apk resources.zip @assets
Check
& "$jdk\bin\jar.exe" uf unsigned.apk -C dex classes.dex
Check
& "C:\Users\IsoldeDieling\.dsh\dsh-runtimes\dsh-primary-runtime\dependencies\python\python.exe" "$PSScriptRoot\fixzip.py" unsigned.apk
Check
& "$bt\zipalign.exe" -p -f 4 unsigned.apk aligned.apk
Check
if (!(Test-Path probe.jks)) { & "$jdk\bin\keytool.exe" -genkeypair -keystore probe.jks -storepass android -keypass android -alias captureprobe -dname 'CN=Local Capture Probe' -keyalg RSA -validity 365; Check }
& "$bt\apksigner.bat" sign --ks probe.jks --ks-pass pass:android --out CaptureProbe.apk aligned.apk
Check
& "$bt\apksigner.bat" verify CaptureProbe.apk
Check

