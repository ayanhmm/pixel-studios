// ------------------------------------------------------------ Settings menu (top right): Storage, Appearance, How to use
const settingsMenu = $("#settings-menu"), settingsBtn = $("#btn-settings");
function setMenu(open) {
  settingsMenu.hidden = !open;
  if (!open) $$("details", settingsMenu).forEach((d) => { d.open = false; });
  settingsBtn.setAttribute("aria-expanded", String(open));
  if (open) (settingsMenu.querySelector(".on") || settingsMenu.querySelector("button"))?.focus();
}
settingsBtn.onclick = (e) => { e.stopPropagation(); setMenu(settingsMenu.hidden); };
document.addEventListener("click", (e) => { if (!settingsMenu.hidden && !e.target.closest(".menu-wrap")) setMenu(false); });
document.addEventListener("keydown", (e) => {
  if (e.key === "Escape" && !settingsMenu.hidden) { setMenu(false); settingsBtn.focus(); }
  if (!settingsMenu.hidden && ["ArrowDown", "ArrowUp"].includes(e.key)) {   // move between the menu's items
    e.preventDefault();
    const items = $$("button, summary", settingsMenu).filter((x) => x.matches("summary") || !x.closest("details:not([open])")), i = items.indexOf(document.activeElement);   // only what's showing
    items[(i + (e.key === "ArrowDown" ? 1 : -1) + items.length) % items.length].focus();
  }
});
$$("[data-menu]").forEach((b) => b.onclick = () => {
  setMenu(false);
  if (b.dataset.menu === "site") siteSettings();
  if (b.dataset.menu === "shortcuts") shortcutsDialog();
  if (b.dataset.menu === "backup") backupDialog();
  if (b.dataset.menu === "bin") binDialog();
  if (b.dataset.menu === "help") go("help");
});

// ------------------------------------------------------------ Recently deleted (⚙ ▾): what was deleted, to restore or delete for good
// Deleting in the studio moves the files into user-data/work/bin/; they stay there until deleted for good here.
const BIN_KIND = { project: ["📁", "Project"], video: ["🎬", "Video"], clip: ["🎞", "Scene"], image: ["🖼", "Image"], "catalog-video": ["📹", "Catalog video"], audio: ["🎵", "Audio"], idea: ["💡", "Idea"],
  instruction: ["📋", "Instruction"], style: ["🎨", "Creation style"], card: ["🖼", "Image card"], watermark: ["💧", "Watermark"], template: ["▤", "Template"], block: ["🧩", "Motion block"],
  guide: ["📖", "Guide"], movement: ["🕺", "Movement"], aspect: ["🦴", "Movable part"], file: ["📄", "File"], "video-card": ["📹", "Video card"], library: ["#️⃣", "Caption / hashtag card"], "local-model": ["🖥", "Local model"], "idea-picture": ["💡", "Idea picture"], site: ["🌐", "Site"], "voice-preset": ["🎙", "Voice preset"], thumbnail: ["🖼", "Thumbnail"], "post-save": ["🎞", "Post production video"] };
