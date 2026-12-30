// ---- ⚙ ▾ → Site Settings (2026-12-18, owner): categories on the left, that category's settings on the right, a search box on top.
// Everything on it comes from ONE list, SITE_SETTINGS. To add a switch, push one entry (an add-on can too):
//   { id, group: "saving", title, tip, key: "⌘⇧L" (its shortcut, shown), options: [[value, label, tip], …],
//     help: "words behind a ? beside the title" (optional), get: () => current value, set: (value) => …, when: () => show it? (optional) }
// or a button: { id, group, title, tip, button: "Open Storage…", run: () => … },
// or a whole panel an add-on draws: { id, group, sub: "Jobs", panel: { load: async () => …, render: () => html, wire: (box) => … }, when }.
// An entry with `sub` sits in a sub-section of its category, listed under it (Auto-pilot: Chat box, Jobs, Permissions…); `say`: the line under
// that sub-section's heading. A setting with pictures in settings/setting-pictures.js shows its choices as tiles.
// Rule (owner): every on/off switch added to the site has a shortcut, an entry here, and a line in Shortcuts (settings/menu.js).
// (icon: a line icon's name; the colour of its tile and the line under the page's heading are in SS_LOOK)
const SS_LOOK = { appearance: ["#e06f9b", "How the studio looks to you, on this Mac."], saving: ["#3fae7c", "When your work is kept, and where."], menus: ["#d99a3c", "What the buttons above a list offer."],
  autopilot: ["#7d8cf5", "What Auto-pilot may do, and how it works."], semantic: ["#3aa6c4", "Finding things by what they mean."], devtools: ["#8a94a6", "Parts of the studio to turn on or off, and tools to change it."], shortcuts: ["#b07be0", "The keys that do things."] };
