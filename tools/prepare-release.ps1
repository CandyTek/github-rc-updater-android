# Prepare the sample and library for a GitHub release. No network or publishing.
param(
    [Parameter(Mandatory)][string]$Version,
    [Parameter(Mandatory)][string]$BuildTools,
    [Parameter(Mandatory)][string]$KeyStore,
    [string]$KeyAlias = 'rc-updater-sample'
)
$ErrorActionPreference = 'Stop'
if ($Version -cnotmatch '^[0-9]{1,9}(\.[0-9]{1,9}){1,3}(-(alpha|beta|rc)\.[0-9]{1,9})?$') {
    throw 'Use a version such as 1.0.0 or 1.1.0-beta.1.'
}
$root = Split-Path $PSScriptRoot -Parent
$apk = Join-Path $root 'sample/build/outputs/apk/release/sample-release-unsigned.apk'
$aar = Join-Path $root 'updater/build/outputs/aar/updater-release.aar'
$aapt = Join-Path $BuildTools 'aapt.exe'
$signer = Join-Path $BuildTools 'apksigner.bat'
$tag = "v$Version"
$dist = Join-Path $root "build/dist/$tag"
$name = 'rcupdater.apk'
$signed = Join-Path $dist $name
$aarName = "rc-updater-$Version.aar"
if (!(Test-Path -LiteralPath $aar -PathType Leaf)) { throw 'Run :updater:assembleRelease first.' }
$info = & $aapt dump badging $apk
if ($LASTEXITCODE -ne 0 -or ($info -match 'application-debuggable') -or
        $info[0] -cnotmatch "^package: name='com\.rc\.updater\.sample' versionCode='(\d+)' versionName='([^']+)'" -or
        $Matches[2] -cne $Version) { throw 'Check the package, version and release build of :sample.' }
$code = $Matches[1]
$manifest = (& $aapt dump xmltree $apk AndroidManifest.xml) -join [Environment]::NewLine
if ($LASTEXITCODE -ne 0 -or $manifest -cnotmatch 'com\.rc\.updater\.edition".*\r?\n\s*A: android:value[^=]*="lite"' -or
        $manifest -cnotmatch 'com\.rc\.updater\.abi".*\r?\n\s*A: android:value[^=]*="universal"') {
    throw 'Expected the lite/universal sample.'
}
[void][IO.Directory]::CreateDirectory($dist)
$password = @()
if ($env:RC_UPDATER_STORE_PASSWORD) { $password = @('--ks-pass', 'env:RC_UPDATER_STORE_PASSWORD') }
& $signer sign --ks $KeyStore --ks-key-alias $KeyAlias @password --v4-signing-enabled false --out $signed $apk
if ($LASTEXITCODE -ne 0) { throw 'APK signing failed.' }
& $signer verify --print-certs $signed
if ($LASTEXITCODE -ne 0) { throw 'Signature verification failed.' }
Copy-Item -LiteralPath $aar -Destination (Join-Path $dist $aarName)
$hash = (Get-FileHash -LiteralPath $signed -Algorithm SHA256).Hash.ToLowerInvariant()
$index = [ordered]@{
    tag_name = $tag
    prerelease = $Version.Contains('-')
    assets = @([ordered]@{
        name = $name
        browser_download_url = "https://github.com/CandyTek/github-rc-updater-android/releases/download/$tag/$name"
        size = (Get-Item -LiteralPath $signed).Length
        digest = "sha256:$hash"
        state = 'uploaded'
    })
}
$utf8 = [Text.UTF8Encoding]::new($false)
[IO.File]::WriteAllText((Join-Path $dist 'updates.json'), ($index | ConvertTo-Json -Depth 5), $utf8)
$sums = foreach ($file in @($aarName, $name, 'updates.json')) {
    $digest = (Get-FileHash -LiteralPath (Join-Path $dist $file) -Algorithm SHA256).Hash.ToLowerInvariant()
    "$digest  $file"
}
[IO.File]::WriteAllLines((Join-Path $dist 'SHA256SUMS'), [string[]]$sums, $utf8)
Write-Output "Prepared $tag (versionCode $code) in $dist. Check the certificate before publishing."
