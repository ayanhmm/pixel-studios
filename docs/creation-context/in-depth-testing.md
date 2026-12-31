# In-depth testing: what to do when the owner asks for it

For any session told to "test in depth", "test everything properly", "visually verify all pages" or "verify whatever remains". It is what the main session has done in such rounds, in order (written 2026-12-31, on the owner's word). How to run things and the known traps are in [testing-and-running.md](testing-and-running.md); this page says **what a full round covers**.

## When, and when not
- **Only when he asks, or before pushing a big batch or a wide server change.** Between pushes, for a commit or for a small change: try only what changed ([rules.md](rules.md)).
- "Skip in-depth testing" still means: it compiles, the few groups it touches pass, and each changed page was looked at once.
- When he asks for it, running every group yourself is right. The test map is still left to GitHub (no `--make-map`).

## Before you start
1. **List what is to be tested**: everything changed since the last full round (status.md, history.md, the commits he asked about), one line each, with where it is on the screen. That list is the plan and, at the end, the report.
2. **Work on a scratch copy**, never his real data or the live studio on 8765: own folder, own port, own data. No posting, no paid model, no real key, no recording from his microphone. Things you make are called "TEST …".
3. **Look at the room**: free disk, free memory, and what is already running. This is a small computer: one heavy thing at a time (a render, a local model, Chrome, the full tests), and never stop a program you didn't start.

## 1. Automatic checks
In this order; stop and fix when one fails.
1. Everything compiles with no warning (`javac -Xlint:all -Werror`, see testing-and-running.md) and `src/test/check-pages.sh` (every page file parses).
2. `src/test/run.sh layout_guard unit`: the quick ones that catch most slips.
3. **Every group**, in three or four parts side by side, each on its own ports. Save as a `bash` script, run it in the background from the scratch copy, and read the logs at the end:

```bash
#!/bin/bash
# all-groups.sh <folder for the logs>: every test group, in 3 parts side by side
LOGS="$1"; PARTS=3; mkdir -p "$LOGS"
all=$(sed -n '/GROUPS = List.of(/,/);/p' src/test/java/testsupport/runner/Order.java | grep -o '"[^"]*"' | tr -d '"')
for p in $(seq 0 $((PARTS - 1))); do
  part=$(echo "$all" | awk -v n=$PARTS -v p="$p" 'NR % n == p')
  PS_TEST_PORT_BASE=$((9100 + p * 20)) src/test/run.sh $part > "$LOGS/part-$p.log" 2>&1 &
done
wait
for f in "$LOGS"/part-*.log; do echo "$f: $(grep -c '^  PASS' "$f") passed, $(grep -c '^  FAIL' "$f") failed"; grep -A14 '^  FAIL\|error:' "$f"; done
```

4. **A failure is read, not repeated until it passes.** Run that group alone: if it passes alone, it was the load or another group's data, and you say so. If it fails alone, find out whether the old code fails too. Know the ones that come from the computer (a router that answers for addresses that don't exist fails `unit`'s network check; no MakeHuman data skips part of the 3D builder).
5. Count the passes against the number of groups: a part that stopped early looks like a pass.

## 2. Every page, by eye
On the scratch studio, in the browser pane or headless Chrome, with some data in it (a project, a video with several scenes, pictures, sounds) and once with none:
- **Open every page and every tab of it**: the left menu and its menus, the top bar, each Workshop tool, each Connections page, Site Settings, a project's tabs, a video's tabs, each scene editor. Wait for it to finish drawing, take a picture **and look at the picture**. A page that "opened without an error" can still look broken.
- **Sizes and themes:** full width, 1024, 768 and 375 pixels; dark and light, and one other colour theme. Not every page in every combination: every page at full width in dark, then the changed pages and one of each kind in the rest.
- **Read the console** after each page. No error, no failed request.
- **Look for:** things sticking out of their card or window, text cut off or on top of something, sideways scrolling, buttons of uneven size or not in line, empty gaps, grey on grey, a missing picture or icon, two wordings for one thing, a number on a tab, an open section that should start closed.
- **Leave a page alone for a few seconds**: it must not draw itself again and again (case `page-does-not-redraw-itself`).

This, pasted in the page's console, finds what the eye misses. It only reads; each line it gives is something to look at, not yet a fault (the round "?" is small on purpose: it can be pressed a little outside its edge):

```js
(() => {
  const seen = (e) => { const r = e.getBoundingClientRect(); return r.width > 0 && r.height > 0 && getComputedStyle(e).visibility !== "hidden"; };
  const say = (e) => `${e.tagName.toLowerCase()}${e.id ? "#" + e.id : ""}.${[...e.classList].join(".")} "${(e.innerText || "").trim().slice(0, 30)}"`;
  const all = [...document.querySelectorAll("body *")].filter(seen), out = {};
  out.sideways = document.documentElement.scrollWidth - innerWidth;
  out.stickingOut = all.filter((e) => /card/.test(e.className) && e.scrollWidth > e.clientWidth + 1 && getComputedStyle(e).overflowX === "visible").map(say).slice(0, 15);
  out.noName = all.filter((e) => e.matches("button, a[href], [role=button]") && !(e.innerText || "").trim() && !e.getAttribute("aria-label") && !e.title).map(say).slice(0, 15);
  out.noLabel = all.filter((e) => e.matches("input:not([type=hidden]), select, textarea") && !e.labels?.length && !e.getAttribute("aria-label") && !e.title && !e.placeholder).map(say).slice(0, 15);
  out.tooSmall = all.filter((e) => e.matches("button, select, [role=button]") && Math.min(e.offsetWidth, e.offsetHeight) < 24).map(say).slice(0, 15);
  out.brokenPictures = all.filter((e) => e.tagName === "IMG" && e.complete && !e.naturalWidth).map((e) => e.src).slice(0, 15);
  return JSON.stringify(out, null, 1);
})()
```

## 3. Every change, used the way he uses it
For each line of your list, from its real button, not by calling its function:
- Do the whole job: make it, save, reload the page, open it again, change it, duplicate it, delete it, bring it back from Recently deleted.
- Press every new control twice, and open every window twice. Enter in fields; Escape; a click outside; Back and Forward; the address opened in a new tab; leave with something unsaved.
- **A window over a window**: a picker opened from inside a pop-up must come back to that pop-up. Click where two things overlap: only the top one may answer.
- Odd values: empty, nought, very long, Hindi, quotes and `<b>`, a huge file, a wrong kind of file, a 3.47-second sound.
- With its add-on switched off: the screen stays and says who to ask. With no model connected. With an old project saved before the change.
- The same thing everywhere else it appears: a fault in one card, picker or menu is looked for in all of them, and fixed at the shared place.
- Also through **Auto-pilot's tools, MCP, import, export, duplicate and backup**, when the change stores or offers something.

## 4. Things that move or sound
- Take frames **one second apart** and look at them side by side; a still picture hides most faults. For a movement: does it move, in the right direction, with feet on the ground, from the front too?
- **Render for real**, not only the preview: a scene, then one whole Compile of a short TEST video with voice, music, captions and a watermark. Compare the file with the preview at three moments; check length, size and that there is sound in it.
- For sound, measure (loudness, peaks, silence, the words with the word-timing model) and say it was measured. How it sounds is his to judge: say so and give him the file.
- Each local model that the change touches: one real result, then stop it.
- 3D: turn it, look from all sides, and note how long a frame takes with a full scene.

## 5. Browsers and computers
- Chrome **and Safari's engine**. Safari has had faults of its own: Hindi mixed with Latin letters, empty colour boxes, more than 100 address changes in 10 seconds.
- Windows and Linux run on GitHub after a push. Say "not tried on Windows" when it wasn't; look at GitHub's result only if he wants it.

## 6. The written cases
In the **Dev test studio** (Site Settings → Developer tools, on the scratch copy): follow every case in **Before a push**, and those of each area on your list; save each result, with a picture when it fails. A step with a word that isn't on the screen is *Blocked*: correct the case.

## 7. Speed
Compare with before the change: the start, `GET /api/state`, the pages that changed, memory after opening many pages. More than about 10% slower needs a reason.

## When something is wrong
Find the cause before fixing it, and look for the same cause elsewhere. A fix gets a test that fails on the old code and, when it could be seen on the screen, a case in the Dev test studio. Then run what the fix touches again, and at the end the whole of step 1 once more if anything shared changed.

## Finish
- Stop the programs you started, delete the TEST things and the copies you made, put changed settings back.
- Note in [status.md](status.md) the date, what the round covered and what it didn't.
- **Tell him, in plain words:** what was tested (his list, line by line), what was wrong and is fixed, what is still wrong, and **what was not tested and why**. "Tests pass" is not "I used it", and "I looked at it" is only said of pages whose picture you looked at. Don't commit, push or restart the live studio as part of testing: those wait for his word.

Add to this page when a round teaches something new: one line, where it belongs.
