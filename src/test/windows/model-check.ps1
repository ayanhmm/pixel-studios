# Sets one local model up on Windows as the guide says, starts it with its own start_windows command and asks it for one
# real result.  model-check.ps1 <model folder>   GitHub runs it (.github/workflows/windows-models.yml); it downloads a lot.
param([Parameter(Mandatory)][string]$Model)
$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"
$root = (Get-Location).Path
$models = Join-Path $root "user-additional-features/locally hosted models"
$temp = if ($env:RUNNER_TEMP) { $env:RUNNER_TEMP } else { $env:TEMP }
$here = Join-Path $temp "my models/$Model"
$port = 9470
$base = "http://127.0.0.1:$port"

function Must($what) { if ($LASTEXITCODE -ne 0) { throw "$what ended with $LASTEXITCODE" } }
function Ask($path, $body, $out, $type) {
    if ($body -is [string]) { $body = [Text.Encoding]::UTF8.GetBytes($body) }
    Invoke-WebRequest "$base$path" -Method Post -Body $body -ContentType $type -OutFile $out -TimeoutSec 900 -UseBasicParsing
}
function Picture($file, $least) {
    $size = ffprobe -v error -show_entries stream=width,height -of csv=p=0 $file; Must "reading $file"
    if ((Get-Item $file).Length -lt $least) { throw "$file is too small to be a real result" }
    "$size, $((Get-Item $file).Length) bytes"
}

$studio = $null
try {
    New-Item -ItemType Directory -Force $here | Out-Null
    Set-Location $here
    # the app's own setup, as the Set up button runs it; only Anything V3 ends early: its model file is put there by a person
    python "$models/user-accessible-models/setup.py" $Model --to $here
    if ($Model -ne "anything-v3") { Must "the setup" }
    # the program runs from the app; this folder holds only the download (ModelRunner sets the same two)
    $env:PS_FOLDER = $here
    $env:PS_HOSTS = "$models/user-accessible-models"
    if ($Model -eq "anything-v3") {
        # the model itself needs its licence accepted by a person, so only the program and its options are checked here
        # (redirected inside cmd: PowerShell 5 would turn each line the program writes there into an error of its own)
        $help = (cmd /d /c "bin\sd-cli.exe --help 2>&1") -join "`n"
        foreach ($option in "--model", "--prompt", "--negative-prompt", "--seed", "--steps", "--cfg-scale", "--width", "--height", "--sampling-method", "--scheduler", "--clip-skip", "--output", "dpm++2m", "karras") {
            if (-not $help.Contains($option)) { throw "sd-cli has no $option" }
        }
        Write-Host "::notice title=anything-v3::sd-cli runs on Windows and knows every option the host uses. No picture was drawn (the model isn't downloaded here)."
        exit 0
    }
    $start = (Get-Content "$models/user-accessible-models/$Model/pixel-host.json" -Raw -Encoding UTF8 | ConvertFrom-Json).start_windows.Replace("{port}", "$port").Replace("{folder}", "%PS_FOLDER%").Replace("{hosts}", "%PS_HOSTS%")
    $studio = Start-Process cmd.exe -ArgumentList "/d /s /c `"$start `"" -PassThru -WindowStyle Hidden -RedirectStandardOutput host.log -RedirectStandardError host.err
    $ready = $false
    for ($i = 0; $i -lt 300 -and -not $ready; $i++) {
        Start-Sleep 2
        try { $ready = (Invoke-RestMethod "$base/health" -TimeoutSec 5).ok } catch { if ($studio.HasExited) { throw "it stopped while starting" } }
    }
    if (-not $ready) { throw "it never said it was ready" }
    $got = switch ($Model) {
        "rembg-cutout" { Ask "/cutout?crop=1" ([IO.File]::ReadAllBytes("$models/samples/cutout-sample.jpg")) "$here/out.png" "image/jpeg"; Picture "out.png" 2000 }
        "whisper-timing" {
            Ask "/timings" ([IO.File]::ReadAllBytes("$models/samples/hello.wav")) "$here/out.json" "audio/wav"
            $said = Get-Content out.json -Raw -Encoding UTF8
            if ($said -notmatch '(?i)hello') { throw "it didn't hear hello: $said" }
            $said.Substring(0, [Math]::Min(200, $said.Length))
        }
        "kokoro-voice" {
            Ask "/speak" '{"text": "नमस्ते दोस्तों", "language": "hi", "voice": "hf_alpha"}' "$here/out.wav" "application/json"
            $seconds = [double](ffprobe -v error -show_entries format=duration -of csv=p=0 out.wav); Must "reading the voice"
            if ($seconds -lt 0.5) { throw "the voice is only $seconds s long" }
            "$seconds s of Hindi"
        }
        "hyperframes-render" {
            Ask "/render" '{"html": "<div style=\"width:100%;height:100%;background:linear-gradient(#123,#456)\"></div>", "width": 540, "height": 960, "fps": 30, "duration": 1}' "$here/out.mp4" "application/json"
            Picture "out.mp4" 1000
        }
    }
    Write-Host "::notice title=$Model on Windows::It answered: $got"
} catch {
    $said = if (Test-Path "$here/host.err") { ((Get-Content "$here/host.log", "$here/host.err" -ErrorAction SilentlyContinue | Select-Object -Last 15) -join "%0A") } else { "" }
    Write-Host "::error title=$Model on Windows::$($_.Exception.Message)%0A$said"
    exit 1
} finally {
    if ($studio) { taskkill /pid $studio.Id /T /F 2>$null | Out-Null }
}
exit 0
