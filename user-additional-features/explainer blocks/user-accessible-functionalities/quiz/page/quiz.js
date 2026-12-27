// ---- Smart overlays → Quiz (2026-12-13, the owner): a question, its 2 to 4 options popping in one by one, a countdown,
// then the answer shown (the right option turns the accent colour with a tick, the others fade). The answer can be
// pinned to a moment of the scene (a word: "the answer is…"); else it comes after the countdown.
xbRegister({
  id: "quiz", name: "Quiz", icon: "❓", order: 10,
  sample: { question: "Which planet is the largest?", options: ["Earth", "Jupiter", "Mars", "Venus"], answer: 1, think: 3 },
  moments: (d) => [["reveal", "When the answer shows"], ...(d.options || []).map((_, k) => [`option:${k}`, `When option ${k + 1} pops in`])],
  draw(b, d) {
    const opts = (Array.isArray(d.options) ? d.options : []).map(String).filter((x) => x.trim()).slice(0, 4);
    if (!d.question || opts.length < 2) return "";
    const ans = Math.max(0, Math.min(opts.length - 1, Math.round(Number(d.answer) || 0))), think = xbClamp(Number(d.think) || 3, 1, 10);
    const tQ = b.t0 + 0.1, tOpt = opts.map((_, k) => b.t0 + 0.6 + k * 0.3), tCount = tOpt.at(-1) + 0.4;
    const tReveal = Math.max(tCount + 0.2, xbWhen(b.ctx, d.reveal, tCount + think)), ring = tReveal - tCount, th = b.th;
    tOpt.forEach((t, k) => b.ev(`option:${k}`, t)); b.ev("reveal", tReveal);
    const secs = Math.max(1, Math.round(ring));
    const counts = Array.from({ length: secs }, (_, k) => `<span style="position:absolute;inset:0;display:grid;place-items:center;animation:${b.shown(`n${k}`, tCount + k * (ring / secs), tCount + (k + 1) * (ring / secs))}">${secs - k}</span>`).join("");
    const L = "ABCD";
    return `<div style="background:${th.panel};border-radius:3.5cqw;padding:5cqw;box-sizing:border-box">
  <div style="font-size:6.2cqw;font-weight:700;line-height:1.2;margin-bottom:4cqw;animation:${b.tween("q", "opacity:0;translate:0 2cqw", "opacity:1;translate:0 0", tQ, 0.4)}">${xbE(d.question)}</div>
  <div style="display:grid;gap:2.4cqw">${opts.map((o, k) => {
    const right = k === ans;
    return `<div style="position:relative;display:flex;align-items:center;gap:3cqw;padding:2.6cqw 3.4cqw;border-radius:2.4cqw;border:.5cqw solid ${th.line};font-size:5cqw;animation:${b.tween(`o${k}`, "opacity:0;scale:.8", "opacity:1;scale:1", tOpt[k], 0.35, "cubic-bezier(.34,1.56,.64,1)")},${right ? b.tween(`r${k}`, `background:transparent;border-color:${th.line}`, `background:${th.accent};border-color:${th.accent}`, tReveal, 0.25) : b.tween(`w${k}`, "filter:opacity(1)", "filter:opacity(.4)", tReveal, 0.25)}">
      <b style="display:inline-grid;place-items:center;width:7cqw;height:7cqw;border-radius:50%;background:${th.line};font-size:4cqw;flex:none">${L[k]}</b><span style="flex:1">${xbE(o)}</span>${right ? `<span style="font-size:6cqw;animation:${b.tween(`t${k}`, "opacity:0;scale:0", "opacity:1;scale:1", tReveal + 0.1, 0.3, "cubic-bezier(.34,1.56,.64,1)")}">✓</span>` : ""}</div>`;
  }).join("")}</div>
  <div style="position:relative;width:12cqw;height:12cqw;margin:4cqw auto 0;font-size:5cqw;font-weight:700;animation:${b.shown("ring", tCount, tReveal)}">
    <svg viewBox="0 0 40 40" style="position:absolute;inset:0;rotate:-90deg"><circle cx="20" cy="20" r="17" fill="none" stroke="${th.line}" stroke-width="3"/><circle cx="20" cy="20" r="17" fill="none" stroke="${th.accent}" stroke-width="3" pathLength="1" style="stroke-dasharray:1 1;animation:${b.tween("rg", "stroke-dashoffset:0", "stroke-dashoffset:1", tCount, ring, "linear")}"/></svg>${counts}</div>
</div>`;
  },
  form(d) {
    const o = [...(d.options || []), "", "", "", ""].slice(0, 4);
    return `<label>Question</label><input class="xbf-q" maxlength="160" value="${xbE(d.question || "")}" placeholder="Which planet is the largest?">
      ${o.map((x, k) => `<label>Option ${"ABCD"[k]}${k > 1 ? " (optional)" : ""}</label><span class="row" style="gap:10px;flex-wrap:nowrap"><input class="xbf-o" style="flex:1;min-width:0" maxlength="80" value="${xbE(x)}"><label class="check" style="margin:0;white-space:nowrap"><input type="radio" name="xbf-a" value="${k}" ${Number(d.answer || 0) === k ? "checked" : ""}> Right answer</label></span>`).join("")}
      <label>Countdown</label><span class="row" style="gap:6px"><input class="xbf-think" type="number" min="1" max="10" step="1" value="${xbE(d.think ?? 3)}" style="width:70px"><span class="muted" style="font-size:var(--size-small)">seconds before the answer</span></span>`;
  },
  read(root) {
    const q = (s) => root.querySelector(s), opts = [...root.querySelectorAll(".xbf-o")].map((x) => x.value.trim());
    const kept = opts.map((x, k) => [x, k]).filter(([x]) => x), pick = Number(root.querySelector('input[name="xbf-a"]:checked')?.value || 0);
    return { question: q(".xbf-q").value.trim(), options: kept.map(([x]) => x), answer: Math.max(0, kept.findIndex(([, k]) => k === pick)), think: Number(q(".xbf-think").value) || 3 };
  },
});
