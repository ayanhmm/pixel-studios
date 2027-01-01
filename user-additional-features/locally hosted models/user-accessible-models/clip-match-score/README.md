# CLIP match score: does the picture show the description?

Scores from 0 to 1 how well a picture or a video matches its English description. It is about what is shown, not how good it looks.

## The exact version

**CLIP ViT-B/32, 8-bit ONNX (Xenova), revision 6b7c523703ae, with onnxruntime 1.32.0**

This is the version the program here was written for. The setup fetches exactly it, never the newest.

| File | SHA-256 |
|---|---|
| `model_quantized.onnx` | `0898a3facfdb27f0a041e57649b4989cfd094e4a0040d6ae75ed69917dfc7328` |
| `tokenizer.json` | `f7f3b7af117d467b58374797691a6438d3e6b9e9cef800dfd5dced7f697a90cd` |

Not tried on the owner's Mac yet. The memory figures below are estimates, not measured.

## What it needs

| | |
|---|---|
| Runs on | A Mac, a Windows PC or Linux. It runs on the processor. |
| Install first | Python 3.12 and ffmpeg |
| Room on the disk | about 0.5 GB |
| Memory while it works | about 0.6 GB (an estimate) |
| Licence | MIT |
| Fetched from | huggingface.co/Xenova/clip-vit-base-patch32, pypi.org |

## Set it up

**In the studio:** Connections → Scoring → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" clip-match-score
```

On Windows write `python` for `python3`. Then Connections → Scoring → **＋ Create** → **Agents**, press **Add** under Your own model, type `clip-match-score`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

## What goes in `user-data/models/clip-match-score/`

`model/` (about 0.1 GB) and `.venv/` (its packages). Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## Use less memory

The card's Settings → **Memory**: **Automatic** (the default) loads the model for the first request and lets it go after 10 minutes with nothing to do. **Low memory** lets it go after every request and runs it with one thread and no spare memory kept: the least memory, and each request starts slower. **Faster** keeps it loaded until the card's own **Idle minutes** stop the host. The card's Idle minutes also free the memory, by stopping the host. Not measured on the owner's Mac yet.

Settings → **Video frames looked at** (3, 5 or 9; 5 unless changed): fewer frames are quicker, more look closer at a long video. Pictures are always scored once.

## If something goes wrong

- **“Can't read the video”**: install ffmpeg (brew install ffmpeg, or winget install ffmpeg).
- **It refuses sound**: use dnsmos-voice-score for voice recordings.
- **Port 9114 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, its settings, and the setup's exact versions and checksums
- `serve.py`: the host: `/health` (answers without loading the model), `/score`, Host and Origin checks, one request at a time; the score is min(1, 2.5 × the cosine of picture and text), and a video's frames are averaged.
- `model.py`: the model's own calls (kept apart, so tests replace it with a stand-in).
- `requirements.txt`: its exact packages.
