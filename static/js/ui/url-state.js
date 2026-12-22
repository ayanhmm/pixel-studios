// ---- What the page shows is in its address (2026-12-18, owner): like ?popup= (popup-urls.js), the page keeps in its address
//   ?filters=tags:<tag id>|<tag id>,not:<tag id>,acc:80,unscored:drop,hidden,faulty,semantic,show:built,collection:ID   the Filters pop-up's choices
//   ?q=words  what is typed in the search box
//   ?page=3                                                                                 the page of a long list
//   ?select=<clip id> | full_video | post_production                                        what a video's timeline has selected
// and opening such an address sets them again. The address is only written after the page is drawn (urlStateSync, called by
// tooltips.js renderTopbar), and not until the first restore has finished, so opening an address never wipes what it carries.
const URLS = { want: null, busy: false };
const urlPairs = () => location.search.slice(1).split("&").filter(Boolean).map((p) => { const i = p.indexOf("="); return i < 0 ? [p, ""] : [p.slice(0, i), p.slice(i + 1)]; });
const urlGet = (k) => (urlPairs().find(([n]) => n === k) || [])[1] || "";
function urlPut(k, v) {   // v is already written for an address ("" takes it off)
  const ps = urlPairs().filter(([n]) => n !== k);
  if (v) ps.push([k, v]);
  const q = ps.length ? "?" + ps.map(([n, x]) => (x === "" ? n : n + "=" + x)).join("&") : "";
  if (q !== location.search) history.replaceState(history.state, "", location.pathname + q + location.hash);
}
const urlEnc = (xs) => xs.map(encodeURIComponent).join("|"), urlDec = (s) => s.split("|").filter(Boolean).map((x) => { try { return decodeURIComponent(x); } catch { return x; } });
const urlSlug = (t) => String(t || "").toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_+|_+$/g, "");
// (2026-12-21, owner) picked tags go in the address by id (tags:tag-3f9a…|tag-81c0…), not by their words. The ids come with the
// studio's state (S.tag_ids, words → id); a tag without one yet is asked for (POST /api/tag-ids) and the address written again.
// An address written before, with the words, still opens: a part that is no tag's id is taken as the tag's words.
const TAGIDS = { asking: new Set() };
const tagIdOf = (t) => (S.tag_ids || {})[t] || "";
const tagFromId = (x) => { const m = S.tag_ids || {}; return Object.keys(m).find((k) => m[k] === x) ?? x; };
function tagIdsAsk(names) {
  const need = names.filter((t) => !tagIdOf(t) && !TAGIDS.asking.has(t)); if (!need.length) return;
  need.forEach((t) => TAGIDS.asking.add(t));
  call("POST", "tag-ids", { names: need }).then((r) => { S.tag_ids = { ...(S.tag_ids || {}), ...(r.ids || {}) }; urlStateSync(); })
    .catch(() => {}).finally(() => need.forEach((t) => TAGIDS.asking.delete(t)));
}
const urlTags = (ts) => { tagIdsAsk(ts); return ts.map((t) => tagIdOf(t) || t); };
// ---- the page's state, read from what is drawn
function urlFilters() {
  const m = document.querySelector("#main .fx-menu"); if (!m) return "";
  const out = [];
  const tags = [...m.querySelectorAll("[data-tftag][aria-pressed=true]")].map((b) => b.dataset.tftag).filter(Boolean);
  if (tags.length) out.push("tags:" + urlEnc(urlTags(tags)));
  const not = [...m.querySelectorAll(".tf-pair.is-not [data-tfnot]")].map((b) => b.dataset.tfnot);
  if (not.length) out.push("not:" + urlEnc(urlTags(not)));
  const min = m.querySelector(".af-min")?.value;
  if (min !== undefined && min !== "") out.push("acc:" + encodeURIComponent(min));
  if (m.querySelector(".af-unscored") && !m.querySelector(".af-unscored").checked) out.push("unscored:drop");
  if (m.querySelector(".fx-hidden input:checked:not(#im-faulty)")) out.push("hidden");
  if (m.querySelector("#im-faulty:checked")) out.push("faulty");   // (2026-12-19) Images → Hide faulty
  if (m.querySelector(".f-meaning[aria-pressed=true]")) out.push("semantic");
  m.querySelectorAll(".fx-show").forEach((r) => { const s = r.querySelector("select"); if (s && s.selectedIndex > 0) out.push(urlSlug(r.querySelector(".fx-lbl")?.textContent) + ":" + encodeURIComponent(s.value)); });
  const tab = m.querySelector(".fx-tabs [aria-selected=true][data-mtab], .fx-tabs [data-mtab].on");
  if (tab && tab.dataset.mtab) out.push("collection:" + encodeURIComponent(tab.dataset.mtab));
  else { const c = m.querySelector(".fx-tabs [aria-selected=true], .fx-tabs .re-tab.on, .fx-tabs [aria-current]"); const sl = urlSlug((c?.textContent || "").replace(/\d+/g, "")); if (c && sl && !c.closest("nav")?.hasAttribute("data-mtabs") && c !== m.querySelector(".fx-tabs .re-tab")) out.push("category:" + sl); }
  return out.join(",");
}
const urlQuery = () => { const q = document.querySelector("#main input.f-q[data-q]"); const v = q ? String(SEARCH_DONE[q.dataset.q] || "").trim() : ""; return v ? encodeURIComponent(v) : ""; };   // what is searched, not what is half typed
const urlPage = () => { const n = Number(document.querySelector("#main .im-pager .pg-in")?.value); return n > 1 ? String(n) : ""; };
const SEL_NAME = { final: "full_video", postsaves: "post_production" };
function urlSelect() {
  if (typeof RE === "undefined" || !view.reelId || typeof reelOf !== "function" || !reelOf(view.reelId) || !RE.sel) return "";
  return SEL_NAME[RE.sel] || encodeURIComponent(RE.sel);
}
function urlStateSync() {
  if (URLS.want || URLS.busy) return;   // an address with state is still being applied
  urlPut("filters", urlFilters());
  urlPut("q", urlQuery());
  urlPut("per_page", document.querySelector("#main .fx-perpage") && PER_PAGE !== 20 ? String(PER_PAGE) : "");
  urlPut("page", urlPage());
  urlPut("select", urlSelect());
}
// ---- opening an address that carries state
const urlWait = (ms) => new Promise((r) => setTimeout(r, ms));
async function urlRestore() {
  const w = URLS.want; if (!w) return;
  URLS.busy = true;
  try {
    for (let i = 0; i < 14 && !document.querySelector("#main .fx-menu, #main .im-pager, #main .re-sec, #main .reel-page"); i++) await urlWait(400);   // the page is on its way
    if (w.select && typeof RE !== "undefined" && view.reelId) {
      const want = Object.keys(SEL_NAME).find((k) => SEL_NAME[k] === w.select) || decodeURIComponent(w.select);
      for (let i = 0; i < 10 && !(typeof reelOf === "function" && reelOf(view.reelId)); i++) await urlWait(300);
      RE.sel = want; render(); await urlWait(500);
    }
    const f = {};
    (w.filters || "").split(",").filter(Boolean).forEach((p) => { const i = p.indexOf(":"); f[i < 0 ? p : p.slice(0, i)] = i < 0 ? "1" : p.slice(i + 1); });
    const menu = () => document.querySelector("#main .fx-menu");
    if (f.collection && menu()) { document.querySelector(`#main .fx-tabs [data-mtab="${CSS.escape(decodeURIComponent(f.collection))}"]`)?.click(); await urlWait(700); }
    if (f.category && menu()) { const t = [...document.querySelectorAll("#main .fx-tabs .re-tab, #main .fx-tabs [role=tab]")].find((x) => urlSlug(x.textContent.replace(/\d+/g, "")) === f.category); if (t) { t.click(); await urlWait(700); } }
    const tf = document.querySelector("#main .im-filter[data-tf]"), af = document.querySelector("#main .acc-filter[data-af]");
    let redraw = false;
    if (tf && (f.tags || f.not)) { const k = tf.dataset.tf; TAGF[k] = urlDec(f.tags || "").map(tagFromId); (TAGF_NOT[k] ||= new Set()).clear(); urlDec(f.not || "").map(tagFromId).forEach((t) => TAGF_NOT[k].add(t)); TAGF_OPEN[k] = true; redraw = true; }
    if (af && (f.acc !== undefined || f.unscored)) { const a = (ACCF[af.dataset.af] ||= { min: "", formula: "", unscored: "keep", open: false }); if (f.acc !== undefined) a.min = decodeURIComponent(f.acc); if (f.unscored) a.unscored = "drop"; redraw = true; }
    if (redraw) { render(); await urlWait(700); }
    for (const r of document.querySelectorAll("#main .fx-show")) {
      const s = r.querySelector("select"), v = f[urlSlug(r.querySelector(".fx-lbl")?.textContent)];
      if (s && v !== undefined) { s.value = decodeURIComponent(v); s.dispatchEvent(new Event("change", { bubbles: true })); await urlWait(700); }
    }
    if (f.hidden) { const c = document.querySelector("#main .fx-hidden input:not(#im-faulty)"); if (c && !c.checked) { c.click(); await urlWait(700); } }
    if (f.faulty) { const c = document.querySelector("#main #im-faulty"); if (c && !c.checked) { c.click(); await urlWait(700); } }
    if (f.semantic) { const b = document.querySelector("#main .f-meaning"); if (b && b.getAttribute("aria-pressed") !== "true" && (typeof meaningReady !== "function" || meaningReady())) { b.click(); await urlWait(700); } }
    if (w.q) { const q = document.querySelector("#main input.f-q[data-q]"); if (q) { q.value = decodeURIComponent(w.q.replace(/\+/g, " ")); SEARCH[q.dataset.q] = SEARCH_DONE[q.dataset.q] = q.value; q.dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", bubbles: true })); await urlWait(700); } }
    if (w.per && Number(w.per) >= 1 && Number(w.per) <= 500 && Number(w.per) !== PER_PAGE) { PER_PAGE = Number(w.per); prefs.perPage = PER_PAGE; savePrefs(); PG = {}; render(); await urlWait(700); }
    if (w.page) { const bar = document.querySelector("#main .im-pager[data-pgkey]"); if (bar) { PG[bar.dataset.pgkey] = Number(w.page); render(); await urlWait(500); } }
  } finally { URLS.want = null; URLS.busy = false; urlStateSync(); }
}
{
  const g = { filters: urlGet("filters"), page: urlGet("page"), q: urlGet("q"), per: urlGet("per_page"), select: urlGet("select") };
  if (g.filters || g.q || g.per || g.page || g.select) { URLS.want = g; setTimeout(urlRestore, 500); }
}
