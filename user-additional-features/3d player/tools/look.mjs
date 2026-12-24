// A picture of a 3D object from chosen angles, for an agent (or anyone) to look at (2026-12-10). The studio must be running.
//   node look.mjs <picture id or name> [views] [out.png]
//   node look.mjs "Village Girl 3D v2"                          front, right, back and top, in one picture
//   node look.mjs img-1234 "three-quarter,top,45:-30" a.png     your own angles: a name, or H:V in degrees
// Views: front right left back top bottom three-quarter, or H:V (H -180 to 180 turns it; V 90 from above, -90 from below).
// It prints the picture's path. Nothing in the studio is changed. Needs Google Chrome and Node 22 or newer.
import { spawn, spawnSync } from "node:child_process";
import { existsSync, mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const WINDOWS = process.platform === "win32";
const CHROME = process.env.PIXEL_STUDIOS_CHROME || (WINDOWS && [process.env.ProgramFiles, process.env["ProgramFiles(x86)"], process.env.LOCALAPPDATA].filter(Boolean)
  .flatMap((root) => [join(root, "Google/Chrome/Application/chrome.exe"), join(root, "Microsoft/Edge/Application/msedge.exe")]).find((p) => existsSync(p)))
  || "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome";   // another Chrome (the tests on Linux, 2026-12-15)
const [model, views = "front,right,back,top", out] = process.argv.slice(2);
const stop = (why) => { console.error(why); process.exit(1); };
if (!model) stop('Use: node look.mjs <picture id or name> [views] [out.png]\nViews: front,right,left,back,top,bottom,three-quarter or H:V like 45:-30');
if (!existsSync(CHROME)) stop("Google Chrome isn't installed.");
const base = `http://127.0.0.1:${process.env.PIXEL_STUDIOS_PORT || 8765}/addons/3d-player/page/look.html`;
if (!(await fetch(base).then((r) => r.ok).catch(() => false))) stop("The studio isn't running (or the 3D player isn't installed).");
const file = resolve(out || join(dirname(fileURLToPath(import.meta.url)), "..", "user-data", "looks", model.replace(/[^A-Za-z0-9._-]/g, "-") + ".png"));

const profile = mkdtempSync(join(tmpdir(), "ps-look-"));
const chrome = spawn(CHROME, ["--headless=new", "--disable-gpu", "--enable-unsafe-swiftshader", "--no-first-run", "--no-default-browser-check", "--hide-scrollbars", "--remote-debugging-port=0", `--user-data-dir=${profile}`, "about:blank"], { stdio: ["ignore", "ignore", "pipe"], detached: !WINDOWS });
const done = async (code, say) => {
  // Chrome runs in its own process group so its helpers stop with it; otherwise they keep writing to the profile.
  if (WINDOWS) spawnSync("taskkill", ["/pid", String(chrome.pid), "/T", "/F"]);
  else try { process.kill(-chrome.pid, "SIGTERM"); } catch { chrome.kill(); }
  await new Promise((ok) => (chrome.exitCode !== null || chrome.signalCode ? ok() : chrome.once("exit", ok)));
  await new Promise((ok) => setTimeout(ok, 300));
  // Chrome's helper processes can still be writing into the profile for a moment after it exits (ENOTEMPTY,
  // 2026-12-11): retry with a pause, and never let a leftover temp folder turn a good picture into a failure.
  try { rmSync(profile, { recursive: true, force: true, maxRetries: 10, retryDelay: 200 }); } catch { /* the OS clears tmp */ }
  (code ? console.error : console.log)(say);
  process.exit(code);
};
setTimeout(() => done(1, "It took more than 90 seconds, so it was stopped."), 90000);

const address = await new Promise((ok) => { let text = ""; chrome.stderr.on("data", (d) => { text += d; const m = /DevTools listening on (ws:\S+)/.exec(text); if (m) ok(m[1]); }); });
const ws = new WebSocket(address), waiting = new Map();
await new Promise((ok, no) => { ws.onopen = ok; ws.onerror = no; });
ws.onmessage = (e) => { const m = JSON.parse(e.data); waiting.get(m.id)?.(m); waiting.delete(m.id); };
let n = 0;
const send = (method, params = {}, sessionId) => new Promise((ok, no) => { const id = ++n; waiting.set(id, (m) => (m.error ? no(new Error(m.error.message)) : ok(m.result))); ws.send(JSON.stringify({ id, method, params, sessionId })); });

try {
  const { targetId } = await send("Target.createTarget", { url: `${base}?model=${encodeURIComponent(model)}&views=${encodeURIComponent(views)}` });
  const { sessionId } = await send("Target.attachToTarget", { targetId, flatten: true });
  const ask = async (expression) => (await send("Runtime.evaluate", { expression, returnByValue: true }, sessionId)).result.value;
  let title = "";
  while (title !== "ready" && title !== "error") { await new Promise((ok) => setTimeout(ok, 150)); title = await ask("document.title"); }
  if (title === "error") await done(1, await ask('document.getElementById("grid").textContent'));
  const [width, height] = await ask('(() => { const g = document.getElementById("grid"), f = [...g.children].map((c) => c.getBoundingClientRect()); return [Math.ceil(Math.max(...f.map((r) => r.right))) + 8, Math.ceil(Math.max(...f.map((r) => r.bottom))) + 8]; })()');
  await send("Emulation.setDeviceMetricsOverride", { width, height, deviceScaleFactor: 1, mobile: false }, sessionId);
  const { data } = await send("Page.captureScreenshot", { format: "png" }, sessionId);
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(file, Buffer.from(data, "base64"));
  await done(0, file);
} catch (e) { await done(1, "It couldn't be drawn: " + e.message); }
