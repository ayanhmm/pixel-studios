// ---- Catalog → Audio → Voice samples (2026-12-31, owner: "sample voices with proper descriptions so that models like qwen base can be assigned
// voices from here"): a person's voice, with who speaks and how they sound, a short recording, and variants (the same person in one dialogue
// delivery each). S.voice_samples: all of them. A voice card picks one (instructions/project-voices.js); its page is voice-samples-page.js.
const VSM_ID = /^vs-/;   // a voice card's sample is one of these, not a Library sound
const vsmAll = () => S.voice_samples || [];
const vsmOf = (id) => vsmAll().find((x) => x.id === id) || null;
const vsmPlay = (x, v = null) => `<button type="button" class="au-play vsm-play" data-vsm-hear="${esc(x.id)}" data-v="${esc(v?.id || "")}" data-tip="${esc(v ? `Hear it ${v.delivery}` : "Hear this voice")}" aria-label="${esc(v ? `Hear ${x.name}, ${v.delivery}` : `Hear ${x.name}`)}">▶</button>`;
/** ▶ on a sample or one of its variants: root is what holds the buttons, so that only one shows it is playing. */
function vsmHear(btn, root) {
  const x = vsmOf(btn.dataset.vsmHear), v = btn.dataset.v ? x?.variants.find((y) => y.id === btn.dataset.v) : x;
  if (v) playToggle(`vsm:${btn.dataset.vsmHear}:${btn.dataset.v}`, audUrl(v), { btn, group: $$(".vsm-play", root), tag: "pick" });
}
const vsmLength = (x) => [x.language ? langName(x.language) : "", `${secs(x.duration)} s`].filter(Boolean).join(" · ");
const vsmVariants = (x) => x.variants?.length ? `Variants: ${x.variants.map((v) => v.delivery).join(", ")}` : "";

/** Choosing one, as cards, straight from the Catalog → its id, or null */
function pickVoiceSample({ title = "Whose voice?", cur = "" } = {}) {
  const card = (x) => `<div class="dl-card ${x.id === cur ? "on" : ""}" data-vsm="${esc(x.id)}" tabindex="0" role="button" aria-pressed="${x.id === cur}"><div class="dl-top">${vsmPlay(x)}<b class="dl-name">${esc(x.name)}</b></div>
    <p class="dl-words">${esc(x.description || "No description yet.")}</p><div class="dl-foot"><span class="muted dl-sound">${esc([vsmLength(x), vsmVariants(x)].filter(Boolean).join(" · "))}</span></div></div>`;
  return pickDialog({ title, over: true, items: vsmAll(), text: (x) => [x.name, x.description, ...(x.tags || [])].join(" "), key: "vsm",
    draw: (xs) => `<div class="dl-grid">${xs.map(card).join("")}</div>`,
    empty: `<div class="empty">No voice samples yet: add some in Catalog → Audio → Voice samples.</div>`,
    body: (list) => `<div class="row" style="gap:8px;margin-top:6px"><input data-pk-q type="search" placeholder="Search…" style="flex:1">${fromCatalog("voice-samples")}</div><div style="margin-top:8px" data-pk-list>${list}</div>`,
    foot: `<div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`,
    onDone: () => listenStop("pick"),
    pick: (id, e, ctx) => { const b = e.target.closest(".vsm-play"); return b ? vsmHear(b, b.closest("[data-pk-list]")) : ctx.finish(id); } });
}
