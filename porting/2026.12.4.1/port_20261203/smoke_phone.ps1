$ErrorActionPreference='Stop'
$adb='C:\Users\User\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$since = (& $adb shell 'date "+%m-%d %H:%M:%S.000"').Trim()
foreach ($app in 'com.skt.tmap.ku','com.nhn.android.nmap') {
    $app
    $activity = (& $adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER $app | Select-Object -Last 1).Trim()
    if (-not $activity.StartsWith($app+'/')) { throw "Launcher missing: $app" }
    & $adb shell am start -W -n $activity
    Start-Sleep -Seconds 4
    & $adb shell dumpsys activity activities | Select-String 'topResumedActivity=' | Select-Object -First 2
    & $adb shell dumpsys package $app | Select-String 'versionCode=|versionName=' | Select-Object -First 2
    $appPid = ([string](& $adb shell pidof $app)).Trim()
    if ($appPid) {
        & $adb logcat -d --pid=$appPid -T $since -s AndroidRuntime KisaNaviSwitch KisaNaver KisaCompanion
    } else { 'Main process unavailable' }
}
& $adb logcat -b crash -d -T $since | Select-String 'FATAL EXCEPTION|Process: com.skt.tmap.ku|Process: com.nhn.android.nmap|Caused by:|NoSuchMethod|NoClassDef|VerifyError' | Select-Object -First 25
