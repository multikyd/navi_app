param([ValidateSet('tmap','naver-map')][string]$App)
$ErrorActionPreference = 'Stop'
$stage = $PSScriptRoot

function Invoke-Step([string]$File, [string[]]$Options = @()) {
    & python (Join-Path $stage $File) @Options
    if ($LASTEXITCODE) { throw "$File failed with exit code $LASTEXITCODE" }
}

Invoke-Step 'patch_launch_home.py'
if ($App -eq 'tmap') {
    Invoke-Step 'patch_ads.py'
    Invoke-Step 'patch_preview.py'
    Invoke-Step 'patch_tmap_signal_range.py'
    Invoke-Step 'patch_voice.py'
    Invoke-Step 'patch_simulation.py'
    Invoke-Step 'patch_engine_extras.py'
    Invoke-Step 'tmap_preview_sources.py'
    Invoke-Step 'tmap_preview_compile.py'
    Invoke-Step 'dump_indexed.py' @('tmap')
    Invoke-Step 'assemble_native.py' @('tmap','--preview','--lossless')
    Invoke-Step 'build_candidate.py' @('tmap','--preview','--batch')
} else {
    Invoke-Step 'patch_naver_speed.py'
    Invoke-Step 'patch_naver_signal_layout.py'
    Invoke-Step 'naver_helpers.py'
    Invoke-Step 'dump_indexed.py' @('naver-map')
    Invoke-Step 'assemble_native.py' @('naver-map','--lossless')
    Invoke-Step 'build_candidate.py' @('naver-map','--batch')
}
