// What the NASA search boxes share (an open API of its own, 2026-12-27): their filters and a result's card.
const NASA_RIGHTS = [["nasa", "NASA's own"], ["all", "With other owners' too"]];
const NASA_ABOUT = "NASA asks to be named as the source: the credit line is kept for you. Its material is generally free of copyright, but some items belong to someone else; those whose own description says so are left out unless you ask for them, and saving one asks first. That check reads words, so look at the item's page when it matters. NASA's logos aren't free to use, people who can be recognised have rights of their own, and nothing you make may look as if NASA approved it.";
const nasaFilters = (pre, st) => `${srcPick(`${pre}-shape`, [["any", "Any shape"], ["tall", "Tall (for 9:16)"], ["wide", "Wide"], ["square", "Square-ish"]], st.shape, "Its shape: a scene crops it to fill")}
  ${srcPick(`${pre}-rights`, NASA_RIGHTS, st.rights, "Whose: an item that names another owner is left out, or shown and marked")}`;
const nasaYears = (pre, st) => srcMore([st.from, st.to], `<label>Years</label><span class="row" style="gap:6px"><input class="${pre}-from" type="number" min="1900" max="2099" placeholder="from" value="${esc(st.from)}" style="width:90px"> to <input class="${pre}-to" type="number" min="1900" max="2099" placeholder="to" value="${esc(st.to)}" style="width:90px"></span>`);
const nasaRead = (pre, st, box) => Object.assign(st, { q: $(`.${pre}-q`, box).value.trim(), shape: $(`.${pre}-shape`, box).value, rights: $(`.${pre}-rights`, box).value, from: $(`.${pre}-from`, box).value.trim(), to: $(`.${pre}-to`, box).value.trim() });
const nasaParams = (st, page) => ({ q: st.q, page: String(page), shape: st.shape, rights: st.rights, ...(st.from ? { from: st.from } : {}), ...(st.to ? { to: st.to } : {}) });
const nasaTake = (d) => ({ results: d.results, count: d.count, pages: d.pages, hidden: d.hidden || 0 });
const nasaAsk = (x) => `“${x.name}”: ${x.warning}\n\nSave it anyway? Only if you may use it.`;
// facts: the line under the name; after: what a card adds before its buttons; save: the Save button or "saved".
function nasaResults(pre, st, facts, after, save) {
  const top = srcStates(st, "Searching NASA's library…");
  if (top) return top;
  return `<div class="muted" style="font-size:var(--size-small);margin:8px 0">${st.count} found${st.pages > 1 ? ` · page ${st.page} of ${st.pages}` : ""}${st.hidden ? ` · ${st.hidden} on this page left out (${st.rights === "all" ? "shape" : "another owner, or shape"})` : ""}</div>
    ${st.results.length ? `<div class="cm-grid">${st.results.map((x) => `<div class="cm-card" data-nasa="${esc(x.id)}">
      <a href="${safeHref(x.landing)}" target="_blank" rel="noopener" class="cm-pic" data-tip="Open its page in NASA's library"><img src="${esc(x.thumb)}" alt="" loading="lazy" referrerpolicy="no-referrer"></a>
      <div class="cm-body"><div class="cm-name" data-tip="${esc([x.name, x.description].filter(Boolean).join(" · "))}">${esc(x.name)}</div>
        <div class="muted cm-sub">${esc([facts(x), (x.date || "").slice(0, 4), x.creator].filter(Boolean).join(" · "))}</div>${after(x)}
        <div class="row" style="gap:4px;margin-top:auto">${srcLicence(x, x.license_url, x.safe ? "Names no other owner. NASA asks to be credited (the credit line is kept). Opens NASA's rules." : x.warning, x.safe ? "NASA" : "Owner?")}
          <span class="grow"></span>${save(x)}</div></div></div>`).join("")}</div>` : nothingFound(st.rights === "all" ? "" : ", or other owners' too")}
    ${srcPager(pre, st.page > 1, st.page < (st.pages || 1))}`;
}
