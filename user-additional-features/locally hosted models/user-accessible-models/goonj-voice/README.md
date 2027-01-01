# goonj: a voice for Hindi, Hinglish and Indian English

Fifteen voices that read Hindi (Devanagari), Hinglish and English with an Indian accent. It takes no acting directions; the studio changes pace and pitch itself.

## The exact version

**goonj-1-82M, revision 7056ccc1a0b5, with kokoro 0.9.4 and torch 2.15.0**

This is the version the program here was written for. The setup fetches exactly it, never the newest.

| File | SHA-256 |
|---|---|
| `kokoro_hindi_final.pth` | `beb3b2c31a2339a150bcb7faeb456c2861e0a738906cd816a28c0a448960d154` |

The checksums of its settings, word list and 15 voices are in `pixel-host.json`.

Tried on an 8 GB M1 on 2026-12-30: ready in 11 s, a sentence in 1.4 s. Not tried on Windows.

## What it needs

| | |
|---|---|
| Runs on | A Mac or a Windows PC. It runs on the processor. |
| Install first | Python 3.11 |
| Room on the disk | about 1.4 GB |
| Memory while it works | about 1.2 GB (measured) |
| Licence | Apache 2.0 |
| Fetched from | huggingface.co/BH-Builds/goonj-1-82M, pypi.org, github.com/explosion/spacy-models |

## Set it up

**In the studio:** Connections → Audio → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" goonj-voice
```

On Windows write `python` for `python3`. Then Connections → Audio → **＋ Create** → **Agents**, press **Add** under Your own model, type `goonj-voice`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

## What goes in `user-data/models/goonj-voice/`

`model/` (the voices, 320 MB) and `.venv/` (its packages, 1.1 GB). Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## Use less memory

- **Memory**: *Automatic*, the default, loads the model once when the program starts, as before. *Low memory* loads it for each line and lets it go after, so each line starts a few seconds later. Not measured on the owner's Mac yet.
- **Processor use**: 4 cores, the default, as before; 1 or 2 is slower but keeps the Mac cooler and quieter. It doesn't change memory.

## If something goes wrong

- **Python 3.11 is needed exactly**: PyTorch 2.15.0 with these packages was set up and tried with it.
- **“phontab: No such file” when it starts**: fixed on 2026-12-30 in this program (macOS had emptied a temporary copy). Start it again.
- **A folder with a very long path**: its speech part can't read one over about 160 characters, so it uses a 19 MB copy in the temporary folder.
- **Port 9103 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, and the setup's exact versions
- `serve.py`: the program
- `requirements.txt`: its exact packages
