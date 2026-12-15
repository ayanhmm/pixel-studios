// ---- Explainer blocks → Chart (2026-12-13, the owner): a bar chart whose bars grow one by one, a line chart that draws
// itself point by point, or one big number that counts up. Each value can come at a moment of the scene (the word that
// says it), else one after another. Drawn in HTML and SVG; ideas from Chart.js and D3 (both MIT), none of their code.
const XB_CHART_KINDS = { bar: "Bars", line: "Line", number: "Big number" };
xbRegister({
  id: "chart", name: "Chart", icon: "📈", order: 30,
  sample: { kind: "bar", title: "Phones sold (millions)", values: [{ label: "2021", value: 120 }, { label: "2022", value: 180 }, { label: "2023", value: 150 }, { label: "2024", value: 240 }] },
  moments: (d) => (d.values || []).map((v, k) => [`value:${k}`, `When ${v.label || `value ${k + 1}`} shows`]),
  aspect: null,
  draw(b, d) {
    const kind = XB_CHART_KINDS[d.kind] ? d.kind : "bar", th = b.th, fmt = (v) => xbFormat(v, d);
    const vals = (Array.isArray(d.values) ? d.values : []).filter((v) => v && Number.isFinite(Number(v.value))).slice(0, kind === "number" ? 1 : 8).map((v) => ({ ...v, value: Number(v.value) }));
    if (!vals.length || (kind !== "number" && vals.length < 2)) return "";
    const spread = xbSpread(vals.length, b.t0 + 0.6, Math.max(b.t0 + 1, b.t1 - 1), 0.8);
    const ts = vals.map((v, k) => Math.max(b.t0 + 0.2, xbWhen(b.ctx, v, spread[k])));
    ts.forEach((t, k) => b.ev(`value:${k}`, t));
    const title = d.title ? `<div style="font-size:5.4cqw;font-weight:700;margin-bottom:3cqw">${xbE(d.title)}</div>` : "";
    const box = (inner) => `<div style="background:${th.panel};border-radius:3.5cqw;padding:5cqw;box-sizing:border-box">${title}${inner}</div>`;
    if (kind === "number") {   // counted up in steps, each step seen only in its own moment (no script runs in a scene)
      const v = vals[0], t = ts[0], dur = xbClamp(Number(d.count_time) || 1.4, 0.3, 6), steps = 24;
      const shown = Array.from({ length: steps + 1 }, (_, k) => {
        const val = k === steps ? v.value : v.value * xbEaseOut(k / steps), a = k ? t + (dur * k) / steps : 0, z = k === steps ? Infinity : t + (dur * (k + 1)) / steps;
        return `<span style="grid-area:1/1;animation:${b.shown(`c${k}`, a, z)}">${xbE(fmt(val))}</span>`;
      }).join("");
      return box(`<div style="display:grid;justify-items:center;font-size:17cqw;font-weight:800;line-height:1.05;color:${th.accent};font-variant-numeric:tabular-nums">${shown}</div>${v.label ? `<div style="text-align:center;font-size:5cqw;color:${th.soft};margin-top:2cqw;animation:${b.tween("lb", "opacity:0", "opacity:1", t + 0.2, 0.4)}">${xbE(v.label)}</div>` : ""}`);
    }
    const max = Math.max(...vals.map((v) => v.value), 0), min = Math.min(...vals.map((v) => v.value), 0), span = max - min || 1;
    if (kind === "bar") {
      return box(`<div style="display:flex;align-items:flex-end;gap:2.4cqw;height:52cqw;border-bottom:.5cqw solid ${th.line}">${vals.map((v, k) => {
        const h = Math.max(0, ((v.value - min) / span) * 100);
        return `<div style="flex:1;height:100%;display:flex;flex-direction:column;justify-content:flex-end;align-items:center">
          <div style="font-size:3.8cqw;font-weight:700;margin-bottom:1cqw;animation:${b.tween(`v${k}`, "opacity:0", "opacity:1", ts[k] + 0.35, 0.3)}">${xbE(fmt(v.value))}</div>
          <div style="width:100%;height:${xbNum(h * 0.82, 2)}%;border-radius:1.4cqw 1.4cqw 0 0;background:${xbColour(v.colour, th.accent)};transform-origin:50% 100%;animation:${b.tween(`b${k}`, "scale:1 0", "scale:1 1", ts[k], 0.6)}"></div></div>`;
      }).join("")}</div><div style="display:flex;gap:2.4cqw;margin-top:1.6cqw">${vals.map((v, k) => `<div style="flex:1;text-align:center;font-size:3.6cqw;color:${th.soft};animation:${b.tween(`l${k}`, "opacity:0", "opacity:1", ts[k], 0.3)}">${xbE(v.label)}</div>`).join("")}</div>`);
    }
    // a line: points in a 100 × 56 box, drawn on to each point at its time
    const W = 100, H = 56, pad = 4, pts = vals.map((v, k) => ({ x: vals.length > 1 ? pad + ((W - 2 * pad) * k) / (vals.length - 1) : W / 2, y: H - pad - ((v.value - min) / span) * (H - 2 * pad) }));
    const draw = xbDrawOn(b.ctx, b.name("ln"), pts, ts);
    return box(`<svg viewBox="0 0 ${W} ${H}" style="display:block;width:100%;overflow:visible">
      <line x1="0" x2="${W}" y1="${H - pad}" y2="${H - pad}" stroke="${th.line}" stroke-width=".4"/>
      <path d="${xbPathD(pts)}" pathLength="1" fill="none" stroke="${th.accent}" stroke-width="1.2" stroke-linecap="round" stroke-linejoin="round" style="stroke-dasharray:1 1;animation:${draw}"/>
      ${pts.map((p, k) => `<g style="transform-box:fill-box;transform-origin:center;animation:${b.tween(`p${k}`, "scale:0", "scale:1", ts[k], 0.3, "cubic-bezier(.34,1.56,.64,1)")}"><circle cx="${xbNum(p.x, 2)}" cy="${xbNum(p.y, 2)}" r="1.6" fill="${th.accent}"/></g>
        <text x="${xbNum(p.x, 2)}" y="${xbNum(p.y - 3.2, 2)}" text-anchor="middle" font-size="3.6" font-weight="700" fill="${th.text}" style="animation:${b.tween(`v${k}`, "opacity:0", "opacity:1", ts[k] + 0.2, 0.3)}">${xbE(fmt(vals[k].value))}</text>`).join("")}
    </svg><div style="display:flex;justify-content:space-between;margin-top:1.4cqw">${vals.map((v, k) => `<div style="width:${xbNum(100 / vals.length, 2)}%;text-align:center;font-size:3.4cqw;color:${th.soft};animation:${b.tween(`l${k}`, "opacity:0", "opacity:1", ts[k], 0.3)}">${xbE(v.label)}</div>`).join("")}</div>`);
  },
  form(d) {
    const vs = [...(d.values || [])]; while (vs.length < 8) vs.push({});
    return `<label>Kind</label><select class="xbf-kind">${Object.entries(XB_CHART_KINDS).map(([k, l]) => `<option value="${k}" ${(d.kind || "bar") === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <label>Title (optional)</label><input class="xbf-title" maxlength="80" value="${xbE(d.title || "")}">
      <label>Before and after</label><span class="row" style="gap:6px"><input class="xbf-pre" maxlength="6" placeholder="₹" value="${xbE(d.prefix || "")}" style="width:60px"><input class="xbf-suf" maxlength="12" placeholder="%" value="${xbE(d.suffix || "")}" style="width:80px"><label style="font-size:12px">decimals <input class="xbf-dec" type="number" min="0" max="3" value="${xbE(d.decimals ?? 0)}" style="width:50px"></label><select class="xbf-grp" style="width:auto"><option value="">1,000,000</option><option value="indian" ${d.grouping === "indian" ? "selected" : ""}>10,00,000</option></select></span>
      ${vs.map((v, k) => `<label>Value ${k + 1}${k ? " (optional)" : ""}</label><span class="row xbf-v" style="gap:6px"><input class="xbf-vl" maxlength="30" placeholder="Label" value="${xbE(v.label || "")}"><input class="xbf-vv" type="number" step="any" placeholder="Value" value="${xbE(v.value ?? "")}" style="width:110px"></span>`).join("")}
      <div class="muted" style="font-size:12px;grid-column:1/-1">A big number uses value 1 only. To bring a value in on a word, set its "when" in the video's JSON (word:5…).</div>`;
  },
  read(root, old = {}) {
    const q = (s) => root.querySelector(s), was = old.values || [];
    const values = [...root.querySelectorAll(".xbf-v")].map((r, k) => ({ label: r.querySelector(".xbf-vl").value.trim(), value: r.querySelector(".xbf-vv").value, ...(was[k]?.when ? { when: was[k].when, ...(was[k].offset ? { offset: was[k].offset } : {}) } : {}), ...(was[k]?.colour ? { colour: was[k].colour } : {}) }))
      .filter((v) => v.value !== "" && Number.isFinite(Number(v.value))).map((v) => ({ ...v, value: Number(v.value) }));
    return { kind: q(".xbf-kind").value, title: q(".xbf-title").value.trim(), ...(q(".xbf-pre").value ? { prefix: q(".xbf-pre").value } : {}), ...(q(".xbf-suf").value ? { suffix: q(".xbf-suf").value } : {}), ...(Number(q(".xbf-dec").value) ? { decimals: Number(q(".xbf-dec").value) } : {}), ...(q(".xbf-grp").value ? { grouping: "indian" } : {}), values };
  },
});
