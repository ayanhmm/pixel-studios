# DNSMOS: how clean does a voice recording sound?

Scores a voice recording from 1 to 5 for how clean it sounds, with separate figures for the speech and the background. It does not judge acting or music. The model is Microsoft's (DNSMOS, from the DNS Challenge, CC BY 4.0); the program around it is our own.

## The exact version

**DNSMOS sig_bak_ovr.onnx from microsoft/DNS-Challenge, commit 785ab12275d5, with onnxruntime 1.32.0**

This is the version the program here was written for. The setup fetches exactly it, never the newest.

| File | SHA-256 |
|---|---|
| `sig_bak_ovr.onnx` | `269fbebdb513aa23cddfbb593542ecc540284a91849ac50516870e1ac78f6edd` |

The model file is by Microsoft (microsoft/DNS-Challenge, CC BY 4.0): credit Microsoft when you share scores made with it.

Not tried on the owner's Mac yet. The memory figures below are estimates, not measured.

## What it needs

| | |
|---|---|
| Runs on | A Mac, a Windows PC or Linux. It runs on the processor. |
| Install first | Python 3.12 and ffmpeg |
| Room on the disk | about 0.2 GB |
| Memory while it works | about 0.3 GB (an estimate) |
| Licence | CC BY 4.0 (Microsoft) |
| Fetched from | github.com/microsoft/DNS-Challenge, pypi.org |

## Set it up

**In the studio:** Connections → Scoring → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" dnsmos-voice-score
```

On Windows write `python` for `python3`. Then Connections → Scoring → **＋ Create** → **Agents**, press **Add** under Your own model, type `dnsmos-voice-score`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

## What goes in `user-data/models/dnsmos-voice-score/`

`model/` (about 1 MB) and `.venv/` (its packages). Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## Use less memory

The card's Settings → **Memory**: **Automatic** (the default) loads the model for the first request and lets it go after 10 minutes with nothing to do. **Low memory** lets it go after every request and runs it with one thread and no spare memory kept: the least memory, and each request starts slower. **Faster** keeps it loaded until the card's own **Idle minutes** stop the host. The card's Idle minutes also free the memory, by stopping the host. Not measured on the owner's Mac yet.

## If something goes wrong

- **“Can't read the sound”**: install ffmpeg (brew install ffmpeg, or winget install ffmpeg).
- **Port 9115 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, its settings, and the setup's exact versions and checksums
- `serve.py`: the host: `/health` (answers without loading the model), `/score`, Host and Origin checks, one request at a time; 9.01 s windows a second apart, each corrected with Microsoft's published polynomials, then averaged.
- `model.py`: the model's own calls (kept apart, so tests replace it with a stand-in).
- `requirements.txt`: its exact packages.
