// the scene's CSS: its layout, the parts' own moves and every @keyframes so far
function sceneCss(ctx, bgmCss) {
  const { S_, partCss, kf } = ctx;
  return `${S_}{position:absolute;inset:0;overflow:hidden;background:#0b0c0e;container-type:size}
${S_} *{box-sizing:border-box}
${S_} .cam{position:absolute;inset:0}
${S_} .ov{position:absolute;inset:0;pointer-events:none}
${S_} .bg{position:absolute;inset:-2%}
${S_} .mf{position:absolute;inset:0;transform:scaleX(-1)} ${S_} .mo{position:absolute;inset:0;pointer-events:none}
${S_} .px{position:absolute;inset:0} ${S_} .bgm{position:absolute;inset:0;overflow:hidden;pointer-events:none}
${bgmCss}
${S_} .fx{width:100%;height:100%;transform:scaleX(-1)}
${S_} .c{position:absolute;bottom:3%;transform:translateX(-50%);aspect-ratio:1/2}
${S_} .c img{height:100%;width:100%;display:block;object-fit:contain;object-position:bottom}
${S_} .c .rig{height:100%;width:100%}
${S_} .th{position:absolute;aspect-ratio:1;translate:-50% -50%}
${S_} .th img,${S_} .th .rig,${S_} .th .lt{width:100%;height:100%;object-fit:contain;filter:drop-shadow(0 .4cqh .8cqh rgba(0,0,0,.35))}
${S_} .th .lt img{filter:none}
${S_} .th .lt svg{overflow:hidden!important}
${S_} .th .tb{position:absolute;pointer-events:none}
${S_} .th .rig svg{width:100%;height:100%;display:block;overflow:visible}
${S_} .th .rig.plain svg{overflow:hidden}
${S_} .c .rig svg{height:100%;width:100%;display:block;overflow:visible}
${partCss.join("\n")}
${S_} .t{position:absolute;left:6%;right:6%;text-align:center;line-height:1.1}
${S_} .t.at-top{top:8%} ${S_} .t.at-middle{top:42%} ${S_} .t.at-bottom{bottom:26%} ${S_} .t.at-right{left:52%;right:4%;top:30%;text-align:left}
${S_} .t.lower{left:0;right:auto;bottom:24%;padding:.4em 1em .4em 6%;text-align:left;border-radius:0 .3em .3em 0;max-width:90%}
${S_} .t i{font-style:normal}
${S_} .cap{position:absolute;left:6%;right:6%;text-align:center;line-height:1.25;text-shadow:0 .08em .25em rgba(0,0,0,.7)}
${S_} .cap.at-bottom,${S_} .cap.kara{bottom:7%} ${S_} .cap.at-middle{top:46%} ${S_} .cap.at-top{top:7%} ${S_} .cap.subs{bottom:6%}${ctx.anyZ ? `${S_} .cap,${S_} .t{z-index:2000}` : ""}
${S_} .cap .g{position:absolute;left:0;right:0;bottom:0;opacity:0}
${S_} .cap.at-top .g,${S_} .cap.at-middle .g{top:0;bottom:auto}
${S_} .cap.subs .g{background:rgba(0,0,0,.45);padding:.2em .4em;border-radius:.2em;text-shadow:none;left:50%;right:auto;transform:translateX(-50%);width:max-content;max-width:100%}
${S_} .cap .k{background:linear-gradient(var(--fill),var(--fill)) no-repeat 0 0/0% 100%;background-color:rgba(0,0,0,.55);padding:.1em .3em;border-radius:.2em;-webkit-box-decoration-break:clone;box-decoration-break:clone}
${S_} .tr{position:absolute;inset:0;pointer-events:none;opacity:0}
${S_} .snd{position:absolute;top:3%;left:4%;font-size:3.2cqh;color:#fff;background:rgba(0,0,0,.45);padding:.15em .5em;border-radius:99px;font-family:-apple-system,sans-serif}
${kf.join("\n")}`;
}
// (2026-12-27, video styles) a look a video style puts on a scene (sceneAddOnLook): css (its rules and @keyframes), cam
// (style on the camera's box: a filter over the background, cast and things), camAnims (more animations of that box,
// moving translate or rotate only, never transform), over (HTML above the pictures and below the big text and captions)
// and root (a class on the scene). No look: nothing is added, so the scene is the same text as before.
const SCENE_NO_LOOK = { css: "", cam: "", camAnims: [], over: "", root: "" };
// The scene's parts a look may name in its rules (after the scene's own #id): one list, so no add-on writes the
// studio's class names itself.
const SCENE_PART_CLASSES = { pictures: ".cam", background: ".bg", elements: ".bge", cast: ".c", things: ".th", text: ".ov", bigText: ".ov .t", captions: ".cap", transition: ".tr" };
// the scene's HTML: the camera over the background, things and characters; the big text; the captions; the
// transition; the sound's label. (The background's own block movement is named here, after the CSS is written.)
function sceneHtml(ctx, css, back, p) {
  const { id, content, anims } = ctx, { bgLook, placeMorph, bgVidHtml, bgm, pxBg, pxFg, bgAnim, bgCu, elHtml } = back;
  const { charHtml, thingBack, thingHtml, addHtml = "", textHtml, capHtml, wmHtml, camAnims, camOrigin, trAnims, outAnims, sndHtml, look = SCENE_NO_LOOK } = p;
  const zOf = (k) => ctx.LY[k]?.z, behind = (k) => Number.isFinite(zOf(k)) && ctx.order.some((o) => /^(characters|things|overlays)\./.test(o.key) && o.z > zOf(k));
  const textIn = behind("text") ? textHtml : "", capIn = behind("captions") ? capHtml : "", wmIn = behind("watermark") ? wmHtml : "";
  return `<div id="${id}" class="ps-scene${look.root ? " " + look.root : ""}"><style>${css}</style>
<div class="cam" style="${camOrigin}${look.cam}${anims([...camAnims, ...look.camAnims, ...(content.keepBgOut ? [] : outAnims)])}">${pxBg ? `<div class="px" style="${anims([pxBg])}">` : ""}${placeMorph?.flip ? `<div class="mf">` : ""}<div class="bg" style="${bgLook};${anims([bgAnim, bgCu])}">${bgVidHtml}</div>${placeMorph?.flip ? "</div>" : ""}${pxBg ? "</div>" : ""}${bgm.html}${elHtml}${morphLayers(placeMorph)}${pxFg ? `<div class="px" style="${anims([pxFg])}">` : ""}${content.keepBgOut ? `<div style="position:absolute;inset:0;${anims(outAnims)}">` : ""}${thingBack}${charHtml}${thingHtml}${addHtml}${textIn}${capIn}${wmIn}${content.keepBgOut ? "</div>" : ""}${pxFg ? "</div>" : ""}</div>${look.over}
<div class="ov" style="${anims(outAnims)}">${textIn ? "" : textHtml}</div>
${capIn ? "" : capHtml}${wmIn ? "" : wmHtml}<div class="tr" style="${anims(content.keepBgOut ? [] : trAnims)}"></div>${sndHtml}</div>`;
}
// A rigged SVG character made ready to sit inside a scene: its ids get a prefix (so two characters, or the same one
// twice, never mix), each part named ps-<part> gets the class p-<part> and its pivot (data-pivot="x y" in the SVG's
// own units, else: arms and legs at their top, the head at its bottom, the eyes and mouth at their centre), and it
// fills its box standing on the bottom. Anything that could run is dropped again, to be safe. {html, parts}.
// Faces (2026-12-01): a part with positions (Movable aspects: eyes, brows, mouth…) is drawn as one layer per position,
// ps-<part>-<position>. The first position is its rest (drawn as ps-<part> or ps-<part>-<first>: eyes rest as ps-eyes,
// the mouth as ps-mouth-closed); the others are hidden until a movement's show step shows one (the rest, and the
// others, hidden meanwhile). Talking flips ps-mouth-open and ps-mouth-closed; a shown mouth wins over it.
const aspectOf = (id) => (S.aspects || []).find((a) => a.id === id);
const posIds = (part, parts = []) => { const a = aspectOf(part); if (a?.positions?.length) return a.positions.map((p) => p.id);
  return parts.filter((p) => p.startsWith(part + "-") && /^[a-z][a-z0-9]{0,15}$/.test(p.slice(part.length + 1))).map((p) => p.slice(part.length + 1)); };
