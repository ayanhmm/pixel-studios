// ---- Under the play area of Catalog → Audio → Baseline audio (2026-12-29, owner: "this should also allow user to select and apply the
// card settings, similar to movements, etc preview where we select the image"): while a card plays you choose the sound it plays with, as
// Movements lets you choose the character, change its settings and hear them at once, and keep them: in the card when it is yours, in a new
// card of yours when it is built in. Nothing is kept until Save. The chosen sound stays for the next card you press.
const SOUND_TRY = { audio: "", values: {} };   // values: a card's id → its settings as changed here, not saved
const soundOwn = (b) => Object.fromEntries((b.settings || []).map((s) => [s.key, s.default]));
/** A card's settings as the play area plays them: its own, what was changed here, and the sound chosen here. */
const soundTry = (b) => { const v = { ...soundOwn(b), ...(SOUND_TRY.values[b.id] || {}) }; return audioOf(SOUND_TRY.audio) ? { ...v, track: SOUND_TRY.audio } : v; };
function soundPlayPanel(box, stage, b) {
  const own = soundOwn(b), rest = { ...b, settings: (b.settings || []).filter((s) => s.key !== "track") }, mine = !b.builtin;
  const again = () => { tplPreview(stage, soloSlots(b), { sound: soundTry(b) }, true); changed(); };
  const changed = () => { const v = soundTry(b), save = $(".spa-save", box); if (save) save.disabled = Object.keys(own).every((k) => String(own[k]) === String(v[k])); };
  const draw = () => {
    const v = soundTry(b), a = audioOf(v.track), fit = a ? [] : tracksFor(b);
    box.innerHTML = `<div class="spa-sound"><span class="muted">Sound</span><div class="spa-row"><b class="spa-name">${a ? esc(a.name) : "None chosen"}</b><button type="button" class="ghost small spa-pick">${a ? "Change" : "Choose a sound"}</button></div>
        ${fit.length ? `<div class="muted spa-fit">Fits this mood:</div>${fit.map((x) => `<button type="button" class="ghost small spa-use" data-aud="${esc(x.id)}">▶ ${esc(short(x.name, 34))}</button>`).join("")}` : ""}
        ${SOUND_TRY.audio && SOUND_TRY.audio !== own.track ? `<button type="button" class="ghost small spa-own">${own.track ? "Back to the card's own sound" : "No sound"}</button>` : ""}</div>
      ${blockSettingsFields(rest, v, "data-spa")}
      <div class="muted spa-say">Quieter while the voice speaks is heard in the finished video, not here.</div>
      ${mine ? "" : `<label class="spa-new">Its name <input class="spa-nm" maxlength="60" value="${esc(b.name)} (mine)"></label>`}
      <button type="button" class="spa-save">${mine ? "Save to this card" : "Save as my own card"}</button>`;
    changed();
  };
  const hear = (id) => { SOUND_TRY.audio = id; draw(); again(); };
  box.oninput = (e) => {
    if (!e.target.matches("[data-spa]")) return;
    const sv = $(".bs-v", e.target.parentElement); if (sv) sv.textContent = e.target.value + (sv.textContent.match(/\s.*$/)?.[0] || "");
    SOUND_TRY.values[b.id] = readBlockFields(box, rest, "spa"); again();
  };
  box.onclick = async (e) => {
    const t = e.target.closest("button"); if (!t) return;
    if (t.matches(".spa-pick")) { const id = await pickAudio({ title: `A sound for “${b.name}”` }); if (id && box.isConnected) hear(id); }
    if (t.matches(".spa-use")) hear(t.dataset.aud);
    if (t.matches(".spa-own")) hear("");
    if (!t.matches(".spa-save")) return;
    const name = mine ? b.name : $(".spa-nm", box).value.trim(); if (!name) { toast("Give the card a name."); return $(".spa-nm", box).focus(); }
    t.disabled = true;
    const d = await call("POST", "templates/blocks", { ...(mine ? { id: b.id } : { from: b.id }), name, note: b.note || "", values: soundTry(b) }).catch(() => null);
    if (!d) { t.disabled = false; return; }
    delete SOUND_TRY.values[b.id]; SOUND_TRY.audio = "";
    toast(mine ? `“${name}” has these settings now` : `“${name}” is one of your cards now, first in the list`);
    TP_PLAYING = `blk:${d.id || b.id}`;   // the saved card goes on playing
    await refresh(true); if (onCatalog() && catalogNow() === "sound") renderPage();
  };
  draw();
}
