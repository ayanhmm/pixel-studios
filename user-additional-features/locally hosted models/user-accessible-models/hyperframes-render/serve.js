// Pixel Studios host for HyperFrames (HeyGen, Apache 2.0): turns an HTML scene into an MP4.
//
// Exposes the Pixel Studios renderer contract on 127.0.0.1 only:
//   GET  /health  -> {ok, role: "render", name, browser}
//   POST /render  {html, width?, height?, fps?, duration?, quality?: "draft" | "standard" | "high", files?}  -> video/mp4
//
// `files` (optional): {"bg-0.mp4": "/absolute/path/on/this/Mac.mp4"}: videos the scene plays (a background video), copied
// next to the scene before it's rendered, so <video src="bg-0.mp4"> finds them. A video can't be put inside the HTML.
//
// `html` is the scene: HTML and CSS animations (or a full HyperFrames composition with data-composition-id).
// A plain scene is placed in a composition of width × height lasting `duration` seconds. One render at a time.
// Browser: HyperFrames downloads its own headless Chrome into ./cache; on some Macs it doesn't answer, so this host
// uses Google Chrome when it's installed (set HYPERFRAMES_BROWSER_PATH to choose another).
// Run:  node serve.js --port 9104
const http = require("http"), fs = require("fs"), path = require("path"), { spawn } = require("child_process");

const HERE = process.env.PS_FOLDER || __dirname;   // the model's own folder (node_modules, cache, jobs): this program runs from the app
const port = Number(process.argv[process.argv.indexOf("--port") + 1]) || 9104;
const WINDOWS = process.platform === "win32";
const CHROMES = WINDOWS   // Chrome, else Edge (always on Windows, the same engine)
  ? ["Google/Chrome/Application/chrome.exe", "Microsoft/Edge/Application/msedge.exe"].flatMap((p) =>
    [process.env.ProgramFiles, process.env["ProgramFiles(x86)"], process.env.LOCALAPPDATA].filter(Boolean).map((root) => path.join(root, p)))
  : ["/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"];
const BROWSER = process.env.HYPERFRAMES_BROWSER_PATH || CHROMES.find((p) => fs.existsSync(p)) || "";
const PACKAGE = path.join(HERE, "node_modules", "hyperframes");
// the program itself, run with this Node: npm's node_modules/.bin/hyperframes is a .cmd file on Windows, which can't be started directly
const CLI = (() => {
  try { const bin = JSON.parse(fs.readFileSync(path.join(PACKAGE, "package.json"), "utf8")).bin; return path.join(PACKAGE, typeof bin === "string" ? bin : bin.hyperframes); }
  catch { return path.join(PACKAGE, "package.json"); }   // not installed yet: /health says so
})();
/** Stops the render and what it started (its browser): Windows leaves those running unless the whole tree is ended. */
const stop = (p) => (WINDOWS ? spawn("taskkill", ["/pid", String(p.pid), "/T", "/F"], { stdio: "ignore" }) : p.kill("SIGTERM"));
let busy = false;

function send(res, code, body, type = "application/json") {
  const b = type === "application/json" ? Buffer.from(JSON.stringify(body)) : body;
  res.writeHead(code, { "Content-Type": type, "Content-Length": b.length });
  res.end(b);
}

function wrap(html, w, h, fps, duration) {
  if (/data-composition-id=/.test(html)) return html;   // already a HyperFrames composition
  return `<!doctype html><html><head><meta charset="utf-8"><style>html,body{margin:0;background:#000}</style></head><body>
<div id="stage" data-composition-id="scene" data-start="0" data-duration="${duration}" data-width="${w}" data-height="${h}" data-fps="${fps}" data-no-timeline
  style="position:relative;width:${w}px;height:${h}px;overflow:hidden">
${html}
</div></body></html>`;
}

// (2026-12-31) The card's Memory setting (PS_SET_MEMORY): "low" asks HyperFrames for its low-memory mode, "fast" turns that
// mode off and renders with two workers; anything else ("auto", the default) passes nothing, as before, and HyperFrames
// picks low-memory mode by itself on a computer with 8 GB or less.
const MEMORY_FLAGS = { low: ["--low-memory-mode"], fast: ["--no-low-memory-mode", "--workers", "2"] }[process.env.PS_SET_MEMORY] || [];

