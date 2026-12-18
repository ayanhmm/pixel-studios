// Accuracy scores and source tags on the Catalog's pages (2026-12-17, owner).
// An item's accuracy is worked out from its scores (✎ Edit → Accuracy score): each put on 0 to 100 (its own scale when
// it gives one, else by size: up to 1 ×100, up to 10 ×10, up to 100 as it is), scores you left out not counted, then
// the average, or a formula of yours. The same rules are in the studio's catalog/Accuracy.java (Auto-pilot and the
// Catalog search use that one). Formula: numbers, + - * /, brackets, avg, min, max, latest, count, user (your own
// scores), scorers (everyone else's), by("scorer"), either(a, b, …) (the first that has a value), min(…), max(…).
// A part with no scores has no value; an item with no value is "unscored".
function accPercent(e) {
  if (!e || e.invalid || typeof e.score !== "number" || !(e.score >= 0)) return null;
  const s = e.score, scale = String(e.scale || "").replace(/\s/g, "").toLowerCase();
  const m = scale.match(/^(-?\d+(?:\.\d+)?)(?:-|to|–|\/)(\d+(?:\.\d+)?)$/);
  let v;
  if (m) { const lo = +m[1], hi = +m[2]; if (hi <= lo) return null; v = (s - lo) / (hi - lo) * 100; }
  else if (/^\d+(\.\d+)?$/.test(scale) && +scale > 0) v = s / +scale * 100;
  else if (s <= 1) v = s * 100;
  else if (s <= 10) v = s * 10;
  else if (s <= 100) v = s;
  else return null;
  return Math.max(0, Math.min(100, Math.round(v * 10) / 10));
}
// The item's accuracy by the formula ("" = the average), or null; throws an Error with a plain message on a bad formula.
function accValue(x, formula) {
  const src = String(formula || "").trim() || "avg", all = (x && x.accuracy) || [];
  if (src.length > 300) throw new Error("The formula is too long (300 characters at most).");
  let i = 0;
  const bad = (why) => new Error(`Formula: ${why}. Use avg, min, max, latest, count, user, scorers, by("scorer"), either(a, b), numbers, + - * / and brackets.`);
  const space = () => { while (i < src.length && /\s/.test(src[i])) i++; };
  const eat = (c) => { space(); if (src[i] === c) { i++; return true; } return false; };
  const scores = (who) => all.filter((e) => {
    if (accPercent(e) == null) return false;
    const by = String(e.by || "");
    if (who === "user") return by === "user";
    if (who === "!user") return by !== "user";
    if (who && who.startsWith("=")) { const w = who.slice(1).trim().toLowerCase(); return by.toLowerCase() === w || String(e.by_name || "").toLowerCase() === w; }
    return true;
  }).map(accPercent);
  const avg = (l) => l.length ? l.reduce((a, b) => a + b, 0) / l.length : null;
  const fold = (l, low) => l.length ? (low ? Math.min(...l) : Math.max(...l)) : null;
  const op = (a, b, f) => a == null || b == null ? null : f(a, b);
  function sum() { let v = product(); for (;;) { if (eat("+")) v = op(v, product(), (a, b) => a + b); else if (eat("-")) v = op(v, product(), (a, b) => a - b); else return v; } }
  function product() { let v = unary(); for (;;) { if (eat("*")) v = op(v, unary(), (a, b) => a * b); else if (eat("/")) { const r = unary(); v = r === 0 ? null : op(v, r, (a, b) => a / b); } else return v; } }
  function unary() { if (eat("-")) { const v = unary(); return v == null ? null : -v; } return atom(); }
  function atom() {
    space();
    if (i >= src.length) throw bad("it ends too soon");
    const c = src[i];
    if (c === "(") { i++; const v = sum(); if (!eat(")")) throw bad("a bracket isn't closed"); return v; }
    if (/[\d.]/.test(c)) { const a = i; while (i < src.length && /[\d.]/.test(src[i])) i++; const n = Number(src.slice(a, i)); if (Number.isNaN(n)) throw bad(`“${src.slice(a, i)}” isn't a number`); return n; }
    if (!/\p{L}/u.test(c)) throw bad(`“${c}” isn't understood`);
    const a = i;
    while (i < src.length && /[\p{L}\p{N}_]/u.test(src[i])) i++;
    const name = src.slice(a, i).toLowerCase();
    if (eat("(")) return fn(name);
    switch (name) {
      case "avg": case "average": return avg(scores());
      case "min": case "lowest": return fold(scores(), true);
      case "max": case "highest": return fold(scores(), false);
      case "latest": { const l = scores(); return l.length ? l[0] : null; }
      case "count": return scores().length;
      case "user": return avg(scores("user"));
      case "scorers": return avg(scores("!user"));
      default: throw bad(`“${name}” isn't a name it knows`);
    }
  }
  function fn(name) {
    if (name === "by") {
      space();
      const q = src[i];
      if (q !== '"' && q !== "'") throw bad('by takes a scorer in quotes, like by("Your score")');
      const a = ++i;
      while (i < src.length && src[i] !== q) i++;
      if (i >= src.length) throw bad("a quote isn't closed");
      const who = src.slice(a, i++);
      if (!eat(")")) throw bad("by( isn't closed");
      return avg(scores("=" + who));
    }
    const args = [];
    let missing = false, any = false;
    if (!eat(")")) {
      do { const v = sum(); any = true; if (v == null) missing = true; else args.push(v); } while (eat(","));
      if (!eat(")")) throw bad(`${name}( isn't closed`);
    }
    if (!any) throw bad(`${name}() needs at least one value`);
    switch (name) {
      case "either": case "first": return args.length ? args[0] : null;
      case "min": case "lowest": return missing ? null : fold(args, true);
      case "max": case "highest": return missing ? null : fold(args, false);
      case "avg": case "average": return missing ? null : avg(args);
      default: throw bad(`“${name}(” isn't a function it knows`);
    }
  }
  const v = sum();
  space();
  if (i < src.length) throw bad(`“${src.slice(i, i + 12)}” isn't understood`);
  return v == null ? null : Math.round(v * 10) / 10;
}
// null when the formula reads, else what's wrong with it.
const accCheck = (f) => { try { accValue({ accuracy: [] }, f); return null; } catch (e) { return e.message; } };

