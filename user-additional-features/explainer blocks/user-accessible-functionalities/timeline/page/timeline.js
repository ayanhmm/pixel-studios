// ---- Explainer blocks → Timeline (2026-12-13, the owner): 2 to 8 dated points along a line that draws itself; each point
// pops in with its date and label in turn (at its own moment, or one after another), and when there are more than fit
// (4), the line slides along so the newest point stays in view.
const XB_TL_VIEW = 4;
xbRegister({
  id: "timeline", name: "Timeline", icon: "🕰", order: 20,
  sample: { title: "Flight", points: [{ date: "1903", label: "First powered flight" }, { date: "1927", label: "Across the Atlantic" }, { date: "1969", label: "Moon landing" }, { date: "2004", label: "Private spaceflight" }, { date: "2021", label: "Flight on Mars" }] },
  moments: (d) => (d.points || []).map((p, k) => [`point:${k}`, `When ${p.date || `point ${k + 1}`} shows`]),
  draw(b, d) {
    const pts = (Array.isArray(d.points) ? d.points : []).filter((p) => p && (p.date || p.label)).slice(0, 8);
    if (pts.length < 2) return "";
    const th = b.th, n = pts.length, view = Math.min(n, XB_TL_VIEW), gap = 100 / view;   // (cqw between points)
    const spread = xbSpread(n, b.t0 + 0.6, Math.max(b.t0 + 1, b.t1 - 1.2), 2.5);
    const ts = pts.map((p, k) => Math.max(b.t0 + 0.3, xbWhen(b.ctx, p, spread[k])));
    for (let k = 1; k < n; k++) ts[k] = Math.max(ts[k], ts[k - 1] + 0.15);   // (in order along the line)
    ts.forEach((t, k) => b.ev(`point:${k}`, t));
    const x = (k) => gap * (k + 0.5), lineW = x(n - 1) - x(0);
    // the line grows to each point as it comes; the track slides so the newest stays in view
    const grow = b.keys("line", [{ t: b.t0, css: "scale:0 1", ease: "ease-in-out" }, ...ts.map((t, k) => ({ t, css: `scale:${xbNum(k ? (x(k) - x(0)) / lineW : 0.001, 4)} 1`, ease: "ease-in-out" }))]);
    const slide = n > view ? b.keys("track", ts.map((t, k) => ({ t: Math.max(b.t0, t - 0.35), css: `translate:${xbNum(-gap * Math.max(0, Math.min(n - view, k - view + 1)), 3)}cqw 0`, ease: "ease-in-out" }))) : "";
    return `<div style="background:${th.panel};border-radius:3.5cqw;padding:4cqw 0 5cqw;overflow:hidden">
  ${d.title ? `<div style="font-size:5.6cqw;font-weight:700;padding:0 5cqw 3cqw">${xbE(d.title)}</div>` : ""}
  <div style="position:relative;height:34cqw;width:${xbNum(gap * n, 3)}cqw;${slide ? `animation:${slide}` : ""}">
    <div style="position:absolute;left:${xbNum(x(0), 3)}cqw;width:${xbNum(lineW, 3)}cqw;top:14cqw;height:.8cqw;border-radius:1cqw;background:${th.accent};transform-origin:0 50%;animation:${grow}"></div>
    ${pts.map((p, k) => `<div style="position:absolute;left:${xbNum(x(k), 3)}cqw;top:0;width:${xbNum(gap - 2, 3)}cqw;translate:-50% 0;text-align:center">
      <div style="font-size:5.4cqw;font-weight:800;height:11cqw;display:flex;align-items:flex-end;justify-content:center;color:${th.accent};animation:${b.tween(`d${k}`, "opacity:0;translate:0 2cqw", "opacity:1;translate:0 0", ts[k], 0.35)}">${xbE(p.date)}</div>
      <div style="width:4.4cqw;height:4.4cqw;margin:.4cqw auto 0;border-radius:50%;background:${th.accent};box-shadow:0 0 0 1.2cqw ${th.panel === "transparent" ? "rgba(0,0,0,.35)" : th.panel};animation:${b.tween(`p${k}`, "scale:0", "scale:1", ts[k], 0.35, "cubic-bezier(.34,1.56,.64,1)")}"></div>
      <div style="font-size:3.8cqw;line-height:1.25;margin-top:2.6cqw;color:${th.soft};animation:${b.tween(`l${k}`, "opacity:0", "opacity:1", ts[k] + 0.15, 0.35)}">${xbE(p.label)}</div></div>`).join("")}
  </div></div>`;
  },
  form(d) {
    const ps = [...(d.points || [])]; while (ps.length < 8) ps.push({});
    return `<label>Title (optional)</label><input class="xbf-title" maxlength="80" value="${xbE(d.title || "")}">
      ${ps.map((p, k) => `<label>Point ${k + 1}${k > 1 ? " (optional)" : ""}</label><span class="row xbf-pt" style="gap:6px"><input class="xbf-date" maxlength="24" placeholder="Date" value="${xbE(p.date || "")}" style="width:90px"><input class="xbf-label" maxlength="60" placeholder="What happened" value="${xbE(p.label || "")}"></span>`).join("")}`;
  },
  read(root, old = {}) {   // (a point's own moment, set in its JSON, stays with it)
    const was = old.points || [], keep = (k) => (was[k]?.when ? { when: was[k].when, ...(was[k].offset ? { offset: was[k].offset } : {}) } : {});
    return { title: root.querySelector(".xbf-title").value.trim(), points: [...root.querySelectorAll(".xbf-pt")].map((r, k) => ({ date: r.querySelector(".xbf-date").value.trim(), label: r.querySelector(".xbf-label").value.trim(), ...keep(k) })).filter((p) => p.date || p.label) };
  },
});
