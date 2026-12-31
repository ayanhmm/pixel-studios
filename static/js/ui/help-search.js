// ---- ⌘K's Help: the "?" texts, found by plain words (2026-12-31, the owner: "⌘K can search them").
// Every help text the page has (the studio's area files and those of the add-ons installed here: an add-on that isn't
// installed sends none, so its texts never show) is searched by plain words, in this browser only: no AI, no network,
// nothing kept. Every word typed must be found; a text whose title has them ranks first, then its hidden search words,
// then its first line, then its points, then More (and where it is). Case and accents don't matter; Hindi works as typed.
// command-palette.js shows the best five under "Help", below every other group, then a "Show all" row; choosing one opens
// the answer inside the ⌘K box (helpAnswerHtml), with Back, "Take me there" and "Read the guide".
const helpFold = (s) => String(s ?? "").normalize("NFC").toLocaleLowerCase().replace(/\*\*/g, "").replace(HELP_BLANK, " ");
// The fields a text is searched in, best first: a word found in a better field ranks the text higher.
const HELP_FIELDS = [(e) => e.title, (e) => (e.words || []).join(" "), (e) => e.short, (e) => (e.points || []).join(" "), (e) => `${e.more || ""} ${e.where || ""}`];
let HELP_INDEX = null;   // [entry, [field texts folded]]: made the first time ⌘K searches (the texts don't change while the page is open)
function helpSearch(q) {
  const words = helpFold(q).split(/\s+/).filter(Boolean);
  if (!words.length) return [];
  HELP_INDEX ||= Object.values(HELP_TEXTS).map((e) => [e, HELP_FIELDS.map((f) => helpFold(f(e)))]);
  const out = [];
  HELP_INDEX.forEach(([e, fields], n) => {
    const best = words.map((w) => fields.findIndex((f) => f.includes(w)));
    if (best.some((b) => b < 0)) return;   // every typed word must be found
    // ranked by the best field of each word, the worst one counting most (title for all words beats title for some)
    out.push([e, [...best].sort((a, b) => b - a), n]);
  });
  const cmp = (a, b) => { for (let i = 0; i < a.length; i++) if (a[i] !== b[i]) return a[i] - b[i]; return 0; };
  return out.sort((a, b) => cmp(a[1], b[1]) || a[2] - b[2]).map(([e]) => e);
}
// Where "Take me there" goes. go.needs "video": the place is inside a video, and only the video on screen is used (one is
// never chosen for you). Returns { run } when it can go, { say } when it can only tell you where, or null.
function helpGoTo(e, r = view && reelOf(view.reelId)) {   // r: the video on screen, if any
  const g = e.go || {}, here = () => $(`.help-i[data-help-id="${CSS.escape(e.id)}"]`);
  if (g.needs === "video") {   // the video that is open, never another: with none open, it says where in words
    if (!r) return g.say ? { say: g.say } : null;
    return { run: () => { if (view.page !== r.project_id || view.reelId !== r.id) go(r.project_id, r.id); helpShowQuestionMark(e.id, 20, g.say); } };
  }
  if (g.page) return { run: () => helpOpenPlace(g.page, e.id, g.say) };
  if (here()) return { run: () => helpShowQuestionMark(e.id) };
  return g.say ? { say: g.say } : null;
}
function helpOpenPlace(page, id, say) {
  if (location.pathname !== page) { const [, a = "", ...rest] = page.split("/"); go(decodeURIComponent(a), rest.map(decodeURIComponent).join("/")); }
  helpShowQuestionMark(id, 20, say);
}
// Scrolls to the "?" of that text on the page and lights it up for a moment (still, with Reduce motion on). When the "?" is
// further in (a tab or a scene that isn't open), it says where in words instead.
function helpShowQuestionMark(id, tries = 20, say = "") {
  const b = $(`.help-i[data-help-id="${CSS.escape(id)}"]`);
  if (!b) { if (tries > 0) setTimeout(() => helpShowQuestionMark(id, tries - 1, say), 100); else if (say) toast("It's here: " + say.replace(/^Open a video → /, "")); return; }
  const still = matchMedia("(prefers-reduced-motion: reduce)").matches;
  b.scrollIntoView({ block: "center", behavior: still ? "auto" : "smooth" });
  b.classList.add("help-here"); b.focus({ preventScroll: true });
  setTimeout(() => b.classList.remove("help-here"), 2000);
}
// The answer inside the ⌘K box: the same shape as the "?" box, with its buttons.
// ⌘K has no page to give a blank its value, so a blank reads as plain words: {site} → "the site".
function helpGeneric(e) {
  const vals = {};
  for (const t of [e.title, e.where, e.short, e.more, ...(e.points || [])]) for (const [, k] of String(t ?? "").matchAll(HELP_BLANK)) vals[k] = "the " + k.replace(/_/g, " ");
  return vals;
}
function helpAnswerHtml(e) {
  const to = helpGoTo(e), link = e.link?.href ? e.link : null;
  return `<div class="cmdk-answer" role="region" aria-labelledby="cmdk-a-t">
    <button type="button" class="cmdk-back" data-act="back">← Back</button>
    <p class="cmdk-where muted">${esc(e.where || "")}</p>
    <div class="cmdk-a-body">${helpShapeHtml(e, helpGeneric(e), { idp: "cmdk-a" })}</div>
    <div class="cmdk-a-acts">${to?.run ? `<button type="button" data-act="there">Take me there</button>` : to?.say ? `<p class="cmdk-say">${esc(to.say)}</p>` : ""}${link ? `<button type="button" class="ghost" data-act="guide" data-href="${esc(link.href)}">Read the guide</button>` : ""}</div>
  </div>`;
}
