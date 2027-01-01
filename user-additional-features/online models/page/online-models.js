// ---- The online models add-on's page part (2027-01-01): models at a company's own computers, answered with your key. What can
// be connected comes from the add-on's folders (S.config.online_models); what is connected is listed with the other models
// (S.local_models, online: true), so a voice card offers both. The key is only ever sent to the studio, never shown again.
const omOffered = () => S.config?.online_models || [];
const omMine = () => (S.local_models || []).filter((x) => x.online);
const omWord = (x) => x.has_key ? `<span class="badge ready">connected</span>` : `<span class="badge error">no key</span>`;
const omPic = (x, size) => modelPic(x, x.role === "voice" ? "mic" : "chip", size);   // its logo
let OM_LINE = { text: "", style: "", voice: "" };   // what was last typed to try, kept while the page is open

// ---- ＋ Create → Agents: a row for each, on its own page or folded under "For other pages"
function omRow(d) {
  return `<div class="lm-q">${omPic(d)}
    <span class="lm-q-text"><span><b>${esc(d.name)}</b> ${help(d.about, { label: `About ${d.name}` })}</span><span class="lm-q-facts muted">online · needs your key</span></span>
    <button type="button" class="small" data-om="${esc(d.id)}" aria-label="${d.connected ? "Open" : "Connect"} ${esc(d.name)}">${d.connected ? "Open" : "Connect"}</button></div>`;
}
function omRows(kind) {
  const all = omOffered(), here = all.filter((d) => d.show_in === kind && (kind !== "audio" || !CONN_MEDIUM)), others = all.filter((d) => !here.includes(d));
  return `${here.length ? `<div class="lm-qs om-qs">${here.map(omRow).join("")}</div>` : `<p class="muted lm-none">None for this page yet.</p>`}
    ${others.length ? `<details class="ep-sec cn-more om-others"><summary>For other pages</summary><div class="ep-body lm-qs">${others.map(omRow).join("")}</div></details>` : ""}`;
}
const omWireRows = (root, kind) => $$("[data-om]", root).forEach((b) => b.onclick = () => {
  const d = omOffered().find((x) => x.id === b.dataset.om), x = omMine().find((y) => y.from === d.id);
  if (x) omOpen(x.id); else omConnect(d, kind);
});

// ---- Trying a voice: the same boxes while connecting and on its card
function omTry(d) {
  return `<label for="om-text">Words</label><textarea id="om-text" rows="3" placeholder="Write a line to hear it">${esc(OM_LINE.text)}</textarea>
    <div class="cn-two"><div class="cn-f"><label for="om-style">How to say it</label><input id="om-style" maxlength="300" placeholder="frightened, whispering" value="${esc(OM_LINE.style)}"></div>
      <div class="cn-f"><label for="om-voice">Voice</label><select id="om-voice">${d.voices.map((v) => `<option value="${esc(v)}" ${v === OM_LINE.voice ? "selected" : ""}>${esc(v)}${d.voice_says?.[v] ? ` · ${esc(d.voice_says[v].toLowerCase())}` : ""}</option>`).join("")}</select></div></div>
    <div class="row om-go-row"><button type="button" class="small om-go">Make the voice</button><span class="muted om-say" aria-live="polite"></span></div>
    <div class="om-out" hidden><audio controls></audio><button type="button" class="ghost small om-keep">Save to Library</button></div>`;
}
function omWireTry(root, from, more) {
  const say = $(".om-say", root), out = $(".om-out", root), go = $(".om-go", root), keep = $(".om-keep", root);
  const typed = () => { OM_LINE = { text: $("#om-text", root).value, style: $("#om-style", root).value, voice: $("#om-voice", root).value }; return OM_LINE; };
  let made = null;
  go.onclick = async () => {
    const line = { ...typed() };
    go.disabled = true; say.className = "muted om-say"; say.textContent = "Making it…"; out.hidden = true;
    const r = await fetch("/api/online-models/try", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ from, ...line, ...more() }) }).catch(() => null);
    const d = r ? await r.json().catch(() => ({})) : {};
    go.disabled = false;
    if (!r?.ok) { say.className = "err om-say"; say.textContent = d.error || "The studio didn't answer. Try again."; return; }
    say.textContent = ""; made = { ...line, audio: d.audio }; out.hidden = false; keep.disabled = false; keep.textContent = "Save to Library";
    const player = $("audio", out); player.src = d.audio; player.play().catch(() => {});
  };
  keep.onclick = async () => {
    keep.disabled = true;
    const file = new File([await (await fetch(made.audio)).blob()], "voice.wav", { type: "audio/wav" });
    const name = `${made.voice}: ${short(made.text.trim(), 50)}`;
    const a = await upload(`audio/upload?kind=voice&tags=${encodeURIComponent("generated voice")}&name=${encodeURIComponent(name)}`, file).catch(() => null);
    keep.disabled = !!a; if (a) { keep.textContent = "Saved"; toast(`Saved “${name}” to Library → Audio`); refresh(true); }
  };
}
const omModelPick = (d, now) => `<select id="om-model">${d.models.map((m) => `<option value="${esc(m.id)}" ${m.id === now ? "selected" : ""}>${esc(m.name)}</option>`).join("")}</select>`;
const omKeyBox = (label) => `<label for="om-key">${label}</label><input id="om-key" type="password" autocomplete="off" spellcheck="false" maxlength="400" placeholder="Paste it here">`;
const omKnow = (d) => `<div class="alert warn om-know">${esc(d.privacy)} ${esc(d.money)}</div>`;