// Source tags: where it came from, in general names (the studio's catalog/Sources.java); older items have one source.
const SOURCE_GENERAL = { commons: "wikimedia commons", wikimedia: "wikimedia commons", lottie: "lottiefiles", upload: "uploaded", code: "svg code", svg: "svg code",
  thumbnail: "kept thumbnail", "3d characters": "3d characters builder", "3d model": "imported 3d model", autopilot: "auto-pilot" };
const sourceGeneral = (s) => { let t = String(s || "").trim().toLowerCase().replace(/\s+/g, " "); const c = t.indexOf(":"); if (c > 0 && !t.startsWith("http")) t = t.slice(0, c).trim(); return SOURCE_GENERAL[t] || t; };
const srcTagsOf = (x) => [...new Set((Array.isArray(x?.sources) ? x.sources : [x?.source]).map(sourceGeneral).filter(Boolean))];
// Every source tag in the Catalog, most used first: what the edit pop-up suggests.
function allSourceTags() {
  const n = {};
  [...(S.images || []), ...(S.audio || []), ...(S.videos || [])].forEach((x) => srcTagsOf(x).forEach((t) => { n[t] = (n[t] || 0) + 1; }));
  return Object.keys(n).sort((a, b) => n[b] - n[a] || a.localeCompare(b));
}

