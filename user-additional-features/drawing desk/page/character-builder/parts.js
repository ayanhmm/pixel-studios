// 🎨 Drawing desk: an add-on of Pixel Studios (2026-12-03). Loaded by the studio's page after its own scripts when this folder is
// in Pixel Studios/user-additional-features/ (it uses the page's helpers: modal, call, $, esc, movesPanel…), or by
// the same page on its own (start.sh, which runs a private studio showing only the desk). Build an SVG (skeletons: simple and jointed characters, held items),
// draw a character, a scene or an object layer by layer, Edit → Drawing desk, expressions, variants drawn on it.
// It registers what it offers in ADDONS["drawing-desk"].
// A picture's address: the studio's ("user-data/…", from its root), or one of its own on its own (data: or blob:)
// (2026-12-03) moved here from the studio's app.js: only the desk uses them
// The rig parts for making a pasted SVG move are read from the catalog: rigPartList() in dialogs.js (2026-12-11).
// The layers of an SVG a part can be: elements with an id, and groups (numbered when unnamed).
function svgLayers(code) {
  const doc = new DOMParser().parseFromString(code, "image/svg+xml");
  if (doc.documentElement.nodeName !== "svg" || doc.querySelector("parsererror")) return { doc: null, layers: [] };
  const layers = [];
  let n = 0;
  doc.querySelectorAll("*").forEach((el, i) => {
    if (el === doc.documentElement || ["defs", "title", "desc", "style", "linearGradient", "radialGradient", "stop", "clipPath", "mask", "pattern", "filter"].includes(el.nodeName) || el.closest("defs")) return;
    if (!el.id && el.nodeName !== "g") return;
    el.setAttribute("data-layer", String(i));
    const fill = el.getAttribute("fill") || el.querySelector("[fill]")?.getAttribute("fill") || "";
    layers.push({ key: String(i), label: el.id ? el.id : `group ${++n}${fill && fill !== "none" ? ` (${fill})` : ""} · ${el.childElementCount} shape${el.childElementCount === 1 ? "" : "s"}`, part: (el.id.match(/^ps-([a-z-]+)$/) || [])[1] || "" });
  });
  return { doc, layers };
}
const deskUrl = (u) => /^(data|blob):/.test(String(u || "")) ? String(u) : "/" + String(u || "").replace(/^\//, "");
// ---- ＋ (Images): make an SVG image here. A character is built from choices (skin, hair, clothes, extras) and
// comes out rigged (ps-head, ps-eyes, ps-mouth-*, ps-arm-*, ps-leg-*), so it talks, blinks, waves and walks in scenes.
const CB_SKIN = { light: "#f2c9a0", wheat: "#e3ad78", brown: "#c68642", deep: "#8d5524" };
// A face's expressions (2026-12-01): each position of the eyes, eyebrows and mouth (Movable aspects), drawn for the house
// head (eyes at 83 and 117, 95 down; brows near 80; the mouth at 100, 121 in the 200 × 400 box). ink: eyes and lines;
// brow: the eyebrows' colour; thick: heavier brows. Used by the builders and the drawing board's expression sets.
function faceSet(o = {}) {
  const INK = o.ink || "#2b1d14", BR = o.brow || "#2b1d14", bw = o.thick ? 5.5 : 3.5, DK = "#5e1a1a", TG = "#e46a6a";
  const both = (f) => f(83) + f(117), line = (d, w = 3) => `<path d="${d}" stroke="${INK}" stroke-width="${w}" fill="none" stroke-linecap="round"/>`;
  const brow = (d) => `<path d="${d}" stroke="${BR}" stroke-width="${bw}" fill="none" stroke-linecap="round"/>`;
  const shiny = (dx = 0) => both((x) => `<ellipse cx="${x + dx}" cy="95" rx="5.5" ry="7" fill="${INK}"/><circle cx="${x + dx + 2}" cy="92" r="1.8" fill="#fff"/>`);
  return {
    brows: { rest: brow("M74 80 Q83 75 92 80 M108 80 Q117 75 126 80"), raised: brow("M74 73 Q83 66 92 72 M108 72 Q117 66 126 73"),
      angry: brow("M74 76 L92 83 M108 83 L126 76"), worried: brow("M74 81 L92 74 M108 74 L126 81") },
    eyes: { open: shiny(), left: shiny(-3.5), right: shiny(3.5),
      wide: both((x) => `<ellipse cx="${x}" cy="94" rx="8" ry="9.5" fill="#fff" stroke="${INK}" stroke-width="1.6"/><circle cx="${x}" cy="95" r="4.2" fill="${INK}"/><circle cx="${x + 1.6}" cy="93" r="1.4" fill="#fff"/>`),
      narrow: both((x) => `<path d="M${x - 8} 96 Q${x} 91 ${x + 8} 96 Q${x} 99 ${x - 8} 96Z" fill="${INK}"/>`),
      happy: line("M76 98 Q83 88 90 98 M110 98 Q117 88 124 98", 3.5), closed: line("M76 95 Q83 101 90 95 M110 95 Q117 101 124 95", 3.2) },
    mouth: { closed: line("M89 119 Q100 128 111 119"), open: `<ellipse cx="100" cy="121" rx="9" ry="7.5" fill="${DK}"/><ellipse cx="100" cy="125" rx="5.5" ry="3" fill="${TG}"/>`,
      smile: line("M84 116 Q100 133 116 116", 3.2), grin: `<path d="M86 116 Q100 132 114 116 Z" fill="#fff" stroke="${INK}" stroke-width="2.5" stroke-linejoin="round"/><path d="M88 119.5 Q100 122 112 119.5" stroke="${INK}" stroke-width="1.2" fill="none"/>`,
      laugh: `<path d="M84 114 Q100 142 116 114 Z" fill="${DK}" stroke="${INK}" stroke-width="2" stroke-linejoin="round"/><path d="M87 115.5 H113" stroke="#fff" stroke-width="3.5"/><ellipse cx="100" cy="131" rx="7" ry="4" fill="${TG}"/>`,
      angry: `<rect x="87" y="115" width="26" height="10" rx="3" fill="#fff" stroke="${INK}" stroke-width="2"/><path d="M93.5 115 V125 M100 115 V125 M106.5 115 V125 M87 120 H113" stroke="${INK}" stroke-width="1.2"/>`,
      shout: `<path d="M84 113 Q100 108 116 113 Q113 141 100 142 Q87 141 84 113Z" fill="${DK}" stroke="${INK}" stroke-width="2" stroke-linejoin="round"/><path d="M86 114 Q100 110 114 114" stroke="#fff" stroke-width="3" fill="none"/><ellipse cx="100" cy="134" rx="8" ry="4.5" fill="${TG}"/>`,
      surprised: `<ellipse cx="100" cy="122" rx="6.5" ry="8.5" fill="${DK}" stroke="${INK}" stroke-width="1.5"/>`, frown: line("M89 125 Q100 116 111 125") },
  };
}
// The face's layers in SVG, as a builder draws them: each position its own group, the rest shown, the others hidden
// (the studio hides them anyway) until a movement shows one.
function faceLayers(o, which) {
  const f = faceSet(o), g = (part, pos, inner, first) => `<g id="ps-${part}-${pos}"${first ? "" : ' style="opacity:0"'}>${inner}</g>`;
  if (which === "brows") return Object.entries(f.brows).map(([p, x], n) => g("brows", p, x, !n)).join("");
  if (which === "eyes") return Object.entries(f.eyes).filter(([p]) => p !== "open").map(([p, x]) => g("eyes", p, x, false)).join("");   // open: ps-eyes itself
  return Object.entries(f.mouth).filter(([p]) => !["closed", "open"].includes(p)).map(([p, x]) => g("mouth", p, x, false)).join("");   // closed and open: as before
}
// What a character holds (2026-12-01): ready-made items drawn with the grip at 0 0 (pointing down as drawn; [name, svg,
// default turn]), or one of your images. It's the layer ps-held, inside the right hand: it moves with the arm (and the
// forearm on a jointed character), and movements can move it on its own (part "held").
const HELD_ITEMS = {
  sword: ["Sword", `<path d="M-5 13 L5 13 L3.5 104 L0 118 L-3.5 104 Z" fill="#d7dde3" stroke="#5f6a75" stroke-width="1.4" stroke-linejoin="round"/><path d="M0 16 L0 104" stroke="#fff" stroke-width="1.2" opacity=".7"/><path d="M-15 8 Q0 2 15 8 L14 13 Q0 9 -14 13 Z" fill="#d4a62a" stroke="#3a2530" stroke-width="1.3"/><rect x="-4" y="-12" width="8" height="21" rx="3" fill="#4a2c18" stroke="#3a2530" stroke-width="1.2"/><circle cx="0" cy="-15" r="5.5" fill="#d4a62a" stroke="#3a2530" stroke-width="1.3"/>`, -165],
  talwar: ["Talwar (curved sword)", `<path d="M-5 10 L5 10 Q16 66 34 116 Q24 112 17 100 Q4 70 -5 10Z" fill="#d7dde3" stroke="#5f6a75" stroke-width="1.4" stroke-linejoin="round"/><path d="M-15 8 Q0 2 15 8 Q16 12 12 13 Q0 9 -12 13 Q-16 12 -15 8Z" fill="#d4a62a" stroke="#3a2530" stroke-width="1.3"/><rect x="-4" y="-12" width="8" height="20" rx="3" fill="#4a2c18" stroke="#3a2530" stroke-width="1.2"/><circle cx="0" cy="-15" r="6" fill="#d4a62a" stroke="#3a2530" stroke-width="1.3"/>`, -150],
  lathi: ["Lathi (stick)", `<rect x="-3.5" y="-70" width="7" height="180" rx="3.5" fill="#8b5a2b" stroke="#4a2c18" stroke-width="1.2"/><rect x="-4.5" y="-6" width="9" height="12" rx="2" fill="#c9a05a"/>`, 12],
  staff: ["Staff", `<rect x="-3" y="-150" width="6" height="250" rx="3" fill="#7a4b2a" stroke="#4a2c18" stroke-width="1.1"/><circle cx="0" cy="-156" r="9" fill="#d4a62a" stroke="#7a5a12" stroke-width="1.4"/>`, 0],
  spear: ["Spear", `<rect x="-2.5" y="-150" width="5" height="240" rx="2.5" fill="#8b5a2b"/><path d="M0 -186 L8 -150 L-8 -150 Z" fill="#cfd6dd" stroke="#5f6a75" stroke-width="1.2"/><rect x="-4" y="-152" width="8" height="5" fill="#d4a62a"/>`, 0],
  flag: ["Flag", `<rect x="-2.5" y="-160" width="5" height="200" rx="2.5" fill="#6b4a2a"/><path d="M2 -158 L70 -146 L2 -118 Z" fill="#e8742c" stroke="#a5481a" stroke-width="1.4"/><circle cx="0" cy="-162" r="4" fill="#d4a62a"/>`, 0],
  book: ["Book", `<rect x="-18" y="-6" width="36" height="46" rx="3" fill="#8a2b2b" stroke="#4a1616" stroke-width="1.4"/><rect x="-15" y="-3" width="30" height="40" rx="2" fill="#f4ecd8"/><rect x="-18" y="-6" width="6" height="46" fill="#6e2020"/>`, 0],
  diya: ["Diya (lamp)", `<path d="M-16 -10 Q0 6 16 -10 Q12 -2 0 0 Q-12 -2 -16 -10Z" fill="#c4682c" stroke="#7a3a14" stroke-width="1.3"/><path d="M0 -14 Q6 -24 0 -36 Q-6 -24 0 -14Z" fill="#ffb627"/><path d="M0 -17 Q3 -23 0 -29 Q-3 -23 0 -17Z" fill="#fff3b0"/>`, 0],
  torch: ["Torch (fire)", `<rect x="-4" y="-40" width="8" height="70" rx="3" fill="#6b4a2a"/><path d="M-9 -40 Q-12 -62 0 -82 Q4 -66 10 -60 Q12 -48 9 -40Z" fill="#ff8c1a"/><path d="M-4 -42 Q-5 -56 1 -68 Q4 -56 5 -42Z" fill="#ffd84d"/>`, 0],
  flower: ["Flower", `<path d="M0 0 Q4 -30 0 -60" stroke="#3f8a3a" stroke-width="3" fill="none"/><g fill="#e8507a">${[0, 72, 144, 216, 288].map((a) => `<ellipse cx="0" cy="-70" rx="6" ry="10" transform="rotate(${a} 0 -62)"/>`).join("")}</g><circle cx="0" cy="-62" r="5" fill="#ffd34d"/>`, 0],
};
// What a hand holds (2026-12-01: each hand its own): the right hand's fields are held, held_size, held_turn, held_data
// (part ps-held, as before), the left's held_l, held_l_size, held_l_turn, held_l_data (part ps-held-l). The left hand
// mirrors a ready-made item (a talwar curves outward) and turns it the other way, so the same item points away from the body.
const HELD_KEYS = { r: { k: "held", part: "held", word: "Right hand" }, l: { k: "held_l", part: "held-l", word: "Left hand" } };
function heldSvg(o, hx, hy, side = "r") {
  const H = HELD_KEYS[side], k = o[H.k] || "", sx = side === "l" ? -1 : 1, size = Math.max(0.2, Math.min(3, (Number(o[`${H.k}_size`]) || 100) / 100));
  const t0 = o[`${H.k}_turn`], turn = Number.isFinite(Number(t0)) && t0 !== "" && t0 != null ? Number(t0) : (HELD_ITEMS[k]?.[2] ?? 0) * sx;
  let inner = "";
  if (HELD_ITEMS[k]) inner = HELD_ITEMS[k][1];
  else if (k.startsWith("img:") && o[`${H.k}_data`]) inner = `<image href="${esc(o[`${H.k}_data`])}" x="-35" y="-35" width="70" height="70" preserveAspectRatio="xMidYMid meet"/>`;
  return inner ? `<g id="ps-${H.part}" data-pivot="${hx} ${hy}"><g transform="translate(${hx} ${hy}) rotate(${turn}) scale(${(size * sx).toFixed(3)} ${size.toFixed(3)})">${inner}</g></g>` : "";
}
// Its fields in a builder: for each hand, what it holds (ready-made, or one of your images), how big and how it's turned.
const heldFields = (o = {}) => Object.entries(HELD_KEYS).map(([, H]) => `<div class="row" style="gap:10px;flex-wrap:wrap;align-items:flex-end;margin-top:8px">
    <div><label>${H.word} holds</label><select name="${H.k}" data-held style="width:auto;max-width:260px"><option value="">Nothing</option><optgroup label="Ready-made">${Object.entries(HELD_ITEMS).map(([k, [l]]) => `<option value="${k}" ${o[H.k] === k ? "selected" : ""}>${esc(l)}</option>`).join("")}</optgroup>
      <optgroup label="Your images">${(S.images || []).filter((x) => !x.hidden && x.kind !== "lottie").map((x) => `<option value="img:${esc(x.id)}">${esc(x.name)}</option>`).join("")}</optgroup></select></div>
    <label class="cb-col">Size <input type="range" name="${H.k}_size" min="40" max="200" step="5" value="${o[`${H.k}_size`] ?? 100}"></label>
    <label class="cb-col">Turned <input type="range" name="${H.k}_turn" min="-180" max="180" step="5" value="${o[`${H.k}_turn`] ?? 0}"></label></div>`).join("");
const CB_HAIR = [["short", "Short"], ["long", "Long"], ["braid", "Braid"], ["bun", "Bun"], ["curly", "Curly"], ["bald", "Bald on top"], ["none", "None"]];
const CB_OUTFIT = [["plain", "T-shirt or top"], ["kurta", "Kurta (long top)"], ["coat", "Lab coat"], ["vest", "Top with a vest"], ["sash", "Saree drape"], ["space", "Space suit"]];
// (2026-12-29, owner: "add some movable parts like leaves or something in characters") What it wears that the wind moves: a layer of its own,
// ps-leaves (stands on the head) or ps-cloth (hangs). Its long hair or braid is ps-hair. They stir by themselves; Movements → Wind blows them.
const CB_LOOSE = [["", "Nothing"], ["leaves", "Leaves on the head"], ["scarf", "Scarf"], ["cape", "Cape"]];
const CB_LOOSE_SVG = {
  leaves: () => `<g id="ps-leaves" data-pivot="100 48">${[[-62, 34, "#4f9340"], [62, 34, "#4f9340"], [-34, 42, "#62aa4c"], [34, 42, "#62aa4c"], [0, 48, "#78c05c"]].map(([deg, len, c]) => `<g transform="translate(100 50) rotate(${deg})"><path d="M0 2 Q${-len * 0.34} ${-len * 0.5} 0 ${-len} Q${len * 0.34} ${-len * 0.5} 0 2Z" fill="${c}" stroke="#2f6b2a" stroke-width="1.4" stroke-linejoin="round"/><path d="M0 0 L0 ${-len * 0.8}" stroke="#2f6b2a" stroke-width="1.2"/></g>`).join("")}</g>`,
  cape: (c) => `<g id="ps-cloth" data-pivot="100 156"><path d="M70 152 Q100 146 130 152 L156 318 Q136 330 118 320 Q100 332 82 320 Q64 330 44 318Z" fill="${c}"/><path d="M84 176 L72 316 M116 176 L128 316" stroke="${cbShade(c, 0.78)}" stroke-width="3" stroke-linecap="round" fill="none"/></g>`,
  scarf: (c) => `<g id="ps-cloth" data-pivot="116 162"><path d="M106 156 L126 156 L134 238 L112 240Z" fill="${cbShade(c, 0.86)}"/><path d="M113 228 L133 226 M112 218 L132 216" stroke="${cbShade(c, 0.6)}" stroke-width="2.5"/></g><rect x="74" y="142" width="52" height="20" rx="10" fill="${c}"/>`,
};
const cbShade = (hex, f) => "#" + [1, 3, 5].map((i) => Math.max(0, Math.min(255, Math.round(parseInt(hex.slice(i, i + 2), 16) * f))).toString(16).padStart(2, "0")).join("");
function characterSvg(o) {
  const s = CB_SKIN[o.skin] || o.skin || CB_SKIN.wheat, sd = cbShade(s, 0.86), hair = o.hair || "#1d1410", hs = o.hair_style || "short", INK = "#2b1d14";
  const long = o.outfit === "kurta" || o.outfit === "coat" || o.outfit === "sash", coat = o.outfit === "coat", helmet = o.outfit === "space";
  const top = o.top || "#3f7fd9", bottom = o.bottom || "#4a4f63", shoes = o.shoes || "#2e2a2a";
  const out = [`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 400" width="200" height="400"><title>${esc(o.name || "Character")}</title>`];
  if (o.loose === "cape") out.push(CB_LOOSE_SVG.cape(o.extra || "#d8443c"));
  if (hs === "long") out.push(`<path id="ps-hair" data-pivot="100 60" d="M50 96 Q46 30 100 34 Q154 30 150 96 L156 210 Q100 232 44 210 Z" fill="${hair}"/>`);
  if (hs === "braid") out.push(`<g id="ps-hair" data-pivot="100 60"><path d="M52 96 Q48 32 100 36 Q152 32 148 96 L150 150 Q100 160 50 150 Z" fill="${hair}"/><g fill="${hair}">${[0, 2, 3, 3, 2].map((k, i) => `<ellipse cx="${146 - k}" cy="${150 + i * 20}" rx="11" ry="12"/>`).join("")}</g><rect x="136" y="246" width="16" height="7" rx="3" fill="#d8443c"/></g>`);
  if (helmet) out.push(`<rect x="66" y="150" width="68" height="90" rx="12" fill="#c9d1db"/>`);
  const knee = Number(o.knee ?? 8) || 0, elbow = Number(o.elbow ?? 10) || 0;   // a jointed character's rest bend (degrees)
  for (const [side, x] of [["l", 79], ["r", 101]]) {
    const shoe = `<path d="M${x - 4} 380 Q${x - 4} 366 ${x + 10} 366 Q${x + 26} 366 ${x + 28} 380 Z" fill="${shoes}"/>`;
    if (o.jointed) {   // thigh (ps-leg-*) turning at the hip, shin (ps-shin-*) at the knee, a little bent
      const kx = x + 10, leg = o.shorts ? s : bottom;
      out.push(`<g id="ps-leg-${side}" data-pivot="${kx} 252"><rect x="${x}" y="248" width="20" height="74" rx="9" fill="${leg}"/>${o.shorts ? `<rect x="${x - 2}" y="246" width="24" height="52" rx="8" fill="${bottom}"/>` : ""}<circle cx="${kx}" cy="316" r="10" fill="${leg}"/>`
        + `<g id="ps-shin-${side}" data-pivot="${kx} 316"><g transform="rotate(${knee} ${kx} 316)"><rect x="${x + 1}" y="310" width="18" height="70" rx="9" fill="${leg}"/>${shoe}<circle cx="${kx}" cy="316" r="9" fill="${leg}"/></g></g></g>`);
    } else out.push(`<g id="ps-leg-${side}" data-pivot="${x + 10} 252"><rect x="${x}" y="248" width="20" height="132" rx="9" fill="${o.shorts ? s : bottom}"/>${o.shorts ? `<rect x="${x - 2}" y="246" width="24" height="52" rx="8" fill="${bottom}"/>` : ""}${shoe}</g>`);
  }
  out.push(`<rect x="62" y="148" width="76" height="${long ? 160 : 108}" rx="24" fill="${coat || helmet ? "#f4f6f8" : top}"/>`);
  if (coat) out.push(`<path d="M86 150 L100 196 L114 150 Z" fill="${top}"/><path d="M86 150 L96 200 L92 300 M114 150 L104 200 L108 300" stroke="#c9ced6" stroke-width="2" fill="none"/><rect x="112" y="214" width="16" height="12" rx="2" fill="#dfe3e8"/>`);
  if (helmet) out.push(`<rect x="88" y="176" width="24" height="16" rx="3" fill="#3c6fd1"/><circle cx="94" cy="184" r="3" fill="#e05252"/><circle cx="104" cy="184" r="3" fill="#f2c14e"/><path d="M62 232 H138" stroke="#c9d1db" stroke-width="6"/>`);
  if (o.outfit === "vest") out.push(`<path d="M66 160 Q62 230 68 262 L94 262 L96 158 Z M134 160 Q138 230 132 262 L106 262 L104 158 Z" fill="${o.extra || "#7a4b2a"}"/>`);
  if (o.outfit === "sash") out.push(`<path d="M66 156 L136 252 L136 290 L120 290 L62 196 Z" fill="${o.extra || "#3b6fb6"}"/><path d="M66 156 L136 252" stroke="#f2c14e" stroke-width="3"/>`);
  if (o.outfit === "kurta") out.push(`<path d="M84 150 L100 166 L116 150" stroke="${o.extra || "#d8443c"}" stroke-width="5" fill="none" stroke-linecap="round"/>`);
  const sleeve = coat || helmet ? "#f4f6f8" : top;
  for (const [side, x] of [["l", 46], ["r", 137]]) {
    const ax = x + 8.5, hand = `<circle cx="${ax}" cy="256" r="10" fill="${helmet ? "#e8ecf0" : s}"/>`, held = heldSvg(o, ax, 256, side);   // each hand its own
    if (o.jointed) {   // upper arm (ps-arm-*) at the shoulder, forearm (ps-forearm-*) at the elbow, a little bent; the hand and what it holds on the forearm
      const el = side === "l" ? -elbow : elbow, cuff = helmet ? "#f4f6f8" : s;
      out.push(`<g id="ps-arm-${side}" data-pivot="${ax} 162"><rect x="${x}" y="156" width="17" height="60" rx="8.5" fill="${s}"/><rect x="${x - 1}" y="154" width="19" height="58" rx="9" fill="${sleeve}"/><circle cx="${ax}" cy="210" r="8.5" fill="${helmet ? sleeve : s}"/>`
        + `<g id="ps-forearm-${side}" data-pivot="${ax} 210"><g transform="rotate(${el} ${ax} 210)"><rect x="${x}" y="204" width="17" height="52" rx="8.5" fill="${cuff}"/>${helmet ? `<rect x="${x - 1}" y="202" width="19" height="40" rx="9" fill="${sleeve}"/>` : ""}${hand}${held}<circle cx="${ax}" cy="210" r="8" fill="${helmet ? sleeve : s}"/></g></g></g>`);
    } else out.push(`<g id="ps-arm-${side}" data-pivot="${ax} 162"><rect x="${x}" y="156" width="17" height="98" rx="8.5" fill="${s}"/><rect x="${x - 1}" y="154" width="19" height="${helmet ? 92 : 58}" rx="9" fill="${sleeve}"/>${hand}${held}</g>`);
  }
  if (o.loose === "scarf") out.push(CB_LOOSE_SVG.scarf(o.extra || "#d8443c"));
  out.push(`<g id="ps-head" data-pivot="100 146">`);
  if (helmet) out.push(`<circle cx="100" cy="92" r="60" fill="#e9eef3" stroke="#b9c3cf" stroke-width="4"/>`);
  out.push(`<rect x="92" y="124" width="16" height="30" rx="6" fill="${sd}"/><circle cx="55" cy="97" r="9" fill="${sd}"/><circle cx="145" cy="97" r="9" fill="${sd}"/><circle cx="100" cy="92" r="46" fill="${s}"/>`);
  out.push({
    short: `<path d="M54 94 Q50 38 100 38 Q150 38 146 94 Q138 60 104 58 Q84 70 60 66 Q56 78 54 94Z" fill="${hair}"/>`,
    long: `<path d="M54 96 Q52 40 100 40 Q148 40 146 96 Q140 66 100 60 Q64 64 54 96Z" fill="${hair}"/>`,
    braid: `<path d="M54 94 Q52 40 100 40 Q148 40 146 94 Q132 60 100 62 Q70 60 54 94Z" fill="${hair}"/>`,
    bun: `<circle cx="100" cy="44" r="17" fill="${hair}"/><path d="M54 94 Q52 44 100 44 Q148 44 146 94 Q136 64 100 62 Q64 64 54 94Z" fill="${hair}"/>`,
    bald: `<path d="M54 100 Q52 74 64 64 Q60 84 62 104Z M146 100 Q148 74 136 64 Q140 84 138 104Z" fill="${hair}"/>`,
    curly: `<g fill="${hair}">${[[-1, .1], [-.9, .5], [-.6, .85], [-.2, 1], [.2, 1], [.6, .85], [.9, .5], [1, .1]].map(([c, sn]) => `<circle cx="${100 + 44 * c}" cy="${86 - 40 * sn}" r="15"/>`).join("")}</g>`,
    none: "",
  }[hs] || "");
  if (o.loose === "leaves") out.push(CB_LOOSE_SVG.leaves());
  out.push(`<circle cx="74" cy="110" r="7" fill="#e88" opacity=".28"/><circle cx="126" cy="110" r="7" fill="#e88" opacity=".28"/>`);
  const fo = { ink: INK, brow: hs === "bald" || hs === "none" ? "#9a9a9a" : cbShade(hair, 1.2), thick: !!o.thick_brows };   // its face's expressions (2026-12-01)
  out.push(faceLayers(fo, "brows"));
  out.push(`<g id="ps-eyes"><ellipse cx="83" cy="95" rx="5.5" ry="7" fill="${INK}"/><ellipse cx="117" cy="95" rx="5.5" ry="7" fill="${INK}"/><circle cx="85" cy="92" r="1.8" fill="#fff"/><circle cx="119" cy="92" r="1.8" fill="#fff"/></g>`);
  out.push(faceLayers(fo, "eyes"));
  if (o.glasses) out.push(`<g fill="none" stroke="#3a3a3a" stroke-width="2.5"><circle cx="83" cy="95" r="12"/><circle cx="117" cy="95" r="12"/><path d="M95 95 H105 M71 93 L58 90 M129 93 L142 90"/></g>`);
  out.push(`<path d="M100 99 Q96 108 100 110" stroke="${cbShade(s, 0.7)}" stroke-width="2.5" fill="none" stroke-linecap="round"/>`);
  if (o.bindi) out.push(`<circle cx="100" cy="74" r="3" fill="#d8443c"/>`);
  if (o.mustache) out.push(`<path d="M84 114 Q92 108 100 113 Q108 108 116 114 Q108 118 100 115 Q92 118 84 114Z" fill="${hs === "bald" || hs === "none" ? "#e6e6e6" : hair}"/>`);
  if (o.beard) out.push(`<path d="M60 104 Q62 146 100 148 Q138 146 140 104 Q126 132 100 132 Q74 132 60 104Z" fill="${hs === "bald" || hs === "none" ? "#ececec" : hair}"/>`);
  out.push(`<path id="ps-mouth-closed" d="M89 119 Q100 128 111 119" stroke="${INK}" stroke-width="3" fill="none" stroke-linecap="round"/>`);
  out.push(`<g id="ps-mouth-open" style="opacity:0"><ellipse cx="100" cy="121" rx="9" ry="7.5" fill="#5e1a1a"/><ellipse cx="100" cy="125" rx="5.5" ry="3" fill="#e46a6a"/></g>`);
  out.push(faceLayers(fo, "mouth"));
  if (helmet) out.push(`<path d="M46 70 Q100 20 154 70" stroke="#ffffff" stroke-width="5" fill="none" opacity=".55"/><circle cx="100" cy="92" r="60" fill="#9fd3ff" opacity=".12"/>`);
  out.push(`</g></svg>`);
  return out.join("");
}
