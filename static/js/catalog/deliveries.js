// ---- Catalog → Audio → Dialogue delivery (2026-12-29, owner: "remove this emotion table … instead we will have 'dialog delivery' tab …
// both the settings we have currently + description of the emotion … wherever we have emotions, we can pick from here"). A delivery is a
// way of saying a line: a name (what a scene's or a line's emotion says), a description, and its sound (speed, pitch, volume, reverb and
// the pause after). S.voice_emotions: all of them by name. A project's and a video's `emotions` can hold their own versions, {name: {…}}:
// what a row holds is changed there only, the rest follows the Catalog's.
// [field, its name, lowest, highest, step, how a value is said, what it does]
const DLV_SOUND = [["speed", "Speed", 0.5, 2, 0.01, (v) => `${v}×`, "How fast it is spoken"], ["pitch", "Pitch", -6, 6, 0.5, (v) => `${v > 0 ? "+" : ""}${v}`, "Higher or lower, in half notes"],
  ["volume", "Volume", -12, 12, 0.5, (v) => `${v > 0 ? "+" : ""}${v} dB`, "Louder or quieter"], ["reverb", "Echo", 0, 1, 0.05, (v) => `${Math.round(v * 100)}%`, "Like a big room"],
  ["pause", "Pause after", 0, 3, 0.05, (v) => `${v} s`, "The silence after a line"]];
const DLV_PLAIN = { speed: 1, pitch: 0, volume: 0, reverb: 0, pause: 0.25 };
const dlvSort = (t) => Object.entries(t).map(([name, v]) => ({ ...DLV_PLAIN, description: "", ...v, name }));
// What applies here: the Catalog's, with these owners' own values over them (a project, then its video).
function emotionsOf(...owners) {
  const out = { ...(S.voice_emotions || {}) };
  owners.forEach((o) => Object.entries(o?.emotions || {}).forEach(([n, v]) => { out[n] = { ...DLV_PLAIN, ...(out[n] || {}), ...v }; }));
  return out;
}
// Its sound in plain words: "a little faster · higher · louder"
function dlvSays(v) {
  const say = (x, a, up, down) => Math.abs(x) < 0.001 ? "" : `${Math.abs(x) < a ? "a little " : ""}${x > 0 ? up : down}`;
  return [say((v.speed ?? 1) - 1, 0.1, "faster", "slower"), say(v.pitch || 0, 1, "higher", "lower"), say(v.volume || 0, 2, "louder", "quieter"), v.reverb > 0.001 ? "with echo" : ""].filter(Boolean).join(" · ") || "the voice as it is";
}
const dlvTakesWords = () => (S.local_models || []).some((m) => m.role === "voice" && m.acting?.directions);
const dlvPlay = (name) => `<button type="button" class="au-play dl-play" data-name="${esc(name)}" data-tip="Hear a line said this way" aria-label="Hear a line said this way">▶</button>`;
function dlvCard(x, { acts = "", mark = "", pick = false, on = false } = {}) {
  return `<div class="dl-card ${on ? "on" : ""}" data-dlv="${esc(x.name)}" ${pick ? `tabindex="0" role="button" aria-pressed="${on}"` : ""}><div class="dl-top">${dlvPlay(x.name)}<b class="dl-name">${esc(x.name)}</b>${acts ? `<span class="dl-acts">${acts}</span>` : ""}</div>
    <p class="dl-words">${esc(x.description || (x.name === "neutral" ? "No feeling added: the voice speaks as it does." : "No description yet."))}</p><div class="dl-foot"><span class="muted dl-sound">${esc(dlvSays(x))}</span>${mark ? `<span class="badge">${esc(mark)}</span>` : ""}</div></div>`;
}
// Plays a sample made on this Mac by the voice model. values: what a window holds now, saved or not. where: {project} or {video}.
const DLV_HEARD = {};
async function dlvHear(btn, name, values = {}, where = {}) {
  const key = JSON.stringify([name, values, where, S.voice_emotions?.[name]]), id = "dl:" + key, group = $$(".dl-play", btn.closest("dialog") || $("#main"));
  if (!DLV_HEARD[key]) {
    btn.disabled = true; btn.textContent = "…";
    const d = await askStudio("deliveries/sample", { name, values, ...where }).catch(() => null);   // what went wrong is shown by askStudio
    btn.disabled = false; btn.textContent = "▶";
    if (!d?.audio) return;
    DLV_HEARD[key] = d.audio;
    if (!btn.isConnected) return;
  }
  playToggle(id, DLV_HEARD[key], { btn, group, tag: "pick" });
}

