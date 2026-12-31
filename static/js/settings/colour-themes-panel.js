// ---- Site Settings → Appearance → Colours, the section (2026-12-30, owner's spec part D2): under "Light or dark".
// Ready themes as small pictures (each shows its light and its dark side), then "Make your own": main, background and text for the
// side being edited, "More colours" folded, the checks that say what reads badly with a button for the nearest readable colour, a live
// preview, and Save, Duplicate, Delete and Back to default. The sums and the keeping are in colour-themes.js.
const CTP = { edit: null, side: "dark", open: false };   // edit: the theme being made or changed (a copy, until Save)
const CTP_HELP = "A colour theme changes the studio's own colours: the background, panels, text, lines and the main colour of buttons and links. "
  + "Each theme has a light side and a dark side, so Light or dark above still works. Default is the studio as it always was. "
  + "Success, warning and error stay green, amber and red. Your videos and pictures keep their own colours: a theme never changes what you make.";
const CTP_NAMES = { main: "Main colour", bg: "Background", text: "Text", panel: "Panels", line: "Lines", muted: "Quiet text", two: "Second colour" };

/** A small picture of a theme: its light side on the left, its dark side on the right. */
function ctpPicture(c) {
  const half = (x, s, light) => { const t = c ? ctTokens(s, light) : null, v = (k, d) => (t ? t[k] : d);
    return `<rect x="${x}" y="0" width="40" height="44" style="fill:${v("--bg", light ? "#f4f6f9" : "#111316")}"/><rect x="${x + 5}" y="6" width="30" height="32" rx="3" style="fill:${v("--panel", light ? "#ffffff" : "#1a1d22")}"/>`
      + `<rect x="${x + 9}" y="11" width="18" height="3" rx="1.5" style="fill:${v("--text", light ? "#1c2027" : "#e8eaed")}"/><rect x="${x + 9}" y="18" width="13" height="3" rx="1.5" style="fill:${v("--muted", light ? "#5d6673" : "#9aa1ab")}"/>`
      + `<rect x="${x + 9}" y="26" width="16" height="7" rx="3" style="fill:${v("--accent", light ? "#2860c2" : "#6aa8ff")}"/>`; };
  return `<svg viewBox="0 0 80 44" width="80" height="44" aria-hidden="true">${half(0, c?.light, true)}${half(40, c?.dark, false)}</svg>`;
}
const ctpSideNow = () => (document.documentElement.dataset.theme || (matchMedia("(prefers-color-scheme: light)").matches ? "light" : "dark"));
/** A new theme to make: from the one picked (or Default's own colours), named so it can be told apart. */
function ctpNew(from) {
  const c = ctColoursOf(from) || { dark: { main: "#6aa8ff", bg: "#111316", text: "#e8eaed" }, light: { main: "#2860c2", bg: "#f4f6f9", text: "#1c2027" } };
  const name = (CT_READY.find(([id]) => id === from)?.[1] || ctState().own.find((t) => t.id === from)?.name || "My colours");
  return { id: `own-${Date.now().toString(36)}`, name: from === "default" ? "My colours" : `${name} (copy)`, dark: JSON.parse(JSON.stringify(c.dark)), light: JSON.parse(JSON.stringify(c.light)), isNew: true };
}
function ctpRender() {
  const st = ctState(), tiles = [...CT_READY.map(([id, name, c]) => [id, name, c]), ...st.own.map((t) => [t.id, t.name, t])];
  const tile = ([id, name, c]) => { const on = st.pick === id;
    return `<button type="button" class="seg-b ss-tile ${on ? "on" : ""}" aria-pressed="${on}" data-ctp-pick="${esc(id)}" data-tip="${esc(id === "default" ? "The studio's own colours" : `${name}: light on the left, dark on the right`)}">${ctpPicture(c)}<span>${esc(name)}</span></button>`; };
  return `<div class="ss-card ss-looks ctp"><b>Colours</b> ${help(CTP_HELP, { label: "About Colours" })}<div class="muted" style="font-size:var(--size-small)">The studio's own colours, for light and for dark.</div>
    <div class="ss-tiles" role="group" aria-label="Colour themes">${tiles.map(tile).join("")}</div>
    <details class="ctp-make" ${CTP.open ? "open" : ""}><summary>Make your own</summary>${CTP.edit ? ctpEditor() : `<div class="row" style="gap:8px;margin-top:8px"><button type="button" class="ghost small" data-ctp-new>Start from ${esc(tiles.find(([id]) => id === st.pick)?.[1] || "Default")}</button>${st.own.some((t) => t.id === st.pick) ? `<button type="button" class="ghost small" data-ctp-change>Change ${esc(st.own.find((t) => t.id === st.pick).name)}</button>` : ""}</div>`}</details>
    ${st.pick !== "default" ? `<div style="margin-top:10px"><button type="button" class="ghost small" data-ctp-default>Back to default</button></div>` : ""}</div>`;
}
function ctpEditor() {
  const e = CTP.edit, s = e[CTP.side], light = CTP.side === "light", checks = ctChecks(s, light), t = ctTokens(s, light);
  const pickBox = (k, val, derived) => `<label class="ctp-col">${esc(CTP_NAMES[k])}<span class="row" style="gap:6px"><input type="color" data-ctp-col="${k}" value="${esc(val)}" aria-label="${esc(CTP_NAMES[k])} (${CTP.side})">`
    + (derived === undefined ? "" : derived ? `<span class="muted" style="font-size:var(--size-small)">worked out</span>` : `<button type="button" class="ghost small" data-ctp-auto="${k}">Work it out</button>`) + `</span></label>`;
  const more = { panel: t["--panel"], line: t["--line"], muted: t["--muted"], two: t["--accent-two"] };
  const prevVars = Object.entries(t).map(([k, v]) => `${k}:${v}`).join(";");
  return `<div class="ctp-ed">
    <label class="ctp-col">Name<input type="text" data-ctp-name maxlength="40" value="${esc(e.name)}"></label>
    <div class="seg ctp-sides" role="radiogroup" aria-label="Side to change">${["light", "dark"].map((x) => `<button type="button" role="radio" class="seg-b ${CTP.side === x ? "on" : ""}" aria-checked="${CTP.side === x}" data-ctp-side="${x}">${x === "light" ? "Light side" : "Dark side"}</button>`).join("")}</div>
    <div class="ctp-cols">${["main", "bg", "text"].map((k) => pickBox(k, s[k])).join("")}</div>
    <details class="ctp-more"><summary>More colours</summary><div class="ctp-cols">${CT_MORE.map((k) => pickBox(k, s.more?.[k] || more[k], !s.more?.[k])).join("")}</div></details>
    ${checks.length ? `<div class="ctp-warn" role="status">${checks.map((c, i) => `<div class="alert warn">${esc(c.what)} is ${c.ratio}:1; it needs ${c.need}:1 to read well. <button type="button" class="small" data-ctp-fix="${i}">Use the nearest readable colour</button></div>`).join("")}</div>`
      : `<div class="muted ctp-ok" style="font-size:var(--size-small)">Everything on this side reads well.</div>`}
    <div class="ctp-preview" style="${esc(prevVars)}" aria-label="Preview of the ${CTP.side} side"><div class="ctp-pv-panel"><b>A panel</b><div class="ctp-pv-muted">Quiet words under it</div>
      <div class="row" style="gap:6px;margin-top:6px"><span class="ctp-pv-btn">Save</span><span class="ctp-pv-ghost">Cancel</span></div>
      <div class="row" style="gap:6px;margin-top:6px"><span class="ctp-pv-ok">Saved</span><span class="ctp-pv-warn">Check this</span><span class="ctp-pv-bad">Failed</span></div></div></div>
    <div class="row" style="gap:8px;margin-top:10px;flex-wrap:wrap"><button type="button" data-ctp-save>Save and use</button>${e.isNew ? "" : `<button type="button" class="ghost" data-ctp-dup>Duplicate</button><button type="button" class="danger" data-ctp-del>Delete</button>`}<button type="button" class="ghost" data-ctp-cancel>Cancel</button></div></div>`;
}
/** A change of theme, as a step that the undo button (Cmd+Z) takes back: {pick, own} after it. */
function ctpChange(label, next, redraw) {
  const was = JSON.parse(JSON.stringify(ctState())), put = (v, again) => { prefs.colours = JSON.parse(JSON.stringify(v)); ctApply(); savePrefs(); if (again) again(); else ssPanelsRedraw(); };
  return act(label, () => put({ pick: next.pick, own: next.own ?? was.own }, redraw), () => put(was));
}
function ctpWire(box) {
  const redraw = () => { const at = document.activeElement?.dataset; box.innerHTML = ctpRender(); ctpWire(box);
    if (at) { const k = Object.keys(at).find((x) => x.startsWith("ctp")); if (k) box.querySelector(`[data-${k.replace(/[A-Z]/g, (c) => "-" + c.toLowerCase())}${at[k] ? `="${CSS.escape(at[k])}"` : ""}]`)?.focus(); } };
  const side = () => CTP.edit[CTP.side];
  const nameOf = (id) => CT_READY.find(([x]) => x === id)?.[1] || ctState().own.find((t) => t.id === id)?.name || "Default";
  $$("[data-ctp-pick]", box).forEach((b) => b.onclick = () => { CTP.edit = null; ctpChange(`Colours: ${nameOf(b.dataset.ctpPick)}`, { pick: b.dataset.ctpPick }, redraw); });
  $("[data-ctp-default]", box)?.addEventListener("click", () => { ctpChange("Colours back to default", { pick: "default" }, redraw); toast("Back to the studio's own colours"); });
  $("[data-ctp-new]", box)?.addEventListener("click", () => { CTP.edit = ctpNew(ctState().pick); CTP.side = ctpSideNow(); CTP.open = true; redraw(); });
  $("[data-ctp-change]", box)?.addEventListener("click", () => { CTP.edit = JSON.parse(JSON.stringify(ctState().own.find((t) => t.id === ctState().pick))); CTP.side = ctpSideNow(); CTP.open = true; redraw(); });
  $(".ctp-make", box)?.addEventListener("toggle", (ev) => { CTP.open = ev.target.open; });
  if (!CTP.edit) return;
  $("[data-ctp-name]", box).oninput = (ev) => { CTP.edit.name = ev.target.value; };
  $$("[data-ctp-side]", box).forEach((b) => b.onclick = () => { CTP.side = b.dataset.ctpSide; redraw(); });
  $$("[data-ctp-col]", box).forEach((inp) => inp.onchange = () => { const k = inp.dataset.ctpCol, s = side();
    if (CT_MORE.includes(k)) s.more = { ...(s.more || {}), [k]: inp.value.toLowerCase() }; else s[k] = inp.value.toLowerCase(); redraw(); });
  $$("[data-ctp-auto]", box).forEach((b) => b.onclick = () => { const s = side(); delete s.more?.[b.dataset.ctpAuto]; if (s.more && !Object.keys(s.more).length) delete s.more; redraw(); });
  $$("[data-ctp-fix]", box).forEach((b) => b.onclick = () => { const light = CTP.side === "light", c = ctChecks(side(), light)[Number(b.dataset.ctpFix)]; if (c) CTP.edit[CTP.side] = ctFix(side(), c, light); redraw(); });
  $("[data-ctp-cancel]", box).onclick = () => { CTP.edit = null; redraw(); };
  $("[data-ctp-save]", box).onclick = () => {
    const t = ctThemeOk({ ...CTP.edit, name: CTP.edit.name.trim() || "My colours" }); if (!t) return toast("These colours can't be kept.");
    const st = ctState(), had = st.own.some((x) => x.id === t.id), own = had ? st.own.map((x) => (x.id === t.id ? t : x)) : st.own.concat(t);
    CTP.edit = null; ctpChange(`Colours: ${had ? "changed" : "made"} "${t.name}"`, { pick: t.id, own }, redraw); toast(`"${t.name}" kept and in use`);
  };
  $("[data-ctp-dup]", box)?.addEventListener("click", () => { CTP.edit = { ...JSON.parse(JSON.stringify(CTP.edit)), id: `own-${Date.now().toString(36)}`, name: `${CTP.edit.name} (copy)`, isNew: true }; redraw(); });
  $("[data-ctp-del]", box)?.addEventListener("click", () => { const id = CTP.edit.id, st = ctState(), gone = st.own.find((x) => x.id === id);
    CTP.edit = null; ctpChange(`Colours: deleted "${gone?.name || "a theme"}"`, { pick: st.pick === id ? "default" : st.pick, own: st.own.filter((x) => x.id !== id) }, redraw);
    toast(`"${gone?.name || "The theme"}" deleted. Undo (Cmd+Z) brings it back.`); });
}
// the section, right under "Light or dark"
SITE_SETTINGS.splice(Math.max(0, SITE_SETTINGS.findIndex((s) => s.id === "theme")) + 1, 0, { id: "colours", group: "appearance", title: "Colours",
  tip: "The studio's own colours: ready themes, or make your own.", panel: { render: ctpRender, wire: ctpWire } });
