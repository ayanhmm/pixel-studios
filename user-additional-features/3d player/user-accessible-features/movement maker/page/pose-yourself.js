// Movement maker, part 6: Pose it yourself (2026-12-11): any body parts, each with a start and an end angle on every axis a
// movement key has (deg, swing, twist; x and y for the whole body), saved as an ordinary 3D movement. Names start with p3p.

const p3pAxis = (key, label, min = -180, max = 180) => ({ key, label, min, max });
const P3P_LIMB = (side) => [p3pAxis("deg", `Out to the side (${side === "l" ? "plus" : "minus"}: away from the body)`), p3pAxis("swing", "Forward (minus) or back (plus)"), p3pAxis("twist", "Twist")];
const P3P_MIDDLE = [p3pAxis("deg", "Tilt to a side", -90, 90), p3pAxis("swing", "Bend towards us (plus) or back (minus)", -90, 90), p3pAxis("twist", "Turn left or right", -90, 90)];
const P3P_BODY = [p3pAxis("deg", "Turn round", -360, 360), p3pAxis("swing", "Tip forward or back"), p3pAxis("twist", "Tip over to a side"), p3pAxis("x", "Move across (% of its height)", -50, 50), p3pAxis("y", "Move down (minus: up)", -50, 50)];
const P3P_CURL = [p3pAxis("deg", "Curl", -20, 100)];
/** [group, [[part, name, axes]]]: "-l" is on the screen's left, which is the character's own right. */
const P3P_GROUPS = [["Head and body", [["body", "Whole body", P3P_BODY], ["head", "Head", P3P_MIDDLE], ["neck", "Neck", P3P_MIDDLE], ["spine", "Back, from the waist", P3P_MIDDLE], ["hips", "Hips", P3P_MIDDLE]]],
  ...[["l", "right", "Right"], ["r", "left", "Left"]].flatMap(([s, own, Own]) => [
    [`Its ${own} arm`, [[`arm-${s}`, `${Own} upper arm`, P3P_LIMB(s)], [`forearm-${s}`, `${Own} forearm`, P3P_LIMB(s)], [`hand-${s}`, `${Own} hand`, P3P_LIMB(s)], [`fingers-${s}`, `${Own} hand: all fingers`, P3P_CURL],
      ...[["thumb", "thumb"], ["index", "index finger"], ["middle", "middle finger"], ["ring", "ring finger"], ["pinky", "little finger"]].map(([f, n]) => [`${f}-${s}`, `${Own} ${n}`, P3P_CURL])]],
    [`Its ${own} leg`, [[`leg-${s}`, `${Own} thigh`, P3P_LIMB(s)], [`shin-${s}`, `${Own} shin`, P3P_LIMB(s)], [`foot-${s}`, `${Own} foot`, P3P_LIMB(s)], [`toes-${s}`, `${Own} toes`, P3P_CURL]]]])];
const P3P_PARTS = Object.fromEntries(P3P_GROUPS.flatMap(([, list]) => list.map(([id, name, axes]) => [id, { name, axes }])));
const P3P_MOST = 12;

/** The parts asked for, cleaned: [{part, <axis>: [start, end]}], only real parts and their own axes, numbers held in range. */
function p3pClean(list) {
  const out = [];
  for (const x of Array.isArray(list) ? list : []) {
    const p = Object.hasOwn(P3P_PARTS, x?.part) ? P3P_PARTS[x.part] : null;
    if (!p || out.some((o) => o.part === x.part) || out.length >= P3P_MOST) continue;
    const one = { part: x.part };
    for (const a of p.axes) one[a.key] = [0, 1].map((i) => Math.max(a.min, Math.min(a.max, Number(x[a.key]?.[i]) || 0)));
    out.push(one);
  }
  return out;
}

