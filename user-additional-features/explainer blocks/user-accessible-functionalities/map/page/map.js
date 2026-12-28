// ---- Smart overlays → Map (2026-12-13, the owner): a map of where the pins are, its land the built-in World (2026-12-28;
// resources/outlines/) or outlines kept in user-data/explainer-blocks/maps/ (Natural Earth's, public domain: put there once
// by the guide's steps, never downloaded by the studio), with up to 8 pins popping in with their labels and, if asked, a route drawn from pin to
// pin. The view fits the pins. With no outline it draws the lines of latitude and longitude only.
// Outlines are read once per file (GeoJSON polygons and lines) and kept as rings of [lon, lat].
const XB_WORLD = { name: "World", url: "addons/explainer-map/resources/outlines/World.geojson" };   // (one of the same name in user-data wins)
const XB_GEO = { list: null, rings: {}, loading: {} };
const XB_MAP_W = 1000, XB_MAP_H = 625;   // (its box: 16:10)
async function xbGeoList() {
  if (XB_GEO.list) return XB_GEO.list;
  let own = [];
  try { const r = await fetch("/api/explainer-blocks/maps"); own = r.ok ? (await r.json()).maps || [] : []; } catch { /* the built-in one only */ }
  return (XB_GEO.list = own.some((m) => m.name === XB_WORLD.name) ? own : [XB_WORLD, ...own]);
}
// A GeoJSON's shapes as rings of [lon, lat] (polygons' outer and inner rings, and lines).
function xbGeoRingsOf(gj) {
  const out = [], add = (g) => {
    if (!g) return;
    if (g.type === "Polygon") g.coordinates.forEach((r) => out.push(r));
    else if (g.type === "MultiPolygon") g.coordinates.forEach((p) => p.forEach((r) => out.push(r)));
    else if (g.type === "LineString") out.push(g.coordinates);
    else if (g.type === "MultiLineString") g.coordinates.forEach((r) => out.push(r));
    else if (g.type === "GeometryCollection") (g.geometries || []).forEach(add);
  };
  (gj?.type === "FeatureCollection" ? gj.features || [] : gj?.type === "Feature" ? [gj] : [{ geometry: gj }]).forEach((f) => add(f?.geometry));
  return out.filter((r) => Array.isArray(r) && r.length > 1).map((r) => r.map((p) => [Number(p[0]), Number(p[1])]).filter((p) => Number.isFinite(p[0]) && Number.isFinite(p[1])));
}
async function xbGeoLoad(name) {
  if (!name || XB_GEO.rings[name]) return;
  XB_GEO.loading[name] ||= (async () => {
    const f = (await xbGeoList()).find((m) => m.name === name);
    if (!f) return;
    try { const r = await fetch("/" + String(f.url).split("/").map(encodeURIComponent).join("/")); if (r.ok) XB_GEO.rings[name] = xbGeoRingsOf(await r.json()); } catch { /* left as lines only */ }
  })();
  await XB_GEO.loading[name];
}
// The view: the pins' box, padded, at least 24° across, widened to the box's shape (longitudes count less away from the
// equator). {x(lon), y(lat), lon0, lon1, lat0, lat1}.
function xbMapView(pins, zoom = 1, H = XB_MAP_H) {
  const lons = pins.map((p) => p.lon), lats = pins.map((p) => p.lat);
  let a = Math.min(...lons), z = Math.max(...lons), s = Math.min(...lats), n = Math.max(...lats);
  const midLat = (s + n) / 2, k = Math.max(0.2, Math.cos((midLat * Math.PI) / 180));
  let wLon = Math.max(24 / zoom, (z - a) * 1.5), hLat = Math.max(12 / zoom, (n - s) * 1.6);
  if ((wLon * k) / hLat > XB_MAP_W / H) hLat = (wLon * k * H) / XB_MAP_W; else wLon = (hLat * XB_MAP_W) / H / k;
  const cLon = (a + z) / 2, cLat = xbClamp(midLat, -85 + hLat / 2, 85 - hLat / 2);
  const lon0 = cLon - wLon / 2, lat1 = cLat + hLat / 2;
  return { lon0, lon1: cLon + wLon / 2, lat0: cLat - hLat / 2, lat1, x: (lon) => ((lon - lon0) / wLon) * XB_MAP_W, y: (lat) => ((lat1 - lat) / hLat) * H };
}
// The land inside the view as one SVG path, points closer than ~1.5 units dropped.
function xbMapLand(rings, v) {
  const pad = 10, parts = [];
  for (const r of rings) {
    let lo = Infinity, hi = -Infinity, la = Infinity, lb = -Infinity;
    for (const [x, y] of r) { if (x < lo) lo = x; if (x > hi) hi = x; if (y < la) la = y; if (y > lb) lb = y; }
    if (hi < v.lon0 - pad || lo > v.lon1 + pad || lb < v.lat0 - pad || la > v.lat1 + pad) continue;
    let d = "", px = null, py = null;
    for (const [lon, lat] of r) { const x = v.x(lon), y = v.y(lat); if (px != null && Math.abs(x - px) < 1.5 && Math.abs(y - py) < 1.5) continue; d += `${d ? "L" : "M"}${x.toFixed(1)} ${y.toFixed(1)}`; px = x; py = y; }
    if (d) parts.push(d + "Z");
  }
  return parts.join("");
}
xbRegister({
  id: "map", name: "Map", icon: "🗺", order: 50, aspect: (d, lk) => XB_MAP_W / XB_MAP_H / (lk?.sz("height") || 1),
  panel: false,   // (its panel is the map)
  colours: (d, th, got) => { const pins = got("pins", th.accent); return [["sea", "Sea", xbColour(d.sea, "#9fc7e6")], ["land", "Land", xbColour(d.land, "#efe6cf")], ["coast", d.borders === false ? "Coast" : "Coast and borders", "rgba(60,50,30,.55)"], ["grid", "Grid lines", "rgba(255,255,255,.45)"], ["route", "Route", th.accent], ["pins", "All pins", th.accent],
    ...(d.pins || []).slice(0, 8).map((p, k) => [`pin_${k + 1}`, `Pin: ${p.label || k + 1}`, pins]), ["pin_edge", "Pins' edge and dot", "#222222"], ["label", "Labels", th.panel === "transparent" ? "rgba(14,16,22,.8)" : th.panel], ["label_text", "Labels' words", th.panel === "transparent" ? "#ffffff" : th.text]]; },
  sizes: () => [["height", "Height", 50, 200], ["corners", "Round corners", 0, 400], ["pins", "Pins", 40, 250], ["labels", "Labels", 50, 200], ["route", "Route", 30, 400], ["coast", "Coast lines", 0, 400], ["grid", "Grid lines", 0, 400]],
  sample: { outline: "World", borders: false, route: true, pins: [{ label: "Delhi", lat: 28.61, lon: 77.21 }, { label: "Mumbai", lat: 19.08, lon: 72.88 }, { label: "Chennai", lat: 13.08, lon: 80.27 }] },
  moments: (d) => (d.pins || []).map((p, k) => [`pin:${k}`, `When ${p.label || `pin ${k + 1}`} shows`]),
  draw(b, d) {
    const pins = (Array.isArray(d.pins) ? d.pins : []).map((p) => ({ ...p, lat: Number(p.lat), lon: Number(p.lon) })).filter((p) => Math.abs(p.lat) <= 85 && Math.abs(p.lon) <= 180).slice(0, 8);
    if (!pins.length) return "";
    const H = XB_MAP_H * b.sz("height"), v = xbMapView(pins, xbClamp(Number(d.zoom) || 1, 0.2, 5), H), rings = XB_GEO.rings[d.outline] || null;
    const spread = xbSpread(pins.length, b.t0 + 0.6, Math.max(b.t0 + 1, b.t1 - 1), 1.4);
    const ts = pins.map((p, k) => Math.max(b.t0 + 0.2, xbWhen(b.ctx, p, spread[k])));
    for (let k = 1; k < ts.length; k++) ts[k] = Math.max(ts[k], ts[k - 1] + 0.3);
    ts.forEach((t, k) => b.ev(`pin:${k}`, t));
    const P = pins.map((p) => ({ x: v.x(p.lon), y: v.y(p.lat) }));
    const step = (span) => [1, 2, 5, 10, 15, 30].find((s) => span / s <= 8) || 30, gl = step(v.lon1 - v.lon0), ga = step(v.lat1 - v.lat0);
    const grid = [...Array.from({ length: Math.floor(v.lon1 / gl) - Math.ceil(v.lon0 / gl) + 1 }, (_, k) => { const x = v.x((Math.ceil(v.lon0 / gl) + k) * gl); return `M${x.toFixed(1)} 0V${xbNum(H, 1)}`; }),
      ...Array.from({ length: Math.floor(v.lat1 / ga) - Math.ceil(v.lat0 / ga) + 1 }, (_, k) => { const y = v.y((Math.ceil(v.lat0 / ga) + k) * ga); return `M0 ${y.toFixed(1)}H${XB_MAP_W}`; })].join("");
    const land = rings ? xbMapLand(rings, v) : "";
    const route = d.route && P.length > 1 ? `<path d="${xbPathD(P)}" pathLength="1" fill="none" stroke="${b.col("route")}" stroke-width="${xbNum(5 * b.sz("route"), 2)}" stroke-linecap="round" stroke-linejoin="round" style="stroke-dasharray:1 1;animation:${xbDrawOn(b.ctx, b.name("route"), P, ts)}"/>` : "";
    const ground = b.col("land"), coast = 1.4 * b.sz("coast"), ps = b.sz("pins");
    // without the countries' borders: the coast drawn twice as thick under the land, whose own edge hides every line inside it
    const shore = !land ? "" : d.borders === false
      ? `<path d="${land}" fill="none" stroke="${b.col("coast")}" stroke-width="${xbNum(coast * 2 + 1.6, 2)}" stroke-linejoin="round"/><path d="${land}" fill="${ground}" stroke="${ground}" stroke-width="1.6" stroke-linejoin="round" fill-rule="evenodd"/>`
      : `<path d="${land}" fill="${ground}" stroke="${b.col("coast")}" stroke-width="${xbNum(coast, 2)}" stroke-linejoin="round" fill-rule="evenodd"/>`;
    const pin = (p, k) => { const at = `<path d="M${xbNum(p.x, 1)} ${xbNum(p.y, 1)}c-7-12-17-19-17-31a17 17 0 1 1 34 0c0 12-10 19-17 31z" fill="${b.col(`pin_${k + 1}`)}" stroke="${b.col("pin_edge")}" stroke-width="2"/><circle cx="${xbNum(p.x, 1)}" cy="${xbNum(p.y - 31, 1)}" r="6" fill="${b.col("pin_edge")}"/>`;
      return ps === 1 ? at : `<g transform="translate(${xbNum(p.x * (1 - ps), 2)} ${xbNum(p.y * (1 - ps), 2)}) scale(${xbNum(ps, 3)})">${at}</g>`; };
    return `<div style="position:absolute;inset:0;border-radius:${b.cq(2.5, "corners")};overflow:hidden;background:${b.col("sea")}">
  <svg viewBox="0 0 ${XB_MAP_W} ${xbNum(H, 1)}" preserveAspectRatio="none" style="position:absolute;inset:0;width:100%;height:100%">
    <path d="${grid}" stroke="${b.col("grid")}" stroke-width="${xbNum(1.2 * b.sz("grid"), 2)}" fill="none"/>
    ${shore}
    ${route}
    ${P.map((p, k) => `<g style="transform-box:fill-box;transform-origin:50% 100%;animation:${b.tween(`pin${k}`, "opacity:0;translate:0 -30px;scale:.4", "opacity:1;translate:0 0;scale:1", ts[k], 0.45, "cubic-bezier(.34,1.56,.64,1)")}">${pin(p, k)}</g>`).join("")}
  </svg>
  ${pins.map((p, k) => p.label ? `<div style="position:absolute;left:${xbNum((P[k].x / XB_MAP_W) * 100, 2)}%;top:${xbNum((P[k].y / H) * 100, 2)}%;translate:${P[k].x > XB_MAP_W * 0.75 ? "-100% 0" : "0 0"};margin:.8cqw 1.6cqw;background:${b.col("label")};color:${b.col("label_text")};font-size:${b.cq(3.4, "labels")};font-weight:700;padding:.6cqw 1.6cqw;border-radius:1.2cqw;white-space:nowrap;animation:${b.tween(`lb${k}`, "opacity:0", "opacity:1", ts[k] + 0.25, 0.3)}">${xbE(p.label)}</div>` : "").join("")}
</div>`;
  },
  form(d) {
    const list = XB_GEO.list || [XB_WORLD];
    return `${xbPinsHtml((d.pins || []).slice(0, XB_PINS_MOST))}
      <label>Outlines ${help("The land under the pins. World is built in; more detailed ones (a country's states) are files you add once: the guide's Map outlines steps.")}</label><span class="row" style="gap:6px"><select class="xbf-outline" style="width:auto"><option value="">None (lines only)</option>${list.map((m) => `<option ${m.name === d.outline ? "selected" : ""}>${xbE(m.name)}</option>`).join("")}${d.outline && !list.some((m) => m.name === d.outline) ? `<option selected>${xbE(d.outline)}</option>` : ""}</select></span>
      <label>Borders</label><label class="check" style="margin:0"><input type="checkbox" role="switch" class="xbf-borders" ${d.borders !== false ? "checked" : ""}> lines between countries</label>
      <label>Route</label><label class="check" style="margin:0"><input type="checkbox" role="switch" class="xbf-route" ${d.route ? "checked" : ""}> a line drawn from pin to pin</label>
      <label>Zoom</label><input class="xbf-zoom" type="number" min="0.2" max="5" step="0.1" value="${xbE(d.zoom ?? 1)}" style="width:70px">`;
  },
  wire: (root) => xbWirePins(root),
  read(root, old = {}) {
    const q = (s) => root.querySelector(s), zoom = Number(q(".xbf-zoom").value), pins = xbPinsOf(root).slice(0, XB_PINS_MOST).map(({ row, ...p }) => p);
    return { ...(q(".xbf-outline").value ? { outline: q(".xbf-outline").value } : {}), route: q(".xbf-route").checked, ...(q(".xbf-borders").checked ? {} : { borders: false }), ...(zoom && zoom !== 1 ? { zoom } : {}), ...(old.sea ? { sea: old.sea } : {}), ...(old.land ? { land: old.land } : {}), pins };
  },
  ready: (d) => xbGeoLoad(d.outline),   // (before a scene is made: its outlines read)
});
