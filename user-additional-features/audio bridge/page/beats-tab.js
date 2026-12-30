// ---- Audio bridge: Library → Audio → Edit → Beats, for music only. Find the song's beats once (they're kept with the
// sound in the add-on's own data), then check and change them in the beat tool. Nothing here changes a video.
const AB_TAB_HELP = "The Audio bridge finds where the beats of this song are, so a video's scenes can be cut to them (in the Clips editor, under the timeline). It listens once and keeps the beats with this song. Changing them here never changes a video by itself.";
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
