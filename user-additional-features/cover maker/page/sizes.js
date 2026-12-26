// ---- Sizes (2026-12-09, owner: "allow specifying dimensions… give some existing dimensions for famous formats"): a list like
// the video sizes' (groups that open and close), and a custom width × height. Everything in a layout is in % of the cover.
const SIZE_GROUPS = [["YouTube", [["yt-thumb", "YouTube thumbnail", 1280, 720], ["yt-shorts", "YouTube Shorts / Reels cover", 1080, 1920]]],
  ["Instagram", [["ig-post", "Instagram post", 1080, 1080], ["ig-portrait", "Instagram portrait", 1080, 1350]]],
  ["Facebook / X", [["fb-link", "Facebook / X link", 1200, 630]]], ["Pinterest", [["pin", "Pinterest pin", 1000, 1500]]]];
const CM_SIZES = SIZE_GROUPS.flatMap(([, l]) => l), DEF_SIZE = { w: 1280, h: 720, preset: "yt-thumb" };
const presetOf = (w, h) => CM_SIZES.find(([, , a, b]) => a === w && b === h)?.[0] || "custom";
const okSize = (z) => { const w = Math.round(Number(z?.w)), h = Math.round(Number(z?.h)); return w >= 200 && w <= 4096 && h >= 200 && h <= 4096 ? { w, h, preset: CM_SIZES.some(([id, , a, b]) => id === z.preset && a === w && b === h) ? z.preset : presetOf(w, h) } : { ...DEF_SIZE }; };
const sizeName = (z) => CM_SIZES.find(([id]) => id === z?.preset)?.[1] || "Custom size";
const sizeOf = (t) => okSize(t?.size || DEF_SIZE);
const sizePick = (z) => `<div class="size-pick cvm-sizepick"><button type="button" class="ghost size-btn cvm-size-btn" aria-haspopup="true" aria-expanded="false" data-tip="The cover's size"><span class="size-cur">${esc(sizeName(z))}</span><span class="size-tag">${z.w}×${z.h}</span><span class="size-caret">▾</span></button>
  <div class="size-menu cvm-size-menu" hidden>${SIZE_GROUPS.map(([g, l]) => `<details class="size-grp" ${l.some(([id]) => id === z.preset) ? "open" : ""}><summary>${esc(g)}<span class="size-n">${l.length}</span></summary>${l.map(([id, n, w, h]) => `<div class="size-item ${id === z.preset ? "on" : ""}"><button type="button" data-pick="${id}" data-cvsize="${id}">${esc(n)}<span class="size-tag">${w}×${h}</span></button></div>`).join("")}</details>`).join("")}
    <div class="size-new"><b style="font-size:var(--size-note)">Custom size</b><div class="size-form"><span class="row" style="gap:6px;align-items:center"><input type="number" class="cvm-szw" min="200" max="4096" step="1" value="${z.w}" aria-label="Width (pixels)"> × <input type="number" class="cvm-szh" min="200" max="4096" step="1" value="${z.h}" aria-label="Height (pixels)"></span><button type="button" class="small cvm-szgo">Use this size</button></div></div></div></div>`;

// Draws the cover on cv (its size is the cover's): layout (a cover template's), bg (an image or canvas), chars ([img|null]),
// title text. Answers where each part is, in the canvas's pixels: {bg, chars: [box|null], title} (for dragging them).
function draw(cv, layout, bg, chars, title) {
  const W = cv.width, H = cv.height, U = Math.min(W, H), g = cv.getContext("2d"), boxes = { chars: [] };   // (characters and the title are sized by the shorter side: a tall cover keeps them in proportion)
  g.clearRect(0, 0, W, H);
  g.fillStyle = "#1b1f2a"; g.fillRect(0, 0, W, H);
  const bb = layout.bgbox || { x: 0, y: 0, w: 100, h: 100 }, bx = bb.x / 100 * W, by = bb.y / 100 * H, bw = bb.w / 100 * W, bh = bb.h / 100 * H;
  boxes.bg = { x: bx, y: by, w: bw, h: bh };
  if (bg) {
    g.save(); g.beginPath(); g.rect(bx, by, bw, bh); g.clip();
    if (layout.fit === "whole" && bg.width / bg.height < bw / bh - 0.01) {   // (2026-12-09) the whole of a narrower still (a vertical scene), its sides filled by itself, blurred and darker
      const blur = Math.round(28 * Math.max(W, H) / 1280);
      g.save(); g.filter = `blur(${blur}px) brightness(0.55)`; cover(g, bg, bx - blur * 1.5, by - blur * 1.5, bw + blur * 3, bh + blur * 3); g.restore();
      const h = bh, w = bg.width * h / bg.height; g.shadowColor = "rgba(0,0,0,.5)"; g.shadowBlur = 30; g.drawImage(bg, bx + (bw - w) / 2, by, w, h);
    } else cover(g, bg, bx, by, bw, bh);
    g.restore();
  }
  if (layout.dim) { g.fillStyle = `rgba(0,0,0,${layout.dim / 100})`; g.fillRect(0, 0, W, H); }
  (layout.chars || []).forEach((slot, i) => {
    const img = chars[i];
    if (!img) return boxes.chars.push(null);
    const h = slot.h / 100 * U, w = img.width * h / img.height, x = slot.x / 100 * W - w / 2, y = slot.y / 100 * H - h;
    boxes.chars.push({ x, y, w, h });
    g.save();
    if (slot.rot || slot.flip) {   // (2026-12-09) turned about its middle (clockwise degrees), then mirrored
      g.translate(x + w / 2, y + h / 2);
      if (slot.rot) g.rotate(slot.rot * Math.PI / 180);
      if (slot.flip) g.scale(-1, 1);
      g.translate(-(x + w / 2), -(y + h / 2));
    }
    g.shadowColor = "rgba(0,0,0,.45)"; g.shadowBlur = 24;
    g.drawImage(img, x, y, w, h);
    g.restore();
  });
  const t = layout.title, size = t.size / 100 * U, text = t.caps ? String(title).toUpperCase() : String(title);
  g.font = `900 ${size}px "Arial Black", "Helvetica Neue", Arial, sans-serif`;
  g.textBaseline = "middle";
  const maxW = t.w / 100 * W, ls = lines(g, text, maxW), lh = size * 1.08, top = t.y / 100 * H - (ls.length * lh) / 2 + lh / 2;
  const align = t.align || "center", ax = align === "left" ? t.x / 100 * W - maxW / 2 : align === "right" ? t.x / 100 * W + maxW / 2 : t.x / 100 * W;
  boxes.title = { x: t.x / 100 * W - maxW / 2, y: top - lh / 2, w: maxW, h: Math.max(1, ls.length) * lh };
  g.textAlign = align;
  if (t.band) { g.fillStyle = t.band; const pad = size * 0.35; g.fillRect(t.w >= 100 ? 0 : t.x / 100 * W - maxW / 2 - pad, top - lh / 2 - pad / 2, t.w >= 100 ? W : maxW + pad * 2, ls.length * lh + pad); }
  ls.forEach((l, k) => {
    const y = top + k * lh;
    if (t.outline) { g.lineJoin = "round"; g.lineWidth = Math.max(2, size * 0.14); g.strokeStyle = t.outline; g.strokeText(l, ax, y); }
    g.fillStyle = t.color; g.fillText(l, ax, y);
  });
  return boxes;
}

