// Page checks (2026-12-29): subtitles that break where a speaker pauses (the same groups drawn and measured), and the
// overview sheet that draws a scene from its layout before it is made.
import { base, stand, wait } from "./helpers.js";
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

  await check("the overview sheet shows made scenes as Made, unmade and out-of-date ones as a Preview, and one that fails says why without stopping the rest", async () => {
    const r = { id: "r-osh", title: "Sheet", format: "vertical", clips: [{ id: "a", narration: "made", file: "a.mp4", duration: 4 }, { id: "b", narration: "not made" }, { id: "c", narration: "old", file: "c.mp4", duration: 4 }, { id: "d", narration: "breaks" }, { id: "e", narration: "site clip, not made" }] };
    const frames = (n) => [0, 1, 2, 3].map((i) => { const cv = document.createElement("canvas"); cv.width = 220; cv.height = 390; cv.getContext("2d").fillStyle = `rgb(${n * 40},${i * 50},90)`; cv.getContext("2d").fillRect(0, 0, 220, 390); cv.at = i + 0.5; return cv; });
    const asked = [], back = stand(["sceneParts", "sceneCurrent", "clipFrames", "layoutFrames"], [
      (_, c) => c.id === "a" || c.id === "e" ? null : { slots: {}, settings: {}, content: {}, duration: 4 }, () => false,
      async (c) => { asked.push(`clip:${c.id}`); return frames(1); },
      async (_, c) => { asked.push(`layout:${c.id}`); if (c.id === "d") throw new Error("its picture is missing"); return frames(2); }]);
    try {
      const done = overviewSheet(r); await wait(30); await done;
      const row = (id) => $(`.osh-row[data-clip="${id}"]`, $("#modal-body")), tag = (id) => row(id).querySelector(".osh-tag")?.textContent || "", pics = (id) => row(id).querySelectorAll("canvas").length;
      const got = { tags: ["a", "b", "c", "d", "e"].map(tag), pics: ["a", "b", "c", "d"].map(pics), d: row("d").textContent.includes("its picture is missing"), e: row("e").textContent.includes("Make this scene"), asked: asked.sort().join(), save: !$(".osh-save", $("#modal-body")).disabled };
      return (got.tags.join() === "Made,Preview,Preview,Preview," && got.pics.join() === "4,4,4,0" && got.d && got.e && got.asked === "clip:a,layout:b,layout:c,layout:d" && got.save) || JSON.stringify(got);
    } finally { back(); if ($("#modal").open) $("#modal").close(); }
  });
  await check("a preview is drawn from the scene's layout, with its subtitles, at the same four moments as a made clip; the cover maker's still is the same drawing without them", async () => {
    const c = { id: "c-osh", template_effective: (S.templates || [])[0]?.id || "story-card", narration: "Words that show as subtitles" }, r = { id: "r-osh2", title: "Self", format: "vertical", clips: [c] };
    if (!sceneParts(r, c)) return "the sample scene has no layout";
    const fs = await layoutFrames(r, c), doc = await stillDoc(r, c, { subtitles: true }), plain = await stillDoc(r, c);
    const lit = (cv) => { const d = cv.getContext("2d").getImageData(0, 0, cv.width, cv.height).data; let k = 0; for (let i = 0; i < d.length; i += 4 * 53) if (d[i] + d[i + 1] + d[i + 2] > 30) k++; return k; };
    const cm = ADDONS["cover-maker"], moments = ovMoments(Number(sceneSecs(c)) || doc.duration).map((x) => x.toFixed(2)).join();
    const got = { n: fs?.length, w: fs?.[0]?.width, lit: fs?.map(lit).every((x) => x > 0), at: fs?.map((x) => x.at.toFixed(2)).join() === moments, subs: /class="cap /.test(doc.html) && !/class="cap /.test(plain.html), cover: !cm || cm.sceneStill === sceneStill };
    return (got.n === 4 && got.w === 220 && got.lit && got.at && got.subs && got.cover) || JSON.stringify(got);
  });
}
