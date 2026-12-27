// Tabs of your own (Catalog → Images, Audios, Videos): "All …", then the owner's, each a filter on top of all of them:
// tags (all of them, or any with "any"), words, a kind. Kept in user-data/media/<image|audio|video>-tabs.json.
const MTAB = {
  images: { key: "image_tabs", pref: "imgTab", pg: "img", all: libraryImages, tagsOf: (x) => imgTagsOf(x), kindOf: (x) => x.kind, word: "images", kinds: [["picture", "Pictures"], ["svg", "SVG drawings"], ["lottie", "Animations"]] },
  audio: { key: "audio_tabs", pref: "audTab", pg: "aud", all: () => S.audio || [], tagsOf: (x) => audTagsOf(x), kindOf: (x) => x.kind || "music", word: "audio", kinds: [["music", "Music"], ["effect", "Sound effects"], ["voice", "Voiceovers"]] },
  videos: { key: "video_tabs", pref: "vidTab", pg: "vid", all: libraryVideos, tagsOf: (x) => vidTagsOf(x), kindOf: (x) => (x.scene3d ? "scene3d" : ""), word: "videos", kinds: [],
    fixed: [{ id: "3d-scenes", name: "3D scenes", kind: "scene3d", tip: "Made in Workshop → 3D scenes: characters acting in a town, with camera cuts", fixed: true }] } };   // (fixed: a tab that is always there, before the owner's)
const mTab = (m) => [...(MTAB[m].fixed || []), ...(S[MTAB[m].key] || [])].find((t) => t.id === prefs[MTAB[m].pref]) || null;
const inMTab = (m, t, x) => !t || ((!t.kind || MTAB[m].kindOf(x) === t.kind) && (!(t.tags || []).length || (t.any ? t.tags.some((g) => MTAB[m].tagsOf(x).includes(g)) : t.tags.every((g) => MTAB[m].tagsOf(x).includes(g))))
  && (!t.q || mediaText(x).toLowerCase().includes(t.q.toLowerCase())));
const imgTab = () => mTab("images"), inImgTab = (t, x) => inMTab("images", t, x);
const mTabText = (m, t) => [t.tags?.length ? `${t.any ? "any of" : "tagged"} ${t.tags.join(", ")}` : "", t.q ? `“${t.q}”` : "", t.kind ? MTAB[m].kinds.find(([k]) => k === t.kind)?.[1].toLowerCase() : ""].filter(Boolean).join(" · ") || `all ${MTAB[m].word}`;
const imgTabText = (t) => mTabText("images", t);
function mTabsBar(m) {
  const tabs = [...(MTAB[m].fixed || []), ...(S[MTAB[m].key] || [])], on = mTab(m), all = MTAB[m].all().filter((x) => !x.hidden);
  return tabBar([["", `All ${MTAB[m].word} <span class="muted">${all.length}</span>`],
    ...tabs.map((t) => [t.id, `${esc(t.name)} <span class="muted">${all.filter((x) => inMTab(m, t, x)).length}</span>`, `data-tip="${esc(t.tip || mTabText(m, t))}"`])], on ? on.id : "",
  { attr: "mtab", cls: "img-tabs", label: "Tabs", navAttrs: `data-mtabs="${m}"`,
    after: `${on && !on.fixed ? `<button type="button" class="re-tab img-tab-ed" data-tip="Change this tab: its name and what it shows" aria-label="Change this tab">✎</button>` : ""}<button type="button" class="re-tab img-tab-add" data-tip="A new tab: all ${MTAB[m].word}, filtered by tags, words${MTAB[m].kinds.length ? " or kind" : ""}" aria-label="New tab">＋ Tab</button>` });
}
const imgTabsBar = () => mTabsBar("images");
function wireMTabs(m, redraw) {
  const bar = $(`[data-mtabs="${m}"]`);
  if (!bar) return;
  wireTabBar(bar, "mtab", (k) => { prefs[MTAB[m].pref] = k; savePrefs(); delete PG[MTAB[m].pg]; TAGF[MTAB[m].pg] = []; redraw(); });
  $(".img-tab-add", bar)?.addEventListener("click", () => mTabDialog(m, null, redraw));
  $(".img-tab-ed", bar)?.addEventListener("click", () => mTabDialog(m, mTab(m), redraw));
}
function mTabDialog(m, t, redraw) {
  const tabs = S[MTAB[m].key] || [], path = `${m}/tabs`;
  const after = (d, pick) => { S[MTAB[m].key] = d.tabs; prefs[MTAB[m].pref] = pick; savePrefs(); delete PG[MTAB[m].pg]; redraw(); };
  modal(`<h2>${t ? `Tab “${esc(t.name)}”` : "A new tab"}</h2><div class="muted" style="font-size:var(--size-note)">It shows all your ${MTAB[m].word} that match: a filter on top of All ${MTAB[m].word}, kept as a tab.</div>
    <label>Name</label><input name="name" maxlength="40" required value="${esc(t?.name || "")}" placeholder="e.g. ${m === "audio" ? "Calm music, Whooshes" : m === "videos" ? "Space, Clouds" : "Characters, Space, Rigged"}">
    <label>Tags</label>${tagEditor("tags", (t?.tags || []).join(", "))}
    <label class="check" style="margin-top:6px"><input type="checkbox" name="any" ${t?.any ? "checked" : ""}> Any of these tags (not all of them)</label>
    <label>Words <span class="muted" style="font-weight:400">in its name, description, aliases or source</span></label><input name="q" maxlength="100" value="${esc(t?.q || "")}">
    ${MTAB[m].kinds.length ? `<label>Kind</label><select name="kind">${optionList([["", "Any"], ...MTAB[m].kinds], t?.kind || "")}</select>` : ""}
    <div class="row between" style="margin-top:16px">${t ? `<button type="button" class="ghost danger it-del">Remove the tab</button>` : "<span></span>"}<span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save" data-save>Save</button></span></div>`,
  async (fd) => {
    const x = { ...(t ? { id: t.id } : {}), name: String(fd.get("name") || "").trim(), tags: String(fd.get("tags") || "").split(",").map((g) => g.trim().toLowerCase()).filter(Boolean),
      any: fd.get("any") === "on", q: String(fd.get("q") || "").trim(), ...(fd.get("kind") ? { kind: String(fd.get("kind")) } : {}) };
    const d = await call("POST", path, { tabs: t ? tabs.map((y) => y.id === t.id ? x : y) : [...tabs, x] }).catch(() => null);
    if (!d) return false;
    after(d, t ? t.id : d.tabs.at(-1)?.id || "");
    return true;
  });
  wireTagEditors($("#modal-body"));
  $(".it-del", $("#modal-body"))?.addEventListener("click", async () => {
    if (!confirm(`Remove the tab “${t.name}”? Your ${MTAB[m].word} stay as they are.`)) return;
    const d = await call("POST", path, { tabs: tabs.filter((y) => y.id !== t.id) }).catch(() => null);
    if (!d) return;
    $("#modal").close(); after(d, "");
  });
}
