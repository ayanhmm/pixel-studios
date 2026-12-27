// Page checks: 3D scenes, part 3 (2026-12-26): poses, looks and pointing, things that move by themselves, effects, the camera's film style, ready scenes, undo.
export default async function (check) {
  if (typeof st3Mover === "undefined" || !WD_KITS["blocky-world"]) return;   // (the 3D player or the blocky lands aren't here)
  const world = wdModern({ kit: "blocky-world", seed: 7, size: 32, biome: "meadow", centre: "village" }), cam = { pos: [20, 12, 34], look: [20, 8, 16], fov: 50 };
  const flat = { size: 40, y: () => 5, free: () => true, near: (x, z) => [x, z], way: (a, b) => ({ pts: [a, b], reached: true }) }, near = (a, b, by = 0.02) => Math.abs(a - b) < by;

  await check("a 3D scene without the new parts is kept exactly as before; the new ones are held to their range, and what isn't known is left out", () => {
    const old = st3Clean({ world, cast: [{ image: "img-a", x: 5, z: 5, steps: [{ do: "wave" }] }], props: [{ image: "img-b", x: 5, z: 5 }], shots: [{ from: cam }] }), keys = [...Object.keys(old), ...Object.keys(old.cast[0]), ...Object.keys(old.props[0]), ...Object.keys(old.shots[0])];
    const s = st3Clean({ world, cast: [{ image: "img-a", looks: "speaker", steps: [{ do: "sit", up: 99 }, { do: "look", to: "nobody" }, { do: "point", to: "p1" }] }], props: [{ image: "img-b", steps: [{ do: "go", x: 9, z: 9, up: 99, ahead: 1 }, { do: "fly" }] }], effects: [{ kind: "fire", on: "c1", size: 50 }, { kind: "bomb" }], shots: [{ from: cam, cut: "wipe", look: "warm", blur: "soft", shake: "x", round: 9000, lean: -90 }] });
    const [c, p, e, h] = [s.cast[0], s.props[0], s.effects, s.shots[0]];
    return (!keys.some((k) => ["effects", "looks", "steps", "cut", "look", "blur", "round", "lean"].includes(k) && k !== "steps") && !old.props[0].steps && c.looks === "speaker" && c.steps[0].up === 10 && c.steps[1].to === "camera" && c.steps[2].to === "p1" && p.steps[0].up === 20 && p.steps[0].ahead && p.steps[1].do === "wait" && e.length === 1 && e[0].on === "c1" && e[0].size === 6 && !h.cut && h.look === "warm" && h.blur === "soft" && !h.shake && h.round === 720 && h.lean === -60 && JSON.stringify(st3Clean(s)) === JSON.stringify(s)) || JSON.stringify(s).slice(0, 900);
  });

  await check("a thing goes, flies, spins, grows and falls one after the other, and is hidden until it appears", () => {
    const m = st3Mover({ x: 10, z: 10, up: 0, turn: 0, steps: [{ do: "show", secs: 1 }, { do: "go", x: 20, z: 10, up: 3, pace: 2, secs: 2, ahead: true }, { do: "spin", secs: 1, turns: 0.5 }, { do: "grow", secs: 1, size: 2 }, { do: "tip", secs: 1 }] }, flat), a = m.at(0), b = m.at(3), c = m.at(9);
    return (a.size === 0 && a.pos.join() === "10,5,10" && near(b.pos[0], 20) && near(b.pos[1], 8) && near(b.turn, Math.PI / 2) && near(c.turn, Math.PI * 1.5) && c.size === 2 && near(c.tip, Math.PI / 2) && m.end === 6) || JSON.stringify([a, b, c, m.end]);
  });

  await check("somebody who looks at whoever talks turns to each in turn; a look step goes first until it says ahead; a pose ends when they walk", () => {
    const talk = (t0) => ({ do: "talk", t0, t1: t0 + 1 }), all = new Map([["c1", { steps: [talk(0)] }], ["c2", { steps: [talk(1)] }], ["c3", { steps: [talk(3), talk(6)] }]]);
    const looks = st3Looks({ id: "c1", looks: "speaker" }, { steps: [{ do: "look", to: "camera", t0: 2 }, { do: "look", to: "ahead", t0: 5 }] }, all).map((x) => `${x.t0}:${x.to}`).join(), none = st3Looks({ id: "c1" }, { steps: [] }, all).length;
    const sit = st3Poses([{ do: "sit", t0: 1, t1: 2 }, { do: "talk", t0: 2, t1: 3 }, { do: "walk", t0: 4, t1: 6 }])[0];
    return (looks === "1:c2,2:camera,5:c3" && !none && st3PoseAt(sit, 0.5) === 0 && st3PoseAt(sit, 3) === 1 && st3PoseAt(sit, 5) === 0) || JSON.stringify([looks, none, sit]);
  });

  await check("an effect is the same at a moment however it is reached, waits for its start and stops after its time", () => {
    const e = { kind: "smoke", t0: 1, t1: 2, size: 1, seed: 40 }, at = (t) => JSON.stringify(st3Bits(e, t, () => [0, 0, 0])), first = at(1.8); at(4);
    return (at(0.9) === "[]" && first !== "[]" && at(1.8) === first && at(9) === "[]" && Object.keys(ST3_KINDS).join() === Object.keys(ST3_EFFECTS).join() && Object.keys(ST3_GRADES).join() === Object.keys(ST3_LOOKS).join() && Object.keys(ST3_BLUR).join() === Object.keys(ST3_BLURS).join() && Object.keys(ST3_RAY).join() === Object.keys(ST3_RAYS).join() && Object.keys(ST3_HAND).join() === Object.keys(ST3_SHAKES).join()) || first.slice(0, 200);
  });

  await check("a shot can circle what it looks at, melt into the next or go through black; a plain one is filmed as before", () => {
    const shots = [{ t0: 0, t1: 2 }, { t0: 2, t1: 4, cut: "fade" }, { t0: 4, t1: 6, cut: "black" }], half = st3ShotCam({}, { t0: 0, t1: 2, from: { pos: [0, 2, 4], look: [0, 1, 0], fov: 50 }, round: 90, ease: "even" }, 2), plain = st3ShotCam({}, { t0: 0, t1: 2, from: cam }, 1), melt = st3Between(shots, 1, 2.1), dark = st3Between(shots, 1, 3.95);
    return (near(half.pos[0], 4) && near(half.pos[2], 0) && !("roll" in plain) && plain.pos.join() === cam.pos.join() && melt.old === shots[0] && melt.k > 0.5 && dark.cover === "#000" && dark.dark > 0.8 && st3Between(shots, 0, 1) === null) || JSON.stringify([half, plain, melt, dark]);
  });

  await check("a colour look and a soft background change the picture, and it stays the same however it is reached", async () => {
    const cv = document.createElement("canvas"), box = document.createElement("div"); box.append(cv); const shot = (more) => ({ secs: 1, from: cam, ...more });
    const stage = await st3Stage(cv, st3Play({ world, cast: [], effects: [{ kind: "fire", x: 20, z: 24 }], shots: [shot(), shot({ look: "grey" }), shot({ blur: "strong" })] }), 90, 160), at = (t) => { stage.show(t); return cv.toDataURL(); };
    try { const a = at(0.5), b = at(1.5), c = at(2.5), again = at(1.5), px = document.createElement("canvas"); px.width = 90; px.height = 160; const g = px.getContext("2d"); stage.show(1.5); g.drawImage(cv, 0, 0); const [r, q] = g.getImageData(45, 120, 1, 1).data; return (new Set([a, b, c]).size === 3 && b === again && Math.abs(r - q) < 3) || `pictures ${r} ${q}`; } finally { stage.dispose(); }
  });

  await check("somebody who rides goes where the thing goes, faces where it goes, sits on its top, and stands beside it once off; two who ride each other don't", () => {
    const thing = st3Mover({ x: 10, z: 10, up: 0, turn: 0, steps: [{ do: "go", x: 20, z: 10, pace: 2, secs: 2, ahead: true }] }, flat), plans = new Map(), movers = new Map([["p1", thing]]), one = { id: "c1", x: 9, z: 11, turn: 0, steps: [{ do: "ride", on: "p1", how: "sit", up: 2, side: 1, secs: 0.5 }, { do: "wait", secs: 2 }, { do: "off", secs: 0.5 }] };
    const seats = st3Seats(null, [one], plans, movers), p = st3Plan(one, flat, () => [0, 0, 0], () => null, seats), on = p.place(2.4), off = p.place(5); plans.set("c1", p);
    const ring = st3Riders([{ id: "c1", steps: [{ do: "ride", on: "c2" }] }, { id: "c2", steps: [{ do: "ride", on: "c1" }] }, { id: "c3", steps: [] }]), chain = st3Riders([{ id: "c1", steps: [{ do: "ride", on: "c2" }] }, { id: "c2", steps: [] }]).order.map((c) => c.id).join();
    return (near(on[0], 20) && near(on[1], 7) && near(on[2], 9) && near(p.facing(2.4), Math.PI / 2) && near(off[1], 5) && Math.hypot(off[0] - 20, off[2] - 10) > 1 && p.place(0).join() === "9,5,11" && [...ring.loop].join() === "c1,c2" && chain === "c2,c1" && st3StepOf({ do: "ride", on: "c2" }).how === "astride") || JSON.stringify([on, off, p.facing(2.4), [...ring.loop], chain]);
  });

  if (typeof sc3Desk === "undefined") return;   // (the maker isn't here)
  await check("the 3D scene desk: every step has its button, a ready scene fills it, and Undo and Redo go back and forth", async () => {
    const shown = SC3_STEP_GROUPS.flatMap(([, l]) => l).sort().join() === Object.keys(ST3_DO).sort().join(); if (!shown) return "steps without a button";
    const D = sc3Desk(), until = async (ok) => { for (let i = 0; i < 80 && !ok(); i++) await new Promise((r) => setTimeout(r, 100)); return ok(); }, root = document.querySelector("#modal-body");
    try {
      if (!await until(() => D.stage)) return "no town"; D.tab = "effects"; D.redraw(); root.querySelector('[data-addeffect="fire"]').click(); await until(() => !root.querySelector(".s3-undo").disabled);
      const added = D.scene.effects?.length; root.querySelector(".s3-undo").click(); const gone = !D.scene.effects; root.querySelector(".s3-redo").click(); const back = D.scene.effects?.[0]?.kind;
      return (added === 1 && gone && back === "fire" && Object.values(SC3_READY).every(([, , many, make]) => { const p = make({ name: "A" }, { name: "B" }, { name: "T", thing: "x" }); return p.cast.length === many && p.shots.length && p.cast.every((c) => c.steps.every((s) => ST3_DO[s.do])) && p.effects?.every((e) => ST3_EFFECTS[e.kind]) !== false && p.shots.every((s) => SC3_FRAMES[s.show]); })) || JSON.stringify([added, gone, back]);
    } finally { MODAL.dirty = false; document.querySelector("#modal").close(); }
  });

  await check("a plan's shot of everyone needs no name; a close-up of nobody is refused", () => {
    const stage = { planOf: () => ({ tall: 2 }), whereIs: () => [20, 5, 20], S: { w: world } }, asked = [], known = (n) => { asked.push(n); throw new Error("asked"); }, of = (s) => { try { sc3PlanShots({ cast: [{ name: "Asha" }], shots: [s] }, stage, known, () => 0); return ""; } catch (e) { return e.message; } };
    return (of({ show: "all" }) === "asked" && asked.join() === "Asha" && /needs who/.test(of({ show: "close" }))) || JSON.stringify([asked, of({ show: "close" })]);
  });
}
