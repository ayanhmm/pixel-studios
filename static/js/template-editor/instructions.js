// ------------------------------------------------------------ The template editor: what each Instruction tab says (2026-12-27)
// (owner: "An instruction tab should be present in all the block tabs and subtabs and should be appropriately filled based on the
// block chosen") A part made of a block says the block's own instruction with its values. What has no block of its own (a scene's
// background, Atmosphere, Ambient motion, a video style, smart overlays, sound effects) is said here from what is picked now.
// The two add-ons say their own part (ADDONS[…].instruction); without them the text says so.
function blockInstruction(st, k) {
  const b = blockOf(st.slots[k]);
  return b ? fillInstr(b, { ...Object.fromEntries((b.settings || []).map((y) => [y.key, y.default])), ...(st.settings[k] || {}) }) : "";
}
const PART_INSTRUCTION = {
  big_text: (ed) => blockInstruction(ed.st, "big_text") + (ed.mode !== "scene" || blockOf(ed.st.slots.big_text)?.motion === "none" ? ""
    : (ed.st.on_screen_text || "").trim() ? `\nIts words: “${ed.st.on_screen_text.trim()}”.` : "\nThis scene has no wording, so nothing is shown."),
  captions: (ed) => blockInstruction(ed.st, "captions") + (ed.mode !== "scene" || blockOf(ed.st.slots.captions)?.motion === "none" ? ""
    : captionWords(ed.st) ? `\nThe captions say: “${captionWords(ed.st)}” (words of their own, not the narration).` : "\nThe captions say the scene's narration."),
  sound: (ed, needs) => {
    const moments = Object.fromEntries(sfxMoments(ed.st, needs, ed.words || [], ed.ui?.varMoments || [], ed.ui?.marks).flatMap(([, xs]) => xs));
    const lines = (ed.st.sfx || []).map((x) => `- “${audioOf(x.audio)?.name || "a sound that is gone"}”, ${(moments[x.when] || x.when || "when the scene starts").replace(/^[A-Z]/, (l) => l.toLowerCase())}${x.offset ? `, ${Math.abs(x.offset)} s ${x.offset < 0 ? "before" : "after"} it` : ""}, at ${x.volume ?? 100} % volume.`);
    return `${blockInstruction(ed.st, "sound")}\nSound effects: ${lines.length ? "\n" + lines.join("\n") : "none."}`;
  },
  scene: (ed) => {
    const [r, c] = ed.scene?.() || []; if (!c) return "";
    const v = vidRefOf(r, c.bg?.video), p = c.images?.place && picOf(r, c.images.place);
    if (c.bg?.same) return "Background: the same as the scene before's, going on from where it was.";
    if (v) return `Background: the video “${v.name}”, filling the frame behind everything, without sound${Number(c.bg.start) ? `, from ${c.bg.start} s into it` : ""}, looped if the scene is longer.`;
    if (stageOf(r, c)) return `Background: the 3D scene “${p?.name || "?"}”, filling the frame behind everything.`;
    return p ? `Background: the picture “${p.name}”, filling the frame behind everything.` : "Background: no picture is chosen, so the scene has a plain background.";
  },
  motion: ({ st }) => {
    const names = (st.bg_motion || []).map((k) => BG_MOTIONS.find(([x]) => x === k)?.[1]).filter(Boolean);
    return names.length ? `Atmosphere: over the place picture, behind the characters and things, looping softly all through the scene: ${names.join("; ")}.` : "Atmosphere: none.";
  },
  elements: ({ st }) => (st.elements || []).map((e) => { const b = blockOf(e.element), im = imageOf(e.image); return b ? `${fillInstr(b, e.settings || {})}${im ? ` Its picture: “${im.name}”.` : " (No picture is set yet, so it isn't drawn.)"}` : ""; }).filter(Boolean).join("\n") || "Ambient motion: none.",
  [TPE_STYLE]: (ed) => {
    const a = ADDONS["video-styles"]; if (!a?.instruction) return "Video style: none (the Video styles add-on isn't here).";
    return a.instruction(a.forDraft?.(ed.st, ed.styleAbove?.() || [], ed.styleIds?.() || []));
  },
  [TPE_XB]: (ed) => {
    if (ed.mode !== "scene") return "Smart overlays belong to each scene, not to a template.";
    const a = ADDONS["explainer-blocks"], [r, c] = ed.scene?.() || [];
    return a?.instruction && c ? a.instruction(r, c) : "Smart overlays: none (the Smart overlays add-on isn't here).";
  },
};
const partInstruction = (ed, k, needs) => (PART_INSTRUCTION[k] ? PART_INSTRUCTION[k](ed, needs) : blockInstruction(ed.st, k)).trim();
