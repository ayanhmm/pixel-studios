// 3D scenes: the desk's sounds (2026-12-28). Each step, each thing's step and each effect has a Sound: its movement's own (for "Do a movement", a walk,
// a wave and a nod: the sounds its character's picture has under Movements), one of Catalog → Audio, or none. Sounds that suit it are offered first,
// never chosen for you. The switch by ▶ turns a scene's sounds on (a new scene has them on; one made before they existed keeps quiet until you do),
// and ▶ plays them with the scene. Timing is the 3D player's (st3Sounds), so the desk, the previews and the video hear the same. Names start with sc3.
/** The Sound box of a step (kind: what it does, or an effect's kind). own: it has a movement's own sound to keep. */
function sc3SoundPick(holder, kind, own) {
  const now = holder.sound, hints = st3SoundHints(kind), chosen = now && now !== "none" ? mediaOf("audio", now.audio) : null;
  const list = [...(own ? [["", "Its movement's sound"]] : []), ["none", own ? "No sound" : "None"], ...(chosen && !hints.includes(chosen) ? [[chosen.id, chosen.name]] : []), ...hints.map((a) => [a.id, `${a.name} (suggested)`]), ["pick", "Choose from Catalog → Audio…"]];
  const value = now === "none" ? "none" : chosen ? chosen.id : own ? "" : "none";
  return `<label class="s3-f" data-tip="${esc(own ? "Left as it is: the sounds this movement has under Movements. Or play one of your sounds instead, or none." : ST3_LOOPED[kind] || ST3_EFFECTS[kind] ? "One sound that goes round for as long as this lasts, softly at both ends." : "Played once, as it starts.")}">Sound <select class="s3-sound">${optionList(list, value)}</select></label>`;
}
/** Wires a row's Sound box: holder gets {sound}, then done(). */
function sc3SoundWire(row, holder, done) {
  const el = $(".s3-sound", row); if (!el) return;
  el.onchange = async () => {
    if (el.value === "pick") { const id = await pickAudio({ title: "Choose a sound" }); if (id) holder.sound = { audio: id }; done(); return; }   // (the picker answers with the id)
    if (el.value === "") delete holder.sound; else if (el.value === "none") holder.sound = "none"; else holder.sound = { audio: el.value };
    done();
  };
}
/** The switch by ▶: whether this scene's steps and effects make their sounds. */
const sc3SoundSwitch = (D) => `<label class="check s3-f" data-tip="The sounds of its steps and effects, in the preview and in the video. A scene made before 3D scenes had sounds keeps quiet until this is on."><input type="checkbox" role="switch" class="s3-sounds" ${D.scene.sounds ? "checked" : ""}> Sounds</label>`;
function sc3SoundSwitchWire(D, root) {
  const el = $(".s3-sounds", root); if (!el) return;
  el.onchange = () => { if (el.checked) D.scene.sounds = true; else delete D.scene.sounds; MODAL.dirty = true; D.keep(); if (D.playing) D.redo?.(); };
}
/** The scene's sounds with its voice: what ▶ plays. speaker: the voice's ({start(voices, t), stop()}). */
function sc3WithSounds(D, speaker) {
  let stop = () => {};
  const halt = () => { stop(); stop = () => {}; };
  const me = { start(voices, t) { speaker.start(voices, t); halt(); stop = sfxPlay(st3Sounds(D.scene, { said: D.said || [], marks: D.marks, D: D.length ? D.length() : ST3_MAX.secs }), t); }, stop() { speaker.stop(); halt(); } };
  D.redo = () => { me.start(D.voice?.voices || [], D.t); };
  return me;
}