P3G_KINDS.pose = { label: "Pose it yourself", what: "Choose any body parts and say where each one starts and ends.",
  nothing: "Add a body part below and move its start or end angle.",
  params: [p3gSlider("length", "How long from start to end (seconds)", 0.2, 8, 0.1, 1),
    p3gChoice("then", "Then", { back: "Go back to how it stood", keep: "Stay at the end", loop: "Go back and forth, over and over" }, "back")],
  make(v, raw) {
    const parts = p3pClean(raw?.parts), end = (i) => Object.fromEntries(parts.map((p) => [p.part, Object.fromEntries(P3P_PARTS[p.part].axes.map((a) => [a.key, p[a.key][i]]))]));
    const from = end(0), to = end(1), biggest = (list) => Math.max(0, ...list.map(Math.abs));
    const starts = biggest(parts.flatMap((p) => P3P_PARTS[p.part].axes.map((a) => p[a.key][0])));
    const travel = biggest(parts.flatMap((p) => P3P_PARTS[p.part].axes.map((a) => p[a.key][1] - p[a.key][0])));
    const length = Math.max(v.length, travel / 360);   // never so fast that it flickers
    if (v.then === "loop") return { moments: [{ t: 0, pose: from }, { t: length, pose: to }, { t: length * 2, pose: from }], loop: true };
    const lead = starts ? Math.max(0.5, starts / 360) : 0;   // from how it stands to the start, so nothing jumps
    const moments = [{ t: 0, pose: {} }, ...(lead ? [{ t: lead, pose: from }] : []), { t: lead + length, pose: to }];
    if (v.then !== "keep") {
      const home = Math.max(0.6, biggest(parts.flatMap((p) => P3P_PARTS[p.part].axes.map((a) => p[a.key][1]))) / 360);
      moments.push({ t: lead + length + 0.5, pose: to }, { t: lead + length + 0.5 + home, pose: {} });
    }
    return { moments, hold: v.then === "keep" };
  } };

/** The form's part of it: add parts, each a folded section with a start and an end slider for every axis. values.parts is
 *  kept up to date; has: the character's parts; changed(): make it again. */
function p3pForm(box, values, has, changed) {
  values.parts ||= [];
  const can = (id) => id === "body" || !has || has.includes(id);
  box.innerHTML = `<label class="p3p-pick">Add a body part<br><select class="p3p-add"><option value="">Choose a part…</option>
    ${P3P_GROUPS.map(([g, list]) => `<optgroup label="${esc(g)}">${list.filter(([id]) => can(id)).map(([id, name]) => `<option value="${id}">${esc(name)}</option>`).join("")}</optgroup>`).join("")}</select></label>
    <div class="muted" style="font-size:12px;margin:4px 0">Left and right are the character's own: its right is on the screen's left. Angles are in degrees; 0 is how it stands.</div>
    <div class="p3p-list"></div>`;
  const list = box.querySelector(".p3p-list"), add = box.querySelector(".p3p-add");
  const draw = (opened) => {
    const open = new Set(opened ? [opened] : [...list.querySelectorAll("details[open]")].map((d) => d.dataset.part));   // one just added: the only one open
    list.innerHTML = values.parts.map((p) => `<details class="p3p-part" data-part="${p.part}"${open.has(p.part) ? " open" : ""}><summary>${esc(P3P_PARTS[p.part].name)}</summary>
      ${P3P_PARTS[p.part].axes.map((a) => `<div class="p3p-axis"><div>${esc(a.label)}</div>${["Start", "End"].map((w, i) => `<label class="p3-row">${w}<input type="range" data-axis="${a.key}" data-end="${i}" min="${a.min}" max="${a.max}" step="1" value="${p[a.key][i]}" aria-label="${esc(P3P_PARTS[p.part].name)}, ${esc(a.label)}, ${w.toLowerCase()}"><input type="number" data-axis="${a.key}" data-end="${i}" min="${a.min}" max="${a.max}" step="1" value="${p[a.key][i]}" aria-label="${esc(P3P_PARTS[p.part].name)}, ${esc(a.label)}, ${w.toLowerCase()} in degrees"></label>`).join("")}</div>`).join("")}
      <button type="button" class="ghost p3p-del">Remove this part</button></details>`).join("");
    list.querySelectorAll(".p3p-part").forEach((d) => {
      const p = values.parts.find((x) => x.part === d.dataset.part);
      d.querySelectorAll("input").forEach((el) => {
        const set = () => {
          const a = P3P_PARTS[p.part].axes.find((x) => x.key === el.dataset.axis), n = Math.max(a.min, Math.min(a.max, Number(el.value) || 0));
          p[a.key][Number(el.dataset.end)] = n;
          d.querySelectorAll(`input[data-axis="${a.key}"][data-end="${el.dataset.end}"]`).forEach((o) => { if (o !== el) o.value = n; });
          changed();
        };
        if (el.type === "range") el.oninput = set; else el.onchange = set;
      });
      d.querySelector(".p3p-del").onclick = () => { values.parts = values.parts.filter((x) => x !== p); draw(); changed(); };
    });
  };
  add.onchange = () => {
    const id = add.value;
    add.value = "";
    if (!id) return;
    if (!values.parts.some((p) => p.part === id)) {
      if (values.parts.length >= P3P_MOST) { toast(`A pose moves at most ${P3P_MOST} parts.`); return; }
      values.parts.push(...p3pClean([{ part: id }]));
    }
    draw(id);
    changed();
  };
  draw();
}
