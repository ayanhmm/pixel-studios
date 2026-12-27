// ------------------------------------------------------------ Text → Captions → Wording: what a scene's captions say (2026-12-27)
// (owner: "two options. One should be video narration, one should be custom … if he selects custom, then the narration one becomes empty
// by default, giving user a warning") Video narration: the captions are the words spoken in the scene, written in its Scene tab. Custom:
// words of the scene's own (caption_text). Picking Custom empties the narration when the scene is saved: the studio sets its words and its
// voice aside (server: scenes/CaptionWords.java) and gives them back when the captions follow the narration again, or on Undo.
// The draft: st.captions = {own: Custom is picked, text, empties: the narration goes when it is saved}.
const captionDraft = (c) => ({ own: !!c.caption_text, text: c.caption_text || "", empties: false });
const captionWords = (st) => (st.captions?.own && st.captions.text.trim()) || null;   // (Custom with no words yet changes nothing)
const saysSomething = (c) => !!(String(c.narration || "").trim() || (c.lines || []).length);
/** What saving the draft changes on scene c: [the change, what Undo puts back], or null. */
function captionChange(st, c) {
  const now = captionWords(st), was = c.caption_text || null;
  if (now === was) return null;
  const next = { caption_text: now }, back = { caption_text: was };
  if (now && !was && st.captions.empties && saysSomething(c)) { next.narration = null; back.narration = c.narration || null; }
  if (!now && c.narration_kept && !saysSomething(c)) back.narration = null;   // (its narration comes back with this: Undo sets it aside again)
  return [next, back];
}
/** Scene c as it will be with the draft, for the preview. */
function captionScene(st, c) {
  const change = captionChange(st, c); if (!change) return {};
  const [next, back] = change, quiet = { narration: "", lines: null, voice: null };
  return { caption_text: next.caption_text, ...("narration" in next ? quiet : {}), ...(!next.caption_text && "narration" in back ? { ...quiet, ...c.narration_kept } : {}) };
}
function captionWordingPane({ st, ro, scene }) {
  const [r, c] = scene(), d = st.captions, said = String(c.narration || c.narration_kept?.narration || (c.lines || c.narration_kept?.lines || []).map((x) => x.text || "").join(" ")).trim();
  const gone = d.own && !saysSomething(c) && c.narration_kept, way = (own, name, note) => `<label class="capw-way ${d.own === own ? "on" : ""}"><input type="radio" name="capw" value="${own ? "own" : "said"}" ${d.own === own ? "checked" : ""} ${ro ? "disabled" : ""}><span><b>${name}</b><span class="muted">${note}</span></span></label>`;
  const warn = (x) => `<div class="tp-check">⚠ ${x}</div>`;
  return `<div class="capw-ways" role="radiogroup" aria-label="What the captions say">${way(false, "Video narration", "The words spoken in this scene")}${way(true, "Custom", "Words of your own")}</div>
    ${d.own ? `<textarea class="capw-text" rows="4" maxlength="1000" placeholder="The words to show as captions" aria-label="Custom captions" ${ro ? "disabled" : ""}>${esc(d.text)}</textarea>
      ${d.empties ? warn("This scene's narration will be emptied when you save, so its voice won't speak. Its words and voice are kept: choose Video narration again to bring them back.")
        : gone ? warn("This scene's narration is empty, so its voice doesn't speak. Choose Video narration to bring its words and voice back.")
        : saysSomething(c) ? warn("This scene also has a narration: its voice says other words than these captions.") : ""}`
    : `<div class="capw-said">${said ? esc(said) : `<span class="muted">This scene has no narration yet, so no captions are shown.</span>`}</div>
      <button type="button" class="ghost small capw-go">✎ Change the narration</button>`}
    ${blockOf(st.slots.captions)?.motion === "none" ? warn("This scene's Captions block shows nothing: pick another one in Block to see these words.") : ""}
    ${r?.setup?.subtitles === false ? warn("Subtitles are off for this video (Setup), so no captions are drawn.") : ""}`;
}
function wireCaptionWording(root, ed, changed) {
  const { st } = ed;
  $$('[name="capw"]', root).forEach((x) => { x.onchange = () => {
    const own = x.value === "own", c = ed.scene()[1], fills = own && !c.caption_text && saysSomething(c);
    if (fills && !confirm("Use captions of your own?\n\nThis scene's narration will be emptied when you save, so its voice won't speak. Choosing Video narration again brings its words and voice back.")) { ed.redraw(); return; }
    st.captions = { ...st.captions, own, empties: fills };
    ed.changed(); ed.redraw();
  }; });
  $(".capw-text", root)?.addEventListener("input", (e) => { st.captions.text = e.target.value; changed(); });
  $(".capw-go", root)?.addEventListener("click", () => {   // the narration itself is the Scene tab's
    const tab = $('#main [data-ctab="cs-scene"]');
    if (!tab || root.closest("dialog")) return toast("Change it in the Clips editor: the scene's Scene tab → Narration");
    tab.click();
    const box = $('#cs-scene [data-sc="narration"]'); box?.scrollIntoView({ block: "center", behavior: "smooth" }); box?.focus({ preventScroll: true });
  });
}