// ---- Its page in the Catalog, beside Baseline audio (2026-12-29, owner: "should they not be in the audio catalog?")
function renderDeliveries() {
  const q = (SEARCH.dlv || "").trim().toLowerCase(), all = dlvSort(S.voice_emotions || {}), list = all.filter((x) => wordsMatch(q, [x.name, x.description, ...(x.tags || [])].join(" ")));
  const acts = (x) => x.builtin ? `<button type="button" class="ghost small icon-only dl-copy" data-tip="Make one of your own from it" aria-label="Copy it">⧉</button>`
    : `<button type="button" class="ghost small icon-only dl-ed" data-tip="Change it" aria-label="Change it">✎</button><button type="button" class="ghost small icon-only dl-copy" data-tip="Make another from it" aria-label="Copy it">⧉</button><button type="button" class="mini-btn dl-del" data-tip="Delete it" aria-label="Delete it">${ICON.cross}</button>`;
  $("#main").innerHTML = `${catalogNav("deliveries")}${tplSubNav("deliveries")}<div class="card nofold" id="dlv-lib">${pageHead("Dialogue delivery", help("A delivery is a way of saying a line: whisper, angry, mysterious. Pick one for a whole scene or for each line, in the scene's Voice tab. Its description tells a voice model that takes written directions how to act it; for the other models the studio changes the sound itself: speed, pitch, volume, echo and the pause after. Used when the voice is made Expressive."),
      addButton({ cls: "dl-new", tip: "New dialogue delivery" }))}
    <div class="row" style="gap:8px;margin-top:8px">${searchBox("dlv", "Search deliveries…")}</div>
    ${dlvTakesWords() ? "" : `<p class="muted" style="font-size:var(--size-small)">No voice model on this Mac reads the descriptions yet, so only the sound settings are heard for now.</p>`}
    <div class="dl-grid">${list.map((x) => dlvCard(x, { mark: x.builtin ? "" : "Yours", acts: acts(x) })).join("") || nothingLine()}</div></div>`;
  const box = $("#dlv-lib");
  wireSearch("dlv", renderDeliveries);
  $(".dl-new", box).onclick = () => dlvDialog({});
  box.addEventListener("click", async (e) => {
    const card = e.target.closest(".dl-card"), x = card && S.voice_emotions[card.dataset.dlv];
    if (!x) return;
    if (e.target.closest(".dl-play")) return dlvHear(e.target.closest(".dl-play"), x.name);
    if (e.target.closest(".dl-ed")) return dlvDialog({ x });
    if (e.target.closest(".dl-copy")) return dlvDialog({ x: { ...x, id: "", name: "" }, copy: x.name });
    if (e.target.closest(".dl-del") && confirm(`Delete “${x.name}”? It goes to Recently deleted.`)) call("DELETE", `deliveries/${x.id}`).then(() => toast("Moved to Recently deleted")).catch(() => {});
  });
}
// The window for one delivery. x: it (none: a new one); copy: the name it starts from.
function dlvDialog({ x = null, copy = "" }) {
  const v = { ...DLV_PLAIN, description: "", ...(x || {}) }, isNew = !x?.id;
  modal(`<h2>${isNew ? copy ? `A delivery from “${esc(copy)}”` : "A new dialogue delivery" : `Change “${esc(x.name)}”`}</h2>
    <div class="dl-form"><label>How it is said <span class="muted" style="font-weight:400">(mood, pace, where the voice rises, how it ends)</span></label>
      <textarea class="dl-about" rows="4" maxlength="300" placeholder="Hushed and slow, as if sharing a secret. Each phrase hangs in the air, and the last words almost fade away.">${esc(v.description)}</textarea>
      <p class="muted dl-say">Voice models that take written directions follow this. It is used for any line, so don't name particular words.</p>
      <details class="pd-sec dl-sound-sec" ${isNew && !copy ? "" : "open"}><summary>Sound<span class="ep-hint dl-now">${esc(dlvSays(v))}</span></summary>
        <p class="muted dl-say">For the other voice models, the studio changes the voice itself. The pause is used for all of them.</p>
        ${DLV_SOUND.map(([k, l, lo, hi, st, say, what]) => `<label class="dl-row"><span data-tip="${esc(what)}">${l}</span><input type="range" data-dl="${k}" min="${lo}" max="${hi}" step="${st}" value="${v[k]}" aria-label="${l}"><output>${say(Number(v[k]))}</output></label>`).join("")}</details>
      <div class="row" style="gap:8px;margin-top:10px">${dlvPlay(x?.name || copy || "new")}<span class="muted" style="font-size:var(--size-small)">Hear it as it is now, saved or not</span></div></div>
    ${detailsBoard({ name: isNew ? "" : x.name, namePlaceholder: "e.g. hopeful", nameMax: 30, tags: (v.tags || []).join(", ") })}
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save</button></div>`,
  async (fd) => {
    const name = String(fd.get("name") || "").trim().toLowerCase();
    if (!name) { toast("Give it a name first"); return false; }
    const d = await call("POST", "deliveries", { ...(isNew ? {} : { id: x.id }), name, tags: String(fd.get("tags") || "").split(",").map((t) => t.trim()).filter(Boolean), ...now() }).catch(() => null);
    if (d) toast(`Saved “${name}”`);
    return !!d;
  }, { cls: "wide", onClose: () => listenStop("pick") });
  const root = $("#modal-body");
  const now = () => ({ description: $(".dl-about", root).value.trim(), ...Object.fromEntries($$("[data-dl]", root).map((f) => [f.dataset.dl, Number(f.value)])) });
  wireTagEditors(root);
  $$("[data-dl]", root).forEach((f) => f.addEventListener("input", () => { f.nextElementSibling.textContent = DLV_SOUND.find(([k]) => k === f.dataset.dl)[5](Number(f.value)); $(".dl-now", root).textContent = dlvSays(now()); }));
  $(".dl-play", root).onclick = (e) => dlvHear(e.currentTarget, (x?.name || copy || "neutral"), now());
}

