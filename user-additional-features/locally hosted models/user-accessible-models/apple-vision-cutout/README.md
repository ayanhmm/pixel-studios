# Apple Vision: cuts the subject out of a picture

The same cut-out as Copy Subject in Photos. The first choice for one clear subject.

## The exact version

**Apple's Vision framework, as built into macOS 14 and later (nothing to download)**

This is the version the program here was written for.

Set up from nothing with the button and tried on an 8 GB M1 on 2026-12-30.

## What it needs

| | |
|---|---|
| Runs on | A Mac with macOS 14 or later. On Windows use `rembg-cutout`. |
| Install first | Apple's command line tools (`xcode-select --install`) |
| Room on the disk | about 0.1 GB |
| Memory while it works | about 0.1 GB (measured) |
| Licence | part of macOS |
| Fetched from | nothing is downloaded |

## Set it up

**In the studio:** Connections → Background removal → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" apple-vision-cutout
```

Then Connections → Background removal → **＋ Create** → **Agents**, press **Add** under Your own model, type `apple-vision-cutout`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

## What goes in `user-data/models/apple-vision-cutout/`

`bin/cutout`, a small program built from `cutout.swift` here (about 80 KB). Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## If something goes wrong

- **No subject found**: the picture has no clear subject. Use another remover from Connections.
- **The first picture takes about 5 seconds**: macOS is loading its model; later ones take under a second.
- **Port 9105 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, and the setup's exact versions
- `serve.py`: the program (Python's standard library only)
- `cutout.swift`, `build.sh`: the cut-out itself, and what builds it into the model's folder
