param([switch]$Install, [switch]$Clean)

$ErrorActionPreference = "Stop"
$env:JAVA_HOME = "E:\envs\jdk-17.0.21.1+2"
$env:ANDROID_HOME = "E:\envs\android-sdk"
$env:ANDROID_SDK_ROOT = "E:\envs\android-sdk"
$env:GRADLE_USER_HOME = "E:\envs\.gradle"
$proj = Split-Path -Parent $MyInvocation.MyCommand.Path

$task = if ($Clean) { "clean" } else { "assembleRelease" }
& "E:\envs\gradle-9.6.1\bin\gradle.bat" -p $proj $task --console=plain
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$apk = Join-Path $proj "app\build\outputs\apk\release\app-release.apk"

# 版本号直接读 build.gradle.kts，产物名跟着走；老的包顺手删掉，只留最新一个
$gradle = Get-Content -LiteralPath (Join-Path $proj "app\build.gradle.kts") -Raw
$ver = [regex]::Match($gradle, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value
$outDir = Split-Path -Parent $proj
Get-ChildItem -LiteralPath $outDir -Filter "轻驭-*.apk" -ErrorAction SilentlyContinue | Remove-Item -Force
$dest = Join-Path $outDir "轻驭-$ver.apk"
Copy-Item -LiteralPath $apk -Destination $dest -Force
"APK: $dest  ($([math]::Round((Get-Item $apk).Length/1MB,2)) MB)"

if ($Install) {
    & "E:\envs\android-sdk\platform-tools\adb.exe" install -r $apk
}
