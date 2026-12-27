// ---- Explainer blocks → Comic panels (2026-12-13, the owner): 2 to 4 panels (pictures of the video's or its project's
// cards), each with a speech bubble and a caption, appearing in turn; the camera can move in to each panel as it comes
// and back out at the end. The box is cut to its edge, so a panel zoomed in fills it.
// The panels' places in a 100 × 100 box, by how many there are: [x, y, w, h].
const XB_COMIC_LAYOUT = {
  2: [[0, 0, 49, 100], [51, 0, 49, 100]],
  3: [[0, 0, 100, 49], [0, 51, 49, 49], [51, 51, 49, 49]],
  4: [[0, 0, 49, 49], [51, 0, 49, 49], [0, 51, 49, 49], [51, 51, 49, 49]],
};
xbRegister({
  id: "comic-panels", name: "Comic panels", icon: "💬", order: 40,
  aspect: (d) => ((d.panels || []).length === 2 ? 1.5 : 1),
  sample: { camera: true, panels: [{ bubble: "Where does the rain go?", caption: "Monday" }, { bubble: "Into the river!", caption: "Then" }, { bubble: "And then the sea.", caption: "At last" }] },
  moments: (d) => (d.panels || []).map((_, k) => [`panel:${k}`, `When panel ${k + 1} shows`]),
  draw(b, d) {
    const ps = (Array.isArray(d.panels) ? d.panels : []).slice(0, 4);
    if (ps.length < 2) return "";
    const th = b.th, L = XB_COMIC_LAYOUT[ps.length], camera = d.camera !== false;
    const spread = xbSpread(ps.length, b.t0 + 0.2, Math.max(b.t0 + 1, b.t1 - 2), 3);
    const ts = ps.map((p, k) => Math.max(b.t0, xbWhen(b.ctx, p, spread[k])));
    for (let k = 1; k < ts.length; k++) ts[k] = Math.max(ts[k], ts[k - 1] + 0.4);
    ts.forEach((t, k) => b.ev(`panel:${k}`, t));
    // the camera: in to each panel as it comes (scaled about the top left: the panel's middle to the box's middle)
    const view = ([x, y, w, h]) => { const s = Math.min(100 / w, 100 / h) * 0.96, cx = x + w / 2, cy = y + h / 2; return `translate:${xbNum(50 - s * cx, 3)}% ${xbNum(50 - s * cy, 3)}%;scale:${xbNum(s, 4)}`; };
    const whole = "translate:0% 0%;scale:1", back = Math.min(b.t1 - 0.8, ts.at(-1) + 2.2);
    const cam = camera ? (() => {   // it holds where it is until a panel comes, then moves there
      const ks = [{ t: b.t0, css: whole, ease: "ease-in-out" }];
      let was = whole;
      ts.forEach((t, k) => { const v = view(L[k]); ks.push({ t, css: was, ease: "ease-in-out" }, { t: Math.max(t + 0.2, Math.min(t + 0.7, (ts[k + 1] ?? Infinity) - 0.05)), css: v, ease: "ease-in-out" }); was = v; });
      if (back > ts.at(-1) + 1.2) ks.push({ t: back - 0.7, css: was, ease: "ease-in-out" }, { t: back, css: whole });
      return b.keys("cam", ks);
    })() : "";
    return `<div style="position:absolute;inset:0;overflow:hidden;border-radius:2.5cqw;background:${th.panel === "transparent" ? "transparent" : "#111"}">
  <div style="position:absolute;inset:0;transform-origin:0 0;${cam ? `animation:${cam}` : ""}">${ps.map((p, k) => {
    const [x, y, w, h] = L[k], right = p.bubble_at === "right";
    return `<div style="position:absolute;left:${x}%;top:${y}%;width:${w}%;height:${h}%;overflow:hidden;border-radius:1.6cqw;border:.7cqw solid #fff;box-sizing:border-box;background:${th.accent};animation:${b.tween(`p${k}`, "opacity:0;scale:.85", "opacity:1;scale:1", ts[k], 0.4, "cubic-bezier(.34,1.56,.64,1)")}">
      ${p.url ? `<img src="${xbE(p.url)}" alt="" style="width:100%;height:100%;object-fit:cover;display:block">` : `<div style="width:100%;height:100%;background:repeating-linear-gradient(45deg,rgba(0,0,0,.08) 0 2cqw,transparent 2cqw 4cqw)"></div>`}
      ${p.bubble ? `<div style="position:absolute;top:5%;${right ? "right" : "left"}:5%;max-width:72%;background:#fff;color:#111;font-size:4.2cqw;font-weight:700;line-height:1.2;padding:2cqw 3cqw;border-radius:3cqw;box-shadow:0 .6cqw 0 rgba(0,0,0,.25);transform-origin:${right ? "100%" : "0"} 100%;animation:${b.tween(`bb${k}`, "opacity:0;scale:0", "opacity:1;scale:1", ts[k] + 0.35, 0.35, "cubic-bezier(.34,1.56,.64,1)")}">${xbE(p.bubble)}<span style="position:absolute;bottom:-1.6cqw;${right ? "right" : "left"}:4cqw;border:1.6cqw solid transparent;border-top-color:#fff;border-bottom:0"></span></div>` : ""}
      ${p.caption ? `<div style="position:absolute;left:0;right:0;bottom:0;background:#ffe14d;color:#111;font-size:3.4cqw;font-weight:800;text-transform:uppercase;letter-spacing:.04em;padding:1cqw 2.4cqw">${xbE(p.caption)}</div>` : ""}</div>`;
  }).join("")}</div></div>`;
  },
  // the panels' pictures: the video's or its project's cards, as the scene's things are picked
  form(d, r) {
    const ps = [...(d.panels || [])]; while (ps.length < 4) ps.push({});
    const cards = typeof cardsOf === "function" && r ? [...(reelProject(r)?.images || []), ...(r.images || [])] : [];
    return `${ps.map((p, k) => `<label>Panel ${k + 1}${k > 1 ? " (optional)" : ""}</label><span class="row xbf-pn" style="gap:6px;flex-wrap:wrap"><select class="xbf-pic" style="width:auto"><option value="">No picture</option>${cards.map((x) => `<option value="${xbE(x.id)}" ${x.id === p.picture ? "selected" : ""}>${xbE(x.name)}</option>`).join("")}</select><input class="xbf-bub" maxlength="90" placeholder="Speech bubble" value="${xbE(p.bubble || "")}"><input class="xbf-cap" maxlength="40" placeholder="Caption" value="${xbE(p.caption || "")}" style="width:110px"><label class="check" style="margin:0"><input type="checkbox" role="switch" class="xbf-right" ${p.bubble_at === "right" ? "checked" : ""}> bubble right</label></span>`).join("")}
      <label>Camera</label><label class="check" style="margin:0"><input type="checkbox" role="switch" class="xbf-cam" ${d.camera !== false ? "checked" : ""}> moves in to each panel as it comes</label>`;
  },
  read(root, old = {}) {
    const was = old.panels || [];
    const panels = [...root.querySelectorAll(".xbf-pn")].map((r, k) => ({ ...(r.querySelector(".xbf-pic").value ? { picture: r.querySelector(".xbf-pic").value } : {}), bubble: r.querySelector(".xbf-bub").value.trim(), caption: r.querySelector(".xbf-cap").value.trim(), ...(r.querySelector(".xbf-right").checked ? { bubble_at: "right" } : {}), ...(was[k]?.when ? { when: was[k].when, ...(was[k].offset ? { offset: was[k].offset } : {}) } : {}) }))
      .filter((p) => p.picture || p.bubble || p.caption);
    return { panels, camera: root.querySelector(".xbf-cam").checked };
  },
  // its pictures as addresses, for drawing (the scene's settings: never saved)
  resolve(d, r) { return { ...d, panels: (d.panels || []).map((p) => ({ ...p, url: p.picture && typeof picOf === "function" ? picOf(r, p.picture)?.url || "" : "" })) }; },
});
