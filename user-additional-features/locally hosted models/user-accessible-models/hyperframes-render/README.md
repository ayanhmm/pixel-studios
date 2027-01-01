# HyperFrames: turns a scene into a video

The studio's normal way to make scenes from templates, 2D and 3D: free, no watermark, full size.

## The exact version

**HyperFrames 0.9.102 (npm), with the exact packages in package-lock.json**

This is the version the program here was written for. The setup fetches exactly it, never the newest.

Tried on an 8 GB M1 on 2026-12-30: a 2-second scene in 8 s.

## What it needs

| | |
|---|---|
| Runs on | A Mac or a Windows PC. |
| Install first | Node 22 or newer, ffmpeg, and Google Chrome (on Windows Microsoft Edge will do) |
| Room on the disk | about 1.3 GB, with the cache it fills as it works |
| Memory while it works | not measured |
| Licence | Apache 2.0 |
| Fetched from | registry.npmjs.org |

## Set it up

**In the studio:** Connections → Video based → Renderers → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" hyperframes-render
```

On Windows write `python` for `python3`. Then Connections → Video based → Renderers → **＋ Create** → **Agents**, press **Add** under Your own model, type `hyperframes-render`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

## What goes in `user-data/models/hyperframes-render/`

`node_modules/` (120 MB), and `cache/` and `jobs/`, which it fills as it works (the cache can grow past 1 GB). Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## Use less memory

**Memory** (the card's Settings tab): *Automatic*, the default, passes nothing, as before: HyperFrames 0.9.102 picks its low-memory mode by itself on a computer with 8 GB or less. *Low memory* always asks for it (`--low-memory-mode`), so renders take longer. *Faster* turns it off and renders with two workers (`--no-low-memory-mode --workers 2`), which is quicker and needs more memory. Not measured on the owner's Mac yet.

## If something goes wrong

- **It hangs while rendering**: install Google Chrome. HyperFrames' own Chrome doesn't answer on some Macs. `HYPERFRAMES_BROWSER_PATH` names another browser.
- **Needs Node 22**: `brew install node` on a Mac, `winget install OpenJS.NodeJS.LTS` on Windows.
- **Port 9104 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, and the setup's exact versions
- `serve.js`: the program
- `start.sh`: starts it on a Mac, finding Node and ffmpeg in Homebrew or nvm too
- `package.json`, `package-lock.json`: the exact packages
