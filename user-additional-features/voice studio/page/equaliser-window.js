// ------------------------------------------------------------ 🎚 The Equaliser window (redesigned 2026-12-25, owner)
// Top to bottom, the way it is used: the sound to work on with its play button (Original or Equalised), the ready-made ones as
// pictures of their curves, the curve itself (equaliser-curve.js), and the two things to keep: the new sound, or the settings.
async function equaliserDialog(opts = {}) {
  const cat = await eqLoad(true);
  if (!cat) { toast("The equaliser can't be reached: is the voice studio add-on running?"); return; }
  const auds = [...(S.audio || [])].sort((a, b) => a.name.localeCompare(b.name)), newest = [...auds].sort((a, b) => String(b.created || "").localeCompare(String(a.created || "")))[0];
  const groups = [["Voices", (a) => a.kind === "voice"], ["Sound effects", (a) => a.kind === "effect"], ["Music and others", (a) => a.kind !== "voice" && a.kind !== "effect"]];
  let cur = typeof opts.start === "string" ? opts.start : opts.start ? "custom" : "voice_clarity", from = cur === "custom" ? "" : cur, bypass = false;
  const picked = opts.audio || newest?.id || "";
  modal(`<h2>Equaliser ${help("Every sound is a mix of low and high parts. Turn a part down or up with − and ＋, or drag a point of the curve: left and right for which part, up and down for how much. A cut takes out everything beyond it; a notch takes out one narrow tone, such as mains hum at 50 Hz. The wheel over a bell or notch makes it wider or narrower. The sound you start from is never changed.")}</h2>
    <div class="sd-card eq-top" data-nodirty><div class="eq-pickrow"><label class="eq-pickl">Sound <select class="eq-aud">${auds.length ? "" : `<option value="">No sounds in Library → Audios yet</option>`}${groups.map(([l, keep]) => { const xs = auds.filter(keep); return xs.length ? `<optgroup label="${l}">${xs.map((a) => `<option value="${esc(a.id)}" ${a.id === picked ? "selected" : ""}>${esc(short(a.name, 60))}</option>`).join("")}</optgroup>` : ""; }).join("")}</select></label>
        <div class="seg eq-ab" role="group" aria-label="What you hear"><button type="button" class="seg-b" data-by="1" aria-pressed="false">Original</button><button type="button" class="seg-b on" data-by="0" aria-pressed="true">Equalised</button></div></div>
      ${sdPlayerHtml()}</div>
    <h3 class="sd-h">Start from a ready-made one</h3>
    <div class="eq-chips" data-nodirty></div><div class="muted eq-about" role="status"></div>
    <div class="sd-card eq-host"></div>
    <div class="sd-keep"><div class="sd-card"><h3 class="sd-h">Save the new sound</h3><div class="sd-line"><input class="eq-name" maxlength="80" aria-label="The new sound's name" placeholder="Its name"></div><div class="eq-tags">${tagEditor("tags", "", { own: ["equalised"], label: "Tags" })}</div>
        <button type="button" class="eq-keep-audio" data-save data-tip="The whole sound through this equaliser, as a new one in the library's Audios. The one you started from stays">💾 Save to library</button></div>
      <div class="sd-card eq-mine"></div></div>`, () => true, { cls: "wide xwide" });
  const root = $("#modal-body"), q = (s) => root.querySelector(s), named = suggestName(q(".eq-name")); sdEnter(root); wireTagEditors(root);
  const play = sdPlayer(root, () => { live(); }), au = play.au;
  const ed = eqEditor(q(".eq-host"), cur === "custom" ? opts.start : eqOf(cur), () => { cur = "custom"; MODAL.dirty = true; chips(); if (!au.paused) live(); });
  const live = () => ed.listen(au, eqLive(au, ed.st, bypass));
  const mine = () => { const e = eqOf(from); return e && !e.built_in ? e : null; };
  const chips = () => {   // which card is picked, and the words that follow from it
    $$(".eq-chip", root).forEach((b) => { const on = b.dataset.e === cur; b.classList.toggle("on", on); b.classList.toggle("was", cur === "custom" && b.dataset.e === from); b.setAttribute("aria-pressed", String(on)); });
    q(".eq-about").textContent = cur !== "custom" ? eqOf(cur)?.about || "One of yours." : eqOf(from) ? `Your own settings, started from ${eqOf(from).name}. Press it again to go back to it.` : "Your own settings.";
    const aud = audioOf(q(".eq-aud").value);
    if (aud) named(`${short(aud.name, 60)} (${cur === "custom" ? "equalised" : eqName(cur).toLowerCase()})`);
    q(".eq-keep-audio").disabled = !aud;
  };
  const cards = () => {   // the ready-made cards and what can be kept: drawn when the list or the card picked changes
    sdRedraw(q(".eq-chips"), eqAll().map((e) => `<button type="button" class="eq-chip" data-e="${esc(e.id)}"><span class="eq-pic">${eqPicture(e)}</span><b>${esc(e.name)}</b>${e.built_in ? "" : `<span class="eq-yours">yours</span>`}</button>`).join(""));
    q(".eq-mine").innerHTML = `<h3 class="sd-h">Keep these settings</h3><div class="sd-line"><input class="eq-mname" maxlength="40" placeholder="${mine() ? esc(mine().name) : "A name, e.g. My narrator"}" aria-label="The equaliser's name"></div>
      <div class="sd-line"><button type="button" class="ghost eq-mkeep" data-tip="They join the ready-made ones here, on voice cards and in a video's Setup">Keep as mine</button>${mine() ? `<button type="button" class="ghost eq-mupd">Update “${esc(short(mine().name, 24))}”</button><button type="button" class="ghost danger eq-mdel">Delete it</button>` : ""}</div>`;
    chips();
  };
  const load = () => { const a = audioOf(q(".eq-aud").value); tagsOwn(q(".eq-tags"), ["equalised", { voice: "voice", effect: "sfx" }[a?.kind] || "music"]); a ? play.load(audUrl(a), a.duration) : play.clear("Pick a sound to hear it"); chips(); };
  q(".eq-chips").onclick = (e) => { const b = e.target.closest(".eq-chip"); if (!b) return; cur = from = b.dataset.e; ed.set(eqOf(cur)); MODAL.dirty = false; cards(); if (!au.paused) live(); };
  q(".eq-aud").onchange = load;
  q(".eq-ab").onclick = (e) => { const b = e.target.closest("[data-by]"); if (!b) return; bypass = b.dataset.by === "1"; $$("[data-by]", root).forEach((x) => { x.classList.toggle("on", x === b); x.setAttribute("aria-pressed", String(x === b)); }); if (!au.paused) live(); };
  q(".eq-mine").onclick = async (e) => {
    const t = e.target.closest("button"), m = mine(), name = q(".eq-mname").value.trim(), now = { bands: ed.st.bands, gain: ed.st.gain }; if (!t) return;
    let d = null;
    if (t.matches(".eq-mkeep")) { if (!name) { toast("Give it a name."); q(".eq-mname").focus(); return; } d = await call("POST", "voice-studio/eq/presets", { name, ...now }).catch(() => null); if (d) { toast(`“${name}” is one of your equalisers now`); cur = from = d.equaliser.id; } }
    if (t.matches(".eq-mupd") && m) { d = await call("POST", "voice-studio/eq/presets", { id: m.id, ...(name ? { name } : {}), ...now }).catch(() => null); if (d) { toast(`“${d.equaliser.name}” has these settings now`); cur = m.id; } }
    if (t.matches(".eq-mdel") && m) {
      if (!confirm(`Delete your equaliser “${m.name}”? Voices and audios already made with it stay as they are; voice cards and videos that use it play without it.`)) return;
      d = await call("DELETE", `voice-studio/eq/presets/${encodeURIComponent(m.id)}`).catch(() => null); if (d) { toast(`Deleted “${m.name}”`); cur = "custom"; from = ""; }
    }
    if (!d) return;
    if (cur !== "custom") MODAL.dirty = false;
    await eqLoad(true); if (root.isConnected) cards(); opts.changed?.();
  };
  q(".eq-keep-audio").onclick = async (e) => {
    const a = audioOf(q(".eq-aud").value), name = q(".eq-name").value.trim(), b = e.currentTarget, words = b.textContent;
    if (!a) return toast("Pick the sound to save first.");
    if (!name) { toast("Give the new sound a name."); q(".eq-name").focus(); return; }
    b.disabled = true; b.textContent = "Saving…";
    const d = await call("POST", "voice-studio/eq/save", { audio: a.id, eq: cur === "custom" ? { bands: ed.st.bands, gain: ed.st.gain } : cur, name, tags: q(".eq-tags input[type=hidden]").value.split(",").map((x) => x.trim()).filter(Boolean) }).catch(() => null);
    b.disabled = false; b.textContent = words;
    if (!d) return;
    toast(`“${name}” is in the library's Audios (“${short(a.name, 40)}” stays as it was)`);
    if (!b.isConnected) { refresh(); return; }   // another window was opened meanwhile: leave that one open
    au.pause(); MODAL.dirty = false; $("#modal").close(); opts.saved?.(d);
  };
  cards(); load();
}
