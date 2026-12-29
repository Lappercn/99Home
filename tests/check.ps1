$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$src = Join-Path $root 'app/src/main/java/com/changjiu/elderlauncher'
$main = Get-Content "$src/MainActivity.java" -Raw -Encoding UTF8
$admin = Get-Content "$src/AdminActivity.java" -Raw -Encoding UTF8
$ui = Get-Content "$src/ui/UiKit.java" -Raw -Encoding UTF8
$guard = Get-Content "$src/service/ElderGuardService.java" -Raw -Encoding UTF8
$boot = Get-Content "$src/receiver/BootReceiver.java" -Raw -Encoding UTF8
$deploy = Get-Content "$root/deploy_and_harden_vivo.ps1" -Raw -Encoding UTF8
$checks = [ordered]@{
    'Home header: move date below controls if needed' = ($main -match 'mainPage.addView\(dateBatteryView' -and $main -notmatch 'dateBatteryView\.setSingleLine')
    'Admin: flexible title' = ($admin -notmatch 'pageTitle\.setSingleLine' -and $admin -match 'pageTitle\.setGravity')
    'Admin: jump between sections' = ($admin -match 'smoothScrollTo')
    'Admin: accessible wrapping buttons' = ($ui -match 'tv\.setMinHeight\(dp\(ctx, 48\)\)' -and $ui -notmatch 'tv\.setSingleLine\(true\)')
    'Admin: sheets can resize' = ($admin -notmatch 'maxListH' -and $admin -match 'SOFT_INPUT_ADJUST_RESIZE')
    'Admin: forms can scroll' = ($ui -match 'new ScrollView\(activity\)')
    'Admin: do not hide phone digits' = ($admin -notmatch '(phoneTv|pTv)\.setSingleLine')
    'Home: no substitute flag' = ($main + $admin -notmatch 'isHomeEffectivelyLocked|isForceHomeGuardEnabled|canDrawOverlays')
    'Home: shared check on both screens' = ($main -match 'HomeSetup.read' -and $admin -match 'HomeSetup.read')
    'Boot: no background launch' = ($boot -notmatch 'startActivity|getContacts')
    'Boot: refresh at first unlock' = ($main -match 'filter.addAction\(Intent.ACTION_USER_UNLOCKED\)')
    'Health: inspect actual process exits' = ($admin -match 'getHistoricalProcessExitReasons' -and $admin -match 'REASON_ANR')
    'Guard: accept short component names' = ($admin -match 'ComponentName.unflattenFromString')
    'Guard: no navigation takeover' = ($guard -notmatch 'foregroundWatchdog|ACTION_CLOSE_SYSTEM_DIALOGS|launchViaPendingIntent|checkForegroundAndRedirect')
    'Calls: no forced routing' = ($main + $guard -notmatch 'setCommunicationDevice|setSpeakerphoneOn|forceAudioSpeakerRoute|applyLocalSpeakerphoneFallback')
    'Calls: system request preserved' = ($main -match 'EXTRA_START_CALL_WITH_SPEAKERPHONE')
    'Deploy: no implicit grants or system changes' = ($deploy -notmatch 'add-role-holder|settings put|set-home-activity|disable-user|appops set|pm grant')
    'Deploy: verify both signals' = ($deploy -match 'resolve-activity' -and $deploy -match 'get-role-holders')
}
$bad = @($checks.Keys | Where-Object { !$checks[$_] })
if ($bad.Count) { throw ("Regression checks failed: " + ($bad -join ', ')) }
Write-Host "$($checks.Count) integration checks passed"
. "$root/jdk.ps1"
$jdk = Get-JdkBin
$classes = Join-Path $root 'build_out/test-classes'
New-Item -Type Directory -Force $classes | Out-Null
& "$jdk/javac.exe" -encoding UTF-8 -d $classes "$src/HomeState.java" "$PSScriptRoot/HomeStateTest.java"
if ($LASTEXITCODE) { throw "Test compilation failed" }
& "$jdk/java.exe" -cp $classes com.changjiu.elderlauncher.HomeStateTest
if ($LASTEXITCODE) { throw "HomeState test failed" }
