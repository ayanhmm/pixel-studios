// ---- Audio bridge: Library → Audio → Edit → Beats, for music only. Find the song's beats once (they're kept with the
// sound in the add-on's own data), then check and change them in the beat tool. Nothing here changes a video.
const AB_TAB_HELP = "The Audio bridge finds where the beats of this song are, so a video's scenes can be cut to them (in the Clips editor: the Video music card under the video). It listens once and keeps the beats with this song. Changing them here never changes a video by itself.";
function abEditTabs(kind, x) {
  if (kind !== "audio" || (x.kind || "music") !== "music") return [];
  let tool = null, gone = false;
  return [{ key: "beats", icon: "music", label: "Beats", wide: true, close: () => { gone = true; tool?.flush(); tool?.stop(); }, open: async (host) => {
    host.innerHTML = `<div class="ab-tab"><div class="row ab-top"><span class="ab-line"></span>${help(AB_TAB_HELP)}</div><div class="ab-host"></div></div>`;
    const line = host.querySelector(".ab-line"), place = host.querySelector(".ab-host");
    const say = (html) => { line.innerHTML = html; };
    let saved = null;
    const summary = (k) => `<b>${esc(k.say || "Check these by ear")}</b> <span class="muted">· ${k.tempo ? `about ${Math.round(k.tempo)} beats a minute · ` : ""}${k.bar || 4} beats in a bar</span>`;
    const toolFor = (k) => {
      tool?.stop();
      tool = abBeatTool(place, { audio: x, beats: k, bar: k?.bar || 4, findAgain: (bar) => find(bar, true),
        changed: (now) => { const was = saved; saved = { ...now }; abKeep(x, now, was).catch(() => toast("Couldn't keep the beats")); } });
    };
    // Finding them: progress and Cancel in the line at the top; the beats, null (no steady beat) or nothing when cancelled.
    async function find(bar, again, resume = false) {
      say(`<span>Listening for the beat…</span> <progress class="ab-progress" max="1" value="0" aria-label="How far it has listened"></progress> <button type="button" class="ghost small ab-cancel">Cancel</button>`);
      line.querySelector(".ab-cancel").onclick = () => abCancel();
      try {
        const got = await abFind(x.id, bar, (p) => { const pr = line.querySelector(".ab-progress"); if (pr) pr.value = p; }, resume);
        if (gone) return null;
        if (got === "cancelled") { say(saved ? summary(saved) : `<span class="muted">Stopped. Nothing was changed.</span>`); if (!again) start(); return null; }
        if (!got) {
          say(`<b>No steady beat found</b> <span class="muted">· you can still tap along while it plays to set the beats yourself</span>`);
          if (!again) toolFor(null);
          return null;
        }
        saved = got; say(summary(got));
        if (!again) toolFor(got);
        return got;
      } catch (e) {
        say(`<span class="warn">${esc(e?.message || "Couldn't find the beats")}</span>`);
        if (!again) start();
        return null;
      }
    }
    // No beats yet: what to press.
    function start() {
      const long = Number(x.duration) > 600;
      place.innerHTML = `<div class="ab-start"><p>${long ? "Songs up to 10 minutes long can have their beats found." : "No beats yet."}</p>
        <div class="row"><label>Beats in a bar <select class="ab-first-bar">${AB_BARS.map((b) => `<option ${b === 4 ? "selected" : ""}>${b}</option>`).join("")}</select></label>
        <button type="button" class="small ab-find" ${long ? "disabled" : ""} data-tip="Listen to the song and find its beats">Find beats</button></div></div>`;
      place.querySelector(".ab-find").onclick = () => { const bar = Number(place.querySelector(".ab-first-bar").value) || 4; place.innerHTML = ""; find(bar, false); };
    }
    try {
      saved = await abBeats(x.id);
      if (gone) return;
      const job = await abJob().catch(() => ({}));
      if (job.state === "working" && job.audio === x.id) { find(4, false, true); return; }
      if (saved) { say(summary(saved)); toolFor(saved); } else { say(""); start(); }
    } catch (e) {
      say(`<span class="warn">${esc(e?.message || "Couldn't read the beats")}</span>`);
    }
  } }];
}
// ---- Workshop → Music studio → Audio bridge (2026-12-31, owner): its two ways. The first is the Beats tab above for any song of the
// Library; the second goes to the video's own Video music card, where its scenes are, so there is one board and not two.
function abDesk(start = "") {
  const songs = (S.audio || []).filter((a) => !a.hidden && (a.kind || "music") === "music").sort((a, b) => a.name.localeCompare(b.name));
  const group = (label, xs) => xs.length ? `<optgroup label="${label}">${xs.map((a) => `<option value="${esc(a.id)}">${esc(short(a.name, 70))} · ${secs(a.duration)} s</option>`).join("")}</optgroup>` : "";
  let tab = null, turn = 0;
  modal(`<div class="ab-desk"><h2>Find the beats ${help("Choose a song from Library → Audio and find where its beats are. Check them by ear, and put right any that are off. They are kept with the song, so every video can use them, and changing them here never changes a video by itself.")}</h2>
    ${songs.length ? `<label class="ab-song">Song <select class="ab-pick"><option value="">Choose a song</option>${group("Beats found", songs.filter((a) => abHasBeats(a.id)))}${group("Not listened to yet", songs.filter((a) => !abHasBeats(a.id)))}</select></label><div class="ab-place"></div>`
      : `<div class="empty">No music yet. Make some in <b>Music beds</b>, or add a song in <a href="/library/audios">Library → Audio</a>.</div>`}</div>`, () => true, { cls: "wide xwide", nodirty: true, onClose: () => tab?.close() });
  const pick = $("#modal-body .ab-pick"), place = $("#modal-body .ab-place"); if (!pick) return;
  const show = async () => {
    tab?.close(); tab = null; place.innerHTML = "";
    const x = songs.find((a) => a.id === pick.value), mine = ++turn; if (!x) return;
    const host = place.appendChild(document.createElement("div"));   // its own place: a slow answer for the song before draws nowhere
    tab = abEditTabs("audio", x)[0]; await tab.open(host);
    if (mine !== turn) host.remove();
  };
  pick.onchange = show;
  if (start) { pick.value = start; show(); }
}
function abCutDesk() {
  const cuttable = (r) => r.stage !== "script" && r.clips?.length, projects = S.projects.filter((p) => reelsOf(p.id).some(cuttable));
  modal(`<div class="ab-desk"><h2>Cut a video to a song ${help("Opens the video at its Video music card, on the part Change scenes on the beat. There you choose the song, how often the scenes change, and play it before you press Apply. Opening it changes nothing.")}</h2>
    ${projects.length ? `<div class="row ab-which"><label>Project <select class="ab-proj">${projects.map((p) => `<option value="${esc(p.id)}">${esc(p.name)}</option>`).join("")}</select></label>
      <label>Video <select class="ab-vid"></select></label><button type="button" class="ab-go">Open its music</button></div>`
      : `<div class="empty">No video with scenes yet. Make one in a project and switch it to <b>Produce</b>.</div>`}</div>`, () => true, { cls: "wide", nodirty: true });
  const proj = $("#modal-body .ab-proj"), vid = $("#modal-body .ab-vid"); if (!proj) return;
  const list = () => { vid.innerHTML = reelsOf(proj.value).filter(cuttable).map((r) => `<option value="${esc(r.id)}">${esc(short(r.title || "Untitled", 60))}${r.audio_bridge ? " · on a beat" : ""}</option>`).join(""); };
  proj.onchange = list; list();
  $("#modal-body .ab-go").onclick = async () => {
    const pid = proj.value, rid = vid.value;
    await closeModal();
    go(pid, rid);
    for (let i = 0; i < 80 && !$("#re-music"); i++) await new Promise((r) => setTimeout(r, 100));   // the video may still be loading
    const card = $("#re-music"), part = $("#re-strip-audio-bridge"); if (!card || view.reelId !== rid) return;
    card.open = true; if (part) part.open = true;
    (part || card).scrollIntoView({ block: "start" });
  };
}
