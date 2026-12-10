// 🎨 Drawing desk: an add-on of Pixel Studios (2026-12-03). Loaded by the studio's page after app.js when this folder is
// in Pixel Studios/user-additional-features/ (it uses the page's helpers: modal, call, $, esc, movesPanel…), or by
// the same page on its own (start.sh, which runs a private studio showing only the desk). Build an SVG (skeletons: simple and jointed characters, held items),
// draw a character, a scene or an object layer by layer, Edit → Drawing desk, expressions, variants drawn on it.
// It registers what it offers in ADDONS["drawing-desk"].
// A picture's address: the studio's ("user-data/…", from its root), or one of its own on its own (data: or blob:)
// (2026-12-03) moved here from the studio's app.js: only the desk uses them
// The rig parts, for making a pasted SVG move: [part, what it does]
const RIG_PARTS = [["head", "Head (nods; turns at its bottom)"], ["eyes", "Eyes (blink)"], ["mouth-closed", "Mouth, closed"], ["mouth-open", "Mouth, open (shown while talking)"],
  ["arm-l", "Arm on the left (waves; turns at its top)"], ["arm-r", "Arm on the right"], ["leg-l", "Leg on the left (walks)"], ["leg-r", "Leg on the right"]];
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
const cbShade = (hex, f) => "#" + [1, 3, 5].map((i) => Math.max(0, Math.min(255, Math.round(parseInt(hex.slice(i, i + 2), 16) * f))).toString(16).padStart(2, "0")).join("");
function characterSvg(o) {
  const s = CB_SKIN[o.skin] || o.skin || CB_SKIN.wheat, sd = cbShade(s, 0.86), hair = o.hair || "#1d1410", hs = o.hair_style || "short", INK = "#2b1d14";
  const long = o.outfit === "kurta" || o.outfit === "coat" || o.outfit === "sash", coat = o.outfit === "coat", helmet = o.outfit === "space";
  const top = o.top || "#3f7fd9", bottom = o.bottom || "#4a4f63", shoes = o.shoes || "#2e2a2a";
  const out = [`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 400" width="200" height="400"><title>${esc(o.name || "Character")}</title>`];
  if (hs === "long") out.push(`<path d="M50 96 Q46 30 100 34 Q154 30 150 96 L156 210 Q100 232 44 210 Z" fill="${hair}"/>`);
  if (hs === "braid") out.push(`<path d="M52 96 Q48 32 100 36 Q152 32 148 96 L150 150 Q100 160 50 150 Z" fill="${hair}"/><g fill="${hair}">${[0, 2, 3, 3, 2].map((k, i) => `<ellipse cx="${146 - k}" cy="${150 + i * 20}" rx="11" ry="12"/>`).join("")}</g><rect x="136" y="246" width="16" height="7" rx="3" fill="#d8443c"/>`);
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
// ---- ＋ → Draw a character / a scene / an object: one drawing board in three modes. Layers keep parts apart (for a
// character, the layers are its rig: whatever is on "Arm, left" moves as the left arm). Ready-made shapes for each
// mode, plus ellipse, box, pen and line; every shape can be moved, resized, flipped, recoloured, copied and mirrored.
// Saved as SVG code in your images (a character comes out rigged; a scene is a 9:16 place; an object a thing).
const SKIN0 = "#e3ad78", SKIN1 = "#c99567", INK0 = "#2b1d14", HAIR0 = "#1d1410";
const dcArm = (x, sleeve, len, hand = SKIN0) => `<rect x="${x}" y="156" width="17" height="98" rx="8.5" fill="${SKIN0}"/><rect x="${x - 1}" y="154" width="19" height="${len}" rx="9" fill="${sleeve}"/><circle cx="${x + 8.5}" cy="256" r="10" fill="${hand}"/>`;
const dcLeg = (x, trousers, shoe, shortsTo = 0) => `<rect x="${x}" y="248" width="20" height="132" rx="9" fill="${shortsTo ? SKIN0 : trousers}"/>${shortsTo ? `<rect x="${x - 2}" y="246" width="24" height="${shortsTo}" rx="8" fill="${trousers}"/>` : ""}<path d="M${x - 4} 380 Q${x - 4} 366 ${x + 10} 366 Q${x + 26} 366 ${x + 28} 380 Z" fill="${shoe}"/>`;
const dcPair = (fn) => [["arm-l", fn(46)], ["arm-r", fn(137)]];
const dcLegs = (fn) => [["leg-l", fn(79)], ["leg-r", fn(101)]];
const dcEars = (l, r, y = 97) => `<circle cx="${l}" cy="${y}" r="9" fill="${SKIN1}"/><circle cx="${r}" cy="${y}" r="9" fill="${SKIN1}"/>`;
const dcNeck = `<rect x="92" y="124" width="16" height="30" rx="6" fill="${SKIN1}"/>`;
// [category, [[name, [[layer, svg], …]], …], thumbnail viewBox]
// (2026-12-03, Ayan) The ready-made shapes are files: this folder's "user-readymade-shapes/<pack>.json" (one file per
// pack, each shape's SVG inside it), read each time the desk opens (GET /api/drawing-desk/packs). DESK_PRE[mode] = the shape lists as the
// board uses them: [category, [[shape name, [[layer ("" = the one you're on), markup]], its own viewBox?]], viewBox].
const DESK_PRE = { character: [], scene: [], object: [] };
// (2026-12-03, Ayan) the ? beside Ready-made shapes: who to ask for more (no folders or files named, as for a missing add-on)
const DESK_MORE_SHAPES = "To get more ready-made shapes, contact the app administrator. ★ Your SVGs, at the bottom of this list, also lets you reuse your own pictures.";
async function deskPacks() {
  const d = await fetch("/api/drawing-desk/packs", { cache: "no-store" }).then((r) => r.ok ? r.json() : null).catch(() => null);
  if (!d) { toast("The ready-made shapes couldn't be read (user-readymade-shapes): the desk opens without them."); return; }
  if ((d.problems || []).length) toast(`Some ready-made shapes were left out: ${d.problems.slice(0, 2).join("; ")}${d.problems.length > 2 ? "…" : ""}`);
  const parse = (svg) => {
    const doc = new DOMParser().parseFromString(svg, "image/svg+xml"), root = doc.documentElement;
    if (root.nodeName !== "svg" || doc.querySelector("parsererror")) return null;
    const vb = root.getAttribute("viewBox") || "";   // (code review 2026-12-08 #32) only numbers go into the page's markup
    return { vb: /^-?[\d.]+([ ,]+-?[\d.]+){3}$/.test(vb.trim()) ? vb.trim() : "", parts: [...root.children].filter((g) => g.hasAttribute("data-desk-layer")).map((g) => [g.getAttribute("data-desk-layer"), g.innerHTML]) };
  };
  for (const mode of Object.keys(DESK_PRE)) {
    DESK_PRE[mode] = [...(d.packs || [])].filter((pk) => (pk.for || []).includes(mode)).sort((a, b) => (a.order - b.order) || a.name.localeCompare(b.name))
      .flatMap((pk) => pk.categories.map((c) => [c.name, c.shapes.map((s) => { const x = parse(s.svg); return x && x.parts.length ? [s.name, x.parts, s.own_view ? x.vb : undefined] : null; }).filter(Boolean), c.viewBox]))
      .filter(([, list]) => list.length);
  }
}
const DC_MODES = {
  character: { title: "Draw a character", w: 200, h: 400, layer: "head", tags: "character, rigged",
    layers: [["hair-back", "Hair (behind)", "", "Hair"], ["leg-l", "Leg, left", "leg-l"], ["leg-r", "Leg, right", "leg-r"], ["body", "Body", ""], ["arm-l", "Arm, left", "arm-l"], ["held-l", "Held item, left hand (moves with the left arm)", "held-l"], ["arm-r", "Arm, right", "arm-r"], ["held", "Held item, right hand (moves with the right arm)", "held"],
      ["head", "Head and hair", "head"], ["face", "Face details (brows, nose, glasses)", "head"], ["eyes", "Eyes (blink)", "eyes"], ["mouth-closed", "Mouth, closed", "mouth-closed"], ["mouth-open", "Mouth, open (while talking)", "mouth-open"]],
    note: "Draw each part on its own layer: arms hang down from the shoulder, legs from the hip, the head sits on the neck. The open mouth is hidden except while talking (pick its layer to see it).",
    guide: `<circle cx="100" cy="92" r="46" fill="none" stroke="#88a" stroke-dasharray="3 3"/><rect x="62" y="148" width="76" height="108" rx="24" fill="none" stroke="#88a" stroke-dasharray="3 3"/><rect x="46" y="156" width="17" height="100" rx="8" fill="none" stroke="#88a" stroke-dasharray="3 3"/><rect x="137" y="156" width="17" height="100" rx="8" fill="none" stroke="#88a" stroke-dasharray="3 3"/><rect x="79" y="248" width="20" height="132" rx="9" fill="none" stroke="#88a" stroke-dasharray="3 3"/><rect x="101" y="248" width="20" height="132" rx="9" fill="none" stroke="#88a" stroke-dasharray="3 3"/><path d="M0 380 H200" stroke="#88a"/>` },
  scene: { title: "Draw a scene (a place)", w: 540, h: 960, layer: "middle", tags: "place, background",
    layers: [["sky", "Sky (and walls)", ""], ["far", "Far away", ""], ["middle", "Middle", ""], ["ground", "Ground and water", ""], ["front", "In front", ""]],
    note: "A 9:16 place to stand characters in front of: sky at the back, things further away on the layers below it, the ground, then anything in front. It's used as a scene's place picture (background).",
    guide: `<g fill="none" stroke="#88a" stroke-dasharray="6 6"><path d="M180 0 V960 M360 0 V960 M0 320 H540 M0 640 H540"/><rect x="0" y="0" width="540" height="960"/></g>` },
  object: { title: "Draw an object (a thing)", w: 200, h: 200, layer: "main", tags: "thing",
    layers: [["back", "Behind", ""], ["main", "Main", ""], ["details", "Details", ""], ["front", "In front", ""]],
    note: "A thing for scenes (a prop at the bottom corners, or anything in Pictures in this scene). Keep it centred with a little room around it.",
    guide: `<g fill="none" stroke="#88a" stroke-dasharray="4 4"><rect x="10" y="10" width="180" height="180"/><path d="M100 0 V200 M0 100 H200"/></g>` },
};
const DC_MIRROR = { "leg-l": "leg-r", "leg-r": "leg-l", "arm-l": "arm-r", "arm-r": "arm-l" };
const DC_FACE = new Set(["eyes", "brows", "mouth"]);   // movable parts drawn in the head (on top of it)
const DC_TOOLS = [["select", "↖", "Select and drag (Delete removes, arrows nudge)"], ["fill", "🪣", "Fill: click a shape on the layer you're on to give it the fill colour (Shift-click: its line colour). Works inside ready-made shapes too, one piece at a time"], ["ellipse", "◯", "Ellipse"], ["rect", "▭", "Rectangle"], ["round", "▢", "Rounded box"], ["pen", "✎", "Draw freehand"], ["line", "╱", "Line"]];
// The desk opens with its ready-made shapes read fresh from its folder (2026-12-03)
async function drawBoard(mode = "character", opts = {}) { await deskPacks(); return drawBoardNow(mode, opts); }
function drawBoardNow(mode = "character", opts = {}) {
  const b = dcState(mode);
  b.edit = opts.edit || null;   // a picture of yours being changed (Edit → Drawing desk, 2026-12-01): saved back into it
  b.variant = opts.variant || null;   // (2026-12-03) a variant of it: {image, id ("" = a new one), name, of}
  MV.id = "";   // its Movements start empty (a picture being changed: its own)
  if (b.edit) { MV.id = "draft-" + mode; MV.st = structuredClone(b.edit.moves || {}); }
  b.gone = new AbortController();   // the desk's own listeners on the shared pop-up body end when it closes
  // (2026-12-01) a scene's moving elements (a rigged picture added to it: e1, e2…), each one's own movements, the scene
  // timeline that combines them, and the scene's other moves; built (Skeleton → Build a scene) or drawn
  b.build = !!opts.build; b.els = {}; b.elMoves = {}; b.timeline = []; b.ownCustom = [];
  b.newEl = () => { let n = 1; while (b.els[`e${n}`]) n++; return `e${n}`; };
  modal(dcBoardHtml(b), (fd) => dcSave(b, fd), { cls: "wide xwide", onClose: () => { b.gone.abort(); $(".tp-stage", $("#modal-body"))?._stop?.(); } });
  b.root = $("#modal-body"); b.svg = $(".dc-svg", b.root); b.L = (k) => $(`g[data-layer="${k}"]`, b.svg);
  wireTagEditors(b.root);
  dcCore(b);
  dcWirePresets(b);
  dcWireTools(b);
  dcWireSelection(b);
  dcWireLayers(b);
  dcExport(b);
  dcWireTabs(b);
  b.sceneMoves = () => dcSceneMoves(b);
  b.drawPresets(); b.showMouth(); b.counts(); b.objPv();
  if (b.edit) b.loadForEdit(b.edit);
  if (b.build) {   // Build a scene: a sky and the ground to start with; items are added from the shapes and dragged into place
    const ci = (n) => b.PRE.findIndex(([c]) => c === n);
    b.putPreset(ci("Skies"), 0, true); b.putPreset(ci("Ground and water"), 0, true);
    const cat = ci("Sun, moon, clouds"); if (cat >= 0) { b.st.cat = cat; $(".dc-cats", b.root).value = String(cat); b.drawPresets(); }
    b.select(null); b.st.undo = []; b.st.redo = []; b.histBtns(); MODAL.dirty = false;
    $(".sb-sky", b.root)?.addEventListener("change", (e) => b.putPreset(ci("Skies"), Number(e.target.value), true));
    $(".sb-ground", b.root)?.addEventListener("change", (e) => b.putPreset(ci("Ground and water"), Number(e.target.value), true));
  }
}
// Which desk a picture of yours opens on: a character (rigged, or tagged character), a place, or else an object.
// The drawing desk's state: its kind (character, scene, object), size, layers (a movable part adds one), ready-made
// shapes, and what's chosen (tool, layer, colours, selection, undo and redo). The parts below add the board's
// elements (root, svg, L) and their own functions to it.
function dcState(mode) {
  // (2026-12-03) the shapes come from the packs in user-readymade-shapes/ (the animals pack is for characters and objects)
  const M = DC_MODES[mode], W = M.w, H = M.h, LAYERS = M.layers.map((x) => [...x]), PRE = DESK_PRE[mode] || [];   // (2026-12-03) from the packs, read as the desk opened
  const KIND_TAG = { character: "character", scene: "place", object: "thing" }[mode];
  const layerBtn = ([k, l, part]) => `<option value="${esc(k)}" ${k === st.layer ? "selected" : ""}>${esc(l)}${part ? " 🦴" : ""}</option>`;   // (2026-12-01) the layer picker is a dropdown
  const st = { tool: "select", layer: M.layer, fill: mode === "scene" ? "#5d8f3a" : "#e3ad78", stroke: "#2b1d14", sw: 0, sel: null, undo: [], redo: [], cat: 0 };
  const thumb = (parts, vb) => `<svg viewBox="${vb}" xmlns="http://www.w3.org/2000/svg">${(parts.length > 3 ? parts.slice(0, 1) : parts).map(([, svgs]) => svgs.replaceAll("{ID}", "t" + Math.random().toString(36).slice(2, 7))).join("")}</svg>`;
  const ASPECT_LAYER = {};   // a movable part's layer → its aspect (Catalog → Templates → Movable aspects)
  const keepPivot = {};   // a picture being changed: each part's own pivot, kept while the part isn't moved or resized
  return { mode, M, W, H, LAYERS, PRE, KIND_TAG, st, layerBtn, thumb, ASPECT_LAYER, keepPivot };
}
// The drawing desk's pop-up: Drawing desk, Movements and Details tabs
function dcBoardHtml(b) {
  const { mode, M, W, H, LAYERS, PRE, KIND_TAG, st, layerBtn } = b;
  const ci = (n) => PRE.findIndex(([c]) => c === n), opts = (n) => (PRE[ci(n)]?.[1] || []).map(([nm], i) => `<option value="${i}">${esc(nm)}</option>`).join("");
  return `<h2>${b.variant ? (b.variant.id ? `Change the variant “${esc(b.variant.name)}” of “${esc(b.variant.of)}”` : `A new variant of “${esc(b.variant.of)}”`) : b.edit ? `Change “${esc(b.edit.name)}”` : b.build ? "🏞 Build a scene" : esc(M.title)}</h2>
    ${tabBar([["desk", b.build ? "Scene" : "Drawing desk"], ["moves", "Movements"], ["details", "Details"]], "desk", { attr: "dct", cls: "imp-tabs dc-tabs", label: "Making it" })}
    <div class="dc-pane" data-dcp="desk"><div class="dc-wrap"><div class="dc-left">
      <div class="dc-tools">${DC_TOOLS.filter(([k]) => !b.build || k === "select" || k === "fill").map(([k, ic, tip]) => `<button type="button" class="tog dc-tool" data-tool="${k}" aria-pressed="${k === st.tool}" data-tip="${esc(tip)}">${ic}</button>`).join("")}
        <span class="dc-sep"></span><label class="dc-col" data-tip="Fill colour (of new shapes, and of the selected one)">Fill<input type="color" class="dc-fill" value="${st.fill}"></label>
        <label class="dc-col" data-tip="Line colour">Line<input type="color" class="dc-stroke" value="${st.stroke}"></label>
        <label class="dc-col" data-tip="Line width (0 = no line)">Width<input type="number" class="dc-sw" min="0" max="20" step="0.5" value="${st.sw}" style="width:52px"></label>
        <span class="dc-sep"></span><button type="button" class="ghost small dc-undo" data-tip="Undo (⌘Z)" disabled>↶</button><button type="button" class="ghost small dc-redo" data-tip="Redo (⌘⇧Z)" disabled>↷</button>
        <span class="dc-selbtns"><button type="button" class="ghost small dc-smaller" data-tip="Smaller" disabled>−</button><button type="button" class="ghost small dc-bigger" data-tip="Bigger" disabled>＋</button>
          <button type="button" class="ghost small dc-flip" data-tip="Flip left ↔ right" disabled>⇆</button><button type="button" class="ghost small dc-dup" data-tip="Duplicate" disabled>⧉</button>
          ${mode === "character" ? `<button type="button" class="ghost small dc-mirror" data-tip="Copy to the other side (left ↔ right arm or leg)" disabled>⇋</button>` : ""}
          <button type="button" class="ghost small dc-back" data-tip="Send backward one step in its layer" disabled>↓</button><button type="button" class="ghost small dc-fwd" data-tip="Bring forward one step in its layer" disabled>↑</button><button type="button" class="ghost small dc-front" data-tip="Bring to front in its layer" disabled>⤒</button><button type="button" class="ghost small dc-del" data-tip="Remove" disabled>🗑</button></span></div>
      <div class="dc-board"><svg class="dc-svg mode-${mode}" tabindex="0" viewBox="0 0 ${W} ${H}" xmlns="http://www.w3.org/2000/svg">
        <g class="dc-guide" pointer-events="none" opacity=".2">${M.guide}</g>${LAYERS.map(([k]) => `<g data-layer="${k}"></g>`).join("")}</svg></div>
      <div class="row" style="gap:10px;margin-top:6px;flex-wrap:wrap"><label class="check" style="margin:0"><input type="checkbox" class="dc-guide-on" checked> Show the guide</label>
        <label class="check" style="margin:0"><input type="checkbox" class="dc-solo"> Edit selected layer ${help("Only the shapes on the layer you draw on can be picked, moved or changed; the other layers can't be touched. Pick another layer in Layer you draw on to work there.")}</label>
        <label class="row" style="gap:6px;margin:0;font-weight:400">Other layers <select class="dc-others" style="width:auto" aria-label="Other layers"><option value="show">Show</option><option value="dim">Dim</option><option value="hide">Hide</option></select></label>
        ${mode === "character" ? `<button type="button" class="ghost small dc-start" data-tip="Start from a built character (its shapes go on the right layers), to change it">Start from a built character</button>` : ""}
        <button type="button" class="ghost small dc-clear">Clear all</button></div></div>
    <div class="dc-right">
      ${b.build ? `<div class="ss-grid"><label>Sky</label><select class="sb-sky">${opts("Skies")}</select><label>Ground</label><select class="sb-ground">${opts("Ground and water")}</select></div>
        <div class="muted" style="font-size:12px;margin:6px 0 10px">Add items below: clouds, the sun, hills, houses, trees, or ★ your own pictures (rigged ones, like birds or a city with window lights, bring their movements). Then drag each into place; − and ＋ resize the one picked. Their movements are in the Movements tab.</div>` : ""}
      <div class="dc-pre-head" style="margin:10px 0 4px;font-size:12px;color:var(--muted)"><label style="display:inline;margin:0">${b.build ? "Add items" : "Ready-made shapes"}</label> ${help(DESK_MORE_SHAPES)} <span style="font-weight:400">(click to add, then move, resize or recolour)</span></div>
      <select class="dc-cats" aria-label="Which ready-made shapes">${PRE.map(([c], i) => `<option value="${i}" ${i === 0 ? "selected" : ""}>${esc(c)}</option>`).join("")}<option value="mine">★ Your SVGs (your own SVG images, to reuse)</option></select>
      <input type="search" class="dc-mine-q" placeholder="Search your SVGs…" hidden style="margin-top:6px">
      <div class="dc-presets"></div>
      <label>Layer you draw on</label><select class="dc-layers" aria-label="Layer you draw on">${LAYERS.map(layerBtn).join("")}</select>
      <div class="muted dc-layer-n" style="font-size:12px;margin-top:3px"></div>
      <details class="dc-order" style="margin-top:8px"><summary>Reorder layers</summary><div class="muted" style="font-size:12px;margin:4px 0 6px">Drag a layer up to bring it to the front, down to send it back.${mode === "character" ? " The saved character keeps this order. Held items stay in their arm and face parts (eyes, mouths, brows) in the head, so they move with them: their order counts among themselves." : ""}</div><div class="dc-order-list"></div></details>
      <div class="row" style="gap:6px;margin-top:6px"><button type="button" class="ghost small dc-addpart" data-tip="Add a part that moves (a tail, wings, ears…) as a layer of its own">＋ A movable part</button>${help(`A movable part is a layer that moves in scenes as a named part. Only parts listed in Catalog → Templates → Movable aspects with the tag “${KIND_TAG}” can be added here; add new kinds of part there first. Movements (the next tab) then move them.`)}</div>
      <div class="muted" style="font-size:12px;margin-top:6px">${esc(M.note)}</div></div></div></div>
    <div class="dc-pane" data-dcp="moves" hidden></div>
    <div class="dc-pane dc-details" data-dcp="details" hidden><div class="dc-det-grid"><div>
      <label>Name</label><input name="name" maxlength="80" value="${esc(b.edit?.name || "")}" placeholder="${mode === "character" ? "e.g. Robo the robot" : mode === "scene" ? "e.g. Village by the river" : "e.g. Red gift box"}">
      <label>Tags</label>${tagEditor("tags", b.edit ? (b.edit.tags || []).join(", ") : M.tags)}
      <label>Description <span class="muted" style="font-weight:400">what it shows (optional)</span></label><textarea name="description" rows="3" maxlength="2000">${esc(b.edit?.description || "")}</textarea>
      <div class="muted dc-parts-sum" style="font-size:12px;margin-top:8px"></div></div>
      <div>${mode === "object" ? `<div class="dc-objpv"></div>` : previewBox("tp-mid")}</div></div></div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${b.edit ? "Save changes" : "Add to my images"}</button></div>`;
}
// A scene's Movements tab (2026-12-01): 🧩 Elements, each moving element's own movements (as on its picture: on or off,
// speed, amount, more added), and 🎬 Scene timeline, which combines them: each entry one element's movement from a time
// (or after another ends), for some seconds or till the end, overlapping as they like; ▶ plays the scene with them.
function sceneMovesPane(b) {
  const { root, svg } = b, pane = $('[data-dcp="moves"]', root);
  const on = [...new Set($$("[data-el]", svg).map((x) => x.dataset.el))].filter((e) => b.els[e]);
  const ui = b.smUi ||= { tab: "els", el: "" };
  if (!on.includes(ui.el)) ui.el = on[0] || "";
  $(".tp-stage", pane)?._stop?.();
  if (!on.length) { pane.innerHTML = `<div class="muted" style="padding:12px">No moving elements yet. In ${b.build ? "Add items" : "Ready-made shapes"} pick ★ Your SVGs and add a rigged picture (🦴: birds, a city with window lights…): it comes in as an element with its movements, and they show here.</div>`; return; }
  const nameOf = (e) => `${b.els[e].name} (${e})`, partsOf = (e) => b.els[e]?.parts || [];
  const mvs = (e) => (S.movements || []).filter((m) => !m.action && moveType(m) === "rigged-2d").sort((p, q) => (moveFits(q, partsOf(e)) - moveFits(p, partsOf(e))) || p.name.localeCompare(q.name));
  const row = (t, i) => `<div class="sm-row" data-i="${i}"><b class="sm-n">${i + 1}</b>
      <select class="sm-e" aria-label="Element">${on.map((e) => `<option value="${esc(e)}" ${t.element === e ? "selected" : ""}>${esc(nameOf(e))}</option>`).join("")}</select>
      <select class="sm-m" aria-label="Movement"><option value="">Pick a movement…</option>${mvs(t.element).map((m) => `<option value="${esc(m.id)}" ${t.movement === m.id ? "selected" : ""}>${moveFits(m, partsOf(t.element)) ? "" : "✕ "}${esc(m.name)}</option>`).join("")}</select>
      <select class="sm-after" aria-label="Starts"><option value="">starts at</option>${b.timeline.slice(0, i).map((_, k) => `<option value="${k}" ${t.after === k ? "selected" : ""}>starts after #${k + 1} ends</option>`).join("")}</select>
      <span class="sm-at" ${t.after != null ? "hidden" : ""}><input type="number" class="sm-from" min="0" max="600" step="0.1" value="${t.from ?? 0}" aria-label="Starts at (seconds)"> s</span>
      <span>for <input type="number" class="sm-for" min="0.1" max="600" step="0.1" value="${t.to != null ? +(t.to - (t.from || 0)).toFixed(2) : ""}" placeholder="till the end" aria-label="For (seconds)"> s</span>
      <button type="button" class="ghost small icon-only sm-del" aria-label="Take it off" data-tip="Take it off">✕</button></div>`;
  pane.innerHTML = `${tabBar([["els", "🧩 Elements"], ["tl", "🎬 Scene timeline"]], ui.tab, { attr: "smt", cls: "imp-tabs", label: "Scene movements" })}
    <div class="sm-p" data-smp="els" ${ui.tab === "els" ? "" : "hidden"}><div class="ss-grid" style="margin:8px 0"><label>Showing</label><select class="sm-el" aria-label="Which element">${on.map((e) => `<option value="${esc(e)}" ${e === ui.el ? "selected" : ""}>${esc(nameOf(e))}</option>`).join("")}</select></div>
      <div class="muted" style="font-size:12px;margin-bottom:6px">This element's own movements, always on in the scene (as on its picture): turn one off, change its speed or amount, or add more. Combine them over time in 🎬 Scene timeline.</div><div class="sm-elpane"></div></div>
    <div class="sm-p" data-smp="tl" ${ui.tab === "tl" ? "" : "hidden"}><div class="muted" style="font-size:12px;margin:8px 0">Combine the elements' movements over time: each starts at a time or after another ends, and runs for some seconds or till the end. They can overlap (birds flap while the lights flicker) or follow each other. ✕ in a list: that movement doesn't fit the element's parts.</div>
      <div class="sm-rows">${b.timeline.map(row).join("") || `<div class="muted" style="font-size:12px">Nothing on the timeline yet.</div>`}</div>
      <div class="row" style="gap:6px;margin-top:8px"><button type="button" class="ghost small sm-add">＋ A movement on the timeline</button></div>
      <div class="sm-pvw" style="margin-top:10px;max-width:260px">${previewBox("tp-mid")}</div><div class="muted" style="font-size:12px">▶ plays the scene with its elements' movements and the timeline (8 s).</div></div>`;
  wireTabBar(pane, "smt", (k) => { ui.tab = k; if (k !== "tl") $(".sm-pvw .tp-stage", pane)?._stop?.(); }, { panes: [".sm-p", "data-smp"] });
  const showEl = () => {   // the element's own movements, in the same panel a picture's are changed in
    const e = ui.el, box = $(".sm-elpane", pane);
    MV.st = b.elMoves[e] ||= { moves: {}, custom: [] }; MV.sel = "c0"; MV.mode = MV.st.custom.length ? "" : "add";   // none yet: the list to add from
    const x = { id: `draft-scene-${e}`, name: b.els[e].name, rig: partsOf(e), tags: imageOf(b.els[e].src)?.tags || [], moves: MV.st };
    box.innerHTML = movesPanel(x, true);
    wireMovesPanel(box, x, { embedded: true, noActs: true, parts: () => partsOf(e), pic: () => ({ svg: b.els[e].svg || "" }) });
  };
  showEl();
  $(".sm-el", pane).addEventListener("change", (e) => { ui.el = e.target.value; showEl(); });
  const rows = $(".sm-rows", pane), redraw = () => { ui.tab = "tl"; sceneMovesPane(b); }, dirty = () => { MODAL.dirty = true; };
  rows.addEventListener("change", (ev) => {
    const r = ev.target.closest(".sm-row"); if (!r) return;
    const i = Number(r.dataset.i), t = b.timeline[i];
    if (ev.target.matches(".sm-e")) { t.element = ev.target.value; const mm = movementOf(t.movement); if (t.movement && (!mm || !moveFits(mm, partsOf(t.element)))) t.movement = ""; dirty(); return redraw(); }
    if (ev.target.matches(".sm-m")) t.movement = ev.target.value;
    if (ev.target.matches(".sm-after")) { if (ev.target.value === "") delete t.after; else t.after = Number(ev.target.value); dirty(); return redraw(); }
    const from = Math.max(0, Number($(".sm-from", r).value) || 0), len = $(".sm-for", r).value === "" ? null : Math.max(0.1, Number($(".sm-for", r).value) || 0.1);
    t.from = t.after != null ? 0 : from; if (len == null) delete t.to; else t.to = +(t.from + len).toFixed(2);
    dirty();
  });
  rows.addEventListener("click", (ev) => {
    const d = ev.target.closest(".sm-del"); if (!d) return;
    const i = Number(d.closest(".sm-row").dataset.i);
    b.timeline.splice(i, 1);
    b.timeline.forEach((t) => { if (t.after === i) delete t.after; else if (t.after > i) t.after -= 1; });
    dirty(); redraw();
  });
  $(".sm-add", pane).addEventListener("click", () => {
    if (b.timeline.length >= 40) return toast("At most 40 movements on the timeline.");
    b.timeline.push({ element: ui.el || on[0], movement: "", from: 0, to: 3 }); dirty(); redraw();
  });
  wirePreviewBox($(".sm-pvw .tp-pv", pane), () => {   // the scene as it will move in a video
    const name = $("[name=name]", root).value || "Scene", u = "/draft-scene.svg";
    SVG_TEXT[u] = b.exportSvg(name); URL_MOVES[u] = b.sceneMoves();
    return [{ ...(tplOf("place-reveal")?.slots || soloSlots(blockOf("slow-zoom-in") || {})) }, {}, { place: u, chars: [], text: "", narration: "" }, 8];
  });
}
// A scene's movements as saved (2026-12-01): its other moves, each element's own (tagged with it) and its timeline (an
// "after" kept pointing at the same entry when one before it was taken out with its element)
function dcSceneMoves(b) {
  const on = new Set($$("[data-el]", b.svg).map((x) => x.dataset.el).filter((e) => b.els[e]));
  const kept = b.timeline.map((t, i) => [t, i]).filter(([t]) => on.has(t.element) && t.movement), map = new Map(kept.map(([, i], k) => [i, k]));
  const tl = kept.map(([t]) => { const x = { element: t.element, movement: t.movement, from: Math.max(0, Number(t.from) || 0) };
    if (t.to != null && t.to > x.from) x.to = t.to;
    if (t.after != null && map.has(t.after) && map.get(t.after) < kept.findIndex(([y]) => y === t)) x.after = map.get(t.after);
    return x; });
  return { custom: [...b.ownCustom, ...[...on].flatMap((e) => (b.elMoves[e]?.custom || []).map((c) => ({ ...c, element: e }))), ...tl] };
}
// Add to my images: the drawing as SVG code (rigged when it has moving parts), its description and movements
async function dcSave(b, fd) {
  const { mode, root, showTab, exportSvg } = b;
  const name = String(fd.get("name") || "").trim();
  if (!name) { toast("Give it a name (Details tab)."); showTab("details"); return false; }
  if (!$$("[data-shape]", root).length) { toast("Draw something first."); return false; }
  if (b.variant) {   // (2026-12-03) a variant: a new one, or its drawing changed (and its name)
    const v = b.variant, body = { svg: exportSvg(name), ...(v.id && name !== v.name ? { name } : {}) };
    const d = await call("POST", v.id ? `images/${v.image}/variants/${v.id}` : `images/${v.image}/variants`, v.id ? body : { ...body, name }).catch(() => null);
    if (!d) return false;
    MV.id = ""; await refresh(true);
    toast(v.id ? `The variant “${name}” changed` : `“${v.of}” has a new variant: “${name}”`);
    return;
  }
  if (b.edit) {   // a picture of yours: its drawing replaced (the one before is kept: Edit → Drawing desk → Undo), then its details and movements
    const id = b.edit.id, d0 = await call("POST", `images/${id}/svg`, { svg: exportSvg(name) }).catch(() => null);
    if (!d0) return false;
    const desc = String(fd.get("description") || "").trim(), mv = mode === "scene" ? b.sceneMoves() : MV.id === "draft-" + mode ? MV.st : null;
    // (code review 2026-12-02 #34) the drawing is saved; when its details or movements aren't, say so (the pop-up stays to try again)
    const kept = await call("POST", `images/${id}`, { name, tags: String(fd.get("tags") || ""), description: desc, ...(d0.rig && mv ? { moves: { ...(Object.keys(mv.moves || {}).length ? { moves: mv.moves } : {}), ...((mv.custom || []).length ? { custom: mv.custom } : {}) } } : {}) }).then(() => true).catch(() => false);
    if (!kept) { toast("The drawing is saved, but its name, details or movements weren't. Press Save changes again."); return false; }
    MV.id = ""; await refresh(true);
    toast(`“${name}” changed${d0.rig ? `: rigged (${rigSummary(d0.rig)})` : ""}. The drawing before is kept (Edit → Drawing desk → Undo).`);
    return;
  }
  const d = await call("POST", "images/code", { name, tags: String(fd.get("tags") || ""), svg: exportSvg(name) }).catch(() => null);
  if (!d) return false;
  const desc = String(fd.get("description") || "").trim(), mv = mode === "scene" ? b.sceneMoves() : MV.id === "draft-" + mode ? MV.st : null, tidyMv = mv ? { ...(Object.keys(mv.moves || {}).length ? { moves: mv.moves } : {}), ...((mv.custom || []).length ? { custom: mv.custom } : {}) } : {};
  const kept = !(desc || (d.rig && Object.keys(tidyMv).length)) || await call("POST", `images/${d.id}`, { ...(desc ? { description: desc } : {}), ...(d.rig && Object.keys(tidyMv).length ? { moves: tidyMv } : {}) }).then(() => true).catch(() => false);
  MV.id = "";
  if (!kept) return toast(`“${d.name}” is added, but its description or movements weren't saved: add them in Catalog → Images (✎ Edit).`);
  toast(d.rig ? `“${d.name}” added: rigged (${rigSummary(d.rig)})${Object.keys(tidyMv).length ? ", with its movements" : ""}` : `“${d.name}” added to SVG and code images`);
}
// What the other parts share: a shape's moves, selection, history (undo and redo), layer counts, the mouth layers
function dcCore(b) {
  const { mode, W, LAYERS, st, root, svg, L } = b;
  // every shape keeps its moves as a list (outermost first, in page units): [t,x,y] move, [s,f,cx,cy] resize, [f,cx] flip, [m] mirror
  const ops = (el) => { try { return JSON.parse(el.dataset.ops || "[]"); } catch { return []; } };
  const setOps = (el, o) => { el.dataset.ops = JSON.stringify(o); el.setAttribute("transform", o.map((x) => x[0] === "t" ? `translate(${x[1]} ${x[2]})` : x[0] === "s" ? `translate(${x[2]} ${x[3]}) scale(${x[1]}) translate(${-x[2]} ${-x[3]})` : x[0] === "f" ? `translate(${2 * x[1]} 0) scale(-1 1)` : `translate(${W} 0) scale(-1 1)`).join(" ")); };
  const centre = (el) => { const r = el.getBoundingClientRect(), p = svg.createSVGPoint(), inv = svg.getScreenCTM().inverse(); p.x = r.left + r.width / 2; p.y = r.top + r.height / 2; const q = p.matrixTransform(inv); return [Math.round(q.x * 10) / 10, Math.round(q.y * 10) / 10]; };
  const snapshot = () => Object.fromEntries(LAYERS.map(([k]) => [k, L(k).innerHTML]));
  const histBtns = () => { $(".dc-undo", root).disabled = !st.undo.length; $(".dc-redo", root).disabled = !st.redo.length; };
  const pushUndo = () => { st.undo.push(snapshot()); if (st.undo.length > 80) st.undo.shift(); st.redo = []; MODAL.dirty = true; histBtns(); };
  const counts = () => { const sel = $(".dc-layers", root); if (!sel) return;
    sel.innerHTML = LAYERS.map(([k, l, part]) => `<option value="${esc(k)}" ${k === st.layer ? "selected" : ""}>${esc(l)}${part ? " 🦴" : ""} (${L(k).childElementCount})</option>`).join("");
    const cur = LAYERS.find(([k]) => k === st.layer);
    $(".dc-layer-n", root).textContent = cur?.[2] ? `🦴 Moves as the ${cur[2]}` : "";
    b.drawOrder?.(); b.soloNow?.(); };
  // the layer drawn on (and, with Only this layer, the only one that can be picked)
  const setLayer = (k) => { st.layer = k; if (st.sel && st.sel.closest("g[data-layer]")?.dataset.layer !== k && $(".dc-solo", root)?.checked) select(null); counts(); showMouth(); };
  // a part with positions (the mouth, eyes, eyebrows…): the picked position's layer shown, its rest faint, the others
  // hidden; other parts at rest
  const showMouth = () => {
    if (mode !== "character") return;
    (S.aspects || []).filter((a) => a.positions?.length > 1).forEach((a) => {
      const lays = a.positions.map((p, n) => (n === 0 && LAYERS.some(([k]) => k === a.id) ? a.id : `${a.id}-${p.id}`)).filter((k) => LAYERS.some(([x]) => x === k)), rest = lays[0], on = lays.includes(st.layer);
      lays.forEach((k) => { L(k).style.opacity = k === st.layer ? "1" : k === rest ? (on ? ".25" : "1") : "0"; });
    });
  };
  const select = (el) => {
    $$("[data-shape].dc-on", svg).forEach((x) => x.classList.remove("dc-on"));
    st.sel = el; el?.classList.add("dc-on");
    $$(".dc-selbtns button", root).forEach((b) => { b.disabled = !el; });
  };
  const pt = (e) => { const p = svg.createSVGPoint(); p.x = e.clientX; p.y = e.clientY; const q = p.matrixTransform(svg.getScreenCTM().inverse()); return { x: Math.round(q.x * 10) / 10, y: Math.round(q.y * 10) / 10 }; };
  const style = (el, closed = true) => { el.setAttribute("fill", closed ? st.fill : "none"); if (st.sw > 0 || !closed) { el.setAttribute("stroke", st.stroke); el.setAttribute("stroke-width", String(st.sw > 0 ? st.sw : 3)); el.setAttribute("stroke-linecap", "round"); el.setAttribute("stroke-linejoin", "round"); } el.dataset.shape = "1"; };
  const refresh = () => { counts(); b.pv?.refresh(); b.objPv(); };
  const restore = (snap) => { LAYERS.forEach(([k]) => { L(k).innerHTML = snap[k] ?? ""; }); select(null); refresh(); histBtns(); };
  const undo = () => { const snap = st.undo.pop(); if (!snap) return; st.redo.push(snapshot()); restore(snap); };   // ↶ and ↷ step through every change
  const redo = () => { const snap = st.redo.pop(); if (!snap) return; st.undo.push(snapshot()); restore(snap); };
  Object.assign(b, { ops, setOps, centre, snapshot, histBtns, pushUndo, counts, setLayer, showMouth, select, pt, style, refresh, restore, undo, redo });
}
function dcWirePresets(b) {
  const { mode, W, H, LAYERS, PRE, KIND_TAG, st, root, svg, L, thumb, setOps, pushUndo, showMouth, select, refresh } = b;
  // ready-made shapes: each goes onto its own layer(s); the layer you're on switches to the first one
  // your own SVG images (Catalog → Images): reuse what's already made. A rigged one's parts (ps-head, ps-arm-l…) go onto
  // the layers of the same name while drawing a character; anything else comes in as one shape on the layer you're on.
  const mineList = () => { const q = $(".dc-mine-q", root)?.value || "";
    return (S.images || []).filter((x) => !x.hidden && x.kind === "svg" && /\.svg(\?|$)/i.test(x.url || "") && wordsMatch(q, mediaText(x)))
      .sort((a, b) => ((b.tags || []).includes(KIND_TAG) - (a.tags || []).includes(KIND_TAG)) || (b.created || "").localeCompare(a.created || "")); };
  const drawMine = () => {
    const xs = mineList();
    $(".dc-presets", root).innerHTML = xs.length ? xs.slice(0, 60).map((x) => `<button type="button" class="dc-pre" data-mine="${esc(x.id)}" data-tip="${esc(x.name)}${x.rig ? ` (rigged: ${esc(rigSummary(x.rig))})` : ""}"><img src="${esc(deskUrl(x.url))}" alt="" loading="lazy"><span>${x.rig ? "🦴 " : ""}${esc(x.name)}</span></button>`).join("")
      : `<div class="muted f-none" style="font-size:12px;grid-column:1/-1">${$(".dc-mine-q", root).value ? NOTHING : "No SVG images yet: what you make here is added to them."}</div>`;
  };
  const addMine = async (im) => {
    const text = await fetch(deskUrl(im.url)).then((r) => r.ok ? r.text() : "").catch(() => "");
    const doc = new DOMParser().parseFromString(text, "image/svg+xml"), src = doc.documentElement;
    if (!src || src.nodeName !== "svg") return toast("Couldn't read that SVG.");
    src.querySelectorAll("script, foreignObject").forEach((x) => x.remove());
    src.querySelectorAll("*").forEach((x) => [...x.attributes].forEach((a) => { if (/^on/i.test(a.name) || (/href$/i.test(a.name) && !a.value.startsWith("#"))) x.removeAttribute(a.name); }));
    const pre = "r" + Math.random().toString(36).slice(2, 7);   // its ids made its own (two copies never mix; a part's ps- id no longer counts inside a layer)
    src.querySelectorAll("[id]").forEach((x) => { x.id = pre + x.id; });
    src.querySelectorAll("*").forEach((x) => [...x.attributes].forEach((a) => {   // links to its own ids follow them (colours like #a3242a stay)
      if (a.value.includes("url(#")) x.setAttribute(a.name, a.value.replace(/url\(#/g, `url(#${pre}`));
      if (/(^|:)href$/i.test(a.name) && a.value.startsWith("#")) x.setAttribute(a.name, `#${pre}${a.value.slice(1)}`); }));
    const vb = (src.getAttribute("viewBox") || `0 0 ${parseFloat(src.getAttribute("width")) || W} ${parseFloat(src.getAttribute("height")) || H}`).split(/[\s,]+/).map(Number);
    const f = Math.min(W * 0.8 / vb[2], H * 0.8 / vb[3]), place = `translate(${((W - vb[2] * f) / 2).toFixed(1)} ${((H - vb[3] * f) / 2).toFixed(1)}) scale(${f.toFixed(4)}) translate(${-vb[0]} ${-vb[1]})`;
    const defs = [...src.querySelectorAll("defs")].map((x) => { x.remove(); return x.outerHTML; }).join("");
    const group = (layer, nodes) => { const g = document.createElementNS("http://www.w3.org/2000/svg", "g"), inner = document.createElementNS("http://www.w3.org/2000/svg", "g");
      inner.setAttribute("transform", place); nodes.forEach((n) => inner.appendChild(document.importNode(n, true)));
      if (defs) inner.insertAdjacentHTML("afterbegin", defs);
      g.appendChild(inner); g.dataset.shape = "1"; setOps(g, []); L(layer).appendChild(g); return g; };
    pushUndo();
    let last = null;
    // a scene: a rigged picture comes in as a moving element (its parts e1-wing-l…), with its movements (2026-12-01)
    const asEl = mode === "scene" && (im.rig || []).length > 0;
    if (asEl) {
      const e = b.newEl();
      src.querySelectorAll("[id]").forEach((x) => { const id0 = x.id.slice(pre.length); if (id0.startsWith("ps-")) x.id = `ps-${e}-${id0.slice(3)}`; });
      last = group(st.layer, [...src.childNodes].filter((n) => n.nodeType === 1 && !["title", "desc", "metadata"].includes(n.nodeName)));
      Object.assign(last.dataset, { el: e, src: im.id, name: im.name });
      b.els[e] = { name: im.name, src: im.id, parts: [...im.rig], svg: text };
      b.elMoves[e] = { moves: {}, custom: structuredClone((im.moves?.custom || []).filter((c) => !c.element && c.from == null)) };
      toast(`“${im.name}” added as a moving element (${e}): its movements are in the Movements tab. Drag it into place.`);
    }
    const layerIds = LAYERS.map(([k]) => k), parts = !asEl && mode === "character" ? [...src.querySelectorAll("[id]")].filter((x) => layerIds.includes(x.id.slice(pre.length + 3)) && x.id.startsWith(pre + "ps-")) : [];
    if (asEl) { /* placed above */ } else if (parts.length) {   // a rigged drawing: each part onto its own layer, deepest first (eyes and mouth out of the head)
      parts.reverse().forEach((x) => { const k = x.id.slice(pre.length + 3); x.remove(); last = group(k, [...x.childNodes]) || last; });
      const rest = [...src.childNodes].filter((n) => n.nodeType === 1 && !["title", "desc", "metadata"].includes(n.nodeName));
      if (rest.length) group(layerIds.includes("body") ? "body" : st.layer, rest);
      toast(`“${im.name}”: its parts went onto their layers (${parts.length})`);
    } else {
      last = group(st.layer, [...src.childNodes].filter((n) => n.nodeType === 1 && !["title", "desc", "metadata"].includes(n.nodeName)));
      toast(`Added “${im.name}” to the layer ${LAYERS.find(([k]) => k === st.layer)?.[1] || st.layer}: move and resize it like any shape`);
    }
    $$(".dc-tool", root).forEach((x) => x.setAttribute("aria-pressed", String(x.dataset.tool === "select"))); st.tool = "select"; svg.style.cursor = "default";
    showMouth(); select(last); refresh();
  };
  // A picture of yours opened to change it (2026-12-01): its drawing put back onto the layers as drawn: each moving part
  // on its own layer, in place (not scaled when it's the desk's size), with every outer group's transform; parts inside
  // a part that has no layer (a forearm, a shin, what a forearm's hand holds) stay inside it, so its joints keep
  // working; each part's own pivot is kept while it isn't moved; what's before the first part goes behind (hair at the
  // back), the rest is the body.
  b.loadForEdit = async (im) => {
    const text = await fetch(deskUrl(im.url), { cache: "reload" }).then((r) => r.ok ? r.text() : "").catch(() => "");
    const doc = new DOMParser().parseFromString(text, "image/svg+xml"), src = doc.documentElement;
    if (!src || src.nodeName !== "svg" || doc.querySelector("parsererror")) { toast("Couldn't read its drawing."); return false; }
    src.querySelectorAll("script, foreignObject").forEach((x) => x.remove());
    src.querySelectorAll("*").forEach((x) => [...x.attributes].forEach((a) => { if (/^on/i.test(a.name) || (/href$/i.test(a.name) && !/^(#|data:image\/)/.test(a.value))) x.removeAttribute(a.name); }));
    const vb = (src.getAttribute("viewBox") || `0 0 ${parseFloat(src.getAttribute("width")) || W} ${parseFloat(src.getAttribute("height")) || H}`).split(/[\s,]+/).map(Number);
    const same = vb[0] === 0 && vb[1] === 0 && vb[2] === W && vb[3] === H, f = same ? 1 : Math.min(W / vb[2], H / vb[3]);
    const place = same ? "" : `translate(${((W - vb[2] * f) / 2).toFixed(1)} ${((H - vb[3] * f) / 2).toFixed(1)}) scale(${f.toFixed(4)}) translate(${-vb[0]} ${-vb[1]})`;
    let defs = [...src.querySelectorAll("defs")].map((x) => { x.remove(); return x.outerHTML; }).join("");
    LAYERS.forEach(([k]) => { L(k).innerHTML = ""; });
    if (mode === "scene") {   // (2026-12-01) its moving elements, its elements' movements and its timeline
      const cu = im.moves?.custom || [], at = LAYERS.some(([k]) => k === "middle") ? "middle" : st.layer;
      b.els = {}; b.elMoves = {}; b.timeline = cu.filter((c) => c.element && c.from != null).map((c) => ({ ...c })); b.ownCustom = cu.filter((c) => !c.element);
      for (const x of [...src.querySelectorAll("[data-el]")]) {
        const e = x.dataset.el, s0 = imageOf(x.dataset.src);
        if (!/^e\d{1,3}$/.test(e)) { delete x.dataset.el; continue; }   // (2026-12-02 #32) only ids like e12: anything else stays plain drawing
        x.remove();
        const g = document.createElementNS("http://www.w3.org/2000/svg", "g"), inn = document.createElementNS("http://www.w3.org/2000/svg", "g");
        if (place) inn.setAttribute("transform", place);
        inn.appendChild(document.importNode(x, true)); g.appendChild(inn); g.dataset.shape = "1"; setOps(g, []); L(at).appendChild(g);
        const parts = s0?.rig || [...x.querySelectorAll(`[id^="ps-${e}-"]`)].map((y) => y.id.slice(e.length + 4));
        b.els[e] = { name: x.dataset.name || s0?.name || e, src: x.dataset.src || "", parts, svg: s0 ? await fetch(deskUrl(s0.url)).then((r) => r.ok ? r.text() : "").catch(() => "") : "" };
        b.elMoves[e] = { moves: {}, custom: cu.filter((c) => c.element === e && c.from == null).map(({ element, ...c }) => c) };
      }
    }
    const layerOf = (id) => { const k = String(id || "").replace(/^ps-/, ""); return String(id || "").startsWith("ps-") && ensureLayer(k) ? k : null; };
    const inLayerless = (x) => { for (let p = x.parentElement; p && p !== src; p = p.parentElement) if (p.id?.startsWith("ps-") && !layerOf(p.id)) return true; return false; };
    const parts = mode === "character" || [...src.querySelectorAll('[id^="ps-"]')].some((x) => layerOf(x.id)) ? [...src.querySelectorAll('[id^="ps-"]')].filter((x) => layerOf(x.id) && !inLayerless(x)) : [];
    const tops = [...src.children].filter((n) => !["title", "desc", "metadata"].includes(n.nodeName)), back = new Set();
    let seen = false;
    tops.forEach((n) => { if (parts.some((p) => n === p || n.contains(p))) seen = true; else if (!seen) back.add(n); });
    const chain = (x) => { const t = []; for (let p = x.parentElement; p && p !== src; p = p.parentElement) if (p.getAttribute("transform")) t.unshift(p.getAttribute("transform")); return t; };
    const put = (k, nodes, tr = []) => {
      nodes = nodes.filter((n) => n.nodeType === 1 || (n.nodeType === 3 && n.textContent.trim()));
      if (!nodes.length) return;
      const g = document.createElementNS("http://www.w3.org/2000/svg", "g"), inner = document.createElementNS("http://www.w3.org/2000/svg", "g"), t = [place, ...tr].filter(Boolean).join(" ");
      if (t) inner.setAttribute("transform", t);
      nodes.forEach((n) => inner.appendChild(document.importNode(n, true)));
      if (defs) { inner.insertAdjacentHTML("afterbegin", defs); defs = ""; }   // its gradients and clips, once
      g.appendChild(inner); g.dataset.shape = "1"; setOps(g, []); L(k).appendChild(g);
    };
    const pivots = {};
    [...parts].reverse().forEach((x) => {   // deepest first: the eyes come out of the head before the head is taken
      const k = layerOf(x.id), tr = chain(x), pv = x.getAttribute("data-pivot");
      if (pv && !place && !tr.length) pivots[k] = pv.trim().split(/[\s,]+/).map(Number);
      const own = x.getAttribute("transform");
      x.remove();
      if (x.nodeName !== "g") { const c = x.cloneNode(true); c.removeAttribute("id"); c.removeAttribute("data-pivot"); c.style.removeProperty("opacity"); put(k, [c], tr); }   // a part that's one shape (a mouth drawn as a path)
      else put(k, [...x.childNodes], own ? [...tr, own] : tr);
    });
    const rest = tops.filter((n) => n.isConnected && !parts.includes(n));
    const has = (k) => LAYERS.some(([x]) => x === k), backL = mode === "character" ? "hair-back" : has("back") ? "back" : st.layer, mainL = mode === "character" ? "body" : has("main") ? "main" : st.layer;
    put(backL, rest.filter((n) => back.has(n)));
    put(mainL, rest.filter((n) => !back.has(n)));
    if (mode === "scene") $$("[data-el]", svg).forEach((x) => { const sh = x.closest("[data-shape]"); sh?.parentNode.appendChild(sh); });   // its moving elements in front of the rest (2026-12-01)
    Object.entries(pivots).forEach(([k, pv]) => { try { const bb = L(k).getBBox(); if (pv.length === 2 && pv.every(Number.isFinite)) b.keepPivot[k] = { pv, box: [bb.x, bb.y, bb.width, bb.height] }; } catch { /* hidden */ } });
    st.undo = []; st.redo = []; MODAL.dirty = false;
    $$(".dc-tool", root).forEach((x) => x.setAttribute("aria-pressed", String(x.dataset.tool === "select"))); st.tool = "select"; svg.style.cursor = "default";
    b.counts?.(); showMouth(); select(null); refresh();
    toast(`“${im.name}” is on the desk${parts.length ? `: ${parts.length} moving parts on their layers` : ""}. ${b.variant ? (b.variant.id ? "Save changes changes this variant." : "Change what's different (an outfit, a colour), then Save changes: it's kept as a variant, with the same parts.") : "Save changes keeps the drawing before (Undo is in its Edit)."}`);
    return true;
  };
  const drawPresets = () => {
    $(".dc-mine-q", root).hidden = st.cat !== "mine";
    if (st.cat === "mine") return drawMine();
    const [, list, vb] = PRE[st.cat];
    $(".dc-presets", root).innerHTML = list.map(([name, parts, ownVb], i) => `<button type="button" class="dc-pre" data-pre="${i}" data-tip="${esc(name)}">${thumb(parts, ownVb || vb)}<span>${esc(name)}</span></button>`).join("");
  };
  $(".dc-cats", root).addEventListener("change", (e) => { st.cat = e.target.value === "mine" ? "mine" : Number(e.target.value); drawPresets(); });
  $(".dc-mine-q", root).addEventListener("input", drawMine);
  const ensureLayer = (k) => b.ensureLayer?.(k);   // (b is the board here; inside the click it's the button)
  const setLayer = (k) => b.setLayer(k);
  $(".dc-presets", root).addEventListener("click", (e) => {
    const mine = e.target.closest("[data-mine]");
    if (mine) { const im = imageOf(mine.dataset.mine); if (im) addMine(im); return; }
    const b = e.target.closest("[data-pre]"); if (!b) return;
    addPreset(st.cat, Number(b.dataset.pre));
  });
  // a ready-made shape onto its layer(s); clear: that layer emptied first (Build a scene's sky and ground)
  function addPreset(ci, ii, clear = false) {
    const shape = PRE[ci]?.[1]?.[ii];   // a pack taken away (no Skies…): nothing to add
    if (!shape) return;
    pushUndo();
    const [, parts] = shape;
    let last = null;
    if (clear) parts.forEach(([layer0]) => { const k = layer0 || st.layer; if (LAYERS.some(([x]) => x === k)) L(k).innerHTML = ""; });
    for (const [layer0, markup] of parts) {
      const layer = layer0 || st.layer;   // "": the layer you're on (the animal parts)
      if (!ensureLayer(layer) && !LAYERS.some(([k]) => k === layer)) continue;   // an expression set adds the face's position layers it needs
      const g = document.createElementNS("http://www.w3.org/2000/svg", "g");
      g.innerHTML = markup.replaceAll("{ID}", "g" + Math.random().toString(36).slice(2, 8));
      g.dataset.shape = "1"; setOps(g, []);
      L(layer).appendChild(g); last = g;
    }
    const layer = parts[0][0] || st.layer;
    setLayer(layer);
    $$(".dc-tool", root).forEach((x) => x.setAttribute("aria-pressed", String(x.dataset.tool === "select"))); st.tool = "select"; svg.style.cursor = "default";
    showMouth(); select(last); refresh();
  }
  b.putPreset = addPreset;
  b.drawPresets = drawPresets;
}
// The tools: drawing and moving shapes on the board, the keys, colours and line width, and the selected shape's buttons
function dcWireTools(b) {
  const { LAYERS, st, root, svg, L, ops, setOps, centre, pushUndo, histBtns, select, pt, style, refresh, undo, redo } = b;
  let drag = null;
  svg.addEventListener("pointerdown", (e) => {
    svg.focus({ preventScroll: true });   // so ⌘Z, ⌘⇧Z, Delete and the arrow keys reach the board
    // (2026-12-01) fill, like Paint's: the one piece clicked takes the fill colour (Shift: the line colour), only on the
    // layer you're on
    if (st.tool === "fill") {
      const lay = L(st.layer), piece = e.target;
      if (!piece || piece === svg || !piece.closest("[data-shape]")) return;
      if (!lay.contains(piece)) { toast(`That's on another layer: pick it in Layer you draw on to fill it`); return; }
      const line = e.shiftKey || piece.getAttribute("fill") === "none";   // a line has no inside: its colour is its line
      pushUndo();
      if (line) piece.setAttribute("stroke", st.stroke); else piece.setAttribute("fill", st.fill);
      refresh(); e.preventDefault(); return;
    }
    const p = pt(e), target = e.target.closest("[data-shape]");
    const top = target && target.parentNode.closest?.("[data-shape]") ? target.parentNode.closest("[data-shape]") : target;   // a ready-made shape moves as one
    if (st.tool === "select") {
      if (!top) return select(null);
      select(top); pushUndo();
      const o = ops(top); if (o[0]?.[0] !== "t") o.unshift(["t", 0, 0]);
      drag = { mode: "move", el: top, x: p.x, y: p.y, o, tx: o[0][1], ty: o[0][2] };
    } else {
      pushUndo();
      const el = document.createElementNS("http://www.w3.org/2000/svg", st.tool === "ellipse" ? "ellipse" : st.tool === "pen" || st.tool === "line" ? "path" : "rect");
      style(el, !["pen", "line"].includes(st.tool));
      if (st.tool === "round") el.setAttribute("rx", "8");
      L(st.layer).appendChild(el);
      drag = { mode: st.tool, el, x: p.x, y: p.y, pts: [p] };
    }
    try { svg.setPointerCapture(e.pointerId); } catch { /* a synthetic pointer */ }
    e.preventDefault();
  });
  svg.addEventListener("pointermove", (e) => {
    if (!drag) return;
    const p = pt(e), { el } = drag, x0 = Math.min(drag.x, p.x), y0 = Math.min(drag.y, p.y), w = Math.abs(p.x - drag.x), h = Math.abs(p.y - drag.y);
    if (drag.mode === "move") { drag.o[0] = ["t", Math.round((drag.tx + p.x - drag.x) * 10) / 10, Math.round((drag.ty + p.y - drag.y) * 10) / 10]; setOps(el, drag.o); }
    else if (drag.mode === "ellipse") { el.setAttribute("cx", (drag.x + p.x) / 2); el.setAttribute("cy", (drag.y + p.y) / 2); el.setAttribute("rx", w / 2); el.setAttribute("ry", h / 2); }
    else if (drag.mode === "rect" || drag.mode === "round") { el.setAttribute("x", x0); el.setAttribute("y", y0); el.setAttribute("width", w); el.setAttribute("height", h); if (drag.mode === "round") el.setAttribute("rx", Math.min(w, h) / 2.5); }
    else if (drag.mode === "line") el.setAttribute("d", `M${drag.x} ${drag.y} L${p.x} ${p.y}`);
    else if (drag.mode === "pen") {   // smoothed through the midpoints of the points drawn
      drag.pts.push(p);
      const ps = drag.pts; let d = `M${ps[0].x} ${ps[0].y}`;
      for (let i = 1; i < ps.length - 1; i++) d += ` Q${ps[i].x} ${ps[i].y} ${((ps[i].x + ps[i + 1].x) / 2).toFixed(1)} ${((ps[i].y + ps[i + 1].y) / 2).toFixed(1)}`;
      el.setAttribute("d", d + (ps.length > 1 ? ` L${ps.at(-1).x} ${ps.at(-1).y}` : ""));
    }
  });
  svg.addEventListener("pointerup", () => {
    if (!drag) return;
    const { el, mode: dm } = drag; drag = null;
    if (dm !== "move") {
      const b = el.getBBox();
      if (b.width < 1.5 && b.height < 1.5) { el.remove(); st.undo.pop(); histBtns(); }   // a click, not a shape
      else { setOps(el, []); select(null); }   // not kept selected: a colour picked next is for the next shape
    }
    refresh();
  });
  root.addEventListener("keydown", (e) => {
    if (e.target.matches("input, textarea")) return;
    if ((e.metaKey || e.ctrlKey) && (e.key === "y" || (e.key.toLowerCase() === "z" && e.shiftKey))) { e.preventDefault(); redo(); return; }
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "z") { e.preventDefault(); undo(); return; }
    if (!st.sel) return;
    if (e.key === "Delete" || e.key === "Backspace") { e.preventDefault(); pushUndo(); st.sel.remove(); select(null); refresh(); }
    const nudge = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[e.key];
    if (nudge) { e.preventDefault(); pushUndo(); const o = ops(st.sel); if (o[0]?.[0] !== "t") o.unshift(["t", 0, 0]); const k = e.shiftKey ? 5 : 1; o[0] = ["t", o[0][1] + nudge[0] * k, o[0][2] + nudge[1] * k]; setOps(st.sel, o); refresh(); }
  }, { signal: b.gone.signal });
  $$(".dc-tool", root).forEach((b) => b.onclick = () => {   // a drawing tool lets go of the selection, so new colours are for new shapes
    st.tool = b.dataset.tool; $$(".dc-tool", root).forEach((x) => x.setAttribute("aria-pressed", String(x === b)));
    svg.style.cursor = st.tool === "select" ? "default" : st.tool === "fill" ? "cell" : "crosshair";
    if (st.tool !== "select") select(null);
  });
}
// The selected shape: its colours and line width, bigger, smaller, flipped, duplicated, mirrored, to the front or
// removed; the guide, and clearing the board
function dcWireSelection(b) {
  const { LAYERS, st, root, svg, L, ops, setOps, centre, pushUndo, select, refresh, undo, redo } = b;
  const recolour = (el, attr, value) => {   // a drawn shape, or the main colour of a ready-made one (the colour most of it uses)
    if (el.tagName !== "g") { if (el.getAttribute(attr) && el.getAttribute(attr) !== "none") el.setAttribute(attr, value); return; }
    const all = [...el.querySelectorAll(`[${attr}]`)].filter((x) => !/^(none|url)/.test(x.getAttribute(attr)));
    if (!all.length) return;
    const tally = {}; all.forEach((x) => { const c = x.getAttribute(attr); tally[c] = (tally[c] || 0) + 1; });
    const main = el.dataset[`main${attr}`] || Object.entries(tally).sort((a, b) => b[1] - a[1])[0][0];
    all.filter((x) => x.getAttribute(attr) === main).forEach((x) => x.setAttribute(attr, value));
    el.dataset[`main${attr}`] = value;
  };
  $(".dc-fill", root).oninput = (e) => { st.fill = e.target.value; if (st.sel) { recolour(st.sel, "fill", st.fill); refresh(); } };
  $(".dc-stroke", root).oninput = (e) => { st.stroke = e.target.value; if (st.sel) { recolour(st.sel, "stroke", st.stroke); refresh(); } };
  $(".dc-sw", root).oninput = (e) => { st.sw = Number(e.target.value) || 0; if (st.sel && st.sel.tagName !== "g") { if (st.sw > 0) { st.sel.setAttribute("stroke", st.stroke); st.sel.setAttribute("stroke-width", String(st.sw)); } else if (st.sel.getAttribute("fill") !== "none") st.sel.removeAttribute("stroke"); refresh(); } };
  const around = (k) => { if (!st.sel) return; pushUndo(); const [cx, cy] = centre(st.sel); const o = ops(st.sel); o.unshift(k === "f" ? ["f", cx] : ["s", k, cx, cy]); setOps(st.sel, o); refresh(); };
  $(".dc-bigger", root).onclick = () => around(1.12);
  $(".dc-smaller", root).onclick = () => around(1 / 1.12);
  $(".dc-flip", root).onclick = () => around("f");
  $(".dc-undo", root).onclick = undo;
  $(".dc-redo", root).onclick = redo;
  $(".dc-del", root).onclick = () => { if (!st.sel) return; pushUndo(); st.sel.remove(); select(null); refresh(); };
  $(".dc-front", root).onclick = () => { if (!st.sel) return; pushUndo(); st.sel.parentNode.appendChild(st.sel); refresh(); };
  $(".dc-fwd", root).onclick = () => { const n = st.sel?.nextElementSibling; if (!n) return toast("Already in front in its layer"); pushUndo(); n.after(st.sel); refresh(); };   // one step (2026-12-01)
  $(".dc-back", root).onclick = () => { const p = st.sel?.previousElementSibling; if (!p) return toast("Already at the back of its layer"); pushUndo(); p.before(st.sel); refresh(); };
  $(".dc-dup", root).onclick = () => { if (!st.sel) return; pushUndo(); const c = st.sel.cloneNode(true); const o = ops(c); o.unshift(["t", 6, 6]); setOps(c, o);
    const eln = c.matches("[data-el]") ? c : c.querySelector("[data-el]");   // a moving element: a new one, with its own name and movements
    if (eln && b.els[eln.dataset.el]) { const e0 = eln.dataset.el, e = b.newEl();
      c.querySelectorAll("[id]").forEach((x) => { if (x.id === `ps-${e0}`) x.id = `ps-${e}`; else if (x.id.startsWith(`ps-${e0}-`)) x.id = `ps-${e}-${x.id.slice(e0.length + 4)}`; });
      eln.dataset.el = e; b.els[e] = { ...b.els[e0] }; b.elMoves[e] = structuredClone(b.elMoves[e0] || { moves: {}, custom: [] }); }
    st.sel.after(c); select(c); refresh(); };
  $(".dc-mirror", root)?.addEventListener("click", () => {   // a copy flipped across the middle, on the other side's layer (left arm ↔ right arm)
    if (!st.sel) return; pushUndo();
    const c = st.sel.cloneNode(true), from = st.sel.parentNode.dataset.layer, o = ops(c);
    c.classList.remove("dc-on"); o.unshift(["m"]); setOps(c, o);
    L(DC_MIRROR[from] || from).appendChild(c); select(c); refresh();
  });
  $(".dc-guide-on", root).onchange = (e) => { $(".dc-guide", svg).style.display = e.target.checked ? "" : "none"; };
  $(".dc-clear", root).onclick = () => { if (!$$("[data-shape]", svg).length || !confirm("Clear the whole drawing?")) return; pushUndo(); LAYERS.forEach(([k]) => { L(k).innerHTML = ""; }); select(null); refresh(); };
}
// The layers: the one drawn on, ＋ A movable part, and starting from a built character (its shapes on the rig's layers)
function dcWireLayers(b) {
  const { mode, LAYERS, KIND_TAG, ASPECT_LAYER, st, root, svg, L, setOps, pushUndo, counts, setLayer, showMouth, select, refresh } = b;
  $(".dc-layers", root).addEventListener("change", (e) => b.setLayer(e.target.value));
  // Only this layer: the others dimmed and out of reach
  b.soloNow = () => { const on = !!$(".dc-solo", root)?.checked, oth = $(".dc-others", root)?.value || "show";
    svg.classList.toggle("dc-solo-on", on); svg.classList.toggle("dc-oth-dim", oth === "dim"); svg.classList.toggle("dc-oth-hide", oth === "hide");
    LAYERS.forEach(([k]) => L(k)?.classList.toggle("dc-cur", k === st.layer)); };
  $(".dc-others", root).addEventListener("change", () => b.soloNow());
  $(".dc-solo", root).addEventListener("change", () => { if (st.sel && $(".dc-solo", root).checked && st.sel.closest("g[data-layer]")?.dataset.layer !== st.layer) select(null); b.soloNow(); });
  // Reorder layers: drag a name; the top of the list is the front. A character's body keeps the rig's order (its added
  // movable parts can move among themselves).
  const movable = () => true;   // (2026-12-01) every layer, a character's too (Ayan: a fixed body order gets in the way of drawing animals)
  b.drawOrder = () => { const box = $(".dc-order-list", root); if (!box || box.dataset.dragging) return;
    box.innerHTML = [...LAYERS].reverse().map(([k, l]) => `<div class="dc-ord ${movable(k) ? "" : "fixed"}" data-k="${esc(k)}" ${movable(k) ? 'draggable="true"' : ""}><span class="dc-grip">${movable(k) ? "⠿" : "·"}</span>${esc(l)}<span class="muted" style="margin-left:auto;font-size:11px">${L(k)?.childElementCount || 0}</span></div>`).join("")
      + `<div class="muted" style="font-size:11px;margin-top:2px">↑ front · back ↓</div>`; };
  const orderBox = $(".dc-order-list", root);
  let dragK = "";
  orderBox.addEventListener("dragstart", (e) => { const r = e.target.closest(".dc-ord[draggable]"); if (!r) return; dragK = r.dataset.k; r.classList.add("dragging"); e.dataTransfer.effectAllowed = "move"; e.dataTransfer.setData("text/plain", dragK); });
  orderBox.addEventListener("dragover", (e) => { const r = e.target.closest(".dc-ord"); if (!dragK || !r || !movable(r.dataset.k)) return; e.preventDefault(); $$(".dc-ord", orderBox).forEach((x) => x.classList.toggle("over", x === r)); });
  orderBox.addEventListener("dragend", () => { dragK = ""; $$(".dc-ord", orderBox).forEach((x) => x.classList.remove("over", "dragging")); });
  orderBox.addEventListener("drop", (e) => {
    const r = e.target.closest(".dc-ord"); e.preventDefault();
    if (!dragK || !r || r.dataset.k === dragK || !movable(r.dataset.k)) return;
    b.moveLayer(dragK, r.dataset.k); dragK = "";
  });
  // the layer k put where `to` is in the list (above it when moved up, below when moved down), on the board too
  b.moveLayer = (k, to) => {
    const i = LAYERS.findIndex(([x]) => x === k), j = LAYERS.findIndex(([x]) => x === to);
    if (i < 0 || j < 0 || i === j) return;
    const [ly] = LAYERS.splice(i, 1); LAYERS.splice(j, 0, ly);
    const g = L(k), nb = L(LAYERS[j + 1]?.[0]);
    if (nb) svg.insertBefore(g, nb); else svg.appendChild(g);
    MODAL.dirty = true; counts(); refresh();
  };
  // ＋ A movable part: from Catalog → Templates → Movable aspects, only ones for this kind of drawing; a part with positions gets a layer each
  $(".dc-addpart", root).onclick = () => {
    const have = new Set(LAYERS.map(([k]) => k)), list = (S.aspects || []).filter((a) => moveType(a) === "rigged-2d" && (a.tags || []).includes(KIND_TAG) && !(a.positions ? a.positions.map((p) => `${a.id}-${p.id}`) : [a.id]).every((k) => have.has(k)));
    const box = document.createElement("div");
    box.className = "dc-partpick";
    box.innerHTML = (list.length > 3 ? `<input type="search" class="dc-part-q" placeholder="Search ${list.length} parts…" aria-label="Search parts">` : "") + (list.length ? list.map((a) => `<button type="button" class="mv-card" data-asp="${esc(a.id)}" data-text="${esc([a.id, a.name, a.description, ...(a.tags || [])].join(" ").toLowerCase())}"><b>${esc(a.name)}</b><span class="muted">${esc(a.description || "")}</span><code class="muted" style="font-size:11px">ps-${esc(a.id)}${a.positions ? `-{${a.positions.map((p) => esc(p.id)).join(",")}}` : ""}</code></button>`).join("")
      : `<div class="muted" style="font-size:12px">Every movable part for a ${esc(KIND_TAG)} is already here. Add new kinds in Catalog → Templates → Movable aspects.</div>`);
    $(".dc-partpick", root)?.remove();
    $(".dc-addpart", root).parentElement.after(box);
    $(".dc-part-q", box)?.addEventListener("input", (e) => filterShown(e.target.value, $$("[data-asp]", box)));
    setTimeout(() => $(".dc-part-q", box)?.focus(), 0);
    box.addEventListener("click", (e) => {
      const b = e.target.closest("[data-asp]"); if (!b) return;
      const a = (S.aspects || []).find((x) => x.id === b.dataset.asp), first = addAspect(a);
      if (first) setLayer(first);
      box.remove(); counts(); showMouth(); toast(`“${a.name}” added as a layer: draw it there`);
    });
  };
  // a movable part's layers (one per position); a face's (eyes, eyebrows, mouth) go in the head, on top; the eyes' rest
  // is the Eyes layer itself. Returns its first layer.
  function addAspect(a) {
    if (!a) return null;
    const face = mode === "character" && DC_FACE.has(a.id), behind = mode === "character" && !face ? $('g[data-layer="body"]', svg) : null, have = new Set(LAYERS.map(([k]) => k));
    const add = (a.positions ? a.positions.map((p) => [`${a.id}-${p.id}`, `${a.name}, ${p.name.toLowerCase()}`, `${a.id}-${p.id}`]) : [[a.id, a.name, a.id]]).filter((ly, n) => !(n === 0 && a.positions && have.has(a.id)));
    add.forEach((ly) => {
      if (have.has(ly[0])) return;
      ASPECT_LAYER[ly[0]] = a;
      const at = behind ? LAYERS.findIndex(([k]) => k === "body") : LAYERS.length;
      LAYERS.splice(at, 0, ly);
      const g = document.createElementNS("http://www.w3.org/2000/svg", "g"); g.dataset.layer = ly[0];
      if (behind) svg.insertBefore(g, behind); else svg.appendChild(g);
      counts();
    });
    return add[0]?.[0] || null;
  }
  // the layer for k, added (as its movable part) when it isn't there yet: an expression set fills a face's positions
  b.ensureLayer = (k) => { if (LAYERS.some(([x]) => x === k)) return true; const a = (S.aspects || []).find((x) => k === x.id || (x.positions || []).some((p) => k === `${x.id}-${p.id}`)); if (!a) return false; addAspect(a); counts(); return LAYERS.some(([x]) => x === k); };
  $(".dc-start", root)?.addEventListener("click", () => {   // a built character's shapes, sorted onto the layers
    if ($$("[data-shape]", svg).length && !confirm("Replace the drawing with a built character?")) return;
    pushUndo();
    const doc = new DOMParser().parseFromString(characterSvg({}), "image/svg+xml");
    LAYERS.forEach(([k]) => { L(k).innerHTML = ""; });
    const put = (k, el) => { const c = document.importNode(el, true); c.removeAttribute("id"); c.dataset.shape = "1"; if (c.getAttribute("style")) c.removeAttribute("style"); setOps(c, []); L(k).appendChild(c); };
    let legsSeen = false;
    [...doc.documentElement.children].forEach((el) => {
      const id = el.id || "";
      if (el.nodeName === "title") return;
      if (id.startsWith("ps-leg-") || id.startsWith("ps-arm-")) { legsSeen = true; [...el.children].forEach((x) => put(id.slice(3), x)); return; }
      if (id === "ps-head") {
        [...el.children].forEach((x) => { const xid = x.id || "";
          if (xid === "ps-eyes") [...x.children].forEach((y) => put("eyes", y));
          else if (xid === "ps-mouth-open") [...x.children].forEach((y) => put("mouth-open", y));
          else if (xid === "ps-mouth-closed") put("mouth-closed", x);
          else if (/^ps-(eyes|brows|mouth)-[a-z0-9]+$/.test(xid) && b.ensureLayer(xid.slice(3))) [...x.children].forEach((y) => put(xid.slice(3), y));   // its expressions
          else put(x.matches("path[stroke]") && !x.getAttribute("fill")?.startsWith("#") ? "face" : "head", x); });
        return;
      }
      put(legsSeen ? "body" : "hair-back", el);
    });
    select(null); showMouth(); refresh();
  });
}
function dcExport(b) {
  const { mode, M, W, H, LAYERS, ASPECT_LAYER, root, L, keepPivot } = b;
  // the drawing as SVG code. A character: layers become its rig parts (ps-…), each turning where it joins the body.
  const inner = (k) => [...L(k).children].map((x) => { const c = x.cloneNode(true); c.classList.remove("dc-on"); c.removeAttribute("class"); [c, ...c.querySelectorAll("[data-shape]")].forEach((y) => { delete y.dataset.shape; delete y.dataset.ops; delete y.dataset.mainfill; delete y.dataset.mainstroke; });
    [c, ...c.querySelectorAll("[data-el]")].filter((y) => y.dataset?.el).forEach((y) => {   // a scene's moving element: its parts in a group of its own (ps-e1)
      const e = y.dataset.el; if ([...y.children].some((z) => z.id === `ps-${e}`)) return;
      const w = document.createElementNS("http://www.w3.org/2000/svg", "g"); w.id = `ps-${e}`; while (y.firstChild) w.appendChild(y.firstChild); y.appendChild(w); });
    // (2026-12-02 #28) written as XML: outerHTML writes a non-breaking space as &nbsp;, which an SVG file can't hold
    return new XMLSerializer().serializeToString(c).replace(/^(<[\w:-]+) xmlns="http:\/\/www\.w3\.org\/2000\/svg"/, "$1"); }).join("");
  // the drawing desk is measured even while another tab is open (a hidden board has no sizes)
  const exportSvg = (name) => {
    const desk = $('[data-dcp="desk"]', root);
    if (!desk?.hidden) return exportSvgNow(name);
    desk.hidden = false; desk.style.cssText = "position:absolute;left:-9999px;visibility:hidden";
    try { return exportSvgNow(name); } finally { desk.hidden = true; desk.style.cssText = ""; }
  };
  const exportSvgNow = (name) => {
    const head = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${W} ${H}" width="${W}" height="${H}"><title>${esc(name || M.title)}</title>`;
    const box = (k) => { try { const b = L(k).getBBox(); return b.width || b.height ? b : null; } catch { return null; } };
    // a picture being changed: a part keeps its own pivot while it's where it was (moved or resized: worked out again)
    const keepPv = (k) => { const kp = keepPivot[k], bb = kp && box(k); return bb && Math.abs(bb.x - kp.box[0]) + Math.abs(bb.y - kp.box[1]) + Math.abs(bb.width - kp.box[2]) + Math.abs(bb.height - kp.box[3]) < 0.5 ? kp.pv : null; };
    const PIV = { top: (b) => [b.x + b.width / 2, b.y], bottom: (b) => [b.x + b.width / 2, b.y + b.height], centre: (b) => [b.x + b.width / 2, b.y + b.height / 2], left: (b) => [b.x, b.y + b.height / 2], right: (b) => [b.x + b.width, b.y + b.height / 2] };
    const aspG = (k) => { const a = ASPECT_LAYER[k], b = box(k); if (!a || !b) return inner(k); const pv = keepPv(k) || (PIV[a.pivot] || PIV.centre)(b), firstPos = !a.positions || k === `${a.id}-${a.positions[0].id}`;
      return `<g id="ps-${k}" data-pivot="${pv[0].toFixed(1)} ${pv[1].toFixed(1)}"${firstPos ? "" : ' style="opacity:0"'}>${inner(k)}</g>`; };
    if (mode !== "character") return head + LAYERS.map(([k]) => aspG(k)).join("") + "</svg>";
    const grp = (id, k, pivot) => { const b = box(k); if (!b) return ""; const pv = keepPv(k) || pivot(b); return `<g id="ps-${id}" data-pivot="${pv[0].toFixed(1)} ${pv[1].toFixed(1)}">${inner(k)}</g>`; };
    const limb = (b) => [b.x + b.width / 2, b.y + Math.min(8, b.height * 0.08)];
    const hb = box("head") || box("face") || box("eyes");
    const faceK = Object.keys(ASPECT_LAYER).filter((k) => DC_FACE.has(ASPECT_LAYER[k].id));   // its expressions (eyebrows, eyes, mouths): in the head
    const hpv = hb ? keepPv("head") || [hb.x + hb.width / 2, hb.y + hb.height] : null;
    // (2026-12-01) saved in the desk's layer order (Reorder layers): held items inside their arm and the face's parts
    // inside the head (they move with them), in their own order there. The default order saves as it always did.
    const order = LAYERS.map(([k]) => k), inHead = (k) => ["face", "eyes", "mouth-closed", "mouth-open"].includes(k) || faceK.includes(k);
    const nestIn = (k) => k === "held-l" ? "arm-l" : k === "held" ? "arm-r" : inHead(k) ? "head" : k;
    const headPart = (k) => k === "head" ? inner("head") : k === "face" ? inner("face") : k === "eyes" ? (L("eyes").childElementCount ? `<g id="ps-eyes">${inner("eyes")}</g>` : "")
      : k === "mouth-closed" ? (L("mouth-closed").childElementCount ? `<g id="ps-mouth-closed">${inner("mouth-closed")}</g>` : "")
      : k === "mouth-open" ? (L("mouth-open").childElementCount ? `<g id="ps-mouth-open" style="opacity:0">${inner("mouth-open")}</g>` : "") : aspG(k);
    const headG = hb ? `<g id="ps-head" data-pivot="${hpv[0].toFixed(1)} ${hpv[1].toFixed(1)}">${order.filter((k) => nestIn(k) === "head").map(headPart).join("")}</g>` : "";
    // the right arm, with what it holds inside it (ps-held turns with the arm, and can move on its own)
    const heldG = (h) => { const hb2 = box(h); if (!hb2) return ""; const pv = keepPv(h) || [hb2.x + hb2.width / 2, hb2.y + hb2.height / 2]; return `<g id="ps-${h}" data-pivot="${pv[0].toFixed(1)} ${pv[1].toFixed(1)}">${inner(h)}</g>`; };
    const armWith = (a, h) => { const b2 = box(a); if (!b2) return heldG(h); const pv = keepPv(a) || limb(b2); return `<g id="ps-${a}" data-pivot="${pv[0].toFixed(1)} ${pv[1].toFixed(1)}">${inner(a)}${heldG(h)}</g>`; };
    const unit = (k) => k === "leg-l" || k === "leg-r" ? grp(k, k, limb) : k === "arm-l" ? armWith("arm-l", "held-l") : k === "arm-r" ? armWith("arm-r", "held") : k === "head" ? headG : ASPECT_LAYER[k] ? aspG(k) : inner(k);
    return `${head}${order.filter((k) => nestIn(k) === k).map(unit).join("")}</svg>`;
  };
  b.exportSvg = exportSvg;
}
function dcWireTabs(b) {
  const { mode, M, ASPECT_LAYER, root, svg, L, exportSvg } = b;
  // the tabs: Drawing desk, Movements (what the parts drawn so far can do), Details
  const partsNow = () => {
    const out = [];
    if (mode === "character") { if (["head", "face", "eyes"].some((k) => L(k)?.childElementCount)) out.push("head"); ["eyes", "mouth-closed", "mouth-open", "arm-l", "arm-r", "leg-l", "leg-r"].forEach((k) => { if (L(k)?.childElementCount) out.push(k); }); }
    Object.keys(ASPECT_LAYER).forEach((k) => { if (L(k)?.childElementCount) out.push(k); });
    return out;
  };
  const showTab = wireTabBar(root, "dct", (k) => {
    if (k === "moves" && mode === "scene") sceneMovesPane(b);
    else if (k === "moves") {
      const pane = $('[data-dcp="moves"]', root), name = $("[name=name]", root).value || M.title, parts = partsNow();
      if (!parts.length) { pane.innerHTML = `<div class="muted" style="padding:12px">Draw on a moving layer first (🦴 in the Drawing desk's layers: head, eyes, mouth, arms, legs, or a movable part you add), then choose what it does here.</div>`; return; }
      const x = { id: "draft-" + mode, name, rig: parts, tags: String(root.querySelector('[name="tags"]')?.value || "").split(",").map((t) => t.trim()).filter(Boolean), moves: MV.id === "draft-" + mode ? MV.st : {} };
      pane.innerHTML = movesPanel(x, true);
      wireMovesPanel(pane, x, { embedded: true, parts: () => parts, pic: () => ({ svg: exportSvg(name) }) });
    }
    if (k === "details") { const ps = partsNow(); $(".dc-parts-sum", root).textContent = ps.length ? `It moves: ${ps.join(", ")}.` : mode === "scene" ? "" : "No moving parts drawn yet."; pv?.refresh(); objPv(); }
    if (k !== "moves") $('[data-dcp="moves"] .tp-stage', root)?._stop?.();
  }, { panes: [".dc-pane", "data-dcp"] });
  // preview: a character waving and talking; a scene as a place being revealed; an object on its own
  const dataUrl = () => "data:image/svg+xml;charset=utf-8," + encodeURIComponent(exportSvg($("[name=name]", root).value));
  const pv = mode === "object" ? null : wirePreviewBox($(".tp-pv", root), () => mode === "character"
    ? [{ ...soloSlots(blockOf("wave-hello")), layout: "one-centre" }, {}, { place: SAMPLE.place, chars: [{ svg: exportSvg($("[name=name]", root).value), url: "" }], text: $("[name=name]", root).value || "Hello!", narration: "Hello! I was drawn from scratch, and I can talk, blink and wave." }, 5]
    : [{ ...(tplOf("place-reveal")?.slots || soloSlots(blockOf("slow-zoom-in") || {})) }, {}, { place: dataUrl(), chars: [], text: $("[name=name]", root).value || "", narration: "" }, 5]);
  const objPv = () => { const b = $(".dc-objpv", root); if (b) b.innerHTML = $$("[data-shape]", svg).length ? `<img alt="" src="${dataUrl()}">` : `<span class="muted">Your object shows here.</span>`; };
  Object.assign(b, { showTab, pv, objPv });
}
// ＋: what to make (2026-12-01): build from a skeleton (a simple or a jointed character), draw from scratch (a character,
// a scene or an object), or paste SVG code. The first two open their own choices in the same pop-up (← Back).
const NSV = {
  skeleton: ["🦴", "Build from skeleton", "Pick skin, hair, clothes and what it holds on a ready body. It comes out rigged: it talks, blinks, waves and walks in scenes.", [
    ["simple", "🧍", "Build a simple character", "Quick: arms and legs move as one piece each (they swing from the shoulder and hip)."],
    ["jointed", "🤺", "Build a jointed character (elbows & knees)", "Arms bend at the elbow and legs at the knee, for walks with real steps, sword strikes and fights (keys movements, ⚡ Actions)."],
    ["scenebuild", "🏞", "Build a scene", "A sky and the ground, then items you add and drag into place: clouds, the sun, hills, houses, trees, or your own pictures. Rigged ones (birds, a city with window lights) bring their movements, set up per element and on a scene timeline."]]],
  scratch: ["✏️", "Draw from scratch", "On the drawing desk: ready-made pieces and your own shapes, each on its own layer.", [
    ["draw", "🧑‍🎨", "Draw a character", "Faces, hair, eyes, mouths, bodies, arms, legs and a held item, each on its own layer. The layers become the rig, so it moves too."],
    ["scene", "🏞", "Draw a scene", "A 9:16 place: skies, sun and moon, mountains, houses, trees, ground and water, in layers from the back to the front."],
    ["object", "🎁", "Draw an object", "A thing for scenes: shapes (star, heart, arrow, speech bubble) and things (ball, book, gift, cup, apple, flower, key…)."]]],
  code: ["&lt;/&gt;", "Paste SVG code", "A drawing from a design app, an AI agent, or written by hand: a place, a thing, a logo, or your own rigged character.", null],
};
function newSvgDialog(group = "") {
  const g = NSV[group], btn = (k, ic, t, d) => `<button type="button" class="choice nsv-choice" data-nsv="${k}"><span class="nsv-ic">${ic}</span><b>${t}</b><span class="muted">${d}</span></button>`;
  modal(`<h2>${g ? `${g[0]} ${g[1]}` : "Make an SVG image"}</h2>
    <div class="choices nsv-choices">${g ? g[3].map(([k, ic, t, d]) => btn(k, ic, t, d)).join("") : Object.entries(NSV).map(([k, [ic, t, d]]) => btn(k, ic, t, d)).join("")}</div>
    <div class="row" style="margin-top:16px;justify-content:${g ? "space-between" : "flex-end"}">${g ? `<button type="button" class="ghost nsv-back">← Back</button>` : ""}<button value="cancel" class="ghost" formnovalidate>Cancel</button></div>`, () => {});
  $(".nsv-back", $("#modal-body"))?.addEventListener("click", () => newSvgDialog());
  $$("[data-nsv]", $("#modal-body")).forEach((b) => b.onclick = () => {
    const k = b.dataset.nsv;
    if (NSV[k]?.[3]) return newSvgDialog(k);   // a group: its own choices
    openWithBack(() => newSvgDialog(group), () => k === "code" ? svgCodeDialog() : k === "draw" ? drawBoard("character") : k === "scene" ? drawBoard("scene") : k === "scenebuild" ? drawBoard("scene", { build: true }) : k === "object" ? drawBoard("object") : characterBuilder(k === "jointed"));
  });
}
// Build a character: choices on the left, the character talking on the right (the same as in a scene). jointed: its arms
// bend at the elbow and its legs at the knee (ps-forearm-*, ps-shin-*), with how bent they stand.
function characterBuilder(jointed = false) {
  const st = { name: "", tags: jointed ? "character, person, rigged, jointed" : "character, person, rigged", skin: "wheat", hair_style: "short", hair: "#1d1410", outfit: "plain", top: "#3f7fd9", extra: "#d8443c", bottom: "#4a4f63", shorts: false, shoes: "#2e2a2a", glasses: false, bindi: false, mustache: false, beard: false,
    jointed, elbow: 10, knee: 8, held: "", held_size: 100, held_turn: "", held_data: "", held_l: "", held_l_size: 100, held_l_turn: "", held_l_data: "" };
  const col = (k, label) => `<label class="cb-col">${label}<input type="color" name="${k}" value="${st[k]}"></label>`;
  const chk = (k, label) => `<label class="check" style="margin:0"><input type="checkbox" name="${k}"> ${label}</label>`;
  modal(`<h2>${jointed ? "🤺 Build a jointed character" : "🧍 Build a simple character"}</h2>
    <div class="bk-ed"><div>
      <label>Name</label><input name="name" maxlength="80" required placeholder="e.g. Rohan, boy in a green t-shirt">
      <label>Tags <span class="muted" style="font-weight:400">(type any tag and press Enter, or click a suggestion)</span></label>${tagEditor("tags", st.tags)}
      <label>Skin</label><div class="cb-skins">${Object.entries(CB_SKIN).map(([k, c]) => `<label class="cb-skin" style="background:${c}" data-tip="${k}"><input type="radio" name="skin" value="${k}" ${k === st.skin ? "checked" : ""}></label>`).join("")}</div>
      <div class="row" style="gap:10px;flex-wrap:wrap;align-items:flex-end">
        <div><label>Hair</label><select name="hair_style">${CB_HAIR.map(([k, l]) => `<option value="${k}" ${k === st.hair_style ? "selected" : ""}>${l}</option>`).join("")}</select></div>${col("hair", "Hair colour")}</div>
      <div class="row" style="gap:10px;flex-wrap:wrap;align-items:flex-end">
        <div><label>Clothes</label><select name="outfit">${CB_OUTFIT.map(([k, l]) => `<option value="${k}" ${k === st.outfit ? "selected" : ""}>${l}</option>`).join("")}</select></div>
        ${col("top", "Top")}${col("extra", "Trim, vest or drape")}${col("bottom", "Trousers")}${col("shoes", "Shoes")}</div>
      <div class="row" style="gap:12px;flex-wrap:wrap;margin-top:8px">${chk("shorts", "Shorts")}${chk("glasses", "Glasses")}${chk("bindi", "Bindi")}${chk("mustache", "Moustache")}${chk("beard", "Beard")}${chk("thick_brows", "Thick eyebrows")}</div>
      ${jointed ? `<div class="row" style="gap:10px;flex-wrap:wrap;align-items:flex-end;margin-top:8px"><label class="cb-col">Elbows bent <input type="range" name="elbow" min="0" max="60" step="1" value="${st.elbow}"></label><label class="cb-col">Knees bent <input type="range" name="knee" min="0" max="40" step="1" value="${st.knee}"></label>
        ${help("How bent its elbows and knees are when it stands still. Movements turn them from there: keys steps on forearm-l/-r and shin-l/-r (a knee a quarter behind its thigh: phase 0.25).")}</div>` : ""}
      ${heldFields(st)}
    </div>
    <div><label>Talking, as in a scene</label>${previewBox("tp-mid")}<div class="muted" style="font-size:12px;margin-top:6px">Rigged: talks, blinks, nods, waves and walks${jointed ? "; its parts: arm, forearm, leg and shin on each side, the head, eyes and mouth" : ""}${" and what its hands hold (parts held and held-l)"}. Its face has expressions a movement can show: eyebrows (raised, angry, worried), eyes (wide, narrowed, happy, closed, looking left or right) and mouths (smile, grin, laugh, angry, shout, surprised, frown): try Laugh (face) or Angry (face) in Movements. You can change it later as SVG code (its file is in your images).</div></div></div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Add to my images</button></div>`,
  async () => {
    const o = read();
    if (!o.name) { toast("Give it a name."); return false; }
    if ((o.held.startsWith("img:") && !o.held_data) || (o.held_l.startsWith("img:") && !o.held_l_data)) { toast("A held picture is still loading: try again in a moment."); return false; }
    const d = await call("POST", "images/code", { name: o.name, tags: o.tags, svg: characterSvg(o) }).catch(() => null);
    if (!d) return false;
    toast(`“${d.name}” added: a rigged character (${rigSummary(d.rig || [])})`);
  }, { cls: "wide", onClose: () => $(".tp-stage", $("#modal-body"))?._stop?.() });
  const m = $("#modal"), root = $("#modal-body");
  wireTagEditors(root);
  const read = () => { const f = new FormData(root.closest("form") || undefined); const o = { ...st };
    $$("input, select", root).forEach((x) => { if (!x.name || x.classList.contains("tag-in")) return; if (x.type === "checkbox") o[x.name] = x.checked; else if (x.type === "radio") { if (x.checked) o[x.name] = x.value; } else o[x.name] = x.value.trim(); });
    o.held_data = st.held_data; o.held_l_data = st.held_l_data;
    return o; };
  // what it holds: a ready-made item turns to its own angle; one of your images is put into the drawing itself (so it
  // shows everywhere the character does)
  $$("[data-held]", root).forEach((sel) => sel.addEventListener("change", async (e) => {
    const f = e.target.name, k = e.target.value, turn = $(`[name=${f}_turn]`, root);
    turn.value = (HELD_ITEMS[k]?.[2] ?? 0) * (f === "held_l" ? -1 : 1);
    st[`${f}_data`] = "";
    if (k.startsWith("img:")) {
      const im = imageOf(k.slice(4));
      const blob = im ? await fetch(deskUrl(im.url)).then((r) => r.ok ? r.blob() : null).catch(() => null) : null;
      if (!blob) return toast("Couldn't load that picture.");
      if (blob.size > 1.5e6) { toast("That picture is too big to hold (over 1.5 MB): pick a smaller one (an SVG works best)."); e.target.value = ""; return; }
      st[`${f}_data`] = await new Promise((ok) => { const fr = new FileReader(); fr.onload = () => ok(fr.result); fr.readAsDataURL(blob); });
      if ($(`[name=${f}]`, root)?.value !== k) st[`${f}_data`] = "";
    }
    pv.refresh();
  }));
  const pv = wirePreviewBox($(".tp-pv", root), () => {
    const o = read(), svg = characterSvg(o);
    return [{ ...soloSlots(blockOf("wave-hello")), layout: "one-centre" }, {}, { place: SAMPLE.place, chars: [{ svg, url: "" }], text: o.name || "Hello!", narration: "Hello! I'm a new character, and I can talk, blink and wave." }, 5];
  });
  $(".tp-pv-play", root).click();
  root.addEventListener("input", () => pv.refresh());
  root.addEventListener("change", () => pv.refresh());
}
// ＋ SVG code: paste a drawing made in code (or a rigged character); it's cleaned of anything that could run.
function svgCodeDialog() {
  let layers = [];   // the pasted SVG's layers (ids and groups), for the rig step
  modal(`<h2>Add SVG code</h2>
    <div class="muted" style="font-size:12px">Paste an SVG: a drawing in code, from a design app (Export → SVG), or written by an AI agent. Scripts and outside links are taken out.</div>
    <div class="bk-ed"><div>
      <label>Name</label><input name="name" maxlength="80" required placeholder="e.g. Meera, girl in a yellow kurta">
      <label>Tags <span class="muted" style="font-weight:400">(type any tag and press Enter, or click a suggestion)</span></label>${tagEditor("tags", userTag(TAGF.img, IMG_AUTO))}
      <label>SVG code</label><textarea name="svg" rows="11" required placeholder="<svg viewBox=&quot;0 0 200 400&quot; …>…</svg>" style="font-family:ui-monospace,Menlo,monospace;font-size:11px"></textarea>
      <details class="clip-prompt rig-box"><summary>🦴 Make it move (rig) <span class="ep-hint rig-state">paste a character first</span></summary>
        <div class="muted" style="font-size:12px;margin:4px 0">A rigged character talks, blinks, nods, waves and walks in scenes. Point each part at the layer (group) of your drawing that is that part; leave the rest on “—”. Layers already named <code>ps-head</code>, <code>ps-eyes</code>… are found by themselves.</div>
        <div class="ss-grid rig-parts"></div></details></div>
      <div><label>Looks like</label><div class="svg-pv"><span class="muted">Paste code to see it</span></div><div class="muted svg-rig" style="font-size:12px;margin-top:6px"></div></div></div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Add</button></div>`,
  async (fd) => {
    let code = String(fd.get("svg") || "");
    const chosen = $$("[data-rig]", $("#modal-body")).filter((x) => x.value);
    if (chosen.length) {   // name the chosen layers ps-<part> (the open mouth hidden until it talks)
      const { doc } = svgLayers(code);
      if (doc) {
        chosen.forEach((sel) => { const part = sel.dataset.rig; doc.querySelectorAll(`[id="ps-${part}"]`).forEach((o) => o.removeAttribute("id")); });
        chosen.forEach((sel) => { const el = doc.querySelector(`[data-layer="${sel.value}"]`); if (!el) return; el.id = `ps-${sel.dataset.rig}`;
          if (sel.dataset.rig === "mouth-open" && !/opacity\s*:\s*0/.test(el.getAttribute("style") || "")) el.setAttribute("style", `${el.getAttribute("style") || ""};opacity:0`); });
        doc.querySelectorAll("[data-layer]").forEach((el) => el.removeAttribute("data-layer"));
        code = new XMLSerializer().serializeToString(doc.documentElement);
      }
    }
    const d = await call("POST", "images/code", { name: String(fd.get("name") || "").trim(), tags: String(fd.get("tags") || ""), svg: code }).catch(() => null);
    if (!d) return false;
    toast(d.rig ? `“${d.name}” added: a rigged character (${rigSummary(d.rig)})` : `“${d.name}” added to SVG and code images`);
  }, { cls: "wide" });
  const root = $("#modal-body"), ta = $("[name=svg]", root);
  wireTagEditors(root);
  const showRig = () => {
    const found = new Set($$("[data-rig]", root).filter((x) => x.value).map((x) => x.dataset.rig));
    $(".svg-rig", root).textContent = found.size ? `🦴 Rigged character: ${rigSummary([...found])}` : "";
    $(".rig-state", root).textContent = !layers.length ? "paste a character first" : found.size ? `${found.size} of 8 parts` : `${layers.length} layers found`;
  };
  ta.addEventListener("input", () => {   // shown as a picture (an <img> never runs anything inside it)
    const code = ta.value.trim(), ok = /^<svg[\s>][\s\S]*<\/svg>$/i.test(code.replace(/^<\?xml[\s\S]*?\?>\s*/i, ""));
    $(".svg-pv", root).innerHTML = ok ? `<img alt="" src="data:image/svg+xml;charset=utf-8,${encodeURIComponent(code)}">` : `<span class="muted">${code ? "That doesn't look like SVG code yet (it starts with <svg and ends with </svg>)." : "Paste code to see it"}</span>`;
    layers = ok ? svgLayers(code).layers : [];
    $(".rig-parts", root).innerHTML = layers.length ? RIG_PARTS.map(([part, label]) => `<label>${esc(label)}</label><select data-rig="${part}"><option value="">—</option>${layers.map((l) => `<option value="${l.key}" ${l.part === part ? "selected" : ""}>${esc(l.label)}</option>`).join("")}</select>`).join("")
      : `<span class="muted" style="font-size:12px">${ok ? "This drawing has no named layers or groups to move." : ""}</span>`;
    showRig();
  });
  root.addEventListener("change", (e) => { if (e.target.matches("[data-rig]")) showRig(); });
}

// ---- Edit → Drawing desk (2026-12-01): an SVG of yours (Catalog → Images) opened on the drawing desk to change it, its
// parts on their layers (a character's joints kept); Save changes replaces its drawing and keeps the one before (Undo).
// A character can be given the face's expressions (eyebrows, eyes, mouths) in one go.
const FACE_DONE = (x) => ["brows-rest", "brows", "eyes-happy", "mouth-laugh"].some((p) => (x.rig || []).includes(p));
// On the default variant's card (✎ Edit → Variants), beside 🎨: expressions for a character that has none, and undo.
// (2026-12-03: the separate Drawing desk tab went; Variants opens every version, the picture itself included, on the desk.)
function deskTools(x) {
  const ch = deskModeOf(x) === "character";
  return `${ch && !FACE_DONE(x) ? `<button type="button" class="ghost small dk-face" data-tip="＋ Add expressions: eyebrows, eyes and mouths, so its face can change in scenes">🙂</button>` : ""}
    ${ch && (x.rig || []).includes("head") ? `<button type="button" class="ghost small dk-sheet" data-tip="Character sheet: its Happy, Sad and Angry faces (its own movable face parts) and a Side view variant, in one go, so the cast looks the same in every video">🎭 Sheet</button>` : ""}
    ${x.edited?.previous ? `<button type="button" class="ghost small dk-undo" data-tip="Put back the drawing from before the last change (${esc(fmtDate(x.edited.at))})">↶</button>` : ""}`;
}
function wireDeskPanel(pane, x, again) {
  $(".dk-sheet", pane)?.addEventListener("click", async (e) => {
    e.target.disabled = true;
    const done = await characterSheet(x).catch((err) => { toast(String(err?.message || err)); return null; });
    if (!done) { e.target.disabled = false; return; }
    if (done === "") return;   // the sheet is open
  });
  $(".dk-undo", pane)?.addEventListener("click", async (e) => {
    if (!confirm(`Put back “${x.name}” as it was before its last change?`)) return;
    e.target.disabled = true;
    const d = await call("POST", `images/${x.id}/svg`, { undo: true }).catch(() => null);
    if (d) { await refresh(true); toast(`“${x.name}”: the drawing before is back`); MODAL.dirty = false; $("#modal").close(); } else e.target.disabled = false;
  });
  $(".dk-face", pane)?.addEventListener("click", async (e) => { e.target.disabled = true; if (!(await addExpressions(x))) e.target.disabled = false; });
}
// Its face's expressions added: drawn by the studio when the face is where a built character's is (the house head:
// eyes at 83 and 117, the mouth at 100, 121 of 200 × 400), its old eyebrows taken over as the rest; otherwise the
// drawing desk opens on Expressions, to place the sets on its own face.
async function addExpressions(x, quiet) {
  const text = await fetch(deskUrl(x.url), { cache: "reload" }).then((r) => r.ok ? r.text() : "").catch(() => "");
  const doc = new DOMParser().parseFromString(text, "image/svg+xml"), svg = doc.documentElement;
  const head = svg?.querySelector('[id="ps-head"]'), eyes = svg?.querySelector('[id="ps-eyes"]'), mouth = svg?.querySelector('[id="ps-mouth-closed"]');
  const house = svg && /^\s*0[\s,]+0[\s,]+200[\s,]+400\s*$/.test(svg.getAttribute("viewBox") || "") && head && eyes && mouth
    && [...eyes.querySelectorAll("ellipse, circle")].some((e) => Math.abs(Number(e.getAttribute("cx")) - 83) < 4 && Math.abs(Number(e.getAttribute("cy")) - 95) < 5)
    && /^M\s*8\d/.test(mouth.getAttribute("d") || mouth.querySelector("path")?.getAttribute("d") || "");
  if (!house) {
    if (quiet) return false;
    toast("Its face is drawn its own way: place the Expressions sets on it on the drawing desk (they're added as their own layers).");
    MODAL.dirty = false; $("#modal").close();
    setTimeout(() => { drawBoard(deskModeOf(x), { edit: x }); setTimeout(() => { const sel = $(".dc-cats"), o = sel && [...sel.options].find((c) => c.textContent === "Expressions"); if (o) { sel.value = o.value; sel.dispatchEvent(new Event("change")); } }, 300); }, 0);
    return true;
  }
  const ink = eyes.querySelector("ellipse, circle")?.getAttribute("fill") || "#2b1d14";
  const brow = [...head.children].find((e) => e.nodeName === "path" && /^M\s*74 80 Q83 75 92 80/.test(e.getAttribute("d") || ""));   // a built character's eyebrows
  const o = { ink, brow: brow?.getAttribute("stroke") || ink };
  const add = (where, html) => where.insertAdjacentHTML("afterend", html);
  const frag = (html) => new DOMParser().parseFromString(`<svg xmlns="http://www.w3.org/2000/svg">${html}</svg>`, "image/svg+xml").documentElement.innerHTML;
  if (brow) { add(brow, frag(faceLayers(o, "brows"))); brow.remove(); } else add(eyes, frag(faceLayers(o, "brows")));
  add(eyes, frag(faceLayers(o, "eyes")));
  add(svg.querySelector('[id="ps-mouth-open"]') || mouth, frag(faceLayers(o, "mouth")));
  const d = await call("POST", `images/${x.id}/svg`, { svg: new XMLSerializer().serializeToString(svg) }).catch(() => null);
  if (!d) return false;
  await refresh(true);
  if (quiet) return true;
  toast(`“${x.name}” has expressions now: eyebrows, eyes and mouths (the drawing before is kept: Undo)`);
  MODAL.dirty = false; $("#modal").close();
  return true;
}

// ---- Character sheet (2026-12-09, Ayan: "one click makes a character's expression and pose sheet as variants (happy, sad,
// angry, side view), so a cast stays consistent across videos"). Then (Ayan): "expressions as movable parts, only side view
// as variant": the looks are the character's own face layers (no copies; scenes show them with the face movements), and
// only the Side view (a different drawing) is a variant, made for the house rig.
const SHEET = [
  ["Happy", { brows: "raised", eyes: "happy", mouth: "smile" }, "Happy: eyes closed in a smile, brows up, a smile (Smile)."],
  ["Sad", { brows: "worried", eyes: "open", mouth: "frown" }, "Sad: brows pinched, a frown."],
  ["Angry", { brows: "angry", eyes: "narrow", mouth: "angry" }, "Angry: brows down, eyes narrowed, teeth gritted."],
];
const SHEET_VIEW = ["Side view", "Side view: turned to face the right (drawn narrower; the player mirrors it to face left)."];
// the face of a parsed drawing set to one position of each part (a part it hasn't got is left as it is)
function setFace(svg, look) {
  const el = (id) => svg.querySelector(`[id="${id}"]`), show = (n, on) => { if (n) n.style.opacity = on ? "1" : "0"; };
  const part = (name, rest, def) => {   // rest: the position drawn as the default layer (ps-eyes, ps-mouth-closed…)
    const pos = look[name], all = [...svg.querySelectorAll(`[id^="ps-${name}-"]`)].filter((n) => /^ps-[a-z]+-[a-z0-9]+$/.test(n.id));
    const pick = pos && pos !== rest ? el(`ps-${name}-${pos}`) : null;
    if (pos && pos !== rest && !pick) return false;
    all.forEach((n) => show(n, n === pick));
    if (def) show(def, !pick);
    return true;
  };
  const open = el("ps-mouth-open");
  part("brows", "rest", null); part("eyes", "open", el("ps-eyes")); part("mouth", "closed", el("ps-mouth-closed"));
  show(open, false);
}
// The side view of a house-rig character: the body, arms and legs narrowed, the head a little, the face turned right
function sideView(svg) {
  const NS = "http://www.w3.org/2000/svg", squeeze = (k, cx = 100) => `translate(${cx} 0) scale(${k} 1) translate(${-cx} 0)`;
  const wrap = (el, tf) => { const g = svg.ownerDocument.createElementNS(NS, "g"); g.setAttribute("transform", tf); while (el.firstChild) g.append(el.firstChild); el.append(g); return g; };
  const pivot = (el, k) => { const [px, py] = (el.getAttribute("data-pivot") || "").split(/[\s,]+/).map(Number); if (Number.isFinite(px) && Number.isFinite(py)) el.setAttribute("data-pivot", `${100 + (px - 100) * k} ${py}`); };
  for (const n of [...svg.children]) {
    if (n.id === "ps-head") continue;
    if (/^ps-(arm|leg|forearm|shin|held)/.test(n.id)) { wrap(n, squeeze(0.5)); pivot(n, 0.5); }
    else if (/^(rect|path|circle|ellipse|g)$/.test(n.nodeName) && !n.id) n.setAttribute("transform", squeeze(0.58));
  }
  svg.querySelectorAll('[id^="ps-arm-"],[id^="ps-leg-"]').forEach((n) => { if (n.parentNode !== svg) { wrap(n, squeeze(0.5)); pivot(n, 0.5); } });
  const head = svg.querySelector('[id="ps-head"]');
  if (!head) return;
  const face = ["ps-eyes", "ps-mouth-closed", "ps-mouth-open"], isFace = (n) => face.includes(n.id) || /^ps-(brows|eyes|mouth)-/.test(n.id) || (n.nodeName === "path" && /stroke/.test(n.outerHTML) && !n.hasAttribute("id")) || (n.nodeName === "circle" && /opacity/.test(n.outerHTML));
  const kids = [...head.children], skull = kids.filter((n) => !isFace(n)), feat = kids.filter(isFace);
  const sk = svg.ownerDocument.createElementNS(NS, "g");
  sk.setAttribute("transform", squeeze(0.86)); skull.forEach((n) => sk.append(n)); head.prepend(sk);
  const ft = svg.ownerDocument.createElementNS(NS, "g");
  ft.setAttribute("transform", `translate(22 0) ${squeeze(0.62)}`); feat.forEach((n) => ft.append(n)); head.append(ft);
}
// The sheet for a character: its face's expressions added when it has none (the layers, no copies), the Side view made as
// a variant when it hasn't one, then the sheet shown: each look drawn from the one drawing, and the side view.
async function characterSheet(x) {
  let notes = [];
  if (!FACE_DONE(x)) {
    if (!(await addExpressions(x, true))) throw new Error("Its face is drawn its own way: place the Expressions sets on it on the drawing desk first, then open the sheet.");
    await refresh(true);
    x = mediaOf("images", x.id) || x;
    notes.push("its expressions were added");
  }
  const text = await fetch(deskUrl(x.url), { cache: "reload" }).then((r) => r.ok ? r.text() : "").catch(() => "");
  if (!text) throw new Error("Its drawing couldn't be read.");
  const doc = () => new DOMParser().parseFromString(text, "image/svg+xml").documentElement;
  const house = (svg) => /^\s*0[\s,]+0[\s,]+200[\s,]+400\s*$/.test(svg.getAttribute("viewBox") || "") && !!svg.querySelector('[id="ps-head"]');
  let side = (x.variants || []).find((v) => String(v.name).toLowerCase() === SHEET_VIEW[0].toLowerCase());
  if (!side && house(doc())) {
    if ((x.variants || []).length >= 11) throw new Error("There is no room for its Side view (at most 12 variants a picture): delete one first.");
    const svg = doc(); sideView(svg);
    await call("POST", `images/${x.id}/variants`, { name: SHEET_VIEW[0], svg: new XMLSerializer().serializeToString(svg), description: SHEET_VIEW[1], tags: ["character sheet"] });
    await refresh(true);
    x = mediaOf("images", x.id) || x;
    side = (x.variants || []).find((v) => v.name === SHEET_VIEW[0]);
    notes.push("its Side view was added as a variant");
  }
  const still = (look) => { const svg = doc(); if (look) setFace(svg, look); return "data:image/svg+xml;charset=utf-8," + encodeURIComponent(new XMLSerializer().serializeToString(svg)); };
  const tile = (name, src, tip) => `<div class="vr-card" data-tip="${esc(tip)}"><div class="vr-pic"><img src="${esc(src)}" alt="" style="max-height:200px"></div><b style="font-size:13px">${esc(name)}</b></div>`;
  modal(`<h2>🎭 ${esc(x.name)}: character sheet</h2>
    <div class="vr-grid" data-nodirty>${tile("As drawn", still(null), "Its default face")}${SHEET.map(([n, look, d]) => tile(n, still(look), d)).join("")}${side ? tile(SHEET_VIEW[0], deskUrl(side.url), SHEET_VIEW[1]) : ""}</div>
    <div class="muted" style="font-size:13px;margin:10px 0">${notes.length ? `Done: ${esc(notes.join("; "))}. ` : ""}The expressions are parts of this one drawing, so they stay in step when you change it: show one in a scene with a face movement (Happy → Smile, Sad → Worried, Angry → Angry (face)) or as a cast action. ${side ? "The Side view is a variant (a different drawing): a card or scene can pick it, and a coin turn shows it." : "No Side view: its drawing isn't the studio's own body shape, so draw one as a variant called “Side view” on the desk."}</div>
    <div class="row" style="justify-content:flex-end"><button value="cancel" class="small">Close</button></div>`, () => true, { cls: "wide", nodirty: true });
  return "";
}

// Its own page (/addon/drawing-desk; on its own with ?alone=1): start a drawing, and your drawings to open on the desk
function deskPage(main) {
  const mine = (S.images || []).filter((x) => deskable(x) && !x.hidden).sort((a, b) => String(b.updated || b.created || "").localeCompare(String(a.updated || a.created || "")));
  main.innerHTML = `<div class="card"><div class="row between"><h2 style="margin:0">🎨 Drawing desk</h2><span class="row" style="gap:6px"><button type="button" class="dkp-new">＋ Make an SVG…</button></span></div>
      <div class="muted" style="font-size:13px;margin-top:6px">Draw characters with moving parts (or build them from a skeleton), objects and scenes, layer by layer. Your drawings are kept in ${document.documentElement.classList.contains("alone") ? "this folder's user-data/ (open them here, ⬇ to save one as a file)" : "Catalog → Images"}.</div></div>
    <div class="card"><div class="row" style="gap:8px"><h3 style="margin:0">Your drawings</h3><span class="muted">${mine.length}</span></div>
      ${mine.length ? `<div class="card-grid" style="grid-template-columns:repeat(auto-fill,minmax(150px,1fr))">${mine.map((x) => `<div class="vr-card" data-dk="${esc(x.id)}"><div class="vr-pic"><img src="${esc(deskUrl(x.url))}" alt="" loading="lazy"></div><b style="font-size:13px">${esc(x.name)}</b>
        <div class="row" style="gap:4px"><button type="button" class="small dkp-open">🎨 Open</button><a class="ghost-btn small" href="${esc(deskUrl(x.url))}" download="${esc(x.name)}.svg">⬇ SVG</a></div></div>`).join("")}</div>`
        : `<div class="empty">No drawings yet: ＋ Make an SVG… to start one.</div>`}</div>`;
  $(".dkp-new", main).onclick = () => newSvgDialog();
  main.querySelectorAll(".dkp-open").forEach((b) => b.onclick = () => { const x = imageOf(b.closest("[data-dk]").dataset.dk); if (x) drawBoard(deskModeOf(x), { edit: x }); });
}

// What the studio's page calls (2026-12-03)
ADDONS["drawing-desk"] = { drawBoard, newSvgDialog, deskTools, wireDeskPanel, faceLayers, page: deskPage };
