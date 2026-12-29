// Page checks (2026-12-29): subtitles that break where a speaker pauses (the same groups drawn and measured).
import { base } from "./helpers.js";
export default async function (check) {
  const said = (text, gapsAfter = []) => { let t = 0.2; return text.split(/\s+/).filter(Boolean).map((w, i) => { const x = { word: w, start: t, end: t + 0.3 }; t += 0.4 + (gapsAfter.includes(i) ? 0.7 : 0); return x; }); };
  const groups = (text, motion = "subtitles", gaps) => captionGroups(said(text, gaps), motion).map((g) => g.map((w) => w.word).join(" "));

  await check("subtitles break after a sentence's end and after commas, not in the middle of a phrase", () => {
    const g = groups("The king rode out at dawn. His army followed him, singing old songs of war.");
    return (g[0] === "The king rode out at dawn." && g.some((x) => x.endsWith("him,")) && g.every((x) => x.split(" ").length <= 6)) || JSON.stringify(g);
  });
  await check("Hindi subtitles break after the danda", () => {
    const g = groups("राजा सुबह निकला। उसकी सेना पीछे चली।");
    return (g.length === 2 && g[0] === "राजा सुबह निकला।") || JSON.stringify(g);
  });
  await check("with no punctuation the groups are even, and no word is left alone", () => {
    const seven = groups("one two three four five six seven"), thirteen = groups("a b c d e f g h i j k l m");
    const sizes = (g) => g.map((x) => x.split(" ").length);
    return (Math.min(...sizes(seven)) >= 3 && Math.min(...sizes(thirteen)) >= 4 && Math.max(...sizes(thirteen)) <= 6) || JSON.stringify([seven, thirteen]);
  });
  await check("a clear gap in the timings is a place to break, and karaoke keeps five words at most", () => {
    const g = groups("one two three four five six seven eight nine", "subtitles", [4]), k = groups("Run! The river is rising fast and the bridge is gone now", "karaoke");
    return (g[0] === "one two three four five" && k[0] === "Run!" && k.every((x) => x.split(" ").length <= 5)) || JSON.stringify([g, k]);
  });
  await check("the words and their times are kept as they were, only grouped", () => {
    const w = said("This is one long line of words without any stops in it at all"), flat = captionGroups(w, "subtitles").flat();
    return (flat.length === w.length && flat.every((x, i) => x === w[i])) || "words changed";
  });
  await check("the scene draws the same groups of words it measures (custom captions and every caption motion)", () => {
    const t = base(), cap = (TPL().blocks || []).filter((b) => b.kind === "captions" && b.motion !== "none"), bad = [];
    const text = "Once upon a time, a small bird lived by the river. It sang every morning.";
    for (const b of cap) {
      const html = sceneDoc({ ...t.slots, captions: b.id }, t.settings, { place: "", chars: [], things: [], text: "", narration: "", captionText: text }, { duration: 6 }).html;
      const box = document.createElement("div"); box.innerHTML = html;
      const drawn = [...box.querySelectorAll(".cap .g")].map((g) => g.textContent.replace(/\s+/g, " ").trim()), want = captionGroups(spreadWords(text, 6), b.motion).map((g) => g.map((w) => w.word).join(" "));
      if (drawn.join("|") !== want.join("|")) bad.push(`${b.motion}: ${JSON.stringify([drawn, want])}`);
    }
    return (cap.length && !bad.length) || bad.join("; ") || "no caption blocks";
  });
}
