// ------------------------------------------------------------ Alerts: error boxes under the top bar
// Expired sign-ins, the studio not answering, and anything that failed. Each one fades away by itself after
// ALERT_SECONDS (paused while the pointer is on it) and doesn't come back until something changes. Lasting problems
// stay visible where they matter: the left menu ("⚠ reconnect needed") and the account's card in its dashboard.
// Only "Pixel Studios isn't responding" stays, until the studio answers again.
const ALERT_SECONDS = 8;
const alertTimers = new Map();   // alert key -> timer
const errorsList = [];   // [{id, msg, n, at, detail}]
// (2026-12-02, owner: "in all error popups, give a copy full error button") everything about an error, as text to paste
// into a chat or a note: what it said, the request and the studio's whole answer, where and when
function errorText(msg, detail = {}, at = Date.now()) {
  const ans = String(detail.answer ?? "").trim();
  return [`Pixel Studios error: ${msg}`, detail.path ? `Request: ${detail.method || "GET"} /api/${detail.path}` : "", detail.status != null ? `Status: ${detail.status}` : "",
    ans && ans !== JSON.stringify({ error: msg }) ? `Answer: ${ans.length > 4000 ? ans.slice(0, 4000) + "…" : ans}` : "",
    `Page: ${location.pathname}`, `Time: ${new Date(at).toLocaleString()}`].filter(Boolean).join("\n");
}
async function copyText(text, btn) {
  let ok = false;
  try { await navigator.clipboard.writeText(text); ok = true; } catch {
    const ta = document.createElement("textarea"); ta.value = text; ta.style.cssText = "position:fixed;left:-9999px"; document.body.append(ta); ta.select();
    try { ok = document.execCommand("copy"); } catch { ok = false; } ta.remove();
  }
  if (btn) { const was = btn.dataset.label ||= btn.textContent; btn.textContent = ok ? "✓ Copied" : "Couldn't copy"; setTimeout(() => { btn.textContent = was; }, 1500); }
  return ok;
}
// Copies, then says how it went; true when it was copied.
async function copyToast(text, done, fail = "Couldn't copy") { const ok = await copyText(text); toast(ok ? done : fail); return ok; }
let errorSeq = 0;
const LONG_WAIT_MIN = 15;   // a clip waiting this long: the site may have signed the user out
const waitedMinutes = (c) => c.waiting_since ? Math.floor((Date.now() / 1000 - c.waiting_since) / 60) : 0;

// Something didn't work (a save, an upload, a request): a red box near the top for 5 seconds (or until ×), as well as
// the list of recent errors in the alert bar. Over an open pop-up too (the top layer).
function errorBox(msg, full = msg) {
  let box = $("#errbox");
  if (!box) { box = document.createElement("div"); box.id = "errbox"; box.setAttribute("role", "alert"); document.body.append(box); }
  box.innerHTML = `<span class="eb-ic" aria-hidden="true">!</span><div class="eb-txt"><b>That didn't work</b><span>${esc(msg)}</span></div><button type="button" class="eb-x" aria-label="Close">×</button>`;
  onTop(box, { pressed: true, stays: true });
  box.classList.add("show");
  clearTimeout(errorBox.closing);   // (2026-12-12) a close still fading must not hide this new error
  $(".eb-x", box).onclick = () => { clearTimeout(errorBox.t); box.classList.remove("show"); clearTimeout(errorBox.closing); errorBox.closing = setTimeout(() => { if (!box.classList.contains("show")) try { box.hidePopover(); } catch { /* not a popover */ } }, 200); };
  $(".eb-x", box).insertAdjacentHTML("beforebegin", `<button type="button" class="eb-copy" data-tip="Copy the whole error (what it said, the request and the studio's answer) to paste somewhere">⧉ Copy</button>`);
  $(".eb-copy", box).onclick = () => { clearTimeout(errorBox.t); copyText(full, $(".eb-copy", box)); };
  box.onmouseenter = () => clearTimeout(errorBox.t);   // it stays while the pointer is on it
  box.onmouseleave = () => { clearTimeout(errorBox.t); errorBox.t = setTimeout(() => $(".eb-x", box)?.click(), 3000); };
  clearTimeout(errorBox.t);
  errorBox.t = setTimeout(() => $(".eb-x", box)?.click(), 5000);
}
// (2026-12-24) Developer tools → Show errors on screen sets this while it is on, to list each message too; null otherwise
let showErrorWatch = null;
function showError(msg, detail = {}) {
  try { showErrorWatch?.(msg, detail); } catch { /* the list must never stop the error being shown */ }
  errorBox(msg, errorText(msg, detail));
  const same = errorsList.find((e) => e.msg === msg);
  if (same) { same.n++; same.at = Date.now(); same.detail = detail; }
  else errorsList.unshift({ id: ++errorSeq, msg, n: 1, at: Date.now(), detail });
  errorsList.length = Math.min(errorsList.length, 4);   // the 4 most recent
  renderAlerts();
}

