// ---- Audio bridge: the chosen scene (its length, its voice, a beat shorter or longer), and what needs a look: one line for each
// kind of problem, with the button that puts it right, never one line for each scene.
function absChosen(P) {
  const box = P.host.querySelector(".abs-chosen"), i = P.D.sel, x = P.scenes[i];
  if (!x) { box.innerHTML = `<span class="muted">Click a scene in the picture to change its length, or drag the end of a scene to another beat.</span>`; return; }
  const len = absNow(P)[i], short = x.least > len + 1 / 30, held = absHeld(P, i);
  box.innerHTML = `<div class="abs-chosen-t"><b>Scene ${i + 1}</b> <span class="muted">${absName(x.name)}</span> · lasts ${absSecs(len)}${x.voice ? ` · <span class="${short ? "warn" : ""}">its voice needs ${absSecs(x.least)}</span>` : ""}${x.fixed ? ` · <span class="muted">${esc(x.why)}, so its length stays</span>` : ""}</div>
    <span class="grow"></span>${x.fixed ? "" : `<button type="button" class="ghost small" data-abs="less" ${held ? "disabled" : ""}>◀ A beat shorter</button><button type="button" class="ghost small" data-abs="more" ${held ? "disabled" : ""}>A beat longer ▶</button>${help("Moves the end of this scene to the beat before or after. The scenes after it move along. It is saved at once, and Undo takes it back.")}
    <label class="check"><input type="checkbox" role="switch" data-abs-keep ${P.D.keep.has(x.id) ? "checked" : ""}> Leave this scene alone</label>${help("On: this scene keeps its length when you pick how often the scenes change. Use it for a scene that is already right.")}`}
    <button type="button" class="ghost small" data-abs="open" data-tip="Open this scene in the editor below">Open scene</button>`;
  const step = (dir) => { absStop(); absStep(P, i, dir); absDone(P, dir > 0 ? "Made a scene a beat longer" : "Made a scene a beat shorter"); };
  Object.assign(P.press, { less: () => step(-1), more: () => step(1), open: () => { absStop(); $(`#main .rb-card[data-pick="${CSS.escape(x.id)}"]`)?.click(); } });
  const keep = box.querySelector("[data-abs-keep]");
  if (keep) keep.onchange = () => { P.D.keep[keep.checked ? "add" : "delete"](x.id); if (P.D.pace) absLook(P, P.D.pace); else P.say(); };
}
const absSongWas = (st) => (st.song?.name ? `“${esc(st.song.name)}”` : "a song that is gone");
function absProblems(P) {
  const box = P.host.querySelector(".abs-problems"), notes = [], st = P.st, looking = !!P.preview;
  const line = (cls, text, act, label) => notes.push(`<div class="abs-note ${cls}"><span>${text}</span>${act ? `<button type="button" class="small" data-abs="${act}">${label}</button>` : ""}</div>`);
  if (st.audio_bridge && !P.saved) line("", `The scenes still follow ${absSongWas(st)}. Apply makes them follow this song instead.`);
  if (P.moved) line(looking ? "" : "warn", "The music starts or stops at another place now, so the scenes are off its beat.", looking ? "" : "fit-beats", "See the new cuts");
  if (!looking && !P.saved) line("", "The scenes don't follow this song yet.", "fit-beats", "See the new cuts");
  if (P.saved && !looking && !P.moved) {
    const cut = P.scenes.filter((x, i) => x.least > P.lengths[i] + 1 / 30).length, off = P.scenes.filter((x) => x.off_beat).length, again = P.scenes.filter((x) => x.make_again), all = again.length === P.scenes.length;
    if (st.changed) line("warn", "You changed this song's beats since the scenes were cut.", "fit-beats", "See the new cuts");
    if (cut) line("warn", `${absMany(cut, "scene is", "scenes are")} too short for ${cut === 1 ? "its voice" : "their voices"}, so the end of the voice would be missing.`, "fit-beats", "Make room for the voices");
    else if (off && !st.changed) line("", `${absMany(off, "scene ends", "scenes end")} between two beats.`, "fit-beats", "Move to the nearest beat");
    if (again.length) {
      const site = siteOf(reelProject(absReel(P.rid))?.site), here = again.filter((x) => { const c = P.clips.get(x.id); return c && clipMaker(c, site).here; }).length;
      line("", `${all ? "The scenes were" : absMany(again.length, "scene was", "scenes were")} made at another length, so the video doesn't follow the song yet.${here ? "" : " Make them again where they were made."}`, here && !cut ? "make" : "", "Make them again");
    }
  }
  if (P.partEnd < absTotal(absNow(P)) - 0.2) line("", `The song stops ${absSecs(absTotal(absNow(P)) - P.partEnd)} before the video ends, and the scenes after that keep their own lengths.`);
  box.innerHTML = notes.join("");
  Object.assign(P.press, { "fit-beats": () => absLook(P, P.st.audio_bridge?.snap === "strong" ? "strong" : "near"), make: () => absMakeAgain(P) });
}
// Makes the scenes whose length changed, after asking: the studio's own "make every scene that needs it" (their voices stay).
async function absMakeAgain(P) {
  const n = P.scenes.filter((x) => x.make_again).length, due = (absReel(P.rid)?.gen_due || []).length;
  const a = await askLimit({ title: `Make ${absMany(n, "scene")} again?`, text: `This Mac makes each scene at its new length, one after another. It can take a while, and you can keep working meanwhile. Their voices stay as they are.${due ? ` ${absMany(due, "picture")} the scenes still need would be generated first.` : ""}`, choices: [{ value: "no", label: "Not now" }, { value: "yes", label: "Make them again", primary: true }] });
  if (a === "yes") makeAllScenes(P.rid, { voices: false });
}