// The accuracy filter above a Catalog list: at least N (0 to 100), by the average or a formula, unscored kept or left out.
// ACCF[key] = {min, formula, unscored: "keep" | "drop", open}; kept while the page is open.
const ACCF = {};
function accFilter(key, items) {
  const f = (ACCF[key] ||= { min: "", formula: "", unscored: "keep", open: false });
  const err = f.formula ? accCheck(f.formula) : null, min = f.min === "" ? null : Number(f.min);
  const valOf = (x) => { if (err) return x.accuracy_score ?? null; try { return accValue(x, f.formula); } catch { return null; } };
  const on = min != null || f.unscored === "drop";
  const list = on ? items.filter((x) => { const v = valOf(x); return v == null ? f.unscored !== "drop" : min == null || v >= min; }) : items;
  const scored = items.filter((x) => valOf(x) != null).length;
  return { list, valOf,
    html: `<details class="im-filter acc-filter" data-af="${esc(key)}" ${f.open ? "open" : ""}><summary>🎯 Accuracy: <b>${on ? `${min != null ? `${esc(String(min))} or more` : "any"}${f.unscored === "drop" ? ", scored only" : ""}` : "Any"}</b>${f.formula ? ` <span class="muted">by ${esc(f.formula)}</span>` : ""} <span class="muted">${list.length}</span>${on || f.formula ? `<button type="button" class="ghost small af-clear" data-tip="Any accuracy again">✕ Clear</button>` : ""}</summary>
      <div class="row af-row" style="gap:8px;flex-wrap:wrap;align-items:center;margin-top:6px">
        <label class="row" style="gap:4px">At least <input type="number" class="af-min" min="0" max="100" step="1" value="${esc(String(f.min))}" placeholder="0" style="width:70px" data-nodirty aria-label="Lowest accuracy, 0 to 100"> <span class="muted">of 100</span></label>
        <label class="row grow" style="gap:4px;min-width:220px"><span class="help-i fx-help" role="button" tabindex="0" aria-label="What is this?" data-help="${scored} of ${items.length} have a score (✎ Edit → Accuracy score). Accuracy is 0 to 100, the average of an item's scores unless you give a formula: min, max, latest, user (your own scores), scorers (everyone else's), by(&quot;Scorer name&quot;), either(user, avg), numbers, + - * / and brackets.">?</span> Formula <input type="text" class="af-formula" value="${esc(f.formula)}" placeholder="avg (the average of its scores)" data-nodirty aria-label="Accuracy formula"></label>
        <label class="check" style="margin:0" data-tip="Items with no accuracy score yet"><input type="checkbox" class="af-unscored" ${f.unscored === "drop" ? "" : "checked"}> Keep unscored</label></div>
      ${err ? `<div class="au-warn" style="margin-top:4px">${esc(err)}</div>` : ""}
</details>` };
}
function wireAccFilter(key, redraw) {
  const d = $(`.acc-filter[data-af="${CSS.escape(key)}"]`);
  if (!d) return;
  const f = ACCF[key];
  d.addEventListener("toggle", () => { f.open = d.open; });
  const set = (k, v) => { f[k] = v; f.open = true; redraw(); };
  $(".af-min", d).onchange = (e) => { const v = e.target.value.trim(); set("min", v === "" ? "" : String(Math.max(0, Math.min(100, Number(v) || 0)))); };
  $(".af-formula", d).onchange = (e) => set("formula", e.target.value.trim());
  $(".af-unscored", d).onchange = (e) => set("unscored", e.target.checked ? "keep" : "drop");
  $(".af-clear", d)?.addEventListener("click", (e) => { e.preventDefault(); e.stopPropagation(); ACCF[key] = { min: "", formula: "", unscored: "keep", open: false }; redraw(); });
}
// A card's accuracy badge: its value (by the filter's formula) or nothing when unscored.
function accBadge(v) {
  if (v == null) return "";
  const tone = v >= 80 ? "ready" : v >= 50 ? "waiting" : "error";
  return `<span class="badge ${tone}" data-tip="Accuracy ${esc(String(v))} of 100: how well it matches its name and description (✎ Edit → Accuracy score)">🎯 ${esc(String(Math.round(v)))}</span>`;
}
