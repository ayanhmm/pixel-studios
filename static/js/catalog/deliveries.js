// ---- Catalog → Audio → Dialogue delivery (2026-12-29, owner: "remove this emotion table … instead we will have 'dialog delivery' tab …
// both the settings we have currently + description of the emotion … wherever we have emotions, we can pick from here"). A delivery is a
// way of saying a line: a name (what a scene's or a line's emotion says), a description, and its sound (speed, pitch, volume, reverb and
// the pause after). S.voice_emotions: all of them by name. A project's, a video's and a scene's `emotions` can hold their own versions, {name: {…}}:
// what a row holds is changed there only, the rest follows the Catalog's.
// [field, its name, lowest, highest, step, how a value is said, what it does]
const DLV_SOUND = [["speed", "Speed", 0.5, 2, 0.01, (v) => `${v}×`, "How fast it is spoken"], ["pitch", "Pitch", -6, 6, 0.5, (v) => `${v > 0 ? "+" : ""}${v}`, "Higher or lower, in half notes"],
  ["volume", "Volume", -12, 12, 0.5, (v) => `${v > 0 ? "+" : ""}${v} dB`, "Louder or quieter"], ["reverb", "Echo", 0, 1, 0.05, (v) => `${Math.round(v * 100)}%`, "Like a big room"],
  ["pause", "Pause after", 0, 3, 0.05, (v) => `${v} s`, "The silence after a line"]];
const DLV_PLAIN = { speed: 1, pitch: 0, volume: 0, reverb: 0, pause: 0.25 };
const dlvSort = (t) => Object.entries(t).map(([name, v]) => ({ ...DLV_PLAIN, description: "", ...v, name }));
// What applies here: the Catalog's, with these owners' own values over them (a project, its video, then a scene).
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
const dlvWords = (x) => x.description || (x.name === "neutral" ? "No feeling added: the voice speaks as it does." : "No description yet.");
const dlvTakesWords = () => (S.local_models || []).some((m) => m.role === "voice" && m.acting?.directions);
const dlvPlay = (name) => `<button type="button" class="au-play dl-play" data-name="${esc(name)}" data-tip="Hear a line said this way" aria-label="Hear a line said this way">▶</button>`;
function dlvCard(x, { acts = "", mark = "", pick = false, on = false } = {}) {
  return `<div class="dl-card ${on ? "on" : ""}" data-dlv="${esc(x.name)}" ${pick ? `tabindex="0" role="button" aria-pressed="${on}"` : ""}><div class="dl-top">${dlvPlay(x.name)}<b class="dl-name">${esc(x.name)}</b>${acts ? `<span class="dl-acts">${acts}</span>` : ""}</div>
    <p class="dl-words">${esc(dlvWords(x))}</p><div class="dl-foot"><span class="muted dl-sound">${esc(dlvSays(x))}</span>${mark ? `<span class="badge">${esc(mark)}</span>` : ""}</div></div>`;
}
// Plays a sample made on this Mac by the voice model. values: what a window holds now, saved or not. where: {project} or {video}.
const DLV_HEARD = {};
async function dlvHear(btn, name, values = {}, where = {}, text = "") {
  const key = JSON.stringify([name, values, where, text, S.voice_emotions?.[name]]), id = "dl:" + key, group = $$(".dl-play", btn.closest("dialog") || $("#main"));
  if (!DLV_HEARD[key]) {
    btn.disabled = true; btn.textContent = "…";
    const d = await askStudio("deliveries/sample", { name, values, ...where, ...(text ? { text } : {}) }).catch(() => null);   // what went wrong is shown by askStudio
    btn.disabled = false; btn.textContent = "▶";
    if (!d?.audio) return;
    DLV_HEARD[key] = d.audio;
    if (!btn.isConnected) return;
  }
  playToggle(id, DLV_HEARD[key], { btn, group, tag: "pick" });
}

// ---- Its settings as fields: how it is said, and its sound. Used by its window, the play area (catalog/deliveries-page.js) and a scene's
// Voice studio (editors/scene-delivery.js).
const dlvFields = (v, { rows = 4 } = {}) => `<div class="dl-l">How it is said ${help("The feeling first, then pitch, pace and loudness in concrete words, such as low, slow, soft. Two or three short sentences work best. Voice models that take written directions follow this. Leave out the speaker's age and gender: the voice card says those. It is used for any line, so don't name particular words.")}</div>
      <textarea class="dl-about" rows="${rows}" maxlength="300" aria-label="How it is said" placeholder="Uneasy, as if sharing a secret. Low, hushed voice, slow pace, soft volume, with short pauses between phrases.">${esc(v.description || "")}</textarea>
      <div class="dl-l">Sound ${help("For the other voice models, the studio changes the voice itself. The pause is used for all of them.")}</div>
      ${DLV_SOUND.map(([k, l, lo, hi, st, say, what]) => `<label class="dl-row"><span data-tip="${esc(what)}">${l}</span><input type="range" data-dl="${k}" min="${lo}" max="${hi}" step="${st}" value="${v[k] ?? DLV_PLAIN[k]}" aria-label="${l}"><output>${say(Number(v[k] ?? DLV_PLAIN[k]))}</output></label>`).join("")}`;
