// Page checks (2026-12-31): the "?" words come from help-text files (static/help-texts/, each add-on's own file), all in one
// shape, and ⌘K can search them. The files themselves are checked by layout_guard; arriving and leaving with an add-on, and
// the proofreading script, by the help_texts group.
import { stand, wait } from "./helpers.js";

const box = (html) => { const d = document.createElement("div"); d.innerHTML = html; document.body.append(d); return d; };
const type = (q, words) => { q.value = words; q.dispatchEvent(new Event("input")); };

export default async function (check) {
  await check("every help-texts file arrived before the first draw, with no problems", () =>
    Object.keys(HELP_TEXTS).length > 200 && !!HELP_TEXTS["clips-editor.timeline"] && !HELP_TEXT_PROBLEMS.length || JSON.stringify(HELP_TEXT_PROBLEMS));
  await check("an old call with plain words still works: its box shows the words", async () => {
    const d = box(help("Plain words, as an add-on outside this repository writes them", { label: "About it" }));
    try {
      const b = d.querySelector(".help-i"); b.click(); await wait(20);
      return !HELP_POP.hidden && HELP_POP.textContent.includes("Plain words, as an add-on") && b.getAttribute("aria-label") === "About it" && !HELP_POP.classList.contains("help-shaped") || HELP_POP.textContent;
    } finally { closeHelp(); d.remove(); }
  });
  await check("an id draws the one shape: the first line in bold, points, More closed", async () => {
    const d = box(help("clips-editor.script"));
    try {
      const b = d.querySelector(".help-i"); b.click(); await wait(20);
      const first = HELP_POP.querySelector(".help-short b"), more = HELP_POP.querySelector("details.help-more");
      return b.dataset.helpId === "clips-editor.script" && /About Script/.test(b.getAttribute("aria-label")) && !!first && HELP_POP.querySelectorAll(".help-points li").length === 3 && !!more && !more.open
        && HELP_POP.getAttribute("role") === "dialog" && !!document.getElementById(HELP_POP.getAttribute("aria-labelledby")) && b.getAttribute("aria-expanded") === "true" || HELP_POP.innerHTML;
    } finally { closeHelp(); d.remove(); }
  });
  await check("a live value is escaped: a name with markup in it shows as words", async () => {
    const d = box(help("connections.watermark.where", { vals: { site: "<img src=x onerror=alert(1)>Fake" } }));
    try {
      d.querySelector(".help-i").click(); await wait(20);
      return HELP_POP.textContent.includes("<img src=x onerror=alert(1)>Fake") && !HELP_POP.querySelector("img") && !/\{site\}/.test(HELP_POP.textContent) || HELP_POP.innerHTML;
    } finally { closeHelp(); d.remove(); }
  });
  await check("More opens by keyboard, keeps the box open, and Esc puts focus back on the ?", async () => {
    const d = box(help("clips-editor.script"));
    try {
      const b = d.querySelector(".help-i"); b.focus(); b.click(); await wait(20);
      const sum = HELP_POP.querySelector("details.help-more summary"); sum.focus(); sum.click(); await wait(30);   // (Enter or Space on a summary is a click)
      const opened = sum.parentElement.open && !HELP_POP.dataset.hover;
      document.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", bubbles: true }));
      return opened && HELP_POP.hidden && document.activeElement === b && b.getAttribute("aria-expanded") === "false" || JSON.stringify({ opened, hidden: HELP_POP.hidden, focus: document.activeElement?.className });
    } finally { closeHelp(); d.remove(); }
  });
  await check("⌘K: the empty box is as before, Help comes only once something is typed, last, five at most, never pinned", () => {
    openCommandPalette();
    const k = document.querySelector("#cmdk"), q = k.querySelector(".cmdk-q");
    try {
      const empty = [...k.querySelectorAll(".cmdk-g")].map((g) => g.textContent);
      if (empty.some((g) => /^\W*Help\b/.test(g))) return "Help in the empty box";
      type(q, "timeline");
      const groups = [...k.querySelectorAll(".cmdk-g")].map((g) => g.textContent.trim()), rows = [...k.querySelectorAll(".cmdk-h:not(.cmdk-all)")];
      const last = groups.at(-1) === "Help" && groups.indexOf("Help") === groups.length - 1;
      const pinless = rows.every((r) => !r.querySelector(".cmdk-pin")), all = k.querySelector(".cmdk-all");
      return last && rows.length >= 1 && rows.length <= 5 && pinless && /Timeline/.test(rows[0].textContent) && (!all || /Show all \d+ help answers/.test(all.textContent)) || JSON.stringify({ groups, n: rows.length, pinless });
    } finally { k.close(); }
  });
  await check("⌘K Help: every word typed must be found, any case, Hindi too", () => {
    const was = HELP_INDEX;
    HELP_TEXTS["top-bar.selftest-hindi"] = { id: "top-bar.selftest-hindi", title: "आवाज़ की जाँच", where: "Somewhere", short: "Checks the voice." };
    try {
      HELP_INDEX = null;
      const hi = helpSearch("आवाज़").map((e) => e.id), both = helpSearch("TIMELINE clips").map((e) => e.id), none = helpSearch("timeline zzqq");
      return hi.includes("top-bar.selftest-hindi") && both[0]?.startsWith("clips-editor.") && !none.length || JSON.stringify({ hi, both: both.slice(0, 3), none: none.length });
    } finally { delete HELP_TEXTS["top-bar.selftest-hindi"]; HELP_INDEX = was; }
  });
  await check("⌘K Help: choosing an answer shows it in the box, and Back brings the list with the words still typed", async () => {
    openCommandPalette();
    const k = document.querySelector("#cmdk"), q = k.querySelector(".cmdk-q");
    try {
      type(q, "timeline");
      const was = location.pathname, row = k.querySelector(".cmdk-h:not(.cmdk-all)"); row.click(); await wait(20);
      const ans = k.querySelector(".cmdk-ans"), shown = !ans.hidden && k.querySelector(".cmdk-list").hidden && !!ans.querySelector(".help-short b") && location.pathname === was;
      ans.querySelector("[data-act=back]").click(); await wait(20);
      return shown && ans.hidden && !k.querySelector(".cmdk-list").hidden && q.value === "timeline" && document.activeElement === q && k.open || JSON.stringify({ shown, value: q.value });
    } finally { k.close(); }
  });
  await check("⌘K Help: with no video open, a place inside a video is said in words, not a button; with one open it takes you there", () => {
    const e = HELP_TEXTS["clips-editor.timeline"], none = helpAnswerHtml(e).replace(/<button[^>]*data-act="back"[^>]*>.*?<\/button>/, "");
    const open = helpGoTo(e, { id: "r-selftest", project_id: "p-selftest" }), noVideo = helpGoTo(e, null);
    if (/\{[a-z_]+\}/.test(none)) return "a blank shows as {…}: " + none;
    return /Open a video → Clips editor → Timeline/.test(none) && !/data-act="there"/.test(none) && typeof open?.run === "function" && noVideo?.say && !noVideo.run || JSON.stringify({ none, open });
  });
  await check("⌘K Help: Take me there lights up the ? where it is, and never changes anything", async () => {
    const id = "settings.recently-deleted", d = box(help(id, { vals: { folder: "x" } })), was = location.pathname, saves = [], back = stand(["savePrefs"], [() => saves.push(1)]);
    try {
      if (HELP_TEXTS[id].go) return "pick another text for this check: " + id + " has a go";
      const to = helpGoTo(HELP_TEXTS[id]);
      if (!to?.run) return "no way there: " + JSON.stringify(to);
      to.run(); await wait(30);
      const b = d.querySelector(".help-i");
      return b.classList.contains("help-here") && document.activeElement === b && location.pathname === was && !saves.length || b.className;
    } finally { back(); d.remove(); }
  });
}
