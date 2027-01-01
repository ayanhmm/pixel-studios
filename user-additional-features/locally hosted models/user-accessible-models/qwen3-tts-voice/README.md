# Qwen3-TTS: an English voice that acts

You describe the voice in words, and each line can say how it is spoken. English only.

## The exact version

**Qwen3-TTS 12Hz 1.7B VoiceDesign, 4-bit MLX (PowerBeef02), revision 62f2646e5549, with mlx-audio 0.6.13**

This is the version the program here was written for. The setup fetches exactly it, never the newest.

Tried on an 8 GB M1 on 2026-12-30: 4 to 8 s a line, 1.5 GB at most, in low memory.

## What it needs

| | |
|---|---|
| Runs on | A Mac with Apple silicon (M1 or newer) only. |
| Install first | Python 3.12 |
| Room on the disk | about 2.5 GB |
| Memory while it works | about 1.9 GB (measured) |
| Licence | Apache 2.0 |
| Fetched from | huggingface.co/PowerBeef02, pypi.org |

## Set it up

**In the studio:** Connections → Audio → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" qwen3-tts-voice
```

Then Connections → Audio → **＋ Create** → **Agents**, press **Add** under Your own model, type `qwen3-tts-voice`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

## What goes in `user-data/models/qwen3-tts-voice/`

`weights/` (1.9 GB) and `.venv/` (640 MB). Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## If something goes wrong

- **“Needs about 1.9 GB of free memory”**: close other apps, or stop other models in Connections.
- **Slow to begin**: that is low memory. Settings → Memory → Faster needs about 3 GB free (an estimate, not measured).
- **It refuses Hindi**: use goonj.
- **Port 9108 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, and the setup's exact versions
- `serve.py`: the host (the same file in every expressive voice host): `/health`, `/speak`, Host and Origin checks, one
  line at a time, the model loaded on the first line and let go when idle, a clear message when memory is short.
- `engine.py`: what this model is (name, limits, ready voices) and how a request becomes the model's instruction; it
  refuses Devanagari text and names goonj.
- `model.py`: the model's own calls through mlx-audio (kept apart, so tests replace it with a stand-in), loaded in less memory
  (the unused encoder left out, the decoder at 16 bits, the two parts one after the other unless the Memory setting says Faster).
  It also puts right a layer name the download's own settings have wrong, as it reads them.
- `setup.py`: run by the app's setup; downloads the model once, from one exact revision, and only its safetensors and settings.
- `requirements.txt`: the exact packages, checked for Python 3.12 on an Apple silicon Mac.
