# Sign a release on a trusted machine. Only the APK and its checksum belong in the release.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidatePattern('^v[0-9]+(\.[0-9]+){1,2}$')][string] $Tag,
    [Parameter(Mandatory)][string] $KeyStore,
    [string] $Apk = 'app/build/outputs/apk/release/app-release-unsigned.apk',
    [string] $OutputDirectory = 'dist'
)

$ErrorActionPreference = 'Stop'
$tools = Join-Path $env:ANDROID_HOME 'build-tools/37.0.0'
$version = $Tag.Substring(1)
$name = "TurkCinema-$version.apk"
$target = Join-Path (New-Item -ItemType Directory -Path $OutputDirectory -Force).FullName $name
$keyPath = (Resolve-Path -LiteralPath $KeyStore).Path

# Check what Android will actually install, independent of Gradle's configuration.
$metadata = & "$tools/aapt" dump badging $Apk
if ($LASTEXITCODE -ne 0 -or $metadata[0] -notlike "package: name='app.turkcinema' *" -or
        !$metadata[0].Contains("versionName='$version'") -or $metadata -contains 'application-debuggable') {
    throw "Expected a non-debuggable Turk Cinema APK matching $Tag."
}
& "$tools/zipalign" -c 4 $Apk
if ($LASTEXITCODE -ne 0) { throw 'APK alignment check failed.' }

# The first installation used a project-specific Android debug keystore. Preserve
# that signing identity for in-place updates, including non-debuggable builds.
& "$tools/apksigner" sign --ks $keyPath --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --v4-signing-enabled false --out $target $Apk
if ($LASTEXITCODE -ne 0) { throw 'APK signing failed.' }
$certificate = & "$tools/apksigner" verify --min-sdk-version 28 --print-certs $target
$expected = 'e33b42f2b30ea639a34c9a4e1a2c22c348128d881202a2c08ee13b42d4cfbf14'
# The signer label depends on the build tools, so compare every reported digest.
$digests = @($certificate | Select-String 'certificate SHA-256 digest: (\S+)$' |
    ForEach-Object { $_.Matches[0].Groups[1].Value } | Sort-Object -Unique)
if ($LASTEXITCODE -ne 0 -or $digests.Count -ne 1 -or $digests[0] -ne $expected) {
    throw 'The signature does not match the original Turk Cinema certificate.'
}
$hash = (Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash.ToLowerInvariant()
[IO.File]::WriteAllText("$target.sha256", "$hash  $name`n", [Text.Encoding]::ASCII)
Write-Output "Verified $name ($hash)"
