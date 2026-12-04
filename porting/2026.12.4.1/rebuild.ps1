param([switch]$ReassembleNative)
$ErrorActionPreference = 'Stop'
$stage = Join-Path $PSScriptRoot 'port_20261203'
$manifest = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'manifest.json') -Raw | ConvertFrom-Json
foreach ($app in $manifest.apps) {
    $original = Join-Path $stage "$($app.id)/merged-original.apk"
    $hash = (Get-FileHash -LiteralPath $original -Algorithm SHA256).Hash
    if ($hash -ne $app.source_apk_sha256) {
        throw "$($app.id) original changed. Port the matching hooks before building."
    }
}

function Invoke-BuildStep([string]$Script, [string[]]$Options = @()) {
    & python (Join-Path $stage $Script) @Options
    if ($LASTEXITCODE -ne 0) { throw "$Script failed with exit code $LASTEXITCODE" }
}

Push-Location -LiteralPath $PSScriptRoot
try {
    Invoke-BuildStep 'tmap_preview_sources.py'
    Invoke-BuildStep 'tmap_preview_compile.py'
    Invoke-BuildStep 'naver_helpers.py'
    if ($ReassembleNative) {
        Invoke-BuildStep 'dump_indexed.py' @('tmap')
        Invoke-BuildStep 'assemble_native.py' @('tmap','--lossless')
        Invoke-BuildStep 'assemble_native.py' @('tmap','--preview','--lossless')
        Invoke-BuildStep 'dump_indexed.py' @('naver-map')
        Invoke-BuildStep 'assemble_native.py' @('naver-map','--lossless')
    }
    Invoke-BuildStep 'build_candidate.py' @('tmap','--preview','--batch')
    Invoke-BuildStep 'build_candidate.py' @('naver-map','--batch')
    Invoke-BuildStep 'prepare_release.py'
    $output = Join-Path $stage 'release'
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'release/restore-apks.ps1') -Destination $output
    $verification = Join-Path $output ('restore-check-' + [Guid]::NewGuid().ToString('N'))
    try {
        & (Join-Path $output 'restore-apks.ps1') -OutputDirectory $verification
    } finally {
        foreach ($name in 'tmap-c4-arm64.apk','naver-map-c4-arm64.apk') {
            $file = Join-Path $verification $name
            if (Test-Path -LiteralPath $file) { Remove-Item -LiteralPath $file }
        }
        if (Test-Path -LiteralPath $verification) { [IO.Directory]::Delete($verification) }
    }
} finally {
    Pop-Location
}
