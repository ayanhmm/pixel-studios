// 3D scenes: the desk's Ready scenes tab (2026-12-26): whole little scenes to start from. Pick who plays them and press one: steps, shots, effects and light are set, and everything can be changed
// after. Each is a plan in words (scene-plan.js), so it is framed on whatever town is open. Names start with sc3.
/** id: [its name, what happens, how many people, its plan(A, B, thing)]. thing: true in the 5th place when it needs one. */
const SC3_PLANS = {   // (2027-01-02) each ready scene's plan(A, B, thing), by its id; its name, what happens, how many play it and whether it needs a thing: resources/configs/lists/3d-ready-scenes.json
  meet: (A, B) => ({ time: "morning",
    cast: [{ ...A, x: 40, z: 78, looks: "speaker", steps: [{ do: "look", to: B.name }, { do: "walk", beside: B.name }, { do: "face", feel: "smile" }, { do: "wave" }, { do: "talk", secs: 3 }, { do: "nod" }] }, { ...B, x: 55, z: 74, turn: -40, looks: "speaker", steps: [{ do: "wait", secs: 1.6 }, { do: "turn", to: A.name }, { do: "face", feel: "smile" }, { do: "wave" }, { do: "wait", secs: 2.6 }, { do: "talk", secs: 3 }] }],
    shots: [{ secs: 3, who: B.name, show: "all", push: true }, { secs: 3, who: A.name, show: "half", blur: "soft" }, { secs: 2.4, who: A.name, show: "close", blur: "strong" }, { secs: 3.4, who: B.name, show: "half", blur: "soft", push: true }] }),
  gift: (A, B, thing) => ({ time: "golden", things: [{ ...thing, fit: 0.75, x: 42, z: 77 }],
    cast: [{ ...A, x: 34, z: 76, steps: [{ do: "walk", x: 40, z: 76.5 }, { do: "hold", thing: thing.name }, { do: "face", feel: "smile" }, { do: "walk", beside: B.name }, { do: "give", thing: thing.name, to: B.name }, { do: "talk", secs: 2 }] }, { ...B, x: 56, z: 77, turn: -70, looks: "speaker", steps: [{ do: "look", to: A.name }, { do: "wait", secs: 5.4 }, { do: "face", feel: "surprised" }, { do: "wait", secs: 1.6 }, { do: "face", feel: "smile" }, { do: "jump" }] }],
    effects: [{ kind: "hearts", on: B.name, start: 7.6, secs: 4 }], shots: [{ secs: 3.4, who: A.name, show: "full" }, { secs: 4, who: B.name, show: "all", push: true }, { secs: 3.4, who: B.name, show: "half", blur: "soft", look: "warm" }] }),
  chase: (A, B) => ({ time: "noon",
    cast: [{ ...A, x: 24, z: 74, steps: [{ do: "face", feel: "worried" }, { do: "walk", x: 78, z: 78, pace: "run" }, { do: "walk", x: 46, z: 88, pace: "run" }, { do: "turn", to: B.name }] }, { ...B, x: 14, z: 72, steps: [{ do: "face", feel: "angry" }, { do: "wait", secs: 0.5 }, { do: "walk", x: 70, z: 77, pace: "run" }, { do: "walk", x: 54, z: 85, pace: "run" }, { do: "point", to: A.name }] }],
    effects: [{ kind: "dust", on: A.name, start: 0.2 }, { kind: "dust", on: B.name, start: 0.8 }], shots: [{ secs: 2.6, who: A.name, show: "full", shake: "strong" }, { secs: 2.4, who: B.name, show: "half", shake: "strong", lean: 6 }, { secs: 4.4, who: A.name, show: "far", shake: "light" }] }),
  magic: (A, B) => ({ time: "evening",
    cast: [{ ...A, x: 50, z: 72, steps: [{ do: "wait", secs: 2.6 }, { do: "show", secs: 0.4 }, { do: "face", feel: "smile" }, { do: "bow" }, { do: "talk", secs: 3 }] }, { ...B, x: 60, z: 76, looks: "speaker", steps: [{ do: "look", to: "left" }, { do: "wait", secs: 2.4 }, { do: "turn", to: A.name }, { do: "face", feel: "surprised" }, { do: "jump" }, { do: "look", to: A.name }] }],
    effects: [{ kind: "burst", x: 50, z: 72, start: 2.5, size: 1.4 }, { kind: "sparkles", x: 50, z: 72, start: 1, secs: 4 }, { kind: "smoke", x: 50, z: 72, start: 2.6, secs: 0.8 }],
    shots: [{ secs: 2.4, who: B.name, show: "full", push: true }, { secs: 3, who: B.name, show: "all", shake: "light", cut: "white" }, { secs: 3.4, who: A.name, show: "low", blur: "soft" }] }),
  fireside: (A, B) => ({ time: "night",
    cast: [{ ...A, x: 46.5, z: 76, turn: 50, steps: [{ do: "sit", secs: 0.3, up: 0 }, { do: "look", to: B.name }, { do: "talk", secs: 6 }, { do: "face", feel: "smile" }] }, { ...B, x: 54.5, z: 76, turn: -50, looks: "speaker", steps: [{ do: "sit", secs: 0.3, up: 0 }, { do: "wait", secs: 3 }, { do: "nod" }, { do: "face", feel: "surprised" }] }],
    effects: [{ kind: "fire", x: 50.5, z: 79.5, size: 0.8 }, { kind: "fireflies", x: 51, z: 70 }], shots: [{ secs: 3.6, who: A.name, show: "all", push: true, cut: "black" }, { secs: 3.4, who: A.name, show: "close", blur: "strong", look: "warm", cut: "fade" }, { secs: 3, who: B.name, show: "half", blur: "soft", look: "warm", cut: "fade" }] }),
  ride: (A, B, thing) => ({ time: "golden", things: [{ ...thing, big: 2.3, x: 40, z: 77, turn: 90, steps: [{ do: "wait", secs: 3.6 }, { do: "go", x: 78, z: 79, ahead: true, secs: 7 }] }],
    cast: [{ ...A, x: 27, z: 84, steps: [{ do: "look", to: thing.name }, { do: "walk", x: 38, z: 81.5, secs: 1.9 }, { do: "ride", on: thing.name }, { do: "face", feel: "smile" }, { do: "look", to: "ahead" }, { do: "wait", secs: 1.6 }, { do: "look", to: "camera" }, { do: "wait", secs: 1 }, { do: "wave" }] }],
    effects: [{ kind: "dust", on: thing.name, start: 3.6, size: 0.7 }], shots: [{ secs: 3.8, who: A.name, show: "far", push: true }, { secs: 3, who: A.name, show: "full" }, { secs: 3.8, who: A.name, show: "half", blur: "soft", look: "warm" }] }),
  party: (A, B) => ({ time: "golden",
    cast: [{ ...A, x: 46, z: 76, steps: [{ do: "face", feel: "smile" }, { do: "jump" }, { do: "wave" }, { do: "jump" }, { do: "jump" }] }, { ...B, x: 54, z: 76, steps: [{ do: "face", feel: "smile" }, { do: "wait", secs: 0.4 }, { do: "jump" }, { do: "jump" }, { do: "wave" }, { do: "jump" }] }],
    effects: [{ kind: "confetti", x: 43, z: 74, start: 0.3 }, { kind: "confetti", x: 57, z: 74, start: 1.6 }, { kind: "petals", x: 50, z: 76 }], shots: [{ secs: 4.4, who: A.name, show: "all", round: 70, look: "bright" }, { secs: 2.4, who: B.name, show: "low", look: "bright" }] }),
  alone: (A) => ({ time: "evening",
    cast: [{ ...A, x: 34, z: 78, steps: [{ do: "face", feel: "worried" }, { do: "walk", x: 50, z: 74, pace: "stroll" }, { do: "turn", to: "camera" }, { do: "sit", up: 0 }, { do: "look", to: "left", secs: 1.2 }, { do: "wait", secs: 0.6 }, { do: "look", to: "ahead" }, { do: "shake" }] }],
    effects: [{ kind: "leaves", x: 50, z: 76 }], shots: [{ secs: 4, who: A.name, show: "far", look: "cold" }, { secs: 4.4, who: A.name, show: "half", blur: "soft", look: "cold", push: true, cut: "fade" }, { secs: 2.6, who: A.name, show: "close", blur: "strong", look: "cold", cut: "fade" }] }),
};
const SC3_READY = Object.fromEntries(Object.entries(wdList("3d-ready-scenes", "scenes")).filter(([k]) => SC3_PLANS[k]).map(([k, s]) => [k, s.thing ? [s.name, s.what, s.people, SC3_PLANS[k], true] : [s.name, s.what, s.people, SC3_PLANS[k]]]));
/** The plan of a ready scene for {ready: its id, cast: who plays (character, name), things: the thing}: Auto-pilot asks for one this way. Its own time, shots or effects go over the ready ones. */
function sc3ReadyPlan({ ready, ...plan }) {
  const [name, , many, make, thing] = SC3_READY[ready] || []; if (!make) throw new Error(`There is no ready scene “${ready}”.`); const who = (plan.cast || []).map(({ character, name: n }) => ({ character, name: n })), t = plan.things?.[0];
  if (who.length < many) throw new Error(`“${name}” needs ${many} characters.`); if (thing && !t) throw new Error(`“${name}” needs a thing.`);
  const own = make(who[0], who[1], t && { thing: t.thing, name: t.name }); return { ...own, ...Object.fromEntries(Object.entries(plan).filter(([k, v]) => !["cast", "things"].includes(k) && (Array.isArray(v) ? v.length : v))) };
}
function sc3ReadyHtml(D) {
  const people = wdLibrary().filter((x) => (x.tags || []).some((t) => /character/.test(t))), lib = wdLibrary().filter((x) => !people.includes(x) || (x.tags || []).some((t) => /animal/.test(t))), names = (l) => l.map((x) => [x.id, x.name]), R = D.ready ||= { a: D.scene.cast[0]?.image || people[0]?.id || "", b: D.scene.cast[1]?.image || people[1]?.id || people[0]?.id || "", thing: D.scene.props?.[0]?.image || lib[0]?.id || "" };
  if (!people.length) return `<div class="s3-none"><b>You need a 3D character first</b><div class="muted">Build one in Blocky art or Basic art, under Characters. Then a ready scene is one click.</div></div>`;
  return `<div class="s3-sec"><div class="s3-lab">Who plays it</div><div class="s3-fields">${sc3Pick("s3-ra", "First", names(people), R.a)}${sc3Pick("s3-rb", "Second", names(people), R.b)}${lib.length ? sc3Pick("s3-rt", "The thing", names(lib), R.thing) : ""}</div></div>
    <div class="s3-sec"><div class="s3-lab">Press one to start from it</div><div class="s3-readies">${Object.entries(SC3_READY).map(([k, [name, says, many, , thing]]) => `<button type="button" class="s3-ready" data-ready="${k}" ${thing && !lib.length ? "disabled" : ""}><b>${esc(name)}</b><span class="muted">${esc(says)}</span><span class="muted s3-say">${many === 1 ? "One person" : "Two people"}${thing ? " and a thing" : ""}</span></button>`).join("")}</div>
      <div class="muted s3-say">It happens in the town you picked. It takes the place of the people, things, effects and shots here now; Undo brings them back.</div></div>`;
}
function sc3ReadyWire(D, root) {
  for (const [sel, key] of [[".s3-ra", "a"], [".s3-rb", "b"], [".s3-rt", "thing"]]) { const el = $(sel, root); if (el) el.onchange = () => { D.ready[key] = el.value; }; }
  $$("[data-ready]", root).forEach((b) => { b.onclick = async () => {
    const [, , , make] = SC3_READY[b.dataset.ready], one = (id) => mediaOf("images", id), A = one(D.ready.a), B = one(D.ready.b), T = one(D.ready.thing); if (!A || !B) return; b.classList.add("busy"); b.disabled = true;
    const name = (im, other) => (other && other.name === im.name ? `${im.name} 2` : im.name).slice(0, 80);
    try { const was = D.scene.world, plan = make({ character: A.id, name: name(A) }, { character: B.id, name: name(B, A) }, T && { thing: T.id, name: T.name.slice(0, 80) }), scene = await sc3FromPlan({ ...plan, shape: was.shape, weather: was.weather, light: D.scene.light, land: was }); D.stop(); D.scene = scene; D.who = "c1"; D.thing = scene.props?.[0]?.id || ""; D.effect = scene.effects?.[0]?.id || ""; D.shot = 0; D.free = null; D.t = 0; D.changed("cast"); D.redraw(); toast(`“${SC3_READY[b.dataset.ready][0]}” is set. Press ▶, then change what you like.`); }
    catch (e) { showError(`That scene couldn't be made here: ${String(e.message || e).slice(0, 200)}`); b.disabled = false; b.classList.remove("busy"); } }; });
}
SC3_TABS.push({ id: "ready", icon: "templates", label: "Ready scenes", at: -1, html: sc3ReadyHtml, wire: sc3ReadyWire });
