# Prefer the isolated local toolchain when it exists, otherwise use the developer's environment.
$ErrorActionPreference = 'Stop'
$base = Join-Path $PSScriptRoot '.tools'
if (Test-Path -LiteralPath "$base\jdk\bin\javac.exe") {
    $env:JAVA_HOME = Join-Path $base 'jdk'
}
if (Test-Path -LiteralPath "$base\sdk\platforms\android-37.0\android.jar") {
    $env:ANDROID_HOME = Join-Path $base 'sdk'
    $env:ANDROID_USER_HOME = Join-Path $base 'android-home'
    $env:GRADLE_USER_HOME = Join-Path $base 'gradle-home'
}

Push-Location -LiteralPath $PSScriptRoot
try {
    & .\gradlew.bat testDebugUnitTest lintDebug assembleDebug --continue --no-daemon
    if ($LASTEXITCODE -ne 0) { throw 'Android checks or packaging failed.' }
    $output = New-Item -ItemType Directory -Path 'dist' -Force
    $target = Join-Path $output.FullName 'TurkCinema-debug.apk'
    Copy-Item -LiteralPath 'app\build\outputs\apk\debug\app-debug.apk' -Destination $target
    Get-FileHash -LiteralPath $target -Algorithm SHA256
} finally {
    Pop-Location
}
