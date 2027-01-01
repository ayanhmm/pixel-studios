# Kokoro: a small, fast English voice

American and British English voices, and four plainer Hindi ones. The lightest voice here.

## The exact version

**Kokoro-82M v1.0, int8 ONNX (kokoro-onnx release model-files-v1.0), with kokoro-onnx 0.6.1**

This is the version the program here was written for. The setup fetches exactly it, never the newest.

| File | SHA-256 |
|---|---|
| `kokoro-v1.0.int8.onnx` | `6e742170d309016e5891a994e1ce1559c702a2ccd0075e67ef7157974f6406cb` |
| `voices-v1.0.bin` | `bca610b8308e8d99f32e6fe4197e7ec01679264efed0cac9140fe9c29f1fbf7d` |

Tried on an 8 GB M1 on 2026-12-30: ready in about 1 s, a line in about 2 s. GitHub's Windows check sets it up and has it speak whenever these files change.

## What it needs

| | |
|---|---|
| Runs on | A Mac or a Windows PC. It runs on the processor. |
| Install first | Python 3.11 |
| Room on the disk | about 0.3 GB |
| Memory while it works | about 0.2 GB (measured) |
| Licence | Apache 2.0 |
| Fetched from | github.com/thewh1teagle/kokoro-onnx, pypi.org |

## Set it up

**In the studio:** Connections → Audio → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" kokoro-voice
```

On Windows write `python` for `python3`. Then Connections → Audio → **＋ Create** → **Agents**, press **Add** under Your own model, type `kokoro-voice`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

## What goes in `user-data/models/kokoro-voice/`

`model/` (115 MB) and `.venv/` (its packages, 180 MB). Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## Use less memory

**Memory** (the card's Settings tab): *Automatic*, the default, loads the model once when the program starts and keeps it until the card's Idle minutes pass, as before. *Low memory* loads it for each line and lets it go after, with onnxruntime keeping no spare memory and using one thread, so each line starts a little later. The voices are listed without loading the model. Kokoro is small, so this saves little; how much was not measured on the owner's Mac yet.

## If something goes wrong

- **Very short lines sound weak**: join one or two words to the next line.
- **Port 9101 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, and the setup's exact versions
- `serve.py`: the program
- `requirements.txt`: its exact packages
