param([switch]$SkipInstall, [switch]$TmapOnly)
$ErrorActionPreference = 'Stop'
$adb = 'C:/Users/User/AppData/Local/Android/Sdk/platform-tools/adb.exe'
$stage = $PSScriptRoot
$uiFile = '/data/local/tmp/kisa-home-ad-check.xml'

function Read-Screen {
    & $adb shell uiautomator dump $uiFile | Out-Null
    if ($LASTEXITCODE) { throw 'Cannot read the activity screen' }
    [xml]$ui = ((& $adb shell cat $uiFile) -join '')
    return $ui.SelectNodes('//node')
}

if (-not $SkipInstall) {
    $items = if ($TmapOnly) { 'tmap' } else { 'tmap','naver-map' }
    foreach ($item in $items) {
        $apk = Get-ChildItem (Join-Path $stage $item) -Filter '*-batch-check.apk'
        & $adb install -r $apk.FullName
        if ($LASTEXITCODE) { throw "Install failed: $item" }
    }
}
$since = (& $adb shell 'date "+%m-%d %H:%M:%S.000"').Trim()
& $adb shell input keyevent KEYCODE_WAKEUP
try {
    & $adb shell am force-stop com.skt.tmap.ku
    & $adb shell am start -W -n com.skt.tmap.ku/com.skt.tmap.activity.TmapIntroActivity
    Start-Sleep -Seconds 2
    $screenNodes = @(Read-Screen)
    foreach ($position in 'first','second','third','fourth','fifth') {
        if (-not ($screenNodes | Where-Object { $_.'resource-id' -match "/main_bottom_navigation_${position}$" })) {
            throw "Tmap bottom navigation item was not visible: $position"
        }
    }
    & $adb shell input swipe 528 2040 528 660 420
    $screenNodes = @(Read-Screen)
    if (-not ($screenNodes | Where-Object { $_.'resource-id' -match '/main_vertical_service_name$' -and $_.text })) {
        throw 'Tmap native service menu was not visible'
    }
    $removed = @($screenNodes | Where-Object {
        $_.'resource-id' -match 'shortform_home|ad_notice_label|home_tmap_video_ad_view|main_vertical_video_ad' -or
        $_.text -match '^광고$|더 많은 영상 보러가기|겨울밤.*빛.*구경|요즘.*충북'
    })
    "Tmap removed elements still visible: $($removed.Count)"
    if ($removed.Count) {
        $removed | Select-Object -ExpandProperty 'resource-id' -Unique
        throw 'Tmap home still displays elements requested for removal'
    }

    if ($TmapOnly) { return }
    & $adb shell am force-stop com.nhn.android.nmap
    & $adb shell am start -W -n com.nhn.android.nmap/com.naver.map.LaunchActivity
    Start-Sleep -Seconds 5
    $screenNodes = @(Read-Screen)
    $ads = @($screenNodes | Where-Object {
        $_.'resource-id' -match 'gfp_splash|ad_close|remind_ad' -or $_.text -match '오늘.{0,4}(보지|그만)'
    })
    "Naver startup ad and popup elements visible: $($ads.Count)"
    if ($ads.Count) { throw 'Naver startup still displays an ad or popup' }
} finally {
    & $adb shell rm -f $uiFile
}

$probe = Join-Path $stage 'naver-probe-build/port-probe.apk'
& $adb install -r $probe
if ($LASTEXITCODE) { throw 'Could not install Naver settings probe' }
try {
    $result = & $adb shell am instrument -w com.kisa.naverportprobe/.NaverPortProbe
    $result
    if ($LASTEXITCODE -or
        $result -notcontains 'INSTRUMENTATION_RESULT: percent_entry_and_warning_boundary=true' -or
        $result -notcontains 'INSTRUMENTATION_RESULT: native_signal_pairs_with_direction_rows=true') {
        throw 'Naver settings or short signal countdown check failed'
    }
    $layoutResult = & $adb shell am instrument -w com.kisa.naverportprobe/com.kisa.tmaprouteprobe.KisaNaverSafetyLayoutRunner
    $layoutResult
    if ($LASTEXITCODE -or -not ($layoutResult -match 'INSTRUMENTATION_RESULT: result=PASS:')) {
        throw 'Naver signal and safety layout check failed'
    }
} finally {
    & $adb uninstall com.kisa.naverportprobe
}

$crash = @(& $adb logcat -b crash -d -T $since | Select-String 'Process: com\.(skt\.tmap\.ku|nhn\.android\.nmap)')
if ($crash.Count) { $crash; throw 'Navigation app crashed during the checks' }
