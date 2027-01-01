// Page checks: the Warnings tab and the studio's warnings about the whole video (2026-12-15). The studio's answer is stood in for.
import { stand } from "./helpers.js";

export default async function (check) {
  const asked = [];
  const answer = { warnings: [
    { scene: "Whole video", scene_id: "", kind: "Cover", text: "It has no cover (the design of its thumbnail): add one, so it has a thumbnail." },
    { scene: "Clip 1", scene_id: "c-1", kind: "Left out", text: "Its video file is missing." }] };
  const back = stand(["fetch"], [async (u) => { asked.push(String(u)); return { json: async () => answer }; }]);
  try {
    const list = await reelWarnings({ id: "r-selftest", title: "T", clips: [] });
    await check("the tab shows the studio's cover warning for the owner", () => list.some((w) => w.kind === "Cover" && w.scene === "Whole video" && /no cover/.test(w.text)) || JSON.stringify(list));
    // (2027-01-01) the studio now works out a scene's warnings too (one list in a config file): the page asks once, for all, and keeps
    // a scene's only while that scene is in the video, so nothing shows twice
    await check("the studio's warnings are asked for once, and a scene's shows only while the scene is in the video, never twice", () => list.length === 1 && asked.length === 1 && !/only=video/.test(asked[0]) || JSON.stringify({ list, asked }));
    const got = await reelAlerts({ id: "r-selftest", title: "T", clips: [], alerts: { off: ["|Cover"] } });
    await check("a kind of alert the owner turned off is listed apart, not shown", () => got.on.length === 0 && got.off.length === 1 || JSON.stringify(got));
  } finally { back(); }
}
