// ---- Smart overlays → Map: its pins, dropped on a map (2026-12-28, owner: "allow dropping pin via clicking on image, very hard
// right now"). A map of the world in the block's fields: click it to drop a pin (up to 8), drag a pin to move it, drag the
// map to look elsewhere, + and − (or a pinch) to come closer. Under it a row for each pin: its label, and its latitude and
// longitude for whoever has the numbers. The dashed frame is what the scene will show. Only for placing: map.js draws the scene's.
const XB_PINS_MOST = 8;
const xbPinRow = (p = {}) => `<div class="row xbf-pin" ${p.when ? `data-when="${xbE(p.when)}" data-offset="${xbE(p.offset ?? "")}"` : ""}><b class="xbf-no"></b><input class="xbf-pl" maxlength="40" placeholder="Name this pin" aria-label="Pin's label" value="${xbE(p.label || "")}"><input class="xbf-lat" type="number" step="any" min="-85" max="85" placeholder="Latitude" aria-label="Latitude" value="${xbE(p.lat ?? "")}"><input class="xbf-lon" type="number" step="any" min="-180" max="180" placeholder="Longitude" aria-label="Longitude" value="${xbE(p.lon ?? "")}"><button type="button" class="mini-btn xbf-off" aria-label="Take this pin off" data-tip="Take this pin off">✕</button></div>`;
const xbPinsHtml = (pins) => `<div class="xbf-map"><div class="xbf-world"><svg viewBox="0 0 ${XB_MAP_W} ${XB_MAP_H}" role="img" aria-label="Map to drop pins on"></svg>
    <span class="xbf-zooms"><button type="button" class="mini-btn" data-z="in" aria-label="Closer" data-tip="Closer">＋</button><button type="button" class="mini-btn" data-z="out" aria-label="Further away" data-tip="Further away">−</button><button type="button" class="mini-btn" data-z="fit" aria-label="Show all the pins" data-tip="Show all the pins">⌖</button></span></div>
  <div class="muted xbf-say">Click the map to drop a pin. Drag a pin to move it, drag the map to look around.</div>
  <div class="xbf-pins">${pins.map(xbPinRow).join("")}</div><button type="button" class="ghost small xbf-more" data-tip="A pin in the middle of the map: type its latitude and longitude, or drag it">＋ Pin by numbers</button></div>`;
/** The pins as the rows say (one with no place yet is left out). */
const xbPinsOf = (root) => $$(".xbf-pin", root).map((r) => ({ label: $(".xbf-pl", r).value.trim(), lat: $(".xbf-lat", r).value, lon: $(".xbf-lon", r).value, ...(r.dataset.when ? { when: r.dataset.when, ...(Number(r.dataset.offset) ? { offset: Number(r.dataset.offset) } : {}) } : {}), row: r }))
  .filter((p) => p.lat !== "" && p.lon !== "").map((p) => ({ ...p, lat: Number(p.lat), lon: Number(p.lon) }));

