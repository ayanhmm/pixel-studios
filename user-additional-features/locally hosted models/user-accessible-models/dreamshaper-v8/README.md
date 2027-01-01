# DreamShaper 8: painted and half-real pictures

Draws painted and half-real pictures from a description, offline, with draw-things-cli on a Mac. For anime, use Anything V3.

## The exact version

**DreamShaper 8 as Draw Things packs it (dreamshaper_v8_f16.ckpt), with draw-things-cli 26.1023.0**

This is the version the program here was written for. The setup fetches exactly it, never the newest.

No checksum is given for `dreamshaper_v8_f16.ckpt`: none is known yet, so the setup checks only that draw-things-cli made the file. It will be added once checked on the owner's Mac.

Not tried on the owner's Mac yet. The memory figures below are estimates, not measured.

## What it needs

| | |
|---|---|
| Runs on | A Mac only (draw-things-cli). |
| Install first | draw-things-cli (brew install draw-things-cli) |
| Room on the disk | about 2.2 GB |
| Memory while it works | about 2.3 GB (an estimate) |
| Licence | CreativeML OpenRAIL-M (the model), GPL-3.0 (draw-things-cli) |
| Fetched from | Draw Things' own model downloads |

## Set it up

**In the studio:** Connections → Image based → Generation → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" dreamshaper-v8
```

Then Connections → Image based → Generation → **＋ Create** → **Agents**, press **Add** under Your own model, type `dreamshaper-v8`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

## What goes in `user-data/models/dreamshaper-v8/`

`dreamshaper_v8_f16.ckpt` and the files draw-things-cli adds with it (about 2.1 GB). Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## Use less memory

Settings → **Largest side of a picture** (512, 640 or 768; 768 unless changed): smaller pictures take less memory and time. The card's Idle minutes also free the memory, by stopping the host. Not measured on the owner's Mac yet.

## If something goes wrong

- **“draw-things-cli not found”**: brew install draw-things-cli.
- **Slow, or the Mac stalls**: don't run it beside a voice model or a render; lower the largest side (below).
- **Port 9117 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, its setting, and the setup's exact version
- `serve.py`: the program (Python standard library only), copied from anything-v3 without the Windows part and the anime wording: 25 steps, CFG 7, clip skip 1, and the same safe negative words.
