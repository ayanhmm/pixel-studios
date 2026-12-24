// ------------------------------------------------------------ warnings that ask
// (2026-12-24, owner) The studio doesn't refuse a big request or cut off a long-running tool on its own: it asks here, and
// the person decides. Two cases: a request over the usual size (askBigRequest, called by call() in core/dom.js) and a tool
// (ffmpeg…) running past its usual time (slowToolsCheck, below: the server lists them at /api/slow-tools).

// A pop-up with choices; answers the chosen value. choices[0] is the safe one: Esc picks it. One at a time, in turn.
function askLimit({ title, text, choices }) {
  askLimit.line = (askLimit.line || Promise.resolve()).then(() => new Promise((res) => {
    let d = $("#ask-limit");
    if (!d) { d = document.createElement("dialog"); d.id = "ask-limit"; d.style.width = "min(460px, 90vw)"; document.body.append(d); }
    d.innerHTML = `<form method="dialog"><h3 style="margin:0 0 6px">${esc(title)}</h3><p class="muted" style="margin:0 0 14px">${esc(text)}</p>
      <div class="row" style="justify-content:flex-end;gap:8px">${choices.map((c) => `<button value="${esc(c.value)}" class="${c.primary ? "" : "ghost"}">${esc(c.label)}</button>`).join("")}</div></form>`;
    const done = (v) => { d.onclick = d.oncancel = null; if (d.open) d.close(); res(v); };
    d.onclick = (e) => { const b = e.target.closest("button[value]"); if (b) { e.preventDefault(); done(b.value); } };
    d.oncancel = (e) => { e.preventDefault(); done(choices[0].value); };
    d.showModal();
    $("button:not(.ghost)", d)?.focus();
  }));
  return askLimit.line;
}

// A request over the usual size: "send" (again, with the yes) or "cancel". d is the server's 413 answer (see web/HttpDoor).
function askBigRequest(d) {
  const mb = (n) => (n >= 104857600 ? Math.round(n / 1048576) : (n / 1048576).toFixed(1));
  const what = d.upload ? "file" : "request";
  return askLimit({
    title: `That ${what} is bigger than usual`,
    text: `${d.error} The studio can take up to about ${mb(d.room)} MB right now, but ${d.upload ? "it will use that much disk space" : "holding it uses a lot of memory and the studio may slow down meanwhile"}. Send it anyway?`,
    choices: [{ value: "cancel", label: "Cancel" }, { value: "send", label: "Send it anyway", primary: true }],
  });
}

// A tool past its usual time: keep waiting (asked again after another while) or stop it. Asked about each one once.
const SLOW_TOOLS = { shown: new Set(), asking: false };
async function slowToolsCheck() {
  if (SLOW_TOOLS.asking) return;
  let list;
  try { const r = await fetch("/api/slow-tools"); if (!r.ok) return; list = (await r.json()).tools || []; } catch { return; }
  const t = list.find((x) => !SLOW_TOOLS.shown.has(x.id));
  if (!t) return;
  SLOW_TOOLS.asking = true; SLOW_TOOLS.shown.add(t.id);
  const ran = t.seconds >= 120 ? `${Math.round(t.seconds / 60)} minutes` : `${t.seconds} seconds`, usual = t.limit >= 120 ? `${Math.round(t.limit / 60)} minutes` : `${t.limit} seconds`;
  try {
    const a = await askLimit({
      title: `${t.tool} is taking a long time`,
      text: `${t.tool} has been running for ${ran}, longer than the usual ${usual}. It may just be a big job (a long video, a model download), or it may be stuck. Stopping it cancels what it was doing; that step fails and can be done again.`,
      choices: [{ value: "keep", label: "Keep waiting", primary: true }, { value: "stop", label: "Stop it" }],
    });
    await fetch(`/api/slow-tools/${encodeURIComponent(t.id)}/${a}`, { method: "POST" }).catch(() => {});
  } finally { SLOW_TOOLS.asking = false; }
}
setInterval(slowToolsCheck, 4000);
