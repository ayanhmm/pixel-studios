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
function Fetch($address, $to) { curl.exe -sSfL --retry 3 -o $to $address; Must "downloading $address" }
function Venv { python -m venv .venv; Must "venv"; .venv\Scripts\python.exe -m pip install -q -r requirements.txt; Must "pip install" }
# A program's Windows zip, from the newest release that has one, unpacked flat into bin\
function Program($repository, $pattern) {
    $all = Invoke-RestMethod "https://api.github.com/repos/$repository/releases?per_page=20" -Headers @{ Authorization = "Bearer $env:GH_TOKEN" }
    $file = $all | ForEach-Object { $_.assets } | Where-Object { $_.name -like $pattern } | Select-Object -First 1
    if (-not $file) { throw "no $pattern in the releases of $repository" }
    Fetch $file.browser_download_url "program.zip"
    Expand-Archive program.zip unpacked
    $exe = Get-ChildItem unpacked -Recurse -Filter *.exe | Where-Object { $_.Name -in "whisper-cli.exe", "sd-cli.exe" } | Select-Object -First 1
    if (-not $exe) { throw "the program isn't in $($file.name): $((Get-ChildItem unpacked -Recurse -File).Name -join ', ')" }
    Copy-Item $exe.DirectoryName bin -Recurse
}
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
    Copy-Item "$models/user-accessible-models/$Model/*" $here
    Set-Location $here
    switch ($Model) {
        "rembg-cutout" { Venv }
        "whisper-timing" {
            Program "ggml-org/whisper.cpp" "whisper-bin-x64.zip"
            New-Item -ItemType Directory -Force models | Out-Null
            Fetch "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.bin" "models/ggml-base.bin"
        }
        "hyperframes-render" { npm install --no-audit --no-fund; Must "npm install" }
        "kokoro-voice" {
            Venv
            New-Item -ItemType Directory -Force model | Out-Null
            $from = "https://github.com/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.0"
            Fetch "$from/kokoro-v1.0.int8.onnx" "model/kokoro-v1.0.int8.onnx"
            Fetch "$from/voices-v1.0.bin" "model/voices-v1.0.bin"
        }
        "anything-v3" { Program "leejet/stable-diffusion.cpp" "sd-*-bin-win-cpu-x64.zip" }
        default { throw "no check for $Model" }
    }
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
    $start = (Get-Content pixel-host.json -Raw -Encoding UTF8 | ConvertFrom-Json).start_windows.Replace("{port}", "$port")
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