function xbWirePins(root) {
  const svg = $(".xbf-world svg", root), list = $(".xbf-pins", root), outline = $(".xbf-outline", root);
  if (!svg) return;
  let view, asked = 0;   // view: {lon, lat (its middle), wide (degrees across), k (how much shorter a degree of longitude is there)}
  const good = () => xbPinsOf(root).filter((p) => Math.abs(p.lat) <= 85 && Math.abs(p.lon) <= 180);
  const look = (lon, lat, wide) => { const w = xbClamp(wide, 3, 340); view = { lon: xbClamp(lon, -180, 180), lat: xbClamp(lat, -80, 80), wide: w, k: w > 150 ? 1 : Math.max(0.3, Math.cos((lat * Math.PI) / 180)) }; };
  const fit = () => { const ps = good(); if (!ps.length) return look(15, 20, 320); const v = xbMapView(ps, 1); look((v.lon0 + v.lon1) / 2, (v.lat0 + v.lat1) / 2, Math.max(40, (v.lon1 - v.lon0) * 1.6)); };
  const now = () => { const high = (view.wide * view.k * XB_MAP_H) / XB_MAP_W, lon0 = view.lon - view.wide / 2, lat1 = view.lat + high / 2;
    return { lon0, lon1: lon0 + view.wide, lat0: lat1 - high, lat1, x: (l) => ((l - lon0) / view.wide) * XB_MAP_W, y: (l) => ((lat1 - l) / high) * XB_MAP_H, lonAt: (x) => lon0 + (x / XB_MAP_W) * view.wide, latAt: (y) => lat1 - (y / XB_MAP_H) * high }; };
  const draw = () => {
    asked = 0;
    const v = now(), ps = good(), rings = XB_GEO.rings[outline.value] || XB_GEO.rings[XB_WORLD.name], route = $(".xbf-route", root).checked, zoom = Number($(".xbf-zoom", root).value) || 1;
    const at = ps.map((p) => ({ x: v.x(p.lon), y: v.y(p.lat) })), s = ps.length ? xbMapView(ps, xbClamp(zoom, 0.2, 5)) : null;
    svg.innerHTML = `<rect width="${XB_MAP_W}" height="${XB_MAP_H}" fill="#9fc7e6"/>${rings ? `<path d="${xbMapLand(rings, v)}" fill="#efe6cf" stroke="#8f8468" stroke-width="1.5" fill-rule="evenodd"/>` : ""}
      ${s ? `<rect x="${xbNum(v.x(s.lon0), 1)}" y="${xbNum(v.y(s.lat1), 1)}" width="${xbNum(v.x(s.lon1) - v.x(s.lon0), 1)}" height="${xbNum(v.y(s.lat0) - v.y(s.lat1), 1)}" fill="none" stroke="#15171c" stroke-width="3" stroke-dasharray="12 9"/>` : ""}
      ${route && at.length > 1 ? `<path d="${xbPathD(at)}" fill="none" stroke="#c2410c" stroke-width="5" stroke-linejoin="round"/>` : ""}
      ${at.map((p, k) => `<g data-pin="${k}" transform="translate(${xbNum(p.x, 1)} ${xbNum(p.y, 1)})"><path d="M0 0c-12-20-28-31-28-50a28 28 0 1 1 56 0c0 19-16 30-28 50z" fill="#c2410c" stroke="#fff" stroke-width="3"/><text y="-39" text-anchor="middle" font-size="32" font-weight="700" fill="#fff">${k + 1}</text></g>`).join("")}`;
    $$(".xbf-pin", list).forEach((r) => { const k = ps.findIndex((p) => p.row === r); $(".xbf-no", r).textContent = k < 0 ? "·" : k + 1; });
    $(".xbf-more", root).disabled = $$(".xbf-pin", list).length >= XB_PINS_MOST;
  };
  const soon = () => { asked ||= requestAnimationFrame(draw); };
  const told = () => list.dispatchEvent(new Event("change", { bubbles: true }));   // (as if typed: saved and played like any field)
  const put = (row, lon, lat) => { $(".xbf-lat", row).value = Math.round(xbClamp(lat, -85, 85) * 100) / 100; $(".xbf-lon", row).value = Math.round(xbClamp(lon, -180, 180) * 100) / 100; };
  const add = (lon, lat) => {
    const empty = $$(".xbf-pin", list).find((r) => !$(".xbf-lat", r).value && !$(".xbf-lon", r).value);
    if (!empty && $$(".xbf-pin", list).length >= XB_PINS_MOST) return toast(`A map holds up to ${XB_PINS_MOST} pins: take one off first`);
    if (!empty) list.insertAdjacentHTML("beforeend", xbPinRow());
    const row = empty || list.lastElementChild;
    put(row, lon, lat); draw(); told(); $(".xbf-pl", row).focus({ preventScroll: true });
  };
  const spot = (e) => { const q = svg.getBoundingClientRect(); return { x: ((e.clientX - q.left) / q.width) * XB_MAP_W, y: ((e.clientY - q.top) / q.height) * XB_MAP_H }; };
  let held = null;
  svg.addEventListener("pointerdown", (e) => {
    if (e.button) return;
    e.preventDefault(); svg.setPointerCapture(e.pointerId);
    const g = e.target.closest("[data-pin]"), p = spot(e), pin = g && good()[Number(g.dataset.pin)], v = now();
    held = { p, from: { ...view }, row: pin?.row, dx: pin ? v.x(pin.lon) - p.x : 0, dy: pin ? v.y(pin.lat) - p.y : 0, moved: false };
  });
  svg.addEventListener("pointermove", (e) => {
    if (!held) return;
    const p = spot(e), dx = p.x - held.p.x, dy = p.y - held.p.y;
    if (!held.moved && Math.hypot(dx, dy) < 12) return;
    held.moved = true;
    if (held.row) { const v = now(); put(held.row, v.lonAt(p.x + held.dx), v.latAt(p.y + held.dy)); }
    else { const f = held.from; view = { ...f, lon: xbClamp(f.lon - (dx / XB_MAP_W) * f.wide, -180, 180), lat: xbClamp(f.lat + (dy / XB_MAP_W) * f.wide * f.k, -80, 80) }; }
    soon();
  });
  const drop = (e) => { const h = held; held = null; if (!h || e.type === "pointercancel") return; if (h.row) { if (h.moved) told(); else $(".xbf-pl", h.row).focus({ preventScroll: true }); } else if (!h.moved) { const v = now(); add(v.lonAt(h.p.x), v.latAt(h.p.y)); } };
  svg.addEventListener("pointerup", drop); svg.addEventListener("pointercancel", drop);
  // closer or further, about a spot of the map (its middle for the buttons)
  const closer = (by, x = XB_MAP_W / 2, y = XB_MAP_H / 2) => { const v = now(), lon = v.lonAt(x), lat = v.latAt(y); look(view.lon, view.lat, view.wide * by); const n = now(); look(view.lon + lon - n.lonAt(x), view.lat + lat - n.latAt(y), view.wide); soon(); };
  svg.addEventListener("wheel", (e) => { if (!e.ctrlKey && !e.metaKey) return; e.preventDefault(); const p = spot(e); closer(Math.exp(xbClamp(e.deltaY, -60, 60) * 0.01), p.x, p.y); }, { passive: false });   // (a pinch on a trackpad, or ⌘ and the wheel; the wheel alone scrolls the page)
  $(".xbf-zooms", root).addEventListener("click", (e) => { const z = e.target.closest("[data-z]")?.dataset.z; if (z === "fit") { fit(); draw(); } else if (z) closer(z === "in" ? 0.55 : 1.8); });
  $(".xbf-more", root).addEventListener("click", () => add(view.lon, view.lat));
  list.addEventListener("click", (e) => { const x = e.target.closest(".xbf-off"); if (!x) return; x.closest(".xbf-pin").remove(); draw(); told(); });
  list.addEventListener("input", soon);
  root.addEventListener("change", (e) => { if (e.target === outline) xbGeoLoad(outline.value).then(draw); else soon(); });
  fit(); draw();
  Promise.all([xbGeoLoad(XB_WORLD.name), xbGeoLoad(outline.value)]).then(() => { if (svg.isConnected) draw(); });
}
