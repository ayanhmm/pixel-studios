// Page checks: settings in lines that fold and say what they're set to, the "Add" menus, and Layers' Order beside Place
// (2026-12-27, owner: "improve ui of following sections"). Nothing is saved here.
import { wait } from "./helpers.js";

export default async function (check) {
  const box = (html) => { const d = document.createElement("div"); d.innerHTML = html; document.body.append(d); return d; };
  const fire = (el, type = "change") => el.dispatchEvent(new Event(type, { bubbles: true }));

  await check("a block's settings: its own first, each add-on's in a line that folds, says what is picked, and hides what does nothing while off", () => {
    const b = { settings: [{ key: "size", label: "Size", type: "number", min: 1, max: 9, step: 1, default: 4 },
      { key: "z_kind", label: "Kind", type: "select", options: ["None", "Wave"], default: "None", addon: "Test effect" }, { key: "z_time", label: "Takes", type: "number", min: 0, max: 5, step: 1, default: 2, addon: "Test effect" }] };
    const d = box(blockSettingsFields(b, {})), bad = [];
    try {
      const line = d.querySelector(".set-sec"), say = () => line.querySelector(".set-say").textContent, rest = line.querySelector(".bs-rest"), kind = line.querySelector("select");
      if (line.open || say() !== "Off" || line.querySelector("[data-bs=size]") || !d.querySelector(".bs-fields [data-bs=size]")) bad.push("at first: " + say());
      line.open = true;
      if (getComputedStyle(rest).display !== "none") bad.push("what hangs on it shows while it is off");
      kind.value = "Wave"; fire(kind);
      if (say() !== "Wave" || !line.classList.contains("in-use") || getComputedStyle(rest).display === "none") bad.push("picked: " + say());
      if (JSON.stringify(readBlockFields(d, b)) !== '{"size":4,"z_kind":"Wave","z_time":2}') bad.push(JSON.stringify(readBlockFields(d, b)));
    } finally { d.remove(); BS_OPEN.delete("Test effect"); }
    return !bad.length || bad.join("; ");
  });

  await check("Element-wise: each line of Motion and Moves says what is set now", () => {
    const says = (o, k) => castSays({ slots: {}, cast: { characters: [o] } }, "c0", k), out = [];
    if (says({}, "when").says !== "By itself" || says({}, "when").on) out.push("when, nothing set");
    if (says({ delay: 2, faces: "left" }, "when").says !== "After 2 s · Faces left") out.push(says({ delay: 2, faces: "left" }, "when").says);
    if (!/^Pop in · Fade out$/.test(says({ enter: { style: "pop" }, exit: { style: "fade" } }, "inout").says)) out.push(says({ enter: { style: "pop" }, exit: { style: "fade" } }, "inout").says);
    if (!says({ path: { mode: "loop", points: [{ x: 1, y: 1 }, { x: 9, y: 9 }] } }, "path").on) out.push("a path isn't marked");
    if (says({}, "acts").says !== "None" || !says({ actions: [{ move: "x" }] }, "acts").on) out.push("actions");
    return !out.length || out.join("; ");
  });

  await check("Atmosphere: a menu adds one, its row takes it off, and what is on isn't offered again", () => {
    const d = document.createElement("div"), ed = { st: { bg_motion: ["snow"] }, base: {}, changed() {}, redraw() { draw(); } };
    const draw = () => { d.innerHTML = bgMotionPanel(ed); wireBgMotionPanel(d, ed); };
    document.body.append(d); draw();
    try {
      const menu = () => d.querySelector(".atm-add"), offered = () => [...menu().options].map((o) => o.value);
      if (offered().includes("snow") || offered().length !== BG_MOTIONS.length) return "offered: " + offered();
      menu().value = "fog"; fire(menu());
      const two = ed.st.bg_motion.join();
      d.querySelector('.atm-del[data-mo="snow"]').click();
      return two === "snow,fog" && ed.st.bg_motion.join() === "fog" && d.querySelectorAll(".atm-row").length === 1 || JSON.stringify([two, ed.st.bg_motion]);
    } finally { d.remove(); }
  });

  await check("Layers: Order and Place stand side by side, and under each other where it is narrow", async () => {
    const d = box(`<div style="width:900px"><div class="ly-two"><section class="ly-order"><div class="ly-list">a</div></section><section class="ly-fields">b</section></div></div>`);
    const top = (s) => d.querySelector(s).getBoundingClientRect().top;
    try {
      const wide = top(".ly-order") === top(".ly-fields");
      d.firstChild.style.width = "400px"; await wait(20);
      return wide && top(".ly-fields") > top(".ly-order") || `wide: ${wide}`;
    } finally { d.remove(); }
  });
}