const SS_GROUPS = [
  ["appearance", "palette", "Appearance"],
  ["saving", "save", "Saving"],
  ["menus", "funnel", "Page menus"],   // (2026-12-21) which options Filters, Sort and Contents show (settings/menu-settings.js)
  ["autopilot", "robot", "Auto-pilot", () => agentsOn(), "Auto-pilot"],   // [id, icon, name, installed?, add-on name]: without the add-on the category says to contact the administrator
  ["semantic", "compass", "Semantic index", () => installed("semantic-search"), "Semantic search"],
  ["devtools", "chip", "Developer tools"],   // (2026-12-25, owner) two sub-sections: Feature flags (settings/feature-flags.js) and Develop app (dev/dev-tools.js)
  ["shortcuts", "keyboard", "Shortcuts"],
];
// Categories that moved (2026-12-25): code that opens the old one lands on the new place
const SS_MOVED = { help: ["appearance", ""], flags: ["devtools", "Feature flags"], storage: ["saving", ""] };
const SITE_SETTINGS = [
  { id: "theme", group: "appearance", title: "Light or dark", tip: "Light, dark, or the same as your Mac.", dataAttr: "data-theme-set",
    options: [["auto", "Auto", "The same as your Mac (changes with it)"], ["light", "Light", "Always light"], ["dark", "Dark", "Always dark"]],
    get: () => prefs.theme || "auto", set: (v) => { prefs.theme = v; savePrefs(); applyTheme(v); } },
  { id: "boxes", group: "appearance", title: "Text boxes", help: "How boxes you type in (text, text areas, dropdowns) look on every page. Quiet mix is the default; Classic is the original one. The three new looks are smaller and lighter. Search boxes never change.",
    tip: "How the boxes you type in look: Quiet mix, two other light looks, or the original Classic. Search boxes stay as they are.", dataAttr: "data-boxes-set",
    options: [["quiet", "Quiet mix", "The default. Dropdowns have a faint fill; text boxes have a dotted underline. A box shows when you point at it or click"],
      ["classic", "Classic", "The original look: every box has a border and a fill"],
      ["plain", "Plain until hover", "Boxes look like plain text. They tint when you point at them and show a box when you click"],
      ["bar", "Side bar", "No box. A thin bar on the left shows when you point at one and turns blue while you type"]],
    get: () => prefs.boxes || BOX_DEFAULT, set: (v) => { prefs.boxes = v; savePrefs(); applyBoxes(prefs.boxes); } },
  { id: "toptabs", group: "appearance", title: "Top tabs", dataAttr: "data-toptabs-set",
    help: "The header is the bar at the top of a page: the page's name and, under it, a row of tabs that opens each of its sections (Script, Setup and Publish on a video, for example). It stays in place while you scroll. This picks how that row looks on every page that has one. Rest the pointer on an option to read what it does.",
    tip: "How the row of tabs under a page's name looks: opening symbols, symbols with names, or names only.",
    options: [["open", "Opening symbols", "The default. Round coloured symbols: point at one and it slides open to show its name. The tab you are on stays open. Takes the least room"],
      ["named", "Symbols with names", "Each coloured symbol has its name under it all the time, like the left menu. Nothing to point at, but the row is taller"],
      ["names", "Names only", "The original look: a line of words, with a blue line under the tab you are on"]],
    get: () => document.documentElement.dataset.toptabs, set: (v) => { prefs.topTabs = v; savePrefs(); applyTopTabs(v); } },
  { id: "ticks", group: "appearance", title: "Tick boxes", dataAttr: "data-ticks-set", tip: "The boxes you tick to pick things from a list.",
    options: [["plain", "Plain", "The browser's own small box"], ["soft", "Soft square", "A bigger box with round corners that fills with blue"], ["round", "Round tick", "A circle that fills with green"]],
    get: () => prefs.ticks || "plain", set: (v) => { prefs.ticks = v; savePrefs(); applyTicks(); } },
  { id: "sliders", group: "appearance", title: "On/off sliders", dataAttr: "data-sliders-set", tip: "The switch of everything that is on or off.",
    options: [["filled", "Filled", "Green when it is on, with a white knob"], ["slim", "Slim", "A thin line with a big round knob, blue when it is on"], ["marked", "With a mark", "An outline; the knob shows a tick when it is on and a cross when it is off"]],
    get: () => prefs.sliders || "filled", set: (v) => { prefs.sliders = v; savePrefs(); applyTicks(); } },
  { id: "tplaces", group: "appearance", dataAttr: "data-tplaces", title: "Time precision", tip: "How many decimals the time boxes (start, end, cuts) show and step by.",
    options: [[1, "0.1 s", "Times like 12.3 s"], [2, "0.01 s", "Times like 12.34 s"], [3, "0.001 s", "Times like 12.345 s, to the millisecond"]],
    get: () => Number(prefs.timePlaces || 1), set: (v) => { prefs.timePlaces = Number(v); savePrefs(); tplacesNow(); render(); toast(`Times now to ${tstep()} s`); } },
  { id: "helpbtn", group: "appearance", title: "Help buttons", help: "Like this one. Rest the pointer on it to read it, or click to keep it open.", tip: "The small ? buttons that explain things.", key: "⌘⇧K",
    options: [[1, "Show", "Show the ? buttons everywhere"], [0, "Hide", "Hide them everywhere"]],
    get: () => (document.documentElement.classList.contains("hide-help") ? 0 : 1), set: (v) => setHelpHidden(Number(v) === 0) },
  { id: "catalogbtn", group: "appearance", title: "Catalog buttons", like: "cards",
    help: "Like this one. It stands beside a choice whose options are cards in the Catalog. Rest the pointer on it to read which page they are on, or click to keep it open; its link opens that page.", tip: "The small round buttons with a hand of cards, beside choices that are cards in the Catalog.",
    options: [[1, "Show", "Show them beside every choice that comes from the Catalog"], [0, "Hide", "Hide them everywhere"]],
    get: () => (catalogButtonsHidden() ? 0 : 1), set: (v) => setCatalogButtons(Number(v) === 1) },
  { id: "hovertips", group: "appearance", title: "Hover labels", tip: "The small labels that appear when you rest the pointer on an icon.", key: "⌘⇧L",
    options: [[1, "Show", "Show hover labels on icons"], [0, "Hide", "Hide hover labels"]],
    get: () => (prefs.hoverTipsOff ? 0 : 1), set: (v) => setHoverTips(Number(v) === 1) },
  { id: "autosave", group: "saving", dataAttr: "data-autosave", title: "Autosave", tip: "Save your changes by themselves after a while, or only when you press Save (⌘S).", key: "⌘S saves now",
    options: [[0, "Off", "Only when you press Save"], [30, "30 s", "30 seconds after your last change"], [60, "1 min", "A minute after your last change"], [300, "5 min", "5 minutes after your last change"]],
    get: () => Number(S.config?.autosave ?? 60),
    set: async (sec) => { await call("POST", "settings", { autosave: sec }).catch(() => null); toast(sec ? `Autosave after ${autosaveLabel(sec)}` : "Autosave is off: press Save (⌘S) to save"); } },
  { id: "storage", group: "saving", title: "Storage", tip: "Where your data lives, the folder downloads arrive in, and extra folders to watch.", button: "Open Storage…", run: () => openSettings() },
  { id: "apdock", group: "autopilot", sub: "Chat box", say: "The bar you type to Auto-pilot in.", title: "Auto-pilot chat box", tip: "The small chat bar at the bottom of every page.", key: "⌘J", when: () => agentsOn(),
    options: [[1, "Show", "Show the chat box on every page"], [0, "Hide", "Hide it (Auto-pilot's own page still works)"]],
    get: () => (prefs.apDockHidden ? 0 : 1), set: (v) => setApDock(Number(v) === 1) },
];
const SS = { group: "appearance", sub: "", q: "", isOpen: false };   // sub: the picked sub-section of a category that has some (Auto-pilot, Shortcuts)
// A setting's own "?"; like: "cards" shows it as the Catalog button it is about (2026-12-30, owner)
const ssAbout = (s) => !s.help ? "" : " " + (s.like === "cards" ? help(s.help, { label: `About ${s.title}`, cls: "cat-i" }).replace(">?<", () => `>${lineIcon("cards", 11)}<`) : help(s.help, { label: `About ${s.title}` }));
const SS_PANEL_BOX = (id) => `<div class="ss-panel-box ap-pane" data-ss-panel="${esc(id)}"></div>`;
// the panel boxes on screen are drawn again by their owner (an add-on calls this after it changed something)
function ssPanelsRedraw() { $$("[data-ss-panel]").forEach((box) => { const e = SITE_SETTINGS.find((x) => x.id === box.dataset.ssPanel); if (e?.panel && !box.contains(document.activeElement)) { box.innerHTML = e.panel.render(); e.panel.wire?.(box); } }); }
// without the add-on that owns a category, it says so and who to ask (the same words every missing add-on uses: ADDON_ASK, core/addons.js)
const missingAddOnHtml = (name) => `<div class="card" style="margin:6px 0"><b>${esc(name)} is an add-on that isn't installed here.</b><div class="muted" style="margin-top:4px">${esc(typeof ADDON_ASK === "string" ? ADDON_ASK : "Contact the app administrator to get it.")}</div></div>`;
function siteSettingsToggle() { if (SS.isOpen && $("#modal .ss-wrap")) $("#modal").close(); else siteSettings(); }
function siteSettings(opts = {}) {
  if (opts.group) { const [g, sub] = SS_MOVED[opts.group] || [opts.group, ""]; SS.group = g; SS.sub = opts.sub || sub; SS.q = ""; }
  const root0 = () => windowWith(".ss-wrap"), above = !(SS.isOpen && $("#modal .ss-wrap"));   // above: over a window that is open, never in its place
  const shown = (s) => (!s.when || s.when());
  const rowHtml = (s) => `<div class="ss-row" data-ss="${esc(s.id)}"><div><b>${esc(s.title)}</b>${ssAbout(s)}${s.key ? ` <kbd class="ss-key">${esc(s.key)}</kbd>` : ""}<div class="muted" style="font-size:var(--size-small)">${esc(s.tip)}</div></div>
    ${ssIsSwitch(s) ? ssSwitchHtml(s) : `<div class="seg">${s.button ? `<button type="button" class="seg-b" data-ss-run="${esc(s.id)}">${esc(s.button)}</button>`
      : s.options.map(([v, label, tip]) => `<button type="button" class="seg-b ${String(s.get()) === String(v) ? "on" : ""}" ${s.dataAttr ? `${s.dataAttr}="${esc(v)}"` : ""} data-ss-set="${esc(s.id)}" data-v="${esc(v)}" data-tip="${esc(tip)}">${label}</button>`).join("")}</div>`}</div>`;
  const looksHtml = (s) => `<div class="ss-card ss-looks" data-ss="${esc(s.id)}"><b>${esc(s.title)}</b>${ssAbout(s)}<div class="muted" style="font-size:var(--size-small)">${esc(s.tip)}</div>
    <div class="ss-tiles">${s.options.map(([v, label, tip]) => { const on = String(s.get()) === String(v); return `<button type="button" class="seg-b ss-tile ${on ? "on" : ""}" aria-pressed="${on}" ${s.dataAttr ? `${s.dataAttr}="${esc(v)}"` : ""} data-ss-set="${esc(s.id)}" data-v="${esc(v)}" data-tip="${esc(tip)}">${SS_PICS[s.id][v] || ""}<span>${esc(label)}</span></button>`; }).join("")}</div></div>`;
  // settings one under another share a card; one with pictures, and a panel, is a card of its own
  const cardsHtml = (es) => { const out = []; let rows = []; const flush = () => { if (rows.length) out.push(`<div class="ss-card">${rows.join("")}</div>`); rows = []; };
    es.forEach((s) => { if (s.panel) { flush(); out.push(SS_PANEL_BOX(s.id)); } else if (SS_PICS[s.id]) { flush(); out.push(looksHtml(s)); } else rows.push(rowHtml(s)); }); flush(); return out.join(""); };
  // a category's sub-sections are listed in the left menu under it; the right side shows the picked one, not collapsible
  const subsOf = (g) => {
    if (g === "shortcuts") return [...new Set(KEYMAP.defs.map((d) => d.area))].concat(SHORTCUTS.map(([a]) => a));
    return [...new Set(SITE_SETTINGS.filter((x) => x.group === g && shown(x) && x.sub).map((x) => x.sub))];
  };
  const groupHtml = (g) => {
    const es = SITE_SETTINGS.filter((x) => x.group === g && shown(x)), subs = subsOf(g);
    const pick = SS.sub && subs.includes(SS.sub) ? SS.sub : subs[0] || "";
    return cardsHtml(es.filter((x) => !x.sub)) + (pick ? cardsHtml(es.filter((x) => x.sub === pick)) : "");
  };
  const right = () => {
    const q = SS.q.trim().toLowerCase();
    if (q) {
      const hits = SITE_SETTINGS.filter((s) => shown(s) && !s.panel && (s.title + " " + s.tip + " " + (s.key || "") + " " + (s.sub || "")).toLowerCase().includes(q));
      const keys = KEYMAP.defs.filter((d) => d.label.toLowerCase().includes(q));
      // pages whose name matches open from here (what is inside an add-on's own page isn't searched)
      const pages = groups().flatMap(([g, , name]) => [["", name], ...subsOf(g).map((sb) => [sb, sb])].filter(([, n]) => n.toLowerCase().includes(q)).map(([sb, n]) => `<div class="ss-row"><div><b>${esc(n)}</b>${sb ? `<div class="muted" style="font-size:var(--size-small)">${esc(name)}</div>` : ""}</div><button type="button" class="ghost small" data-ss-open="${esc(g)}" data-sub="${esc(sb)}">Open</button></div>`));
      const card = (title, xs) => xs.length ? `<div class="ss-card"><div class="side-title" style="margin:12px 0 0">${title}</div>${xs.join("")}</div>` : "";
      return (card("Settings", hits.map(rowHtml)) + card("Pages", pages) + card("Shortcuts", keys.map(keyRowHtml))) || `<div class="ss-none">Nothing is called that. Try another word.</div>`;
    }
    if (SS.group === "shortcuts") return shortcutsPane();
    const grp = SS_GROUPS.find(([g]) => g === SS.group);
    if (grp?.[3] && !grp[3]()) return missingAddOnHtml(grp[4]);
    return groupHtml(SS.group);
  };
  const groups = () => SS_GROUPS.filter(([g, , , has]) => g === "shortcuts" || (has && !has()) || SITE_SETTINGS.some((s) => s.group === g && shown(s)));
  const draw = () => {
    const r = root0(); if (!r) return;
    if (!groups().some(([g]) => g === SS.group)) SS.group = "appearance";
    $(".ss-nav", r).innerHTML = groups().map(([g, ic, label]) => {
      const subs = subsOf(g), here = !SS.q.trim() && g === SS.group, cur = SS.sub && subs.includes(SS.sub) ? SS.sub : subs[0];
      return `<button type="button" class="ss-cat ${here ? "on" : ""}" data-ss-group="${g}">${folderPic(ic, SS_LOOK[g]?.[0])}${esc(label)}${subs.length ? `<i class="ss-caret">${here ? "▾" : "▸"}</i>` : ""}</button>`
        + (here && subs.length ? `<div class="ss-subnav">${subs.map((sb) => `<button type="button" class="ss-subcat ${sb === cur ? "on" : ""}" data-ss-pick="${esc(sb)}">${esc(sb)}</button>`).join("")}</div>` : "");
    }).join("");
    const q = SS.q.trim(), grp = SS_GROUPS.find(([g]) => g === SS.group), subs = subsOf(SS.group), sub = q ? "" : SS.sub && subs.includes(SS.sub) ? SS.sub : subs[0] || "", look = SS_LOOK[SS.group] || [];
    const say = SITE_SETTINGS.find((x) => x.group === SS.group && x.sub === sub && x.say)?.say || (sub && SS.group !== "shortcuts" ? "" : look[1]);
    $(".ss-head", r).innerHTML = q ? `${folderPic("target", "", 22)}<div><h3>Results for “${esc(q)}”</h3></div>`
      : `${folderPic(grp[1], look[0], 22)}<div>${sub ? `<div class="ss-crumb">${esc(grp[2])}</div>` : ""}<h3>${esc(sub || grp[2])}</h3>${say ? `<p>${esc(say)}</p>` : ""}</div>`;
    const pane = $(".ss-pane", r), at = SS.group + "/" + sub + "/" + q; pane.innerHTML = right();
    if (pane.dataset.at !== at) { pane.dataset.at = at; pane.scrollTop = 0; }
    wire(r);
  };
  // ---- shortcuts: one collapsible per area; each shortcut shows its keys (✕ takes one away), ＋ adds another, ↺ puts the defaults back
  const keyRowHtml = (d) => `<div class="ss-key-row" data-ss-key="${esc(d.id)}"><span class="ss-key-label">${esc(d.label)}${d.available && !d.available() ? ` <span class="muted" style="font-size:var(--size-small)">(${esc(d.unavailableText || `needs the ${d.addon || "add-on"} add-on. ${typeof ADDON_ASK === "string" ? ADDON_ASK : "Contact the app administrator to get it."}`)})</span>` : ""}</span>
    <span class="ss-key-chips">${keysOf(d).map((c) => `<kbd class="ss-chip">${esc(comboShow(c))}<button type="button" class="ss-chip-x" data-ss-keydel="${esc(d.id)}" data-combo="${esc(c)}" aria-label="Remove ${esc(comboShow(c))}" data-tip="Remove this key">✕</button></kbd>`).join("") || `<span class="muted">no key</span>`}
    <button type="button" class="ghost small ss-key-add" data-ss-keyadd="${esc(d.id)}" data-tip="Press the keys you want for this">＋ Add key</button>
    ${prefs.keymap?.[d.id] ? `<button type="button" class="ghost small" data-ss-keyreset="${esc(d.id)}" data-tip="Back to the original keys">↺</button>` : ""}</span></div>`;
  const shortcutsPane = () => {
    const subs = subsOf("shortcuts"), pick = SS.sub && subs.includes(SS.sub) ? SS.sub : subs[0];
    const fixed = SHORTCUTS.find(([a]) => a === pick);
    const hint = `<div class="muted" style="font-size:var(--size-small);">${fixed ? "These belong to one editor and cannot be changed." : "Click ＋ Add key, then press the keys. A shortcut can have several. On Windows and Linux, ⌘ is Ctrl. Esc cancels."}</div>`;
    if (fixed) return hint + `<div class="ss-card"><div class="kbd-list">${fixed[1].map(([k, what]) => `<div class="kbd-line"><span class="kbd-row">${k.split(" / ").map((x) => `<kbd>${esc(x)}</kbd>`).join(" / ")}</span><span>${esc(what)}</span></div>`).join("")}</div></div>`;
    return hint + `<div class="ss-card">${KEYMAP.defs.filter((d) => d.area === pick).map(keyRowHtml).join("")}</div>`;
  };
  const wire = (r) => {
    $$("[data-ss-group]", r).forEach((x) => x.onclick = () => { if (SS.group !== x.dataset.ssGroup) SS.sub = ""; SS.group = x.dataset.ssGroup; SS.q = ""; $(".ss-q", r).value = ""; draw(); });
    $$("[data-ss-open]", r).forEach((x) => x.onclick = () => { SS.group = x.dataset.ssOpen; SS.sub = x.dataset.sub; SS.q = ""; $(".ss-q", r).value = ""; draw(); });
    $$("[data-ss-pick]", r).forEach((x) => x.onclick = () => { SS.sub = x.dataset.ssPick; draw(); });
    $$("[data-ss-set]", r).forEach((x) => x.onclick = async () => { const s = SITE_SETTINGS.find((y) => y.id === x.dataset.ssSet); const raw = s.options.find(([v]) => String(v) === x.dataset.v)[0]; await s.set(raw); draw(); });
    $$("[data-ss-flip]", r).forEach((x) => x.onclick = async () => {   // the slider moves first; then the page is drawn again, as other rows may follow it
      const s = SITE_SETTINGS.find((y) => y.id === x.dataset.ssFlip), on = x.getAttribute("aria-checked") !== "true";
      x.setAttribute("aria-checked", String(on)); await s.set(s.options.find(([v]) => String(v) === (on ? "1" : "0"))[0]);
      setTimeout(() => { if (!x.isConnected) return; draw(); $(`[data-ss-flip="${CSS.escape(s.id)}"]`, r)?.focus({ preventScroll: true }); }, 180);
    });
    $$("[data-ss-run]", r).forEach((x) => x.onclick = () => SITE_SETTINGS.find((y) => y.id === x.dataset.ssRun).run());
    drawPanels(r);
    $$("[data-ss-keyadd]", r).forEach((x) => x.onclick = () => {
      const d = KEYMAP.defs.find((y) => y.id === x.dataset.ssKeyadd);
      x.textContent = "Press the keys…"; x.disabled = true;
      KEYCAPTURE = (combo) => {
        if (combo) {
          const other = shortcutUsedBy(combo, d.id);
          if (other) toast(`${comboShow(combo)} already does “${other.label}”: change that one first`);
          else if (!keysOf(d).includes(combo)) setShortcutKeys(d.id, [...keysOf(d), combo]);
        }
        draw();
      };
    });
    $$("[data-ss-keydel]", r).forEach((x) => x.onclick = () => { const d = KEYMAP.defs.find((y) => y.id === x.dataset.ssKeydel); setShortcutKeys(d.id, keysOf(d).filter((c) => c !== x.dataset.combo)); draw(); });
    $$("[data-ss-keyreset]", r).forEach((x) => x.onclick = () => { delete prefs.keymap[x.dataset.ssKeyreset]; savePrefs(); draw(); });
  };
  // an add-on's panel is drawn when its section is open (it may need to fetch its state first)
  async function drawPanels(d) {
    for (const box of $$("[data-ss-panel]", d)) {
      const e = SITE_SETTINGS.find((x) => x.id === box.dataset.ssPanel); if (!e?.panel || box.dataset.ready) continue;
      box.dataset.ready = "1"; box.innerHTML = `<div class="muted">Loading…</div>`;
      try { await e.panel.load?.(); } catch { /* shown empty */ }
      if (!box.isConnected) return;
      box.innerHTML = e.panel.render(); e.panel.wire?.(box);
    }
  }
  SS.isOpen = true;
  modal(`<div class="ss-wrap"><div class="ss-side"><h2>Site Settings</h2>
      <input type="search" class="ss-q" placeholder="Search settings…" aria-label="Search settings" value="${esc(SS.q)}">
      <nav class="ss-nav" aria-label="Settings categories"></nav><div class="muted ss-saved">Changes are saved as you make them.</div></div>
      <div class="ss-main"><div class="ss-head"></div><div class="ss-pane no-cap"></div></div></div>`, () => {}, { cls: "wide xwide ss-win", nodirty: true, popup: above, onClose: () => { SS.isOpen = false; KEYCAPTURE = null; } });
  const r = root0(); r.dataset.nodirty = "";
  // (2026-12-19, owner) every on/off checkbox here, an add-on's panel's too, shows as a slider (ssOnOff below); panels
  // that draw themselves again get theirs back by this watcher
  const mo = new MutationObserver(() => ssOnOff(r)); mo.observe(r, { childList: true, subtree: true });
  $("#modal").addEventListener("close", () => mo.disconnect(), { once: true });
  $(".ss-q", r).oninput = (e) => { SS.q = e.target.value; draw(); $(".ss-q", r).focus(); };
  draw();
}

