// Page checks: the paged search of pictures and sounds (2026-12-28). The page's search and the studio's answer every
// case in search-cases.json the same way (the studio's side: unit test MediaFindTest), the studio answers a page with
// its total, a late answer is dropped, and when the studio can't be reached the Library says so calmly.
import { wait } from "./helpers.js";
export default async function (check) {
  if (typeof mediaFind === "undefined") return;
  const cases = await fetch("/selftest/search-cases.json").then((r) => r.json()).catch(() => null);
  await check("the page reads every word case in search-cases.json as the studio does: -word, not word, Hindi, other spaces", () => {
    if (!cases) return "no search-cases.json";
    const wrong = cases.words.filter((c) => wordsMatch(c.q, c.text) !== c.match);
    return !wrong.length || JSON.stringify(wrong);
  });
  await check("the page reads what a picture and a sound say as the studio does (names, other names, where from, kind, tags)", () => {
    if (!cases) return "no search-cases.json";
    const textOf = { images: imgSearchText, audio: audSearchText };
    const wrong = cases.finds.filter((f) => JSON.stringify(cases.items[f.list].filter((x) => wordsMatch(f.q, textOf[f.list](x))).map((x) => x.id)) !== JSON.stringify(f.ids));
    return !wrong.length || JSON.stringify(wrong);
  });
  await check("the studio answers a page of 40 with the total, and the same pictures the page's own search finds", async () => {
    const all = (S.images || []).filter((x) => !x.hidden), d = await mediaFind("images", { q: "" });
    if (!d) return "no answer";
    const word = String(all[0]?.name || "").split(/\s+/)[0] || "", got = await mediaFind("images", { q: word, fields: "ids", per: 2000 });
    const here = all.filter((x) => wordsMatch(word, imgSearchText(x))).map((x) => x.id).sort();
    return (d.total === all.length && d.items.length === Math.min(40, all.length) && JSON.stringify([...got.items].sort()) === JSON.stringify(here)) || JSON.stringify({ total: d.total, all: all.length, got: got?.items.length, here: here.length });
  });
  await check("an answer that comes after a newer ask is dropped", async () => {
    const a = mediaFind("images", { q: "a" }, "selftest-late"), b = mediaFind("images", { q: "b" }, "selftest-late");
    const [ra, rb] = await Promise.all([a, b]);
    return (ra === undefined && rb && Array.isArray(rb.items)) || JSON.stringify({ ra: typeof ra, rb: typeof rb });
  });
  await check("when the studio can't be reached, the Library's word search keeps the page's own match and says so calmly", async () => {
    const real = window.fetch, list = (S.images || []).slice(0, 30);
    window.fetch = (u, o) => String(u).includes("/find") ? Promise.reject(new TypeError("offline")) : real(u, o);
    try {
      SEARCH.img = "zz-nothing-has-this " + Date.now(); delete WORDS.img;
      const shown = byWords("img", list, imgSearchText);
      for (let i = 0; i < 40 && !WORDS.img?.away; i++) await wait(25);
      return (shown.length === 0 && WORDS.img.away && wordsNote("img").includes("be reached just now")) || JSON.stringify({ n: shown.length, away: WORDS.img?.away });
    } finally { window.fetch = real; SEARCH.img = ""; delete WORDS.img; }
  });
}
