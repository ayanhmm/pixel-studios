// Page checks: 3D scenes, part 2 (2026-12-26): things people hold, give and drop; a scene fitted to its voice; shots that may look wrong.
export default async function (check) {
  if (typeof st3Carry === "undefined" || !WD_KITS["blocky-world"]) return;   // (the 3D player or the blocky lands aren't here)
  const cam = { pos: [20, 12, 34], look: [20, 8, 16], fov: 50 }, world = wdModern({ kit: "blocky-world", seed: 7, size: 32, biome: "meadow", centre: "village" });

  await check("a 3D scene's things are kept, and one without any is kept exactly as before", () => {
    const old = st3Clean({ world, cast: [{ image: "img-a", x: 5, z: 5, steps: [{ do: "wave" }] }], shots: [{ from: cam }] });
    const s = st3Clean({ world, cast: [{ image: "img-a", x: 5, z: 5, steps: [{ do: "hold", prop: "p1" }] }], props: [{ image: "img-b", x: 6, z: "x", up: 99, scale: 99 }, { name: "no model" }], shots: [] }), p = s.props?.[0];
    return (!("props" in old) && !("props" in st3Play(old)) && s.props.length === 1 && p.id === "p1" && p.up === 20 && p.z === 24 && s.cast[0].steps[0].prop === "p1" && JSON.stringify(st3Clean(s)) === JSON.stringify(s)) || JSON.stringify([old, s]).slice(0, 700);
  });

  await check("a thing goes from the ground to a hand, to another person and down again; what can't be done is said", () => {
    const step = (d, t0, more = {}) => ({ do: d, t0, t1: t0 + 1, prop: "p1", ...more }), who = (id, steps) => ({ id, name: id.toUpperCase(), plan: { steps } });
    const c = st3Carry([who("a", [step("hold", 0), step("give", 2, { to: "b" }), step("drop", 6)]), who("b", [step("drop", 4)])], [{ id: "p1", name: "Coin" }]);
    const way = c.moves.get("p1").map((m) => `${m.by}:${m.to}`).join(), arm = c.arms.get("a")[0];
    return (way === "a:hand,b:hand,b:ground" && arm.t1 === 3 && arm.hand === "r" && c.wrong.length === 1 && c.wrong[0].who === "a" && c.wrong[0].step === 2 && /Coin/.test(c.wrong[0].text)) || JSON.stringify([way, arm, c.wrong]);
  });

  if (typeof sc3Stretch === "undefined") return;   // (the 3D scene maker isn't here)
  await check("steps fitted to a voice fill it: what has a word starts on it, gestures keep their length, the last ends with the scene", () => {
    const got = sc3Stretch([{ kind: "talk", secs: 1 }, { kind: "nod", secs: 1 }, { kind: "talk", secs: 1, at: 4 }, { kind: "talk", secs: 9, together: true }], 10);
    return JSON.stringify(got) === "[3,1,6,54]" || JSON.stringify(got);
  });

  await check("a scene fitted to a voice lasts as long as it, cuts in its pauses, and names the words that are never said", () => {
    const said = "The bread is hot. Come and buy the bread now, my friend!".split(" ").map((word, i) => ({ word, start: i * 0.5, end: i * 0.5 + 0.4 })), scene = st3Clean({ world, cast: [], shots: [{ secs: 1, from: cam }, { secs: 1, from: cam }, { secs: 1, from: cam, word: "cake" }] });
    const { scene: s, missing } = sc3Fit(scene, { plans: new Map() }, said, 6), all = s.shots.reduce((n, x) => n + x.secs, 0);
    return (Math.abs(all - 6) < 0.05 && Math.abs(s.shots[0].secs - 2) < 0.01 && missing.join() === "cake" && scene.shots[0].secs === 1) || JSON.stringify([s.shots.map((x) => x.secs), missing]);
  });

  await check("a head cut off at the edge and somebody talking with their back to the camera are warned about; a good shot isn't", async () => {
    const { THREE } = await PS3D.lib(await PS3D.fetchSrcs());
    const camera = new THREE.PerspectiveCamera(50, 9 / 16, 0.1, 100), scene = new THREE.Scene(), root = new THREE.Group(); let turn = 0;
    const plan = { steps: [{ do: "talk", t0: 0, t1: 9 }], walks: [], facing: () => turn }, look = (x) => { camera.position.set(x, 1.4, 4); camera.rotation.set(0, 0, 0); };
    const stage = { S: { THREE, scene, camera }, cast: [{ id: "c1", root, tall: 1.6, plan }], shots: [{ t0: 0, t1: 2 }], whereIs: () => [0, 0, 0], show: () => {} }, kinds = () => sc3Checks(stage, { cast: [{ id: "c1", name: "Asha" }] }).map((w) => w.kind).join();
    look(0); const good = kinds(); turn = Math.PI; const away = kinds(); turn = 0; look(1.05); const edge = kinds();
    return (good === "" && away === "away" && edge === "edge") || JSON.stringify({ good, away, edge });
  });
}