// (2026-12-27, owner: "replace them with good looking slider type ones") Everything here that is only on or off is a slider
// (styles/shell/ticks-and-sliders.css). A setting whose two options are 1 and 0 gets one by itself (ssIsSwitch). A checkbox in a
// label.ap-switch, or marked data-onoff (an add-on marks its own), becomes one and stands at the end of its row.
const ssIsSwitch = (s) => s.options?.length === 2 && s.options.map(([v]) => String(v)).sort().join() === "0,1";
const ssSwitchHtml = (s) => { const on = Number(s.get()) === 1; return `<button type="button" class="ui-switch" role="switch" aria-checked="${on}" aria-label="${esc(s.title)}" data-ss-flip="${esc(s.id)}" data-tip="${esc(s.options.find(([v]) => Number(v) === (on ? 0 : 1))[2])}"></button>`; };
const SS_ONOFF = 'label.ap-switch > input[type=checkbox], input[type=checkbox][data-onoff]';
function ssOnOff(root) {
  $$(SS_ONOFF, root).forEach((cb) => {
    if (cb.dataset.onoffDone) return;
    cb.dataset.onoffDone = "1"; cb.setAttribute("role", "switch"); cb.classList.add("ss-onoff"); cb.style.margin = "";
    const row = cb.closest("label") || cb.parentElement;
    row.classList.add("ss-onoff-row"); row.append(cb);
  });
}