function hiddenAlerts() { try { return JSON.parse(sessionStorage.getItem("pixelstudios-hidden-alerts") || "[]"); } catch { return []; } }

const PAGE_VERSION = { first: 0 };
function renderAlerts() {
  const box = $("#alerts");
  if (!box) return;
  const hidden = hiddenAlerts();
  const items = [];
  // the studio's page code changed since this page was opened: old code can draw scenes the old way, so reload
  if (S.config?.page_version) { PAGE_VERSION.first ||= S.config.page_version; if (S.config.page_version !== PAGE_VERSION.first) items.push({ cls: "warn", key: `page:${S.config.page_version}`, sticky: true,
    html: `<b>Pixel Studios was updated since this page was opened.</b> Reload it so scenes are made with the new code (an old page can make them the old way).`, actions: [["Reload", "reload"]] }); }
  if (S.offline) items.push({ cls: "bad", key: "offline", sticky: true,
    html: `<b>Pixel Studios isn't responding.</b> It may have stopped, or your Mac was asleep. Start it again with <code>start.command</code> (or <code>./run.sh</code>); this page reconnects by itself. Changes made meanwhile aren't saved.` });
  items.push(...(publishing()?.alerts() || []), ...unsentAlerts());   // sign-ins (the publishing add-on's), posts that didn't go out
  errorsList.forEach((e) => items.push({ cls: "bad", key: "err" + e.id, err: e.id, actions: [["⧉ Copy", "copy"]], full: errorText(e.msg, e.detail, e.at),
    html: `${esc(e.msg)}${e.n > 1 ? ` <span class="muted">(×${e.n})</span>` : ""} <span class="muted" style="font-size:var(--size-tiny)">${new Date(e.at).toLocaleTimeString()}</span>` }));
  const shown = items.filter((i) => !hidden.includes(i.key));
  const html = shown.map((i, n) => `<div class="alert ${i.cls}" role="alert" data-alert="${n}">
      <span class="alert-icon">${i.cls === "warn" ? "⚠" : "⛔"}</span><div class="grow">${i.html}</div>
      ${(i.actions || []).map(([label, act]) => `<button class="small ${act === "reconnect" ? "" : "ghost"}" data-act="${act}">${label}</button>`).join("")}
      ${i.sticky ? "" : `<button class="ghost small alert-x" title="${i.err ? "Close" : "Hide until next time"}" aria-label="${i.err ? "Close" : "Hide until next time"}">✕</button>`}</div>`).join("");
  if (html === renderAlerts.html && box.childElementCount === shown.length) return;   // (2026-12-02 #25) nothing new: not read out again
  renderAlerts.html = html;
  box.innerHTML = html;
  const dismiss = (i) => {
    clearTimeout(alertTimers.get(i.key));
    alertTimers.delete(i.key);
    if (i.err) { const at = errorsList.findIndex((e) => e.id === i.err); if (at >= 0) errorsList.splice(at, 1); }
    else sessionStorage.setItem("pixelstudios-hidden-alerts", JSON.stringify([...new Set([...hiddenAlerts(), i.key])]));
    renderAlerts();
  };
  const later = (i, el, sec) => {
    clearTimeout(alertTimers.get(i.key));
    alertTimers.set(i.key, setTimeout(() => {
      const now = $(`[data-key="${CSS.escape(i.key)}"]`, box);
      if (now) { now.classList.add("leaving"); setTimeout(() => dismiss(i), 400); } else dismiss(i);
    }, sec * 1000));
  };
  $$("[data-alert]", box).forEach((el) => {
    const i = shown[Number(el.dataset.alert)];
    el.dataset.key = i.key;
    $$("[data-act]", el).forEach((b) => b.onclick = () => b.dataset.act === "copy" ? copyText(i.full || "", b) : b.dataset.act === "reload" ? location.reload() : i.on?.[b.dataset.act]?.());
    $(".alert-x", el)?.addEventListener("click", () => dismiss(i));
    if (i.sticky) return;
    if (!alertTimers.has(i.key)) later(i, el, ALERT_SECONDS);
    el.addEventListener("mouseenter", () => { clearTimeout(alertTimers.get(i.key)); alertTimers.set(i.key, 0); });
    el.addEventListener("mouseleave", () => later(i, el, 3));
  });
}

// keep "waiting for N min" current on an open video
setInterval(() => {
  if (view.reelId && !typing() && S.reels.some((r) => r.id === view.reelId && r.clips.some((c) => c.status === "waiting"))) render();
}, 60000);

