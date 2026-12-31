// CREMA-D emotion recordings: the search box under ＋ Add → Online libraries (2026-12-31). Real actors' short recordings, found by
// emotion, the clearest first. The studio searches and downloads; ▶ plays a recording straight from the service.
// CR.q is the emotion (the shared search needs one word to search for); CR.words is what is said in it.
const CR = { q: "angry", words: "", gender: "", strength: "30", page: 1, results: null, busy: false, error: "", count: 0, pages: 0 };
const CR_EMOTIONS = [["angry", "Angry"], ["sad", "Sad"], ["fear", "Afraid"], ["happy", "Happy"], ["disgust", "Disgusted"], ["neutral", "Calm"]];
function cremaDBox() {
  return srcFrame("cremad", { title: "🎭 CREMA-D: actors' emotions", about: help("Short recordings of 91 actors, each saying a plain sentence with an emotion. Use one to show a voice model how a line should feel. Don't use one as a voice sample: nothing found says the actors agreed to have their voices copied. Free, no account; the licence allows monetised videos and asks for credit (kept with the file: Copy credit). The first search after a quiet time can take half a minute."),
    results: cremaDResults(), body: srcQuery("cremad", CR.words, "words they say (optional), e.g. eleven o'clock", `${srcPick("cremad-emotion", CR_EMOTIONS, CR.q, "The emotion to look for")}
      ${srcPick("cremad-gender", [["", "Women and men"], ["female", "Women"], ["male", "Men"]], CR.gender)}
      ${srcPick("cremad-strength", [["30", "Any strength"], ["60", "Clear"], ["80", "Very clear"]], CR.strength, "How clearly listeners heard this emotion")}`) });
}
function cremaDResults() {
  const top = srcStates(CR, "Searching CREMA-D… the first search can take half a minute.");
  if (top) return top;
  if (!CR.results.length) return nothingFound(", or pick Any strength");
  const saved = new Set((S.audio || []).map((a) => a.cremad_id).filter(Boolean));
  return `<div class="muted" style="font-size:var(--size-small);margin:8px 0">${CR.count} found · page ${CR.page} of ${CR.pages || 1}</div>
    ${CR.results.map((x) => `<div class="cremad-row" data-cremad="${esc(x.id)}">
      <button type="button" class="ghost small icon-only cremad-play" data-tip="Listen" aria-label="Listen to ${esc(x.title)}">▶</button>
      <div class="grow" style="min-width:0"><div class="cremad-title">${esc(x.title)}</div>
        <div class="muted" style="font-size:var(--size-small)">“${esc(x.text)}” · <span data-tip="How clearly listeners heard this emotion">${esc(String(x.rating))}% clear</span></div></div>
      ${srcLicence(x, x.license_url || "#", "Fine for monetised videos; credit CREMA-D", licenceCode(x))}
      ${srcSave(saved.has(x.id), "cremad")}</div>`).join("")}
    ${srcPager("cremad", CR.page > 1, CR.page < (CR.pages || 1))}`;
}
function wireCremaD() {
  const box = $("#cremad-box");
  if (!box) return;
  sourceSearch({ st: CR, box, pre: "cremad", draw: cremaDResults, paging: "page", url: "/api/crema-d/search",
    read: () => { Object.assign(CR, { q: $(".cremad-emotion", box).value, words: $(".cremad-q", box).value.trim(), gender: $(".cremad-gender", box).value, strength: $(".cremad-strength", box).value }); },
    params: (page) => ({ emotion: CR.q, strength: CR.strength, page: String(page), ...(CR.gender ? { gender: CR.gender } : {}), ...(CR.words ? { q: CR.words } : {}) }),
    take: (d) => ({ results: d.results, count: d.count, pages: d.pages }),
    card: [".cremad-row", (row) => CR.results.find((y) => y.id === row.dataset.cremad), (row, x) => {
      $(".cremad-play", row).onclick = (e) => playToggle("cremad:" + x.id, x.preview, { btn: e.currentTarget, group: $$(".cremad-play", box), fail: "Couldn't play it: its link may be too old. Search again." });
    }],
    save: { ask: () => "", send: (x) => call("POST", "crema-d/save", { id: x.id, emotion: x.emotion }),
      done: (d) => toast(d.existing ? "Already in your audio" : `Saved “${d.audio.name}” to your audio (credit line kept with it)`) } });
}

ADDONS["cremad-emotions"] = { libraries: [
  { kind: "audio", key: "crema-d", order: 2, icon: "🎭", name: "CREMA-D", what: "Actors' emotions", box: cremaDBox, wire: wireCremaD },
] };
