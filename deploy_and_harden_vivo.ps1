[CmdletBinding()]
param([switch]$Install)
# Read-only by default. -Install replaces the APK without clearing app data.
$ErrorActionPreference = 'Stop'
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
$apk = Join-Path $PSScriptRoot 'dist\changjiu-elder-launcher.apk'
$pkg = 'com.changjiu.elderlauncher'
if (!(Test-Path -LiteralPath $adb)) { throw "Missing SDK tool: $adb" }

function Invoke-Adb {
    $result = & $adb @args
    if ($LASTEXITCODE -ne 0) { throw "adb $($args[0]) failed: $result" }
    return ($result -join [Environment]::NewLine).Trim()
}

if ((Invoke-Adb get-state) -ne 'device') { throw 'Connect exactly one authorized device.' }
$userId = Invoke-Adb shell am get-current-user
if ($userId -notmatch '^\d+$') { throw 'Could not identify current Android user.' }

if ($Install) {
    if (!(Test-Path -LiteralPath $apk)) { throw "Build first: $apk" }
    $result = Invoke-Adb install --user $userId -r $apk
    if ($result -notmatch '(?m)^Success\s*$') { throw "APK update failed: $result" }
    Write-Host 'APK installed. No automatic grants or changes to system settings.'
}

$version = Invoke-Adb shell dumpsys package $pkg
if ($version -notmatch '(?m)^\s*versionName=(\S+)') { throw 'App version not found.' }
$name = $Matches[1]
Write-Host "Installed: $pkg v$name (user $userId)"
if ($Install -and $name -ne '3.0.1') { throw 'Unexpected version after installation.' }
$holder = Invoke-Adb shell cmd role get-role-holders --user $userId android.app.role.HOME
$resolution = Invoke-Adb shell cmd package resolve-activity --brief --user $userId -a android.intent.action.MAIN -c android.intent.category.HOME
$target = ($resolution -split '\r?\n')[-1].Trim()
Write-Host "HOME role: $holder"
Write-Host "HOME resolves to: $target"
if ($holder -cne $pkg -or $target -cnotin @("$pkg/.MainActivity", "$pkg/$pkg.MainActivity")) {
    Write-Warning 'Default HOME is NOT verified. Select the launcher in system Home settings, then re-run this script without -Install.'
    exit 2
}
Write-Host 'HOME verified for the current user. Reboot, unlock and recheck without -Install.'
exit 0