// ---- Connecting one: its key, a line to try, then Add
function omConnect(d, kind) {
  modal(`<button type="button" class="ghost small om-back">‹ All models</button>
    <h2 class="lm-one">${omPic(d, 36)} ${esc(d.name)}</h2><p class="muted">${esc(d.about)}.</p>
    <div class="cn-sec"><h3>Your key</h3><p class="muted om-small">Use a key made for this. <a href="${esc(d.keys_at)}" target="_blank" rel="noopener">Get one from ${esc(d.company)} ↗</a></p>
      ${omKeyBox("Key")}<label for="om-model">Model</label>${omModelPick(d)}${omKnow(d)}</div>
    <div class="cn-sec"><h3>Try it first</h3>${omTry(d)}</div>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Add</button></div>`,
  async () => {
    const x = await call("POST", "online-models", { from: d.id, key: $("#om-key").value, model: $("#om-model").value }).catch(() => null);
    if (!x) return false;
    toast(`${d.name} added: pick it on a voice card`);
    await refresh(true);
  }, { cls: "wide" });
  const root = $("#modal-body");
  $(".om-back", root).onclick = () => addConnection(kind, CONN_MEDIUM, "local");
  omWireTry(root, d.id, () => ({ key: $("#om-key", root).value, model: $("#om-model", root).value }));
}

// ---- Its section on a Connections page, and its card
function omSection(kind) {
  const here = CONN_MEDIUM ? [] : omMine().filter((x) => x.show_in === kind);
  return !here.length ? "" : connTitleRow("Online models", "with your key", help("connections.add.online", { label: "About online models" }))
    + connCards(here.map((x) => `<button type="button" class="site-tile lm-tile" data-om-tile="${esc(x.id)}">${omPic(x)}<span class="st-name">${esc(x.name)}</span>${omWord(x)}<span class="st-used">${x.voices.length} voices</span></button>`));
}
const omWire = () => $$("[data-om-tile]").forEach((b) => b.onclick = () => omOpen(b.dataset.omTile));
function omOpen(id) {
  const x = omMine().find((y) => y.id === id);
  if (!x) return;
  const pane = (k, html) => `<div data-ompane="${k}" ${k === "test" ? "" : "hidden"}>${html}</div>`;
  modal(`<h2 class="lm-one">${omPic(x, 36)} ${esc(x.name)} ${omWord(x)}</h2>
    ${tabBar([["test", "Test"], ["notes", "Usage notes"], ["settings", "Settings"], ["remove", "Remove"]], "test", { attr: "omtab", cls: "lm-tabs", label: x.name })}
    ${pane("test", omTry(x))}
    ${pane("notes", usageNotesBox(x))}
    ${pane("settings", `<label for="om-model">Model</label>${omModelPick(x, x.model)}
      ${omKeyBox("New key")}<div class="row om-go-row"><button type="button" class="small om-newkey">Change the key</button><a href="${esc(x.keys_at)}" target="_blank" rel="noopener">Your keys ↗</a><a href="${esc(x.limits_at)}" target="_blank" rel="noopener">Your limits ↗</a></div>${omKnow(x)}`)}
    ${pane("remove", `<p class="muted">Takes it out of Connections and deletes its key from this computer. Voices already made stay. A voice card that names it can't speak until you pick another.</p>
      <button type="button" class="danger small om-del">Remove from Connections</button>`)}
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {}, { cls: "wide", nodirty: true });
  const root = $("#modal-body"), save = (body) => call("POST", `online-models/${encodeURIComponent(id)}`, body);
  wireTabBar(root, "omtab", () => {}, { panes: ["[data-ompane]", "data-ompane"] });
  omWireTry(root, x.from, () => ({ model: $("#om-model", root).value }));
  usageNotesWire($("[data-ompane=notes]", root), x, (text) => save({ usage_notes: text }));
  $("#om-model", root).onchange = (e) => save({ model: e.target.value }).then(() => toast("Saved")).catch(() => {});
  $(".om-newkey", root).onclick = () => save({ key: $("#om-key", root).value }).then(() => { $("#om-key", root).value = ""; toast("Key changed"); }).catch(() => {});
  $(".om-del", root).onclick = () => { if (confirm(`Remove “${x.name}” from Connections? Its key is deleted from this computer.`)) call("DELETE", `online-models/${encodeURIComponent(id)}`).then(() => $("#modal").close()).catch(() => {}); };
}
ADDONS["online-models"] = { section: omSection, wire: omWire, rows: omRows, wireRows: omWireRows };
