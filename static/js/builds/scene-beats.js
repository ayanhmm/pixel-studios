// ---- (2027-01-02, the owner: warn when a scene drags on after its last words, and trim it in one click) A scene's beats: when
// things happen in it as it is drawn, which only the page knows (an action "on word 4", a camera move that starts at a way in).
// They go to the studio with the sound effects' times (sendSfxTimes, sound-effects.js), and it keeps them signed with the scene as
// it was, so they stop counting once the scene changes (videos/SceneBeats.java). The studio works out the Dragging scene alert
// from them (videos/DraggingScenes.java); its Trim, and Trim all in the Alerts window, are here, each with ↶.
/** {length, last, hold, text_at, text_words} of a drawn scene (sceneDoc); times: its sounds [{at}]. */
function sceneBeatsOf(doc, times = []) {
  const hold = Math.max(0, Number(doc.hold) || 0), skip = new Set(["start", "end", "text"]), at = [Number(doc.camEnd) || 0];
  for (const [k, v] of Object.entries(doc.events || {})) if (!skip.has(k) && !/^(word|exit|mark):?/.test(k) && Number.isFinite(v)) at.push(v);   // its words are the studio's to count; a way out is its ending
  for (const x of times) if (Number.isFinite(x.at)) at.push(x.at);
  const n = (v, most) => Math.max(0, Math.min(most, Math.round((Number(v) || 0) * 1000) / 1000));
  return { length: n(doc.duration, 600), last: n(Math.max(0, ...at.filter((t) => t < hold - 0.01)), 600), hold: n(hold, 600), text_at: n(doc.textShown, 600), text_words: n(doc.textWords, 400) };
}
// What the studio was last sent, per scene: a scene as it stands, without what the studio keeps about it (so one that wasn't
// measured isn't drawn again at every look).
const BEATS_SENT = {};
const beatsKey = (c) => JSON.stringify(c, (k, v) => ["beats", "beats_fresh", "sfx_times", "voice_times", "camera_note", "status", "waiting_since"].includes(k) ? undefined : v);
/** Before the alerts are read: the scenes with words that the studio hasn't measured as they are now are drawn and sent. */
async function sendSceneBeats(r) {
  const due = (r.clips || []).filter((c) => !c.edit?.skip && (c.voice?.duration > 0) && c.beats_fresh !== true && BEATS_SENT[c.id] !== beatsKey(c));
  if (!due.length) return;
  due.forEach((c) => { BEATS_SENT[c.id] = beatsKey(c); });
  await sendSfxTimes(r).catch(() => {});
}
/** The Dragging scene alert's Trim: these scenes end sooner (those that still drag), with ↶ putting their lengths back. */
async function trimSceneEnds(r, ids) {
  const label = ids.length === 1 ? `Trimmed the end of ${clipLabel(r.clips.find((c) => c.id === ids[0]) || {}, r.clips.findIndex((c) => c.id === ids[0]))}` : `Trimmed the ends of ${ids.length} scenes`;
  let done = [];
  const run = async () => {
    const got = await call("POST", `reels/${r.id}/trim-ends`, { scenes: ids });
    done = got.trimmed || [];
    if (!done.length) throw new Error(got.skipped?.[0]?.reason || "nothing to trim now");
    return got;
  };
  const back = () => call("POST", `reels/${r.id}/scene-lengths`, { scenes: done.map((x) => ({ id: x.id, length: x.was, auto: !!x.auto })) });
  try {
    const got = await act(label, run, back);
    const s = got.trimmed.map((x) => x.from - x.to).reduce((a, b) => a + b, 0);
    toast(`${label}: ${Math.round(s * 10) / 10} s shorter. ↶ puts ${done.length === 1 ? "it" : "them"} back.${got.skipped?.length ? ` ${got.skipped.length} left as ${got.skipped.length === 1 ? "it was" : "they were"}: ${got.skipped[0].reason}.` : ""}`);
    Object.keys(WARN_CACHE).forEach((k) => delete WARN_CACHE[k]);
  } catch (e) { toast(`Not trimmed: ${e.message || e}`); }
}
/** The button an alert's row carries for its fix (catalog/item-alerts.js), or "". */
const alertFixButton = (fix) => fix?.id === "trim-end" && fix.clips?.length ? `<button type="button" class="ghost small al-fix" data-clips="${esc(fix.clips.join(","))}" data-tip="End the scene sooner, keeping every word, movement, sound and its ending (↶ puts it back)">Trim to ${esc(warnShow(fix.to))} s</button>` : "";
