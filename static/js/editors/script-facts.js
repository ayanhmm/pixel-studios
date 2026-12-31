// ------------------------------------------------------------ The script and its scenes (2026-12-31, owner: "always in sync with each other")
// The scenes are the one source of truth: the server works the script out from them, and a script edited here changes them.
// What a script has no line for (when a scene plays, its template, voice, sounds) is shown under its heading, read from the
// scene itself: never part of the text, so it can't be out of date. r.script_scenes: the scene of each heading, "" for none yet.
const SCRIPT_HEAD = /^\s*(?:#+\s*|\*{1,2}\s*)?(?:scene|clip|shot)\s*\d+\b/i, SCRIPT_NAME = /^\s*\[(?!\s*pause\b)[^\]]+\]\s*$/i;
const scriptHeads = (text) => { const ls = text.split("\n"), re = ls.some((l) => SCRIPT_HEAD.test(l)) ? SCRIPT_HEAD : SCRIPT_NAME; return ls.flatMap((l, line) => (re.test(l) ? [{ line, text: l.trim() }] : [])); };

// Each scene as the Clips editor has it: {secs, words: what is shown under its heading}
function sceneFacts(r) {
  const out = new Map(), sounds = new Map((S.audio || []).map((a) => [a.id, a.name]));
  let at = 0;
  (r.clips || []).forEach((c) => {
    const secs = c.file ? editLength(c) : sceneSecs(c), spoken = c.narration || (c.lines || []).length, skip = c.edit?.skip;
    const sfx = [...new Set((Array.isArray(c.sfx) ? c.sfx : []).map((x) => sounds.get(typeof x === "string" ? x : x?.audio)).filter(Boolean))];
    const more = (c.voice_more || []).map((x) => x.text || x.name || "").filter(Boolean);
    out.set(c.id, { secs, words: [skip ? "left out of the video" : `${mmss(at)} to ${mmss(at + secs)} (${Math.round(secs * 10) / 10} s)`,
      tplOf(c.template_effective)?.name && `Template: ${tplOf(c.template_effective).name}`,
      spoken && sceneVoiceOf(r, c)?.name && `Voice: ${sceneVoiceOf(r, c).name}`,
      sfx.length && `Sounds: ${sfx.join(", ")}`, more.length && `Also said: ${more.map((x) => `“${short(x, 60)}”`).join(" ")}`].filter(Boolean).join(" · ") });
    if (!skip) at += secs;
  });
  return out;
}
// Which scene each heading of the text being written is: as saved where the headings are as many, else by the heading's own words.
function scriptScenes(r, text) {
  const now = scriptHeads(text), was = scriptHeads(r.script || ""), ids = r.script_scenes || [], bare = (h) => h.text.replace(/\d+/, "");
  if (now.length === was.length) return now.map((h, i) => ({ ...h, id: ids[i] || "" }));
  const left = was.map((h, i) => ({ k: bare(h), id: ids[i] || "" }));
  return now.map((h) => { const i = left.findIndex((x) => x.k === bare(h)); return { ...h, id: i < 0 ? "" : left.splice(i, 1)[0].id }; });
}
// Saving a script that leaves out a scene asks first → {go, remove}
async function askScriptScenes(r, script) {
  if (!r.clips?.length) return { go: true };
  const does = await askStudio(`reels/${r.id}/script-check`, { script });
  if (!does.removes.length) return { go: true };
  const names = does.removes.map((x) => x.name).join(", ");
  const yes = await askLimit({ title: does.removes.length === 1 ? "Remove this scene from the video?" : "Remove these scenes from the video?",
    text: `The script no longer has ${names}. Saving it takes ${does.removes.length === 1 ? "that scene" : "those scenes"} out of the video too, into Recently deleted, where it can be put back.`,
    choices: [{ value: "no", label: "Keep writing" }, { value: "yes", label: does.removes.length === 1 ? "Remove the scene" : "Remove the scenes", primary: true }] });
  return { go: yes === "yes", remove: true };
}
