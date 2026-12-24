# Starts the studio on Windows the way an owner does (run.bat), from a folder with spaces in its name, and looks at what
# it answers. GitHub's Windows check runs it (.github/workflows/windows.yml). It uses a data folder of its own.
$ErrorActionPreference = "Stop"
$temp = if ($env:RUNNER_TEMP) { $env:RUNNER_TEMP } else { $env:TEMP }
$app = Join-Path $temp "Pixel Studios (it's a copy)"
git clone -q --depth 1 "file:///$((Get-Location).Path -replace '\\', '/')" $app
if ($LASTEXITCODE -ne 0) { throw "could not copy the studio" }
$env:PIXEL_STUDIOS_DATA = Join-Path $temp "start check data"
$env:PIXEL_STUDIOS_PORT = "9460"
New-Item -ItemType Directory -Force $env:PIXEL_STUDIOS_DATA | Out-Null
$log = Join-Path $temp "start-check.log"
$studio = Start-Process cmd.exe -ArgumentList '/d', '/c', 'call', "`"$app\run.bat`"" -PassThru -WindowStyle Hidden -RedirectStandardOutput $log -RedirectStandardError "$log.err"
$base = "http://127.0.0.1:9460"
try {
    $state = $null
    for ($i = 0; $i -lt 90 -and -not $state; $i++) {
        Start-Sleep 2
        try { $state = Invoke-RestMethod "$base/api/state" -TimeoutSec 5 } catch { if ($studio.HasExited) { break } }
    }
    if (-not $state) { throw "the studio didn't answer" }
    $page = (Invoke-WebRequest "$base/" -UseBasicParsing).Content
    if ($page -notmatch "<html") { throw "no page came back" }
    $guide = (Invoke-WebRequest "$base/api/docs/human" -UseBasicParsing).Content
    if ($guide -match "this Mac" -or $guide -notmatch "this PC") { throw "the guide doesn't speak of a PC" }
    Write-Host "::notice title=Started on Windows::run.bat built and started the studio, and it answered."
} catch {
    $said = ((Get-Content $log, "$log.err" -ErrorAction SilentlyContinue | Select-Object -Last 20) -join "%0A")
    Write-Host "::error title=Starting on Windows::$($_.Exception.Message)%0A$said"
    exit 1
} finally {
    taskkill /pid $studio.Id /T /F 2>$null | Out-Null
    $global:LASTEXITCODE = 0
}
