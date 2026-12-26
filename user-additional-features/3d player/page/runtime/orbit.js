// 3D runtime: turning a model by hand.
(function () {
  "use strict";
  const PS3D = window.PS3D;
  // ---- turning it by hand: drag across to turn it, up or down to see it from above or below, Option-drag (Alt) to lean it over, Shift-drag (or right-drag) to ----
  // move it anywhere, scroll to come closer, double-click to face the front again; or set the three angles with the sliders.
  // (2026-12-08, owner: "also allow to drag and reposition ... so that when we zoom in, we can see the body part we want to".
  // 2026-12-10: "we can only rotate along the middle axis, unable to see the top views - add that", and set both angles. 2026-12-26: "we only have 2 degrees of rotation while actually we should have 3": Lean.)
  /** el: what is dragged. view: {yaw, lift, roll, zoom, panX, panY} (kept by the caller, so it lasts when the model is made again;
   *  yaw: turned, degrees; lift: seen from above (minus: below); roll: leaned over to the right (minus: left); panX/panY: how far the camera moved, in the model's heights).
   *  changed(): draw. The three sliders go after el, or after opts.after (when el sits in a frame that would cut them off), or into
   *  opts.bar; opts.bar false: none. A ? in el's corner says how to turn and move it. Returns a function that shows the
   *  view's angles on the sliders again, for a caller that changes them itself. */
  PS3D.PAN_MAX = { x: 0.3, y: 0.5 };   // in the model's heights: far enough to bring its feet, head or a hand to the middle, never off the view
  const wrap = (d) => ((d + 180) % 360 + 360) % 360 - 180;
  PS3D.orbit = (el, view, changed = () => {}, opts = {}) => {
    view.yaw ||= 0; view.lift ||= 0; view.roll ||= 0; view.zoom ||= 1; view.panX ||= 0; view.panY ||= 0;
    el.style.cursor = "grab"; el.style.touchAction = "none"; el.style.pointerEvents = "auto";
    const clamp = (v, k = "y") => Math.max(-PS3D.PAN_MAX[k], Math.min(PS3D.PAN_MAX[k], v));
    const high = (v) => Math.max(-90, Math.min(90, v));
    const anchor = opts.after || el;
    anchor._psBar?.remove();
    el.querySelector(":scope > .ps3d-help")?.remove();
    if (typeof help === "function") {   // (the studio's own ? button)
      if (getComputedStyle(el).position === "static") el.style.position = "relative";
      el.insertAdjacentHTML("beforeend", help(PS3D.ORBIT_HELP));
      el.lastElementChild.classList.add("ps3d-help");
    }
    let bar = null;
    const sync = () => { for (const i of bar?.querySelectorAll("input") || []) { const v = Math.round(i.dataset.k === "lift" ? view.lift : wrap(view[i.dataset.k])); i.value = v; i.nextElementSibling.textContent = `${v}°`; } };
    const draw = () => { sync(); changed(); };
    if (opts.bar !== false) {
      bar = anchor._psBar = document.createElement("div");
      bar.className = "ps3d-angles";
      bar.dataset.ct = "angles";   // (2026-12-21, owner) a page's Contents menu can hide the angle sliders ("angles")
      bar.innerHTML = [["yaw", "Horizontal", 180], ["lift", "Vertical", 90], ["roll", "Lean", 180]].map(([k, l, m]) => `<label>${l}<input type="range" data-k="${k}" min="${-m}" max="${m}" step="1" aria-label="View angle, ${l.toLowerCase()}"><output></output></label>`).join("");
      bar.oninput = (e) => { e.stopPropagation(); view[e.target.dataset.k] = Number(e.target.value); draw(); };   // looking round isn't an edit
      bar.onchange = (e) => e.stopPropagation();
      if (opts.bar) opts.bar.append(bar); else anchor.after(bar);
      sync();
    }
    let from = null;
    el.onpointerdown = (e) => {
      if (e.target.closest?.(".ps3d-help")) return;   // the ? is clicked, not dragged
      from = { x: e.clientX, y: e.clientY, yaw: view.yaw, lift: view.lift, roll: view.roll, lean: e.altKey, panX: view.panX, panY: view.panY, free: e.shiftKey || e.button === 2 || e.button === 1, moved: false };
      el.setPointerCapture(e.pointerId); el.style.cursor = from.free ? "move" : "grabbing"; e.preventDefault();
    };
    el.onpointermove = (e) => {
      if (!from) return;
      const dx = e.clientX - from.x, dy = e.clientY - from.y, per = 1 / Math.max(60, el.clientHeight || 300) / (view.zoom || 1);   // the model's heights a pixel is
      if (from.free) { view.panX = clamp(from.panX - dx * per, "x"); view.panY = clamp(from.panY + dy * per); draw(); return; }
      if (!from.moved && Math.hypot(dx, dy) <= 4) return;   // a click isn't a turn
      from.moved = true;
      if (from.lean) { view.roll = wrap(from.roll + dx * 0.6); draw(); return; }
      view.yaw = from.yaw + dx * 0.9; view.lift = high(from.lift + dy * 0.6);
      draw();
    };
    el.onpointerup = el.onpointercancel = () => { from = null; el.style.cursor = "grab"; };
    el.oncontextmenu = (e) => e.preventDefault();   // right-drag moves it
    // Two fingers on a trackpad move it, a pinch comes closer (Chrome sends it as a wheel with Ctrl, Safari as a gesture), and so
    // does a mouse's wheel (which turns in whole notches of 120).
    const zoomTo = (z) => { view.zoom = Math.max(1, Math.min(3.5, z)); draw(); };
    el.onwheel = (e) => {
      e.preventDefault();
      if (e.ctrlKey) return zoomTo(view.zoom * Math.exp(-e.deltaY * 0.01));
      if (!e.deltaX && e.wheelDeltaY && Math.abs(e.wheelDeltaY) % 120 === 0) return zoomTo(view.zoom * (e.deltaY < 0 ? 1.1 : 1 / 1.1));
      const per = 1 / Math.max(60, el.clientHeight || 300) / (view.zoom || 1);
      view.panX = clamp(view.panX + e.deltaX * per, "x"); view.panY = clamp(view.panY - e.deltaY * per);
      draw();
    };
    let pinch = 1;
    el.ongesturestart = (e) => { e.preventDefault(); pinch = view.zoom; };
    el.ongesturechange = (e) => { e.preventDefault(); zoomTo(pinch * e.scale); };
    el.ondblclick = (e) => {
      if (e.target.closest?.(".ps3d-help")) return; view.yaw = 0; view.lift = 0; view.roll = 0; view.zoom = 1; view.panX = 0; view.panY = 0; draw(); };
    return sync;
  };
  PS3D.ORBIT_HELP = "Rotate: drag with one finger (across turns it, up or down shows it from above or below). Lean it over: hold Option (Alt) and drag across. Move: swipe with two fingers, or hold Shift and drag with one. Zoom: pinch, or a mouse's scroll wheel. Double-click: as it was.";

  /** A box over a scene's poster that takes the poster's own look: how it is turned, filtered and animated. */
})();
