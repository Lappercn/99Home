# Windows / JDK 17 / Android SDK 34. No distribution key is shipped.
[CmdletBinding()]
param([string]$Keystore, [string]$KeyAlias)
$ErrorActionPreference = 'Stop'
if ([bool]$Keystore -ne [bool]$KeyAlias) { throw 'Specify both -Keystore and -KeyAlias, or neither.' }
if ($Keystore) { $Keystore = (Resolve-Path -LiteralPath $Keystore).Path }
. "$PSScriptRoot\jdk.ps1"
$jdk = Get-JdkBin
$sdk = $env:ANDROID_HOME
if (!$sdk) { $sdk = $env:ANDROID_SDK_ROOT }
if (!$sdk) { $sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$tools = Join-Path $sdk 'build-tools\34.0.0'
$jar = Join-Path $sdk 'platforms\android-34\android.jar'
foreach ($item in @($jar,"$tools\aapt2.exe","$tools\d8.bat","$tools\zipalign.exe","$tools\apksigner.bat")) {
    if (!(Test-Path -LiteralPath $item -PathType Leaf)) { throw "Missing Android SDK component: $item" }
}
function Invoke-Tool {
    param([string]$Executable)
    & $Executable @args
    if ($LASTEXITCODE -ne 0) { throw "$Executable failed with exit code $LASTEXITCODE" }
}
$oldHome = $env:JAVA_HOME
$oldPath = $env:PATH
Push-Location $PSScriptRoot
try {
    $env:JAVA_HOME = Split-Path $jdk -Parent
    $env:PATH = "$jdk;$oldPath"
    $out = 'build_out\apk-' + [Guid]::NewGuid().ToString('N').Substring(0,8)
    New-Item -Type Directory -Force -Path "$out\gen","$out\classes","$out\dex",'dist' | Out-Null
    Invoke-Tool "$tools\aapt2.exe" compile --dir app\src\main\res -o "$out\res.zip"
    Invoke-Tool "$tools\aapt2.exe" link -o "$out\base.apk" -I $jar --manifest app\src\main\AndroidManifest.xml --java "$out\gen" --min-sdk-version 26 --target-sdk-version 34 --auto-add-overlay "$out\res.zip"
    $sources = Get-ChildItem 'app\src\main\java',"$out\gen" -Filter '*.java' -Recurse | ForEach-Object { $_.FullName.Substring($PSScriptRoot.Length + 1) }
    Invoke-Tool "$jdk\javac.exe" -encoding UTF-8 -source 11 -target 11 -classpath $jar -d "$out\classes" $sources
    $classes = Get-ChildItem "$out\classes" -Filter '*.class' -Recurse | ForEach-Object { $_.FullName.Substring($PSScriptRoot.Length + 1) }
    Invoke-Tool "$tools\d8.bat" --min-api 26 --lib $jar --output "$out\dex" $classes
    Add-Type -AssemblyName System.IO.Compression
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $apk = [IO.Compression.ZipFile]::Open("$PSScriptRoot\$out\base.apk", [IO.Compression.ZipArchiveMode]::Update)
    try {
        foreach ($dex in Get-ChildItem "$out\dex" -Filter '*.dex') {
            [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($apk, $dex.FullName, $dex.Name, [IO.Compression.CompressionLevel]::Optimal) | Out-Null
        }
    } finally { $apk.Dispose() }
    $unsigned = 'dist\changjiu-elder-launcher-unsigned.apk'
    Invoke-Tool "$tools\zipalign.exe" -f -p 4 "$out\base.apk" $unsigned
    Invoke-Tool "$tools\zipalign.exe" -c -p 4 $unsigned
    if ($Keystore) {
        # apksigner prompts locally. Never put passwords in source or command arguments.
        $signed = 'dist\changjiu-elder-launcher.apk'
        Invoke-Tool "$tools\apksigner.bat" sign --ks $Keystore --ks-key-alias $KeyAlias --out $signed $unsigned
        Invoke-Tool "$tools\apksigner.bat" verify --verbose --print-certs $signed
        Write-Host "Signed: $signed"
    } else {
        Write-Host "Unsigned (not installable): $unsigned"
    }
} finally {
    $env:JAVA_HOME = $oldHome
    $env:PATH = $oldPath
    Pop-Location
}
