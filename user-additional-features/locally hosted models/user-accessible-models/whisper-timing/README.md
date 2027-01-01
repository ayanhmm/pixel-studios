# Whisper: when each word is said

Finds the start and end of every word in a voice, for captions, mouths and sounds that follow a word.

## The exact version

**whisper.cpp 1.9.6 (commit 79b11911d9d3; on Windows build b5907) with the base model, revision 5359861c739e**

This is the version the program here was written for. The setup fetches exactly it, never the newest.

| File | SHA-256 |
|---|---|
| `ggml-base.bin` | `60ed5bc3dd14eea856493d334349b405782ddcaf0028d4b5df4088345fba2efe` |
| `ggml-small.bin (optional)` | `1be3a9b2063867b937e64e2ec7483364a79917e157fa98c5d94b5c1fffea987b` |
| `whisper-bin-x64.zip (Windows)` | `ecca07b277d943e9b9f4712856a144b857271a6b333104e511e1988e80db582b` |

Tried on an 8 GB M1 on 2026-12-30: the sample recording in 1.6 s.

## What it needs

| | |
|---|---|
| Runs on | A Mac or a Windows PC (Windows gets the ready-made program). |
| Install first | ffmpeg; on a Mac also git, cmake and Apple's command line tools, because whisper-cli is built there (about 3 minutes) |
| Room on the disk | about 0.3 GB |
| Memory while it works | about 0.4 GB (measured) |
| Licence | MIT |
| Fetched from | github.com/ggml-org/whisper.cpp, huggingface.co/ggerganov/whisper.cpp |

## Set it up

**In the studio:** Connections → Captions → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" whisper-timing
```

On Windows write `python` for `python3`. Then Connections → Captions → **＋ Create** → **Agents**, press **Add** under Your own model, type `whisper-timing`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

**The small model** (488 MB, better at Hindi, optional):

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" whisper-timing --with small
```

Then pick it on the card: **Settings → Model → Small**.

## What goes in `user-data/models/whisper-timing/`

`models/` (148 MB), and `build/` with `src/` on a Mac or `bin/` on Windows. Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## If something goes wrong

- **`'array' file not found` while building**: Apple's command line tools are missing or old. Run `xcode-select --install`, then set it up again.
- **Hindi comes out in Urdu script**: the times are still right. The small model above writes Devanagari.
- **“The small model isn't downloaded”**: run the command above, or put Settings → Model back to Base.
- **Port 9102 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, and the setup's exact versions
- `serve.py`: the program (Python's standard library only)