// ---- Picking one, as cards, straight from the Catalog (2026-12-29, owner: "for all template block cards we directly chose from the
// catalog"). owners: [project, video]: one that has a version of its own of a delivery (set by an agent or an import, or from the emotion
// table before) is marked, with ↺ back to the Catalog's. → its name, or null
const dlvOwnOf = (owners, name) => owners.filter((o) => Object.keys(o?.emotions?.[name] || {}).length).at(-1);
function pickDelivery({ title = "How is it said?", owners = [], cur = "" } = {}) {
  const last = owners.at(-1), where = !last ? {} : last.clips ? { video: last.id } : { project: last.id };
  const mark = (x) => { const o = dlvOwnOf(owners, x.name); return o ? `This ${o.clips ? "video" : "project"}'s version` : ""; };
  const acts = (x) => dlvOwnOf(owners, x.name) && S.voice_emotions?.[x.name] ? `<button type="button" class="ghost small icon-only dl-back" data-tip="Take this version away, and use the one it came from" aria-label="Take this version away">↺</button>` : "";
  return pickDialog({ title, items: dlvSort(emotionsOf(...owners)), text: (x) => [x.name, x.description, ...(x.tags || [])].join(" "), key: "dlv",
    draw: (xs) => `<div class="dl-grid">${xs.map((x) => dlvCard(x, { pick: true, on: x.name === (cur || "neutral"), mark: mark(x), acts: acts(x) })).join("")}</div>`,
    body: (list) => `<div class="row" style="gap:8px;margin-top:6px"><input data-pk-q type="search" placeholder="Search…" style="flex:1">${fromCatalog("deliveries")}</div><div style="margin-top:8px" data-pk-list>${list}</div>`,
    foot: `<div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`,
    onDone: () => listenStop("pick"),
    pick: (name, e, ctx) => {
      const b = e.target.closest(".dl-play"), back = e.target.closest(".dl-back");
      if (b) return dlvHear(b, name, {}, where);
      return back ? dlvBack(dlvOwnOf(owners, name), name, back, (x) => dlvCard(x, { pick: true, on: x.name === (cur || "neutral"), mark: mark(x), acts: acts(x) }), owners) : ctx.finish(name);
    } });
}
// Takes a video's or project's own version away: what applies then (its project's version, else the Catalog's) is drawn in its place.
async function dlvBack(o, name, btn, draw, owners) {
  const was = o.emotions, now = { ...was }, video = !!o.clips; delete now[name]; btn.disabled = true;
  const ok = await editStep(`Took away its own “${name}” in “${short(video ? o.title : o.name)}”`, video ? `reels/${o.id}` : "projects", { ...(video ? {} : { id: o.id }), emotions: now },
    { ...(video ? {} : { id: o.id }), emotions: was }, pagePath(), false).catch(() => null);
  if (!ok || !btn.isConnected) { btn.disabled = false; return; }
  o.emotions = now;
  const card = btn.closest(".dl-card"), t = document.createElement("template");
  t.innerHTML = draw({ ...DLV_PLAIN, description: "", ...emotionsOf(...owners)[name], name }); card.replaceWith(t.content);
}
