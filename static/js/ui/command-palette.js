// ------------------------------------------------------------ Command palette: one shortcut to any page or action (2026-12-18, owner)
// The menus have grown a lot, so ⌘K (Ctrl+K elsewhere; changeable in Site Settings → Shortcuts) opens a box: type a few letters of a
// page, a project, a video or an action, then ↑ ↓ and Enter (or a click). It lists what the left rail, its menus and the shortcuts
// already offer, read fresh each time it opens, so a new page or add-on shows up here by itself. A Workshop add-on that isn't
// installed stays in the list and opens the contact-admin message, as everywhere else (no disappearing features).
// It is its own <dialog id="cmdk">, never the shared #modal, so it can open over nothing and never closes a pop-up you were in.
const CMDK = { all: [], shown: [], at: 0, helpAll: false };
// (2026-12-31, owner) the "?" texts are searched too: a "Help" group below all the others, only once something is typed
// (ui/help-search.js). Its best five show, then "Show all"; choosing one opens the answer in this box, never another page.
function cmdkItems() {
  const out = [], page = (group, label, href, ic = "") => out.push({ group, label, href, ic });
  page("Pages", "Home", addr("home"), "logo");
  page("Pages", "Videos: everything you made", addr("all"), "line:videos");
  page("Pages", "Being built now", addr("compiling"), "line:compiling");
  page("Pages", "Projects", addr("projects"), "line:projects");
  page("Pages", "Dashboards", addr("dashboards"), "line:dashboards");
  page("Pages", "Workshop: every tool", addr("workshop"), "line:blocks");
  Object.entries(typeof ADDON_PAGES === "object" ? ADDON_PAGES : {}).forEach(([id, x]) => page("Pages", x.label, addr(id), "line:robot"));
  const groups = { concepts: "Concepts", instructions: "Prompts", branding: "Branding", catalog: "Catalog", library: "Library" };
  for (const [k, g] of Object.entries(groups)) {
    try { RAIL_GROUPS[k]().filter((x) => !x.none).forEach((x) => page(g, x.label, x.href, x.ic)); } catch { /* a group that can't list now */ }
  }
  (typeof CONN_GROUPS !== "undefined" ? CONN_GROUPS : []).forEach(([, gl, , subs]) => subs.forEach(([p, , l]) => page("Connections · " + gl, l, addr(p), "line:chip")));
  workshopTools().forEach((t) => {
    out.push({ group: "Workshop", label: t.name, href: wsToolHref(t), ic: "line:blocks", note: wsMissing(t) ? "not installed" : "", run: () => openWorkshopTool(t.id) });
    (t.tabs || []).forEach((x) => out.push({ group: "Workshop", label: x.name, ic: "line:blocks", note: wsMissing(t, x) ? "not installed" : t.name, run: () => openWorkshopTool(t.id, x.name) }));
  });
  (S.projects || []).forEach((p) => page("Projects", p.name || "Untitled project", `/${encodeURIComponent(p.id)}`, "line:projects"));
  (S.reels || []).forEach((r) => {
    const p = projectOf(r.project);
    if (p) page("Videos", `${r.title || "Untitled video"}`, `/${encodeURIComponent(p.id)}/${encodeURIComponent(r.id)}`, "line:clip");
    if (p) out[out.length - 1].note = p.name || "";
  });
  const act = (label, run, note = "") => out.push({ group: "Actions", label, run, note, ic: "line:settings" });
  const create = $(".cr-btn");
  if (create && !create.disabled) act("Create on this page", () => create.click());
  act("Site Settings", () => siteSettings());
  act("Recently deleted", () => binDialog());
  act("Export & import", () => backupDialog());
  act("How to use the studio", () => go("help"));
  KEYMAP.defs.filter((d) => d.id !== "palette" && (!d.available || d.available())).forEach((d) => act(d.label, () => d.run(new KeyboardEvent("keydown")), keysShow(d)));
  return out;
}
const cmdkScore = (x, words) => {
  const hay = `${x.label} ${x.group} ${x.note || ""}`.toLowerCase(), name = x.label.toLowerCase();
  if (!words.every((w) => hay.includes(w))) return -1;
  return (name.startsWith(words[0] || "") ? 0 : 2) + (name.includes(words.join(" ")) ? 0 : 1);
};
// (2026-12-21, owner) "allow user to pin some pages, so that those pages appear on top when the pop up is opened - also change its
// sections to collapsables": ☆ on a row (or Alt+P on the lit row) pins it into "Pinned" at the top; a section's name folds it.
// Both are kept in this browser (prefs.cmdkPins, prefs.cmdkFold). Typing searches every section, folded or not.
const cmdkKey = (x) => x.href || `run:${x.group}:${x.label}`;
function cmdkList() {
  const box = $("#cmdk"), q = $(".cmdk-q", box).value.trim().toLowerCase(), words = q.split(/\s+/).filter(Boolean);
  const pins = prefs.cmdkPins || [], fold = new Set(prefs.cmdkFold || []);
  const pinned = pins.map((k) => CMDK.all.find((x) => cmdkKey(x) === k)).filter(Boolean).map((x) => ({ ...x, group: "Pinned", note: x.note || x.group }));
  const pool = pinned.concat(CMDK.all);
  CMDK.shown = words.length ? pool.map((x, n) => [x, cmdkScore(x, words), n]).filter(([, s]) => s >= 0).sort((a, b) => a[1] - b[1] || a[2] - b[2]).map(([x]) => x).slice(0, 60)
    : pool.filter((x) => !fold.has(x.group)).slice(0, 400);
  if (words.length) {   // Help comes last, below every other group (and is never pinned)
    const found = helpSearch(q), rows = CMDK.helpAll ? found : found.slice(0, 5);
    CMDK.shown = CMDK.shown.concat(rows.map((e) => { const v = helpGeneric(e); return { group: "Help", label: helpPlainLine(e.title, v), note: helpPlainLine(e.where, v), line: helpPlainLine(e.short, v), help: e }; }));
    if (found.length > rows.length) CMDK.shown.push({ group: "Help", label: `Show all ${found.length} help answers`, more: true });
  }
  CMDK.at = Math.min(CMDK.at, Math.max(0, CMDK.shown.length - 1));
  const count = {}; pool.forEach((x) => { count[x.group] = (count[x.group] || 0) + 1; });
  const row = (x, n) => {
    const ic = x.ic?.startsWith("line:") ? lineIcon(x.ic.slice(5), 18) : x.ic ? appIcon(x.ic, 18) : "";
    if (x.help || x.more) return `<li role="option" id="cmdk-${n}" class="cmdk-i cmdk-h ${x.more ? "cmdk-all" : ""} ${n === CMDK.at ? "on" : ""}" aria-selected="${n === CMDK.at}" data-n="${n}">${x.more ? "" : lineIcon("help", 18)}<span class="cmdk-l">${esc(x.label)}${x.line ? `<span class="cmdk-s muted">${esc(x.line)}</span>` : ""}</span><span class="cmdk-n muted">${esc(x.note || "")}</span></li>`;
    const on = pins.includes(cmdkKey(x));
    return `<li role="option" id="cmdk-${n}" class="cmdk-i ${n === CMDK.at ? "on" : ""}" aria-selected="${n === CMDK.at}" data-n="${n}">${ic}<span class="cmdk-l">${esc(x.label)}</span><span class="cmdk-n muted">${esc(x.note || "")}</span><button type="button" class="cmdk-pin ${on ? "pinned" : ""}" data-k="${esc(cmdkKey(x))}" aria-pressed="${on}" aria-label="${on ? "Unpin" : "Pin"} ${esc(x.label)}" data-tip="${on ? "Unpin" : "Pin to the top"}" tabindex="-1">${on ? "★" : "☆"}</button></li>`;
  };
  const head = (g, open) => words.length ? `<li class="cmdk-g muted" role="presentation">${esc(g)}</li>`
    : `<li class="cmdk-g muted" role="presentation"><button type="button" class="cmdk-fold" data-g="${esc(g)}" aria-expanded="${open}" tabindex="-1"><span class="cmdk-caret">${open ? "▾" : "▸"}</span>${esc(g)} <span class="cmdk-c">${count[g]}</span></button></li>`;
  let html = "", last = "";
  if (words.length) CMDK.shown.forEach((x, n) => { if (x.group !== last) html += head(x.group, true); last = x.group; html += row(x, n); });
  else {
    let n = 0;
    [...new Set(pool.map((x) => x.group))].forEach((g) => {
      const open = !fold.has(g); html += head(g, open);
      if (open) while (n < CMDK.shown.length && CMDK.shown[n].group === g) { html += row(CMDK.shown[n], n); n++; }
    });
  }
  $(".cmdk-list", box).innerHTML = html || `<li class="cmdk-none muted" role="presentation">Nothing called that. Try fewer letters.</li>`;
  $(".cmdk-q", box).setAttribute("aria-activedescendant", CMDK.shown.length ? `cmdk-${CMDK.at}` : "");
  $(`#cmdk-${CMDK.at}`)?.scrollIntoView?.({ block: "nearest" });
}
function cmdkPinToggle(k) {
  const pins = prefs.cmdkPins || [];
  prefs.cmdkPins = pins.includes(k) ? pins.filter((x) => x !== k) : [...pins, k];
  savePrefs(); cmdkList(); $("#cmdk .cmdk-q")?.focus();
}
function cmdkFoldToggle(g) {
  const fold = new Set(prefs.cmdkFold || []);
  fold.has(g) ? fold.delete(g) : fold.add(g);
  prefs.cmdkFold = [...fold]; savePrefs(); CMDK.at = 0; cmdkList(); $("#cmdk .cmdk-q")?.focus();
}
// Another page: a pop-up that is open belongs to this one, so it closes first (it asks when something isn't saved). Resolves
// false when the person kept it open. (2026-12-30: the pop-up stayed open over the new page)
async function cmdkLeavePopUp() {
  while ($("#modal").matches(":modal")) {
    const m = $("#modal"); await closeModal();
    for (let i = 0; i < 30 && m.open && !modalDirty(); i++) await new Promise((r) => setTimeout(r, 100));   // Save is on its way
    if (m.open) return false;
  }
  return true;
}
async function cmdkPick(n) {
  const x = CMDK.shown[n]; if (!x) return;
  if (x.more) { CMDK.helpAll = true; cmdkList(); return; }
  if (x.help) { cmdkAnswer(x.help); return; }
  $("#cmdk").close();
  // An action such as Site Settings opens above a pop-up instead.
  if ((x.href || x.group === "Workshop") && !(await cmdkLeavePopUp())) return;
  if (x.run) x.run();
  else { const [, a = "", ...rest] = x.href.split("/"); go(decodeURIComponent(a), rest.map(decodeURIComponent).join("/")); }
}
// A Help answer, in the box in place of the list; Back brings the list back with the words still typed.
function cmdkAnswer(e) {
  const box = $("#cmdk"), ans = $(".cmdk-ans", box);
  ans.innerHTML = helpAnswerHtml(e); ans.hidden = false; $(".cmdk-list", box).hidden = true;
  ans.onclick = async (ev) => {
    const act = ev.target.closest("[data-act]")?.dataset.act;
    if (act === "back") { cmdkBack(); return; }
    if (act !== "there" && act !== "guide") return;
    const to = act === "there" ? helpGoTo(e) : null, href = act === "guide" ? ev.target.closest("[data-act]").dataset.href : "";
    box.close();
    if (!(await cmdkLeavePopUp())) return;
    if (to?.run) to.run();
    else if (href) { const [, a = "", ...rest] = href.split("/"); go(decodeURIComponent(a), rest.map(decodeURIComponent).join("/")); }
  };
  $(".cmdk-back", ans).focus();
}
function cmdkBack() {
  const box = $("#cmdk"); $(".cmdk-ans", box).hidden = true; $(".cmdk-list", box).hidden = false;
  cmdkList(); $(".cmdk-q", box).focus();
}
function openCommandPalette() {
  let box = $("#cmdk");
  if (!box) {
    document.body.insertAdjacentHTML("beforeend", `<dialog id="cmdk" class="cmdk" aria-label="Go to a page or do an action">
      <input class="cmdk-q" type="search" role="combobox" aria-expanded="true" aria-controls="cmdk-list" aria-autocomplete="list" placeholder="Go to a page, project, video or action…" autocomplete="off" spellcheck="false">
      <ul class="cmdk-list" id="cmdk-list" role="listbox" aria-label="Matches"></ul>
      <div class="cmdk-ans" hidden></div>
      <p class="cmdk-foot muted">↑ ↓ to move · Enter to open · ☆ or Alt+P pins to the top · a section's name folds it · Esc to close</p></dialog>`);
    box = $("#cmdk");
    const q = $(".cmdk-q", box);
    q.oninput = () => { CMDK.at = 0; CMDK.helpAll = false; if (!$(".cmdk-ans", box).hidden) { $(".cmdk-ans", box).hidden = true; $(".cmdk-list", box).hidden = false; } cmdkList(); };
    q.onkeydown = (e) => {
      if (e.key === "ArrowDown" || e.key === "ArrowUp") { e.preventDefault(); CMDK.at = (CMDK.at + (e.key === "ArrowDown" ? 1 : -1) + CMDK.shown.length) % Math.max(1, CMDK.shown.length); cmdkList(); }
      if (e.key === "Enter" && !e.isComposing) { e.preventDefault(); cmdkPick(CMDK.at); }
      if (e.altKey && e.code === "KeyP" && CMDK.shown[CMDK.at] && !CMDK.shown[CMDK.at].help && !CMDK.shown[CMDK.at].more) { e.preventDefault(); cmdkPinToggle(cmdkKey(CMDK.shown[CMDK.at])); }
    };
    $(".cmdk-list", box).onclick = (e) => {
      const pin = e.target.closest(".cmdk-pin"); if (pin) { e.stopPropagation(); cmdkPinToggle(pin.dataset.k); return; }
      const f = e.target.closest(".cmdk-fold"); if (f) { cmdkFoldToggle(f.dataset.g); return; }
      const li = e.target.closest(".cmdk-i"); if (li) cmdkPick(+li.dataset.n);
    };
    box.onclick = (e) => { if (e.target === box) box.close(); };   // a click outside the box closes it
  }
  if (box.open) { box.close(); return; }
  CMDK.all = cmdkItems(); CMDK.at = 0; CMDK.helpAll = false;
  $(".cmdk-ans", box).hidden = true; $(".cmdk-list", box).hidden = false;
  $(".cmdk-q", box).value = "";
  cmdkList();
  box.showModal();
  $(".cmdk-q", box).focus();
}
defineShortcut({ id: "palette", area: "Everywhere", label: "Go to any page or action (command palette)", keys: ["mod+k"], typing: true, run: () => openCommandPalette() });
