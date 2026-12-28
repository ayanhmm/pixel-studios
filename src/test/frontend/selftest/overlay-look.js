// Page checks: a smart overlay's look (a colour and a size for every part) and a map's pins dropped by clicking (2026-12-28).
import { wait } from "./helpers.js";

export default async function (check) {
  const formOf = (id) => { const host = document.createElement("div"), b = xbBlock(id), data = JSON.parse(JSON.stringify(b.sample)); host.innerHTML = `<div class="xb-form">${b.form(data, null)}</div><div class="xb-look">${xbLookHtml(b, data)}</div>`; document.body.append(host);
    const form = host.querySelector(".xb-form"), box = host.querySelector(".xb-look"); b.wire?.(form, data); xbWireLook(box, form, b, () => b.read(form, data)); return { host, b, data, form, box }; };
  const say = (x, v) => { x.value = v; x.dispatchEvent(new Event("input", { bubbles: true })); x.dispatchEvent(new Event("change", { bubbles: true })); };

  await check("a smart overlay's Look: only what is changed is kept, a part follows the main colour until then, and ↺ takes it back", () => {
    if (typeof xbBlock !== "function") return true;   // (the add-on isn't installed)
    const { host, b, form, box, data } = formOf("chart"), bad = [], col = (k) => box.querySelector(`[data-col="${k}"]`);
    try {
      if (JSON.stringify(xbReadLook(box)) !== '{"theme":"dark","accent":"#ffc83d"}') bad.push("something is kept before any change");
      say(box.querySelector(".xb-accent"), "#00aa88");
      if (col("bars").value !== "#00aa88" || col("bar_2").value !== "#00aa88") bad.push("the bars don't follow the main colour");
      say(col("bar_2"), "#ff0000"); say(box.querySelector('[data-size="height"]'), 150);
      const look = xbReadLook(box); if (look.colours?.bar_2 !== "#ff0000" || Object.keys(look.colours).length !== 1 || look.sizes?.height !== 150) bad.push(JSON.stringify(look));
      say(form.querySelector(".xbf-kind"), "line");
      if (col("bars") || !col("line")) bad.push("the parts of a line aren't listed"); if (xbReadLook(box, look).colours?.bar_2 !== "#ff0000") bad.push("a bar's colour is lost while it is a line");
      say(col("line"), "#123456"); box.querySelector('[data-k="line"] .xb-back').click();
      if (col("line").value !== "#00aa88" || col("line").dataset.set) bad.push("↺ doesn't take it back");
    } finally { host.remove(); }
    return !bad.length || bad.join("; ");
  });
  await check("a Map's pins: a click on the map drops one where it was clicked, and drags don't", async () => {
    if (typeof xbBlock !== "function" || !xbBlock("map")) return true;
    const { host, form } = formOf("map"), svg = form.querySelector(".xbf-world svg"), n = () => xbPinsOf(form).length, bad = [];
    host.style.cssText = "position:fixed;left:0;top:0;width:480px;z-index:9999";
    svg.setPointerCapture = () => {};   // (made-up pointers can't be held)
    try {
      await wait(50);
      const q = svg.getBoundingClientRect(), send = (type, x, y) => svg.dispatchEvent(new PointerEvent(type, { bubbles: true, clientX: q.left + x, clientY: q.top + y, pointerId: 1, button: 0 }));
      const at = (x, y) => { send("pointerdown", x, y); send("pointerup", x, y); };
      at(q.width * 0.9, q.height * 0.9);
      if (n() !== 4) bad.push(`${n()} pins after a click`);
      const p = xbPinsOf(form).at(-1); if (!(p.lon > 80 && p.lat < 19)) bad.push(`dropped at ${p.lat}, ${p.lon}`);
      send("pointerdown", q.width * 0.1, q.height * 0.9); send("pointermove", q.width * 0.4, q.height * 0.9); send("pointerup", q.width * 0.4, q.height * 0.9);
      if (n() !== 4) bad.push("dragging the map dropped a pin");
      for (let k = 0; k < 6; k++) at(q.width * (0.2 + k * 0.1), q.height * 0.95);
      if (n() !== 8) bad.push(`${n()} pins, more or fewer than the most`);
    } finally { host.remove(); document.querySelector("#toast")?.classList.remove("show"); }
    return !bad.length || bad.join("; ");
  });
}
