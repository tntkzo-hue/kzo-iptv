# Builds iptv.apk without Gradle (aapt2 + javac + d8 + apksigner).
# Needs: Windows PowerShell, a JDK 11+ on PATH (javac, jar, keytool), the Android SDK with build-tools and a platform.
# The APK is debug-signed with a local keystore that is generated on first run (never commit it).
$ErrorActionPreference = 'Continue'  # native tools write progress to stderr
$root = $PSScriptRoot
$sdk  = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { "$env:LOCALAPPDATA\Android\Sdk" }
$bt   = (Get-ChildItem "$sdk\build-tools" -Directory | Sort-Object { [version]($_.Name -replace '[^\d\.]', '') } | Select-Object -Last 1).FullName
$plat = (Get-ChildItem "$sdk\platforms" -Directory | Where-Object Name -Match '^android-\d+$' | Sort-Object { [int]($_.Name -replace '\D', '') } | Select-Object -Last 1).FullName
$jar  = "$plat\android.jar"
$out  = "$root\build"
$ks   = "$root\debug.keystore"
"Using build-tools: $bt"
"Using platform:    $plat"

if (-not (Test-Path $ks)) {
    & keytool -genkeypair -keystore $ks -storepass android -keypass android -alias key `
        -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Kzo IPTV Debug"
}

if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory "$out\classes" | Out-Null

& "$bt\aapt2.exe" compile --dir "$root\res" -o "$out\res.zip"
& "$bt\aapt2.exe" link -o "$out\base.apk" -I $jar --manifest "$root\AndroidManifest.xml" `
    --min-sdk-version 30 --target-sdk-version 30 "$out\res.zip"

$srcs = Get-ChildItem "$root\src" -Recurse -Filter *.java | ForEach-Object FullName
& javac -encoding UTF-8 --release 11 -cp $jar -d "$out\classes" $srcs
$classes = Get-ChildItem "$out\classes" -Recurse -Filter *.class | ForEach-Object FullName
& "$bt\d8.bat" --lib $jar --output $out $classes

Push-Location $out
& jar uf base.apk classes.dex
Pop-Location

& "$bt\zipalign.exe" -f 4 "$out\base.apk" "$out\aligned.apk"
& "$bt\apksigner.bat" sign --ks $ks --ks-pass pass:android --key-pass pass:android `
    --out "$root\iptv.apk" "$out\aligned.apk"
"Built: $root\iptv.apk"
