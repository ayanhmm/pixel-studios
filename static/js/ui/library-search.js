// ---- The search box over an open library (pictures, sounds, videos, animations). An add-on in user-additional-features/open apis gives its filters, request, cards and save call
// (2026-12-26, owner: shared from the core; before, in the open APIs' own folder). Here: the results part's waiting/error/not-searched states, the licence badge, Save (or "saved"), "More like"
// and the page buttons; sourceSearch wires the search, Enter, paging, "more like this" and Save. Each source keeps its
// own filters, request, cards and save call. A source's state (st) holds q, results, busy and error, plus page (paging
// "page") or a stack of offsets (paging: ["offsets", 0]).
// No background (for props): a search result's transparent, true | false | null (not checked).
const bareBadge = (x) => x.transparent === true ? `<span class="badge ready" data-tip="No background: it can be a prop (a scene's thing or character)">no background</span>` : x.transparent === false ? `<span class="badge" data-tip="It has a background: fine for a place, not for a prop">has background</span>` : "";
// (2027-01-02, the owner: "each library's own config holds… its search filters (id, label, choices, default, tip)") A box's filters,
// from library-filters.json: each library's in its own folder, the choices several share in the studio's. How each is read and sent
// stays with the library. A filter the list hasn't got shows no choices and is named in the console.
const SRC_FILTERS = () => LISTS_NOW()["library-filters"] || {};
const libFilter = (box, id) => (SRC_FILTERS().filters?.[box] || []).find((f) => f && f.id === id) || (console.warn(`library-filters.json has no filter ${box}.${id}`), {});
const libChoices = (box, id) => { const c = libFilter(box, id).choices; return Array.isArray(c) ? c : SRC_FILTERS().shared?.[c] || []; };
const libDefault = (box, id) => libFilter(box, id).default ?? "";
const libLabel = (box, id) => esc(libFilter(box, id).label || "");
const libPick = (box, id, cls, v) => srcPick(cls, libChoices(box, id), v, libFilter(box, id).tip || "");
const libTickBox = (box, id, cls, on) => srcTick(cls, on, esc(libFilter(box, id).tick || ""), libFilter(box, id).tip || "");
// How many of a box's narrower filters are set (shown beside "More filters").
const moreCount = (xs) => xs.filter(Boolean).length ? ` <span class="badge">set</span>` : "";
// A search box's own frame and its parts. pre: the source's class prefix (oi, cm, lt…).
const srcFrame = (pre, { title, about, site = "", body, results }) => `<div class="card" id="${pre}-box"><div class="row between"><div class="row" style="gap:6px"><h3>${title}</h3>${about}</div>
      ${site}</div>
    ${body}
    <div class="${pre}-res">${results}</div></div>`;
const srcQuery = (pre, q, eg, controls) => `<div class="row src-line"><input type="search" class="${pre}-q src-q" value="${esc(q)}" placeholder="${esc(eg)}" data-nodirty>
      ${controls}
      <button type="button" class="${pre}-go">Search</button></div>`;
const srcPick = (cls, list, v, tip = "") => `<select class="${cls} src-pick"${tip ? ` data-tip="${esc(tip)}"` : ""}>${optionList(list, v)}</select>`;
const srcTick = (cls, on, label, tip) => `<label class="check src-tick" data-tip="${esc(tip)}"><input type="checkbox" role="switch" class="${cls}" ${on ? "checked" : ""}> ${label}</label>`;
const srcMore = (set, grid, after = "") => `<details class="clip-prompt src-more"><summary>More filters${moreCount(set)}</summary>
      <div class="src-grid">${grid}</div>${after}</details>`;
const srcTags = (pre, tags) => `<div class="row src-line src-tagline"><span class="muted">Tags for what you save</span><div class="grow ${pre}-tags">${tagEditor(`${pre}_tags`, tags)}</div></div>`;
const srcStates = (st, busy) => st.busy ? `<div class="muted" style="margin-top:10px">${busy}</div>`
  : st.error ? `<div class="err" style="margin-top:10px">${esc(st.error)}</div>`
  : !st.results ? `<div class="muted" style="font-size:var(--size-small);margin-top:8px">Search to see results here.</div>` : "";
