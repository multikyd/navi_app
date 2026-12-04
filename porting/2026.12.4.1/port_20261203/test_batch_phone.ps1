$ErrorActionPreference = 'Stop'
$adb = 'C:\Users\User\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$stage = $PSScriptRoot
if ((& $adb get-state) -ne 'device') { throw 'ADB device is unavailable' }
foreach ($app in 'tmap','naver-map') {
    $apk = Get-ChildItem (Join-Path $stage $app) -Filter '*-batch-check.apk'
    if (@($apk).Count -ne 1) { throw "APK count invalid: $app" }
    & $adb install -r $apk.FullName
    if ($LASTEXITCODE) { throw "Install failed: $app" }
}
& (Join-Path $stage 'smoke_phone.ps1')
if (-not ([string](& $adb shell pidof com.skt.tmap.ku)).Trim()) { throw 'Tmap main process did not survive' }

$test = Join-Path $stage 'probe-build/port-probe.apk'
& $adb install -r $test
if ($LASTEXITCODE) { throw 'Unable to install the temporary preview probe' }
try {
    & $adb shell input keyevent KEYCODE_WAKEUP
    $probe = & $adb shell am instrument -w com.kisa.portprobe/.TmapPortProbe
    $probe
    if ($LASTEXITCODE -or -not ($probe -contains 'INSTRUMENTATION_CODE: -1') -or
        -not ($probe -contains 'INSTRUMENTATION_RESULT: tmap_route=true') -or
        -not ($probe -contains 'INSTRUMENTATION_RESULT: naver_route=true')) {
        throw 'Preview probe did not obtain both routes'
    }
} finally {
    & $adb uninstall com.kisa.portprobe
}

& $adb shell am start -W -n com.skt.tmap.ku/com.skt.tmap.activity.TmapIntroActivity
$file='/data/local/tmp/kisa-batch-ad-smoke.xml'
try {
    & $adb shell uiautomator dump $file
    if ($LASTEXITCODE) { throw 'Unable to read Tmap after the preview test' }
    [xml]$ui = ((& $adb shell cat $file) -join '')
    $labels = @($ui.SelectNodes('//node') | Where-Object {
        $_.text -match '오늘.{0,5}(그만|보지|안 보기)|^광고$|^AD$' -or $_.'content-desc' -match '^광고$|^AD$'
    })
    "Visible ad labels: $($labels.Count)"
    foreach ($item in $labels) { $item.'resource-id' }
} finally {
    & $adb shell rm -f $file
}
