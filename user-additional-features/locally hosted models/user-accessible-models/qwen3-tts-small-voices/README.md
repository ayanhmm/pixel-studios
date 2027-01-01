# Qwen3-TTS small: nine ready English voices

A smaller Qwen3-TTS with nine ready voices. It takes no description and no direction (the 0.6B model ignores them): for acted lines use Qwen3-TTS voice design. English only.

## The exact version

**Qwen3-TTS 12Hz 0.6B CustomVoice, 8-bit MLX (mlx-community), revision 049ef77fe881, with mlx-audio 0.6.13**

This is the version the program here was written for. The setup fetches exactly it, never the newest.

Not tried on the owner's Mac yet. The memory figures below are estimates, not measured.

## What it needs

| | |
|---|---|
| Runs on | A Mac with Apple silicon (M1 or newer) only. |
| Install first | Python 3.12 |
| Room on the disk | about 2.7 GB |
| Memory while it works | about 1.3 GB (an estimate) |
| Licence | Apache 2.0 |
| Fetched from | huggingface.co/mlx-community, pypi.org |

## Set it up

**In the studio:** Connections → Audio → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" qwen3-tts-small-voices
```

Then Connections → Audio → **＋ Create** → **Agents**, press **Add** under Your own model, type `qwen3-tts-small-voices`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

## What goes in `user-data/models/qwen3-tts-small-voices/`

`weights/` (about 2 GB) and `.venv/`. Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## Use less memory

The card's Settings → **Memory**, as in the larger Qwen3-TTS: **Low memory** loads the part that talks and the part that makes the sound one after the other, so each line takes longer to start; **Faster** keeps both loaded and needs more free memory; **Automatic** picks Faster when at least 4 GB is free as the model loads. The card's Idle minutes also free the memory, by stopping the host. Not measured on the owner's Mac yet.

## If something goes wrong

- **It refuses Hindi**: use goonj.
- **A voice is not on the list**: the voices are ryan, aiden, vivian, serena, uncle_fu, dylan, eric, ono_anna and sohee.
- **Port 9111 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, its Memory setting, and the setup's exact versions
- `serve.py`: the host (the same file in every expressive voice host): `/health`, `/speak`, Host and Origin checks, one line at a time, the model loaded on the first line and let go when idle.
- `engine.py`: what this model is (name, limits, its nine voices); it refuses Devanagari text and names goonj.
- `model.py`: the model's own calls through mlx-audio (kept apart, so tests replace it with a stand-in), copied from qwen3-tts-voice with only the call that makes the sound codes changed.
- `setup.py`: run by the app's setup; downloads the model once, from one exact revision, and only its safetensors and settings; it stops with an error when a file is missing.
- `requirements.txt`: the exact packages, the same as qwen3-tts-voice's.
