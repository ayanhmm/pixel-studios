// Page checks: 3D scenes' sounds (2026-12-28): a scene made before sounds existed stays quiet; a new one plays its steps' and effects' sounds with the scene's other
// timed sounds (the ones the video is mixed with), a movement's own sounds included; the desk has a Sound box on each step and the switch by ▶.
import { wait, draw, base } from "./helpers.js";
export default async function (check) {
  if (typeof st3Sounds === "undefined" || !WD_KITS["blocky-world"]) return;   // (the 3D player or the blocky lands aren't here)
  const cam = { pos: [20, 12, 34], look: [20, 8, 16], fov: 50 }, world = wdModern({ kit: "blocky-world", seed: 7, size: 32, biome: "meadow", centre: "village" });
  // a sound and a picture of the studio's own, or stand-ins while these checks run (a studio with none must still give every result)
  const was = { audio: S.audio, images: S.images };
  const audio = (S.audio || []).find((a) => a.kind !== "voice") || { id: "selftest-sound", name: "Test sound", kind: "effect", duration: 1, file: "selftest.wav", url: "selftest.wav" };
  const model = (S.images || []).find((x) => x.model) || (S.images || [])[0] || { id: "selftest-picture", name: "Test picture", file: "selftest.png", url: "selftest.png", tags: [] };
  if (!(S.audio || []).includes(audio)) S.audio = [...(S.audio || []), audio];
  if (!(S.images || []).includes(model)) S.images = [...(S.images || []), model];
  try {
  const scene = (more) => ({ world, cast: [{ image: model.id, x: 10, z: 10, steps: [{ do: "wait", secs: 1 }, { do: "jump", sound: { audio: audio.id } }] }], effects: [{ kind: "fire", x: 5, z: 5, start: 0.5, secs: 2, sound: { audio: audio.id } }], shots: [{ secs: 4, from: cam }], ...more });
  const heard = (stage3d) => draw(base().slots, base().settings, { stage3d }).moveSfx || [];
  await check("a 3D scene made before sounds existed is drawn and heard exactly as before: no sounds, and nothing added to it", () => {
    const old = scene(), was = JSON.stringify(old), got = heard(old);
    return (!got.length && JSON.stringify(old) === was && !("sounds" in st3Clean(old))) || JSON.stringify(got);
  });
  await check("a 3D scene with its sounds on gives its steps' and effects' sounds to the video's timed sounds: a jump's once, a fire's in a loop", () => {
    const got = heard(scene({ sounds: true })), jump = got.find((x) => !x.loop), fire = got.find((x) => x.loop);
    return (got.length === 2 && Math.abs(jump.at - 1) < 0.02 && Math.abs(fire.at - 0.5) < 0.02 && Math.abs(fire.secs - 2) < 0.02) || JSON.stringify(got);
  });
  await check("the 3D scene desk has a Sound box on a step, and a switch by ▶ that shows the scene's own setting", async () => {
    ADDONS["3d-scenes"].build({ scene: { world, cast: [{ image: model.id, x: 10, z: 10, steps: [{ do: "wave" }] }], shots: [{ secs: 2, from: cam }], sounds: true }, tab: "cast" }); const root = () => document.querySelector("#modal-body"), till = async (f) => { for (let i = 0; i < 100 && !f(); i++) await wait(100); return f(); };
    try {
      if (!(await till(() => root().querySelector(".s3-cv")))) return "no picture: " + root().querySelector(".s3-note")?.textContent;
      await wait(50); const sw = root().querySelector(".s3-sounds"), box = root().querySelector(".s3-step .s3-sound");
      return (sw?.matches('[role="switch"]') && sw.checked && box && box.value === "" && [...box.options].some((o) => o.value === "none") && [...box.options].some((o) => o.value === "pick")) || JSON.stringify({ sw: !!sw, on: sw?.checked, box: box?.value });
    } finally { MODAL.dirty = false; document.querySelector("#modal").close(); await wait(50); }
  });
  } finally { S.audio = was.audio; S.images = was.images; }
}