const srcLicence = (x, href, tip, label) => `<a class="badge ${x.safe ? "ready" : "waiting"}" href="${safeHref(href)}" target="_blank" rel="noopener" data-tip="${esc(tip)}">${esc(label)}</a>`;
const srcSave = (saved, pre) => saved ? `<span class="badge ready">saved</span>` : `<button type="button" class="small ${pre}-save">Save</button>`;
const srcRelated = (st, pre) => st.related ? `<div class="row" style="gap:8px;margin-top:8px"><span class="muted" style="font-size:var(--size-small)">More like “${esc(st.related)}”</span><button type="button" class="ghost small ${pre}-back">← Back to the search</button></div>` : "";
const srcPager = (pre, prev, next, more) => `<div class="row" style="gap:6px;margin-top:8px">${prev ? `<button type="button" class="ghost small ${pre}-prev">← Previous</button>` : ""}${next ? `<button type="button" class="ghost small ${pre}-next">${more ? "More →" : "Next →"}</button>` : ""}</div>`;
// o: { st, box, pre (class prefix), draw (the results' HTML), read (inputs → st), url, params(page or offset), take(d) → st,
//   paging: "page" | [stack key, first], card: [selector, (card) → its result], like: { url, name, query: (x) → related query },
//   save: { ask(x), send(x), done(d, x), busy(x), keep } (keep: the Save button stays), rows(api): the source's own extras }
function sourceSearch(o) {
  const { st, box, pre } = o, [stack, first] = o.paging === "page" ? [] : o.paging;
  const redraw = () => { $(`.${pre}-res`, box).innerHTML = o.draw(); wireRows(); };
  const search = async (at) => {
    o.read();
    if (!st.q) return toast("Type what to search for.");
    Object.assign(st, { busy: true, error: "" }, stack ? {} : { page: at }); redraw();
    try {
      const r = await fetch(o.url + "?" + new URLSearchParams(o.params(at))), d = await r.json();
      if (!r.ok) throw new Error(d.error || "Search failed");
      Object.assign(st, o.take(d));
    } catch (e) { st.error = e.message; st.results = null; }
    st.busy = false; redraw();
  };
  const restart = () => { if (stack) { st[stack] = [first]; search(first); } else search(1); };
  $(`.${pre}-go`, box).onclick = restart;
  $(`.${pre}-q`, box).onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); restart(); } };
  const wireRows = () => {
    if (stack) {
      $(`.${pre}-next`, box)?.addEventListener("click", () => { st[stack].push(st.next); search(st.next); });
      $(`.${pre}-prev`, box)?.addEventListener("click", () => { st[stack].pop(); search(st[stack].at(-1)); });
    } else {
      $(`.${pre}-next`, box)?.addEventListener("click", () => search(st.page + 1));
      $(`.${pre}-prev`, box)?.addEventListener("click", () => search(st.page - 1));
      $(`.${pre}-back`, box)?.addEventListener("click", () => search(st.page));
    }
    $$(o.card[0], box).forEach((card) => {
      const x = o.card[1](card);
      $(`.${pre}-like`, card)?.addEventListener("click", async (e) => {   // more like this one (Openverse's own "related")
        e.preventDefault();
        Object.assign(st, { busy: true, error: "" }); redraw();
        try { const r = await fetch(o.like.url + "?" + new URLSearchParams(o.like.query(x))), d = await r.json(); if (!r.ok) throw new Error(d.error || `Couldn't ask ${o.like.name}`);
          Object.assign(st, { results: d.results, related: x.title }); } catch (err) { st.error = err.message; }
        st.busy = false; redraw();
      });
      $(`.${pre}-save`, card)?.addEventListener("click", async (e) => {
        const s = o.save, b = e.currentTarget;
        if (!x.safe && !confirm(s.ask(x))) return;
        b.disabled = true; b.textContent = s.busy?.(x) || "Saving…";
        const d = await s.send(x).catch(() => null);
        if (!d || s.keep) { b.disabled = false; b.textContent = "Save"; }
        if (!d) return;
        s.done(d, x);
        if (!s.keep) b.replaceWith(Object.assign(document.createElement("span"), { className: "badge ready", textContent: "saved" }));
      });
      o.card[2]?.(card, x);
    });
    o.rows?.({ restart });
  };
  wireRows();
}