// a drawing's layers for a part's positions: {rest, all, of(position)}; rest: the layer drawn for its first position
function posLayers(parts, part) {
  const ids = posIds(part, parts), of = (p) => parts.includes(`${part}-${p}`) ? `${part}-${p}` : p === ids[0] && parts.includes(part) ? part : null;
  const all = [...new Set(ids.map(of).filter(Boolean))];
  return { rest: ids.length ? of(ids[0]) : null, all, of };
}
// hidden until shown: a layer that's a part's position other than its first (ps-mouth-open, ps-eyes-wide, ps-brows-angry…)
// (lip sync, the owner's review) the mouth's lip-sync shapes start hidden even when an owner's mouth aspect doesn't list them
const posHidden = (layer) => /^mouth-[a-hx]$/.test(layer) || (S.aspects || []).some((a) => a.positions?.length > 1 && layer.startsWith(a.id + "-") && a.positions.slice(1).some((p) => `${a.id}-${p.id}` === layer));
// (code review 2026-12-08 #33) A drawing's own <style> applies only to that drawing: every selector is put under a
// class on its <svg> (a leading "svg" becomes that svg itself), "#id" and url(#id) follow the new ids. Two characters
// exported with the same .cls-1 keep their own colours, and a gradient named in the style text is still found.
function scopeSvgStyles(doc, svg, prefix, ids) {
  const styles = [...doc.querySelectorAll("style")];
  if (!styles.length || typeof CSSStyleSheet !== "function") return;
  const scope = `rs-${prefix}`.replace(/[^A-Za-z0-9_-]/g, "_");
  svg.classList.add(scope);
  const newId = (s) => s.replace(/#(-?[A-Za-z_][\w-]*)/g, (m, k) => ids.has(k) ? `#${CSS.escape(ids.get(k))}` : m);
  const one = (sel) => { sel = newId(sel.trim()); return /^svg(?![\w-])/i.test(sel) ? `svg.${scope}${sel.slice(3)}` : `.${scope} ${sel}`; };
  const fix = (rules) => [...rules].forEach((r) => {
    if (r.selectorText != null) r.selectorText = r.selectorText.split(/,(?![^(]*\))/).map(one).join(", ");
    if (r.cssRules && !(r instanceof CSSKeyframesRule)) fix(r.cssRules);
  });
  styles.forEach((st) => {
    const sheet = new CSSStyleSheet();
    try { sheet.replaceSync(st.textContent); } catch { st.remove(); return; }
    fix(sheet.cssRules);
    st.textContent = [...sheet.cssRules].map((r) => r.cssText).join("\n")
      .replace(/url\(\s*["']?#([^)"'\s]+)["']?\s*\)/g, (m, k) => ids.has(k) ? `url("#${ids.get(k)}")` : m);
  });
}
function rigSvg(code, prefix, align = "xMidYMax meet") {
  const doc = new DOMParser().parseFromString(code, "image/svg+xml"), svg = doc.documentElement;
  if (svg.nodeName !== "svg" || doc.querySelector("parsererror")) return null;
  doc.querySelectorAll("script, foreignObject, iframe, object, embed").forEach((n) => n.remove());
  // (code review 2026-12-08 #2) processing instructions and comments aren't elements, so the cleaning below doesn't see
  // them, and put back into the page as HTML they can turn into real tags: removed. A CDATA block (often a <style>'s
  // text) becomes plain text, which is escaped when serialised.
  const odd = [], tw = doc.createTreeWalker(doc, NodeFilter.SHOW_PROCESSING_INSTRUCTION | NodeFilter.SHOW_COMMENT | NodeFilter.SHOW_CDATA_SECTION);
  for (let n = tw.nextNode(); n; n = tw.nextNode()) odd.push(n);
  odd.forEach((n) => { if (n.nodeType === Node.CDATA_SECTION_NODE) n.replaceWith(doc.createTextNode(n.data)); else n.remove(); });
  const parts = [], ids = new Map();
  doc.querySelectorAll("*").forEach((el) => {
    [...el.attributes].forEach((a) => { if (/^on/i.test(a.name) || /javascript:/i.test(a.value)) el.removeAttribute(a.name); });
    if (el.id) { const nid = `${prefix}-${el.id}`; ids.set(el.id, nid); el.id = nid; }
  });
  doc.querySelectorAll("*").forEach((el) => [...el.attributes].forEach((a) => {   // url(#x) and href="#x" follow the new ids
    let v = a.value.replace(/url\(\s*#([^)\s]+)\s*\)/g, (m, k) => ids.has(k) ? `url(#${ids.get(k)})` : m);
    if (/(^|:)href$/.test(a.name) && v.startsWith("#") && ids.has(v.slice(1))) v = "#" + ids.get(v.slice(1));
    if (v !== a.value) el.setAttribute(a.name, v);
  }));
  scopeSvgStyles(doc, svg, prefix, ids);
  doc.querySelectorAll(`[id^="${prefix}-ps-"]`).forEach((el) => {
    // (2026-12-12, review of the lip sync fallback) a part's movements set its CSS transform, which takes the place of a
    // transform the drawing gave the part itself, so the part jumped while it moved: that transform goes one level in,
    // onto a group of the part's insides (a single shape: into a group around it), and the moves add to it
    const own = el.getAttribute("transform");
    if (own) {
      const g = doc.createElementNS("http://www.w3.org/2000/svg", "g");
      if (el.localName === "g") { g.setAttribute("transform", own); while (el.firstChild) g.appendChild(el.firstChild); el.removeAttribute("transform"); el.appendChild(g); }
      else { el.replaceWith(g); g.appendChild(el); ["id", "class", "data-pivot", "style"].forEach((a) => { if (el.hasAttribute(a)) { g.setAttribute(a, el.getAttribute(a)); el.removeAttribute(a); } }); el = g; }
    }
    const part = el.id.slice(prefix.length + 4);
    parts.push(part);
    el.classList.add(`p-${part}`);
    const pv = (el.getAttribute("data-pivot") || "").trim().split(/[\s,]+/).map(Number);
    const origin = pv.length === 2 && pv.every(Number.isFinite) ? `transform-box:view-box;transform-origin:${pv[0]}px ${pv[1]}px`
      : `transform-box:fill-box;transform-origin:${PART_ORIGIN[part] || (/^(arm|leg)/.test(part) ? "50% 0%" : "50% 50%")}`;
    el.setAttribute("style", `${el.getAttribute("style") || ""};${origin}${posHidden(part) ? ";opacity:0" : ""}`);
  });
  svg.removeAttribute("width"); svg.removeAttribute("height");
  svg.setAttribute("preserveAspectRatio", align);
  return { html: new XMLSerializer().serializeToString(svg), parts };
}
// A picture's own Movements (✎ Edit → Movements), by its address: {moves: {talk|blink|nod|wave|walk|idle: {on, speed, amount, part, note}}, custom: [...]}.
const URL_MOVES = {};   // a scene picture's address → its picture's Movements (a card's picture is a copy of a library one)
const URL_MODEL = {};   // … and the 3D model of a picture that is one (the 3D player add-on, 2026-12-03)
const URL_TAGS = {};   // … and its tags (a movement can have its own way for pictures tagged animal, bird…)
