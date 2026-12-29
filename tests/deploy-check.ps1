# Simulate both HOME queries. The test copy cannot use the real adb.
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$mockRoot = Join-Path $root 'build_out/test-deploy'
New-Item -ItemType Directory -Force "$mockRoot/dist" | Out-Null
Set-Content "$mockRoot/dist/changjiu-elder-launcher.apk" 'not an apk'
$script = Get-Content "$root/deploy_and_harden_vivo.ps1" -Raw -Encoding UTF8
$script = $script.Replace('Join-Path $env:LOCALAPPDATA ''Android\Sdk\platform-tools\adb.exe''', 'Join-Path $PSScriptRoot ''fake.ps1''')
if ($script -match 'adb\.exe' -or $script -notmatch 'fake\.ps1') { throw 'Failed to isolate adb' }
Set-Content "$mockRoot/check.ps1" $script -Encoding UTF8
@'
$global:LASTEXITCODE = 0
$pkg = "com.changjiu.elderlauncher"
$case = $env:TEST_HOME
switch -Wildcard ($args -join ' ') {
    'get-state' { 'device' }
    'shell am get-current-user' { '0' }
    'install --user 0 -r *' {
        if ($case -eq 'failed') { 'Failure'; $global:LASTEXITCODE = 1 }
        elseif ($case -eq 'install') { 'Success' }
        else { throw 'Unexpected install' }
    }
    "shell dumpsys package $pkg" { '  versionName=3.0.1' }
    'shell cmd role get-role-holders --user 0 android.app.role.HOME' {
        if ($case -in 'vivo','wrong-role') { 'com.bbk.launcher2' }
        elseif ($case -ne 'empty') { $pkg }
    }
    'shell cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME' {
        'priority=0 isDefault=true'
        if ($case -in 'vivo','wrong-target') { 'com.bbk.launcher2/.Launcher' }
        elseif ($case -eq 'full') { "$pkg/$pkg.MainActivity" }
        else { "$pkg/.MainActivity" }
    }
    default { throw "Unexpected adb command: $args" }
}
'@ | Set-Content "$mockRoot/fake.ps1" -Encoding UTF8
$cases = @{vivo=2; 'wrong-role'=2; 'wrong-target'=2; empty=2; full=0; short=0; install=0; failed=1}
$previous = $env:TEST_HOME
try {
    foreach ($case in $cases.Keys) {
        $env:TEST_HOME = $case
        $opt = @()
        if ($case -in 'failed','install') { $opt += '-Install' }
        $output = & (Get-Process -Id $PID).Path -NoProfile -File "$mockRoot/check.ps1" @opt 2>&1
        if ($LASTEXITCODE -ne $cases[$case]) { throw "Unexpected exit code $LASTEXITCODE for $case : $output" }
        if (($cases[$case] -eq 0) -ne [bool]($output -match 'HOME verified')) { throw "Bad report: $case" }
    }
} finally { $env:TEST_HOME = $previous }
Write-Host "$($cases.Count) simulated deployment checks passed"
