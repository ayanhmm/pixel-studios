# Indic-Mio: Indian languages in the voice of a sample

Hindi, 22 more Indian languages and English, in the voice of a recording you give it (your own, or one you may use). It acts a few emotions itself.

## The exact version

**Indic-Mio, revision 25feace00ca7, with MioCodec 25Hz 24kHz (3a737f0de2c6) and WavLM Base+ (98fd61b9c652)**

This is the version the program here was written for. The setup fetches exactly it, never the newest.

**Not tried here**: the model was never downloaded on this Mac. Its program is tested with a stand-in model only, and the versions were checked to install together, not to speak.

## What it needs

| | |
|---|---|
| Runs on | Made for a Mac with Apple silicon (its graphics part); elsewhere it runs on the processor, slowly. |
| Install first | Python 3.12 and git |
| Room on the disk | about 3.6 GB (an estimate) |
| Memory while it works | about 4 GB free (an estimate, not measured) |
| Licence | Apache 2.0 (Indic-Mio), MIT (MioCodec, WavLM) |
| Fetched from | huggingface.co/SPRINGLab, huggingface.co/Aratako, huggingface.co/microsoft, github.com/Aratako/MioCodec, pypi.org |

## Set it up

**In the studio:** Connections → Audio → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" indic-mio-voice
```

On Windows write `python` for `python3`. Then Connections → Audio → **＋ Create** → **Agents**, press **Add** under Your own model, type `indic-mio-voice`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

## What goes in `user-data/models/indic-mio-voice/`

`weights/` (2.1 GB) and `.venv/` (about 1.5 GB). Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## Use less memory

**Memory** (the card's Settings tab): *Automatic*, the default, keeps the models loaded until the card's Idle minutes pass, as before. *Low memory* lets them go after every line, so each line starts several seconds later but almost nothing stays in memory between lines. Not measured on the owner's Mac yet.

## If something goes wrong

- **“Needs about 4 GB of free memory”**: close other apps and stop other models. On an 8 GB Mac it may not fit at all.
- **Test says it needs a sample**: try it from a voice card that has one.
- **Port 9109 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, and the setup's exact versions
- `serve.py`: the host (the same file in every expressive voice host): `/health`, `/speak`, Host and Origin checks, one
  line at a time, the model loaded on the first line and let go when idle, a clear message when memory is short.
- `engine.py`: what this model is (name, limits) and how a request becomes sentences with emotion tags; it reads the
  tags from `pixel-host.json`.
- `model.py`: the model's own calls: Indic-Mio with transformers, MioCodec for the sound and the voice sample, and WavLM
  Base+ loaded from safetensors in place of torchaudio's pickled download (kept apart, so tests replace it).
- `setup.py`: run by the app's setup; downloads the three models once, each from one exact revision, and only their safetensors and settings.
- `requirements.txt`: the exact packages, checked for Python 3.12 on an Apple silicon Mac.