const dlvRead = (root) => ({ description: $(".dl-about", root).value.trim(), ...Object.fromEntries($$("[data-dl]", root).map((f) => [f.dataset.dl, Number(f.value)])) });
/** What of these values differs from under: {} when nothing does. */
const dlvDiffers = (now, under) => Object.fromEntries(Object.entries(now).filter(([k, v]) => k === "description" ? v !== (under.description || "") : Math.abs(v - (under[k] ?? DLV_PLAIN[k])) > 0.0001));
/** The numbers follow the sliders; changed(): called as something moves or is typed. */
function dlvWire(root, changed = () => {}) {
  $$("[data-dl]", root).forEach((f) => f.addEventListener("input", () => { f.nextElementSibling.textContent = DLV_SOUND.find(([k]) => k === f.dataset.dl)[5](Number(f.value)); changed(); }));
  $(".dl-about", root).addEventListener("input", changed);
}

// ---- Picking one, as cards, straight from the Catalog (2026-12-29, owner: "for all template block cards we directly chose from the
// catalog"). owners: [project, video, scene], as many as there are: one that has a version of its own of a delivery (set by an agent or an import, or from the emotion
// table before) is marked, with ↺ back to the Catalog's. → its name, or null
const dlvKind = (o) => o.clips ? "video" : String(o.id).startsWith("c-") ? "scene" : "project";
const dlvOwnOf = (owners, name) => owners.filter((o) => Object.keys(o?.emotions?.[name] || {}).length).at(-1);
function pickDelivery({ title = "How is it said?", owners = [], cur = "", over = false } = {}) {
  const reel = owners.find((o) => o.clips), where = reel ? { video: reel.id } : owners[0] ? { project: owners[0].id } : {}, scene = owners.find((o) => dlvKind(o) === "scene");
  const mark = (x) => { const o = dlvOwnOf(owners, x.name); return o ? `This ${dlvKind(o)}'s version` : ""; };
  const acts = (x) => dlvOwnOf(owners, x.name) && S.voice_emotions?.[x.name] ? `<button type="button" class="ghost small icon-only dl-back" data-tip="Take this version away, and use the one it came from" aria-label="Take this version away">↺</button>` : "";
  return pickDialog({ title, over, items: dlvSort(emotionsOf(...owners)), text: (x) => [x.name, x.description, ...(x.tags || [])].join(" "), key: "dlv",
    draw: (xs) => `<div class="dl-grid">${xs.map((x) => dlvCard(x, { pick: true, on: x.name === (cur || "neutral"), mark: mark(x), acts: acts(x) })).join("")}</div>`,
    body: (list) => `<div class="row" style="gap:8px;margin-top:6px"><input data-pk-q type="search" placeholder="Search…" style="flex:1">${fromCatalog("deliveries")}</div><div style="margin-top:8px" data-pk-list>${list}</div>`,
    foot: `<div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`,
    onDone: () => listenStop("pick"),
    pick: (name, e, ctx) => {
      const b = e.target.closest(".dl-play"), back = e.target.closest(".dl-back");
      if (b) return dlvHear(b, name, scene?.emotions?.[name] || {}, where);
      return back ? dlvBack(dlvOwnOf(owners, name), name, back, (x) => dlvCard(x, { pick: true, on: x.name === (cur || "neutral"), mark: mark(x), acts: acts(x) }), owners) : ctx.finish(name);
    } });
}
// Takes a scene's, video's or project's own version away: what applies then (its project's version, else the Catalog's) is drawn in its place.
async function dlvBack(o, name, btn, draw, owners) {
  const was = o.emotions, now = { ...was }, kind = dlvKind(o), id = kind === "project" ? { id: o.id } : {}; delete now[name]; btn.disabled = true;
  const at = kind === "project" ? "projects" : kind === "video" ? `reels/${o.id}` : `reels/${owners.find((x) => x.clips).id}/clips/${o.id}`;
  const ok = await editStep(`Took away its own “${name}” in “${short((kind === "video" ? o.title : o.name) || "a scene")}”`, at, { ...id, emotions: now }, { ...id, emotions: was }, pagePath(), false).catch(() => null);
  if (!ok || !btn.isConnected) { btn.disabled = false; return; }
  o.emotions = now;
  const card = btn.closest(".dl-card"), t = document.createElement("template");
  t.innerHTML = draw({ ...DLV_PLAIN, description: "", ...emotionsOf(...owners)[name], name }); card.replaceWith(t.content);
}
