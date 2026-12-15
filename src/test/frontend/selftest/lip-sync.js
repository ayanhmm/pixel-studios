// Page checks: who moves a mouth, and when it stops (2026-12-15). A drawn or 3D character talks only when the scene or its cast
// says so; a narrator's voice alone moves nobody's mouth; a mouth stops at the last sound of its word.
import { base } from "./helpers.js";

const MOUTHS = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 200">${["head", "mouth-closed", "mouth-open"].map((p, i) => `<g id="ps-${p}"><rect x="${10 + i * 12}" y="40" width="8" height="40"/></g>`).join("")}</svg>`;
const WORDS = [{ word: "namaste", start: 0.5, end: 1.4, mouth: [{ at: 0, shape: "B" }, { at: 0.2, shape: "C" }, { at: 0.4, shape: "A" }, { at: 0.6, shape: "D" }], mouth_len: 0.7 }, { word: "doston", start: 1.5, end: 2.2, mouth: [{ at: 0, shape: "C" }], mouth_len: 0.5 }];
const pic = () => ({ url: "data:,", svg: MOUTHS, tags: [], moves: { moves: {} } });
const scene = (cast, layers) => {
  const t = base(), settings = { ...t.settings, cast: { characters: cast } };
  return sceneDoc(t.slots, settings, { place: "", chars: [pic(), pic()], things: [], text: "", narration: "namaste doston", words: WORDS, ...(layers ? { layers } : {}) }, { duration: 4 }).html;
};
// the animation names a mouth part (in the css rules of this scene) runs, per character
const mouthRun = (html, c) => (html.match(new RegExp(`\\.c${c} \\.p-mouth-open\\{[^}]*\\}`)) || [""])[0];

export default async function (check) {
  // (a Characters block whose motion is talk used to make the first character talk to any narration)
  await check("a narrator's voice alone moves no drawn character's mouth; the one the cast names talks (2026-12-15)", () => {
    const blk = TPL().blocks.find((x) => x.kind === "character" && x.motion === "talk")?.id, none = scene([{ block: blk }, {}]), named = scene([{ talks: true, block: blk }, {}]), off = scene([{ talks: false }, { talks: false }]);
    const move = (h, c) => /-mo |-ls\d|-lf\d/.test(mouthRun(h, c));
    return !move(none, 0) && !move(none, 1) && !move(off, 0) && move(named, 0) && !move(named, 1) || JSON.stringify({ none: [move(none, 0), move(none, 1)], off: [move(off, 0)], named: [move(named, 0), move(named, 1)] });
  });

  await check("a scene's own Talks (its layer) names the speaker over the cast (2026-12-15)", () => {
    const h = scene([{}, { talks: true }], { "characters.0": { talks: true }, "characters.1": { talks: false } });
    const move = (c) => /-mo |-ls\d|-lf\d/.test(mouthRun(h, c));
    return move(0) && !move(1) || JSON.stringify([move(0), move(1)]);
  });

  // (2026-12-12, owner: lip sync on by default) with lip sync on, a drawing without lip-sync mouths shows default shapes (-lf);
  // with it off, its open and closed mouth follow the sounds (-ls), not an even flap (-mo)
  await check("a talking drawn mouth with no lip-sync drawings follows the sounds, not an even flap (2026-12-15)", () => {
    const run = mouthRun(scene([{ talks: true, lipsync: false }, {}]), 0), on = mouthRun(scene([{ talks: true }, {}]), 0);
    return /-ls\d+ [\d.]+s step-end/.test(run) && !/-mo /.test(run) && /-lf\d+ [\d.]+s step-end/.test(on) || JSON.stringify({ off: run, on });
  });

  await check("a 3D character speaks only when named, and its mouth stops at the last sound (2026-12-15)", () => {
    const pl = ADDONS["3d-player"];
    if (!pl || typeof p3Plan !== "function") return true;
    const mk = (speaks) => p3Plan({ mv: { moves: {} }, tags: [], said: WORDS, speaks, lipsync: true, motion: "", x: 50, i: 0, start: 0, delay: 0, enter: 0.7, walk: false });
    const yes = mk(true), no = mk(false);
    const first = yes.said[0];
    return yes.said.length === 2 && no.said.length === 0 && Math.abs(first.end - 1.2) < 1e-6 || JSON.stringify({ yes: yes.said, no: no.said });
  });

  await check("a word's mouth ends at its last sound: the mouth is at rest from there to the next word (2026-12-15)", () => {
    const cues = lipCues(WORDS), at = (t) => cues.filter((c) => c.t <= t + 1e-9).at(-1)?.shape;
    return at(1.1) === "D" && at(1.25) === "X" && at(1.45) === "X" && at(1.55) === "C" && at(2.05) === "X" && !cues.some((c) => c.t > 1.2 && c.t < 1.5 && c.shape !== "X") || JSON.stringify(cues);
  });
}