function render(job, quality, res) {
  return new Promise((resolve, reject) => {
    const env = { ...process.env, HYPERFRAMES_CACHE_DIR: path.join(HERE, "cache") };
    if (BROWSER) env.HYPERFRAMES_BROWSER_PATH = BROWSER;
    const p = spawn(process.execPath, [CLI, "render", "-o", "out.mp4", "--quality", quality, ...MEMORY_FLAGS], { cwd: job, env });
    let log = "";
    p.stdout.on("data", (d) => { log = (log + d).slice(-4000); });
    p.stderr.on("data", (d) => { log = (log + d).slice(-4000); });
    const timer = setTimeout(() => { stop(p); reject(new Error("The render took over 10 minutes and was stopped.")); }, 600000);
    // (2026-12-08) Pixel Studios hung up (its Cancel build): stop rendering at once
    res?.on("close", () => { if (!res.writableEnded) stop(p); });
    p.on("close", (code) => { clearTimeout(timer); code === 0 ? resolve() : reject(new Error(`hyperframes render failed (exit ${code}): ${log.slice(-800)}`)); });
  });
}

http.createServer((req, res) => {
  // only Pixel Studios on this Mac: the Host is this address and port, and no web page sent it (a page sends Origin)
  // (Pixel Studios code review 2026-12-02 #11: any website could start renders while this host ran)
  const host = String(req.headers.host || "").toLowerCase(), port = req.socket.localPort;
  if (![`127.0.0.1:${port}`, `localhost:${port}`].includes(host) || req.headers.origin !== undefined) { res.writeHead(403); return res.end(); }
  if (req.method === "GET" && req.url === "/health") return send(res, 200, { ok: fs.existsSync(CLI), role: "render", name: "HyperFrames", busy, browser: BROWSER || "HyperFrames' own Chrome" });
  if (req.method !== "POST" || req.url !== "/render") return send(res, 404, { error: "Not found" });
  if (busy) return send(res, 429, { error: "A render is already running: try again when it's done." });
  // (Pixel Studios code review 2026-12-02 #33) taken at once: two requests arriving together both got past the check
  // while their bodies were still being read
  busy = true;
  let ended = false;
  req.on("close", () => { if (!ended) busy = false; });   // the request broke off (or was too big) before its end
  const chunks = [];
  let size = 0;
  req.on("data", (c) => { size += c.length; if (size > 20e6) req.destroy(); else chunks.push(c); });
  req.on("end", async () => {
    ended = true;
    let job;
    try {
      const b = JSON.parse(Buffer.concat(chunks).toString("utf8") || "{}");
      const w = Math.round(b.width || 1080), h = Math.round(b.height || 1920), fps = Math.round(b.fps || 30), duration = Number(b.duration || 5);
      const quality = ["draft", "standard", "high"].includes(b.quality) ? b.quality : "standard";
      if (typeof b.html !== "string" || !b.html.trim()) return send(res, 400, { error: "html is needed" });
      if (w < 64 || w > 4096 || h < 64 || h > 4096 || w % 2 || h % 2) return send(res, 400, { error: "width and height are even numbers from 64 to 4096" });
      if (fps < 1 || fps > 60 || !(duration > 0 && duration <= 600)) return send(res, 400, { error: "fps is 1 to 60, duration 0 to 600 s" });
      job = fs.mkdtempSync(path.join(HERE, "jobs", "job-"));
      fs.writeFileSync(path.join(job, "index.html"), wrap(b.html, w, h, fps, duration));
      for (const [name, from] of Object.entries(b.files || {})) {
        if (!/^[a-z0-9-]{1,40}\.mp4$/.test(name) || typeof from !== "string" || !path.isAbsolute(from) || !from.endsWith(".mp4") || !fs.existsSync(from))
          throw new Error(`files: ${name} must be a name like bg-0.mp4 and an MP4 file on this computer`);
        fs.copyFileSync(from, path.join(job, name));
      }
      await render(job, quality, res);
      send(res, 200, fs.readFileSync(path.join(job, "out.mp4")), "video/mp4");
    } catch (e) {
      send(res, 500, { error: String(e.message || e) });
    } finally {
      busy = false;
      if (job) fs.rmSync(job, { recursive: true, force: true });
    }
  });
}).listen(port, "127.0.0.1", () => {
  fs.mkdirSync(path.join(HERE, "jobs"), { recursive: true });
  console.log(`[hyperframes] listening on http://127.0.0.1:${port} (browser: ${BROWSER || "HyperFrames' own"})`);
});