async function binDialog(keep = {}) {
  const d = await call("GET", "bin").catch(() => null);
  if (!d) return;
  const m = $("#modal"), kinds = [...new Set(d.items.map((x) => x.kind))], picked = new Set((keep.picked || []).filter((id) => d.items.some((x) => x.id === id)));
  let kind = kinds.includes(keep.kind) ? keep.kind : "", q = keep.q || "", last = null;
  modal(`<div class="row between"><div class="row" style="gap:6px"><h2 style="margin:0">🗑 Recently deleted</h2>${help(`What you delete in the studio (projects, videos, scenes, images, audio, ideas, instructions, watermarks, your templates and blocks) comes here first, with its files, instead of being removed from your Mac. Restore puts it back where it was. Delete for good removes its files from this Mac, and can't be undone. Nothing leaves here by itself. Tick several (Shift-click ticks a run) to restore or delete them together. The files are kept in user-data/${d.folder}/.`)}</div>
      <span class="muted" style="font-size:12px">${d.items.length} item${d.items.length === 1 ? "" : "s"} · ${fmtBytes(d.bytes)}</span></div>
    ${d.items.length ? `<div class="row bin-bar">
      <label class="check" style="margin:0"><input type="checkbox" class="bin-all"> All</label>
      <input type="search" class="bin-q" placeholder="Search names" value="${esc(q)}" aria-label="Search deleted items">
      <select class="bin-kind" aria-label="Kind"><option value="">Every kind</option>${kinds.map((k) => `<option value="${k}" ${k === kind ? "selected" : ""}>${(BIN_KIND[k] || ["•", k]).join(" ")}</option>`).join("")}</select>
      <span class="bin-n muted"></span>
      <button type="button" class="ghost small bin-restore" disabled>↺ Restore</button>
      <button type="button" class="ghost small danger bin-delete" disabled>✕ Delete for good</button></div>
    <div class="bin-list" role="list" data-pg-anchor="bin"></div>` : `<div class="empty" style="margin:16px 0">Nothing here. What you delete comes here first, so you can restore it.</div>`}
    <div class="bin-fail"></div>
    <div class="row" style="margin-top:14px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {}, { cls: "wide", nodirty: true });
  const root = $("#modal-body");
  if (keep.failed?.length) $(".bin-fail", root).innerHTML = `<div class="alert warn" style="font-size:12px">${keep.failed.map((f) => `<div><b>${esc(f.name)}:</b> ${esc(f.error)}</div>`).join("")}</div>`;
  if (!d.items.length) return;
  const shown = () => d.items.filter((x) => (!kind || x.kind === kind) && wordsMatch(q, x.name));
  const row = (x) => { const [ic, label] = BIN_KIND[x.kind] || ["•", x.kind];
    return `<div class="bin-card ${picked.has(x.id) ? "on" : ""}" role="listitem" data-id="${esc(x.id)}" data-tip="${esc(x.name)}">
      <div class="bin-top"><input type="checkbox" class="bin-tick" ${picked.has(x.id) ? "checked" : ""} aria-label="Tick ${esc(x.name)}"><span class="bin-ic" aria-hidden="true">${ic}</span>
        <span class="badge">${esc(label)}</span><span class="grow"></span>${kebab([["restore", "↺ Restore"], ["delete", "✕ Delete for good", "danger"]])}</div>
      <b class="bin-title">${esc(x.name)}</b>
      <span class="muted bin-meta">Deleted ${esc(fmtDate(x.deleted))} ${esc(new Date(x.deleted).toLocaleTimeString(undefined, { hour: "2-digit", minute: "2-digit" }))}<br>${fmtBytes(x.bytes)} · ${x.files.length} file${x.files.length === 1 ? "" : "s"}</span></div>`; };
  const draw = () => {
    const xs = shown(), pg = pageOf("bin", xs), bar = pageBar("bin", pg, xs.length);
    $(".bin-list", root).innerHTML = xs.length ? `${bar}<div class="bin-grid">${pg.items.map(row).join("")}</div>${bar}` : nothingLine();
    wirePageBars($(".bin-list", root), draw);
    $$(".bin-card", root).forEach((el) => el.addEventListener("kebab", (e) => act(e.detail, [el.dataset.id])));
    const n = xs.filter((x) => picked.has(x.id)).length;
    $(".bin-n", root).textContent = n ? `${n} ticked` : "";
    $(".bin-restore", root).disabled = $(".bin-delete", root).disabled = !n;
    $(".bin-restore", root).textContent = n > 1 ? `↺ Restore ${n}` : "↺ Restore";
    $(".bin-delete", root).textContent = n > 1 ? `✕ Delete ${n} for good` : "✕ Delete for good";
    $(".bin-all", root).checked = !!xs.length && n === xs.length;
    $(".bin-all", root).indeterminate = n > 0 && n < xs.length;
  };
  const act = async (what, ids) => {
    if (!ids.length) return;
    const names = d.items.filter((x) => ids.includes(x.id)).map((x) => `“${x.name}”`);
    if (what === "delete" && !confirm(`Delete ${ids.length === 1 ? names[0] : `these ${ids.length} items`} for good? Their files are removed from this Mac and can't be restored.`)) return;
    const r = await call("POST", `bin/${what}`, { ids }).catch(() => null);
    if (!r) return;
    toast(`${what === "restore" ? "Restored" : "Deleted for good"}: ${r.done.length} item${r.done.length === 1 ? "" : "s"}${r.failed.length ? ` · ${r.failed.length} couldn't be` : ""}`);
    if (what === "restore" && r.done.length) refresh(true);
    binDialog({ kind, q, picked: [...picked].filter((id) => !r.done.includes(id)), failed: r.failed });
  };
  $(".bin-list", root).addEventListener("click", (e) => {
    const r = e.target.closest(".bin-card"); if (!r || e.target.closest(".kebab")) return;
    const ids = shown().map((x) => x.id), i = ids.indexOf(r.dataset.id), on = !picked.has(r.dataset.id);
    if (e.shiftKey && last != null && ids.includes(last)) {   // Shift-click: the whole run from the last one ticked
      const j = ids.indexOf(last); ids.slice(Math.min(i, j), Math.max(i, j) + 1).forEach((id) => on ? picked.add(id) : picked.delete(id));
    } else on ? picked.add(r.dataset.id) : picked.delete(r.dataset.id);
    last = r.dataset.id;
    draw();
  });
  $(".bin-all", root).onchange = (e) => { shown().forEach((x) => e.target.checked ? picked.add(x.id) : picked.delete(x.id)); draw(); };
  $(".bin-q", root).oninput = (e) => { q = e.target.value; delete PG.bin; draw(); };
  $(".bin-kind", root).onchange = (e) => { kind = e.target.value; delete PG.bin; draw(); };
  $(".bin-restore", root).onclick = () => act("restore", shown().filter((x) => picked.has(x.id)).map((x) => x.id));
  $(".bin-delete", root).onclick = () => act("delete", shown().filter((x) => picked.has(x.id)).map((x) => x.id));
  draw();
}

// ------------------------------------------------------------ Export & import (⚙ ▾): a backup zip in user-data/work/exports/
// Projects with their videos, the extras they use, and (only if ticked, with a passphrase) the sign-ins of every
// Instagram account and YouTube channel, sealed so the zip alone can't be read. Importing only adds; nothing is replaced.
// Export as one file (2026-12-09, owner): a project, or one video, with its pictures, voices and settings, as the same zip
// ⚙ ▾ → Export & import makes (so Import brings it back on another Mac). Sign-ins never go in.
async function exportOneFile(what, label, btn) {
  if (btn) btn.disabled = true;
  toast(`Exporting “${label}”…`);
  const d = await call("POST", "backup/export", { ...what, media: true, extras: true, connections: false, label, reveal: true }).catch(() => null);
  if (btn) btn.disabled = false;
  if (d) toast(`Saved ${d.name}: ${d.videos} video${d.videos === 1 ? "" : "s"} (shown in Finder). Bring it back with ⚙ ▾ → Export & import → Import.`);
}
function backupDialog(tab = "export") {
  const m = $("#modal"), folders = [...new Set(S.projects.map((x) => x.folder || ""))];
  const nAcc = PLATFORMS().reduce((n, pl) => n + accountsOf(pl).length, 0);
  const projBox = (x) => `<label class="check" style="margin:0"><input type="checkbox" name="bk-p" value="${esc(x.id)}" checked> ${avatar(x, 16)} ${esc(x.name)} <span class="muted">${reelsOf(x.id).length} videos</span></label>`;
  modal(`<h2>Export &amp; import</h2>
    <div class="we-tabs">${[["export", "⬇ Export"], ["import", "⬆ Import"]].map(([k, l]) => `<button type="button" class="ghost small bk-tab ${k === tab ? "on" : ""}" data-bk="${k}">${l}</button>`).join("")}</div>
    <div class="bk-export" ${tab === "export" ? "" : "hidden"}>
      <div class="row" style="gap:6px"><b>Projects</b><label class="check" style="margin:0 0 0 auto"><input type="checkbox" class="bk-all" checked> All</label></div>
      <div class="bk-projects">${folders.map((f) => `${f ? `<div class="muted" style="font-size:12px;margin-top:6px">📁 ${esc(f)}</div>` : ""}${S.projects.filter((x) => (x.folder || "") === f).map(projBox).join("")}`).join("") || `<span class="muted">No projects yet.</span>`}</div>
      <label class="check"><input type="checkbox" name="bk-media" checked> Videos and pictures too <span class="muted">(off = only the settings, scripts and texts: a small file)</span></label>
      <label class="check"><input type="checkbox" name="bk-extras" checked> The watermarks they use, your own sites, Captions &amp; hashtags, your templates and blocks, and your settings</label>
      <label class="check"><input type="checkbox" name="bk-conn" ${nAcc ? "" : "disabled"}> Sign-ins of every connection <span class="muted">(${nAcc} account${nAcc === 1 ? "" : "s"}${S.youtube_client?.has_client ? " and the Google app" : ""})</span></label>
      <div class="bk-pass" hidden>
        <div class="alert warn" style="font-size:12px">The sign-ins let anyone with them post as you. They're sealed in the zip with a passphrase you choose (at least 8 characters). Without it they can't be read, and the studio can't get it back if you forget it.</div>
        <label>Passphrase</label><input type="password" name="bk-pw" autocomplete="new-password" minlength="8">
        <label>The same again</label><input type="password" name="bk-pw2" autocomplete="new-password" minlength="8"></div>
      <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="bk-go" data-save>Export</button></div>
    </div>
    <div class="bk-import" ${tab === "import" ? "" : "hidden"}>
      <div class="muted" style="font-size:13px">Pick a backup made by Pixel Studios. You see what's in it before anything is added. Importing only <b>adds</b>: projects, videos, watermarks, sites and sign-ins already here are skipped, never replaced.</div>
      <label class="ghost-btn" style="cursor:pointer;margin-top:10px;display:inline-block">Choose a backup (.zip)…<input type="file" class="bk-file" accept=".zip,application/zip" hidden></label>
      <div class="bk-what"></div>
      <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>
    </div>`, () => {}, { cls: "wide", nodirty: true });
  const root = $("#modal-body");
  $$(".bk-tab", root).forEach((b) => b.onclick = () => backupDialog(b.dataset.bk));
  $(".bk-all", root)?.addEventListener("change", (e) => $$("[name=bk-p]", root).forEach((x) => { x.checked = e.target.checked; }));
  $("[name=bk-conn]", root).onchange = (e) => { $(".bk-pass", root).hidden = !e.target.checked; };
  $(".bk-go", root).onclick = async (e) => {
    const ids = $$("[name=bk-p]:checked", root).map((x) => x.value), conn = $("[name=bk-conn]", root).checked;
    if (!ids.length && !conn) return toast("Tick at least one project (or the sign-ins).");
    const pw = $("[name=bk-pw]", root).value;
    if (conn && pw.length < 8) return toast("The passphrase needs at least 8 characters.");
    if (conn && pw !== $("[name=bk-pw2]", root).value) return toast("The two passphrases aren't the same.");
    e.target.disabled = true; e.target.textContent = "Exporting…";
    const d = await call("POST", "backup/export", { projects: ids.length === S.projects.length ? "all" : ids, media: $("[name=bk-media]", root).checked,
      extras: $("[name=bk-extras]", root).checked, connections: conn, ...(conn ? { passphrase: pw } : {}), reveal: true }).catch(() => null);
    e.target.disabled = false; e.target.textContent = "Export";
    if (!d) return;
    m.close();
    toast(`Saved ${d.name}: ${d.projects} project${d.projects === 1 ? "" : "s"}, ${d.videos} video${d.videos === 1 ? "" : "s"}${d.connections ? `, ${d.connections} sign-in${d.connections === 1 ? "" : "s"} (sealed)` : ""} (shown in Finder)`);
  };
  onFiles($(".bk-file", root), async ([f]) => {
    if (!f) return;
    $(".bk-what", root).innerHTML = `<div class="muted" style="margin-top:8px">Reading ${esc(f.name)}…</div>`;
    const d = await upload("backup/inspect", f).catch(() => null);
    if (!d) { $(".bk-what", root).innerHTML = ""; return; }
    const cc = d.connections_count || {};
    $(".bk-what", root).innerHTML = `<div class="sp-sec"><div class="muted" style="font-size:12px">${d.scope === "videos" ? "One video's own file · " : ""}Made ${esc(fmtDate(d.made))} · ${d.videos} video${d.videos === 1 ? "" : "s"} · ${d.media ? "with videos and pictures" : "settings and texts only"}</div>
      <b style="display:block;margin-top:8px">Projects</b>
      ${(d.projects || []).map((x) => `<label class="check" style="margin:0"><input type="checkbox" name="bi-p" value="${esc(x.id)}" ${x.exists && !x.new_videos ? "disabled" : "checked"}> ${esc(x.name || x.id)}${x.exists ? ` <span class="muted">(already here: ${x.new_videos ? `only its ${x.new_videos} new video${x.new_videos === 1 ? "" : "s"} added` : "skipped"})</span>` : ""}</label>`).join("") || `<span class="muted">none</span>`}
      ${d.connections ? `<label class="check" style="margin-top:8px"><input type="checkbox" name="bi-conn"> Sign-ins: ${cc.instagram || 0} Instagram, ${cc.youtube || 0} YouTube${cc.google_app ? ", the Google app" : ""} <span class="muted">(only ones not here are added)</span></label>
        <div class="bi-pass" hidden><label>Its passphrase</label><input type="password" name="bi-pw" autocomplete="current-password"></div>` : ""}
      <div class="row" style="margin-top:12px;justify-content:flex-end"><button type="button" class="bi-go">Import</button></div></div>`;
    $("[name=bi-conn]", root)?.addEventListener("change", (ev) => { $(".bi-pass", root).hidden = !ev.target.checked; });
    $(".bi-go", root).onclick = async (ev) => {
      const conn = !!$("[name=bi-conn]", root)?.checked, ids = $$("[name=bi-p]:checked", root).map((x) => x.value);
      if (!ids.length && !conn) return toast("Nothing ticked to import.");
      ev.target.disabled = true; ev.target.textContent = "Importing…";
      const r = await call("POST", "backup/import", { token: d.token, projects: ids, connections: conn, ...(conn ? { passphrase: $("[name=bi-pw]", root).value } : {}) }).catch(() => null);
      ev.target.disabled = false; ev.target.textContent = "Import";
      if (!r) return;
      m.close();
      const a = r.added || {};
      toast(`Imported ${a.projects || 0} project${a.projects === 1 ? "" : "s"}, ${a.videos || 0} video${a.videos === 1 ? "" : "s"}${a.connections ? `, ${a.connections} sign-in${a.connections === 1 ? "" : "s"}` : ""}${(r.skipped || []).length ? ` · ${r.skipped.length} already here, skipped` : ""}${(r.unreadable || []).length ? ` · ${r.unreadable.length} project${r.unreadable.length === 1 ? "" : "s"} couldn't be read, left out` : ""}`);
      refresh(true);
    };
  });
}

// ------------------------------------------------------------ ⚙ ▾ → Site Settings: appearance, autosave, time precision (a pop-up)
function siteSettings() {
  const row = (title, tip, items) => `<div class="ss-row"><div><b>${title}</b><div class="muted" style="font-size:12px">${tip}</div></div><div class="seg">${items}</div></div>`;
  const b = (attr, v, label, tip) => `<button type="button" class="seg-b" ${attr}="${v}" data-tip="${esc(tip)}">${label}</button>`;
  modal(`<h2>⚙ Site Settings</h2>
    ${row("Appearance", "Light, dark, or the same as your Mac.", b("data-theme-set", "auto", "◐ Auto", "The same as your Mac (changes with it)") + b("data-theme-set", "light", "☀ Light", "Always light") + b("data-theme-set", "dark", "☾ Dark", "Always dark"))}
    ${row("Autosave", "Save your changes by themselves after a while, or only when you press Save (⌘S).", b("data-autosave", 0, "Off", "Only when you press Save") + b("data-autosave", 30, "30 s", "30 seconds after your last change") + b("data-autosave", 60, "1 min", "A minute after your last change") + b("data-autosave", 300, "5 min", "5 minutes after your last change"))}
    ${row("Time precision", "How many decimals the time boxes (start, end, cuts) show and step by.", b("data-tplaces", 1, "0.1 s", "Times like 12.3 s") + b("data-tplaces", 2, "0.01 s", "Times like 12.34 s") + b("data-tplaces", 3, "0.001 s", "Times like 12.345 s, to the millisecond"))}
    ${agentsOn() ? row("Auto-pilot chat box", "The small chat bar at the bottom of every page. Shortcut: ⌘J.", b("data-apdock", 1, "Show", "Show the chat box on every page") + b("data-apdock", 0, "Hide", "Hide it (Auto-pilot's own page still works)")) : ""}
    <div class="ss-row"><div><b>Storage</b><div class="muted" style="font-size:12px">Where your data lives, the folder downloads arrive in, and extra folders to watch.</div></div><div class="seg"><button type="button" class="seg-b" id="ss-storage">🗂 Open Storage…</button></div></div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {});
  const root = $("#modal-body");
  root.dataset.nodirty = "";
  $("#ss-storage", root).onclick = () => openSettings();
  $$("[data-apdock]", root).forEach((x) => x.onclick = () => { setApDock(x.dataset.apdock === "1"); shown(); });
  const shown = () => { $$("[data-apdock]", root).forEach((x) => x.classList.toggle("on", (x.dataset.apdock === "1") === !prefs.apDockHidden)); applyTheme(prefs.theme); tplacesNow(); const as = Number(S.config?.autosave ?? 60); $$("[data-autosave]", root).forEach((x) => x.classList.toggle("on", Number(x.dataset.autosave) === as)); };
  $$("[data-theme-set]", root).forEach((x) => x.onclick = () => { prefs.theme = x.dataset.themeSet; savePrefs(); shown(); });
  $$("[data-tplaces]", root).forEach((x) => x.onclick = () => { prefs.timePlaces = Number(x.dataset.tplaces); savePrefs(); shown(); render(); toast(`Times now to ${tstep()} s`); });
  $$("[data-autosave]", root).forEach((x) => x.onclick = async () => {
    const sec = Number(x.dataset.autosave);
    await call("POST", "settings", { autosave: sec }).catch(() => null);
    shown(); toast(sec ? `Autosave after ${autosaveLabel(sec)}` : "Autosave is off: press Save (⌘S) to save");
  });
  shown();
}

// ------------------------------------------------------------ theme: auto (follow the Mac), light or dark
function applyTheme(mode) {
  const root = document.documentElement;
  if (mode === "light" || mode === "dark") root.dataset.theme = mode;
  else root.removeAttribute("data-theme");
  $$("[data-theme-set]").forEach((b) => {
    const on = b.dataset.themeSet === (mode || "auto");
    b.classList.toggle("on", on);
    b.setAttribute("aria-checked", String(on));
  });
  const tn = $("#theme-now"); if (tn) tn.textContent = { auto: "Auto", light: "Light", dark: "Dark" }[mode || "auto"] || "Auto";
}
$$("[data-theme-set]").forEach((b) => b.onclick = () => { prefs.theme = b.dataset.themeSet; savePrefs(); applyTheme(prefs.theme); });
applyTheme(prefs.theme);


// ------------------------------------------------------------ Auto-pilot's chat box: shown or hidden (Site Settings, or ⌘J)
// (2026-12-17) The add-on's pinned chat reads prefs.apDockHidden (its page/pinned-chat.js) and follows within a second.
function setApDock(show) {
  prefs.apDockHidden = !show; savePrefs();
  toast(show ? "Auto-pilot chat box shown (⌘J hides it)" : "Auto-pilot chat box hidden (⌘J shows it)");
}
document.addEventListener("keydown", (e) => {
  if (!(e.metaKey || e.ctrlKey) || e.shiftKey || e.altKey || e.key.toLowerCase() !== "j" || $("#modal").open || !agentsOn()) return;
  e.preventDefault();
  setApDock(!!prefs.apDockHidden);
});

// ------------------------------------------------------------ Shortcuts (⚙ ▾ → Shortcuts…, or press ?)
// (2026-12-17) One list of every keyboard shortcut. ⌘ is Ctrl on Windows and Linux. Keep this list in step with the key handlers
// (main.js: save, undo/redo, left menu, sections).
const SHORTCUTS = [
  ["Everywhere", [["⌘S", "Save now"], ["⌘Z", "Undo the last change"], ["⇧⌘Z", "Redo"], ["⌘⇧E", "Close every section on the page (or open them all, when all are closed)"], ["⌘J", "Show or hide the Auto-pilot chat box"], ["⌘⇧K", "Hide or show every ? button (the explanations stay one press away: press it again)"], ["?", "Show this list"], ["Esc", "Close a pop-up or menu"], ["Tab", "Move to the next control; the first stop skips the menu and goes to the page"]]],
  ["Voice studio", [["R", "Start or stop recording"], ["⌘Z / ⇧⌘Z", "Undo / redo in the recording"]]],
  ["Writing desk", [["⌘F", "Find in the text"], ["⌘S", "Save the text"]]],
  ["Film editor and drawing", [["⌘Z / ⇧⌘Z", "Undo / redo"], ["⌘Y", "Redo"]]],
];
function shortcutsDialog() {
  const kbd = (k) => `<span class="kbd-row">${k.split(" / ").map((x) => `<kbd>${esc(x)}</kbd>`).join(" / ")}</span>`;
  modal(`<h2>⌨ Shortcuts</h2><div class="muted" style="font-size:12px;margin-bottom:6px">On Windows and Linux, ⌘ is Ctrl.</div>
    ${SHORTCUTS.map(([area, rows]) => `<h3 style="margin:14px 0 4px;font-size:14px">${esc(area)}</h3>
      <div class="kbd-list">${rows.map(([k, what]) => `<div class="kbd-line">${kbd(k)}<span>${esc(what)}</span></div>`).join("")}</div>`).join("")}
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {}, { nodirty: true });
}
document.addEventListener("keydown", (e) => {
  if (e.key !== "?" || e.metaKey || e.ctrlKey || e.altKey || $("#modal").open) return;
  const t = document.activeElement;
  if (t && (["INPUT", "TEXTAREA", "SELECT"].includes(t.tagName) || t.isContentEditable)) return;
  e.preventDefault();
  shortcutsDialog();
});

// (2026-12-18, owner) ⌘⇧K hides every "?" button on every page (and shows them again); the choice is kept. Only how they look changes:
// they stay in the page, so everything that reads or counts them (the top bar's "?", the help pop-up) works the same when they come back.
const HELP_HIDE_KEY = "ps-hide-help";
const setHelpHidden = (on) => { document.documentElement.classList.toggle("hide-help", on); try { localStorage.setItem(HELP_HIDE_KEY, on ? "1" : ""); } catch { /* private mode */ } if (on) { const p = document.getElementById("help-pop"); if (p) p.hidden = true; } };
try { if (localStorage.getItem(HELP_HIDE_KEY)) document.documentElement.classList.add("hide-help"); } catch { /* */ }
document.addEventListener("keydown", (e) => {
  if (!(e.metaKey || e.ctrlKey) || !e.shiftKey || e.altKey || e.code !== "KeyK") return;
  e.preventDefault();
  const on = !document.documentElement.classList.contains("hide-help");
  setHelpHidden(on);
  toast(on ? "? buttons hidden (⌘⇧K shows them again)" : "? buttons shown");
});
