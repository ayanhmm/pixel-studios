// ---- Smart overlays → Quiz (2026-12-13, the owner): a question, its 2 to 4 options popping in one by one, a countdown,
// then the answer shown (the right option turns the accent colour with a tick, the others fade). The answer can be
// pinned to a moment of the scene (a word: "the answer is…"); else it comes after the countdown.
xbRegister({
  id: "quiz", name: "Quiz", icon: "❓", order: 10,
  sample: { question: "Which planet is the largest?", options: ["Earth", "Jupiter", "Mars", "Venus"], answer: 1, think: 3 },
  moments: (d) => [["reveal", "When the answer shows"], ...(d.options || []).map((_, k) => [`option:${k}`, `When option ${k + 1} pops in`])],
  colours: (d, th, got) => [["question", "Question", th.text], ["options", "Options' words", th.text], ["option_back", "Behind the options", "transparent"], ["edges", "Options' edges", th.line], ["letters", "Circles", th.line], ["letter_text", "A B C D", got("options", th.text)],
    ["right", "Right answer", th.accent], ["right_text", "Right answer's words", got("options", th.text)], ["countdown", "Countdown ring", th.accent], ["track", "Behind the ring", th.line], ["count", "Countdown number", th.text]],
  sizes: () => [["question", "Question", 50, 200], ["options", "Options' words", 50, 200], ["option_height", "Height of the options", 0, 300], ["gap", "Space between them", 0, 400], ["edges", "Edges", 0, 400], ["letters", "Circles", 50, 200], ["countdown", "Countdown", 40, 250]],
  draw(b, d) {
    const opts = (Array.isArray(d.options) ? d.options : []).map(String).filter((x) => x.trim()).slice(0, 4);
    if (!d.question || opts.length < 2) return "";
    const ans = Math.max(0, Math.min(opts.length - 1, Math.round(Number(d.answer) || 0))), think = xbClamp(Number(d.think) || 3, 1, 10);
    const tQ = b.t0 + 0.1, tOpt = opts.map((_, k) => b.t0 + 0.6 + k * 0.3), tCount = tOpt.at(-1) + 0.4;
    const tReveal = Math.max(tCount + 0.2, xbWhen(b.ctx, d.reveal, tCount + think)), ring = tReveal - tCount, th = b.th;
    tOpt.forEach((t, k) => b.ev(`option:${k}`, t)); b.ev("reveal", tReveal);
    const secs = Math.max(1, Math.round(ring));
    const counts = Array.from({ length: secs }, (_, k) => `<span style="position:absolute;inset:0;display:grid;place-items:center;animation:${b.shown(`n${k}`, tCount + k * (ring / secs), tCount + (k + 1) * (ring / secs))}">${secs - k}</span>`).join("");
    const L = "ABCD", back = b.col("option_back"), turns = b.col("options") !== b.col("right_text");   // (its words change colour only when asked to)
    return `<div style="background:${th.panel};border-radius:${b.cq(3.5, "corners")};padding:${b.cq(5, "padding")};box-sizing:border-box">
  <div style="font-size:${b.cq(6.2, "question")};font-weight:700;line-height:1.2;margin-bottom:4cqw${b.colIf("question")};animation:${b.tween("q", "opacity:0;translate:0 2cqw", "opacity:1;translate:0 0", tQ, 0.4)}">${xbE(d.question)}</div>
  <div style="display:grid;gap:${b.cq(2.4, "gap")}">${opts.map((o, k) => {
    const right = k === ans;
    return `<div style="position:relative;display:flex;align-items:center;gap:3cqw;padding:${b.cq(2.6, "option_height")} 3.4cqw;border-radius:${b.cq(2.4, "corners")};border:${b.sz("edges") === 1 ? ".5cqw" : b.cq(0.5, "edges")} solid ${b.col("edges")};${back === "transparent" ? "" : `background:${back};`}font-size:${b.cq(5, "options")}${b.colIf("options")};animation:${b.tween(`o${k}`, "opacity:0;scale:.8", "opacity:1;scale:1", tOpt[k], 0.35, "cubic-bezier(.34,1.56,.64,1)")},${right ? b.tween(`r${k}`, `background:${back};border-color:${b.col("edges")}${turns ? `;color:${b.col("options")}` : ""}`, `background:${b.col("right")};border-color:${b.col("right")}${turns ? `;color:${b.col("right_text")}` : ""}`, tReveal, 0.25) : b.tween(`w${k}`, "filter:opacity(1)", "filter:opacity(.4)", tReveal, 0.25)}">
      <b style="display:inline-grid;place-items:center;width:${b.cq(7, "letters")};height:${b.cq(7, "letters")};border-radius:50%;background:${b.col("letters")};font-size:${b.cq(4, "letters")}${b.colIf("letter_text")};flex:none">${L[k]}</b><span style="flex:1">${xbE(o)}</span>${right ? `<span style="font-size:6cqw;animation:${b.tween(`t${k}`, "opacity:0;scale:0", "opacity:1;scale:1", tReveal + 0.1, 0.3, "cubic-bezier(.34,1.56,.64,1)")}">✓</span>` : ""}</div>`;
  }).join("")}</div>
  <div style="position:relative;width:${b.cq(12, "countdown")};height:${b.cq(12, "countdown")};margin:4cqw auto 0;font-size:${b.cq(5, "countdown")};font-weight:700${b.colIf("count")};animation:${b.shown("ring", tCount, tReveal)}">
    <svg viewBox="0 0 40 40" style="position:absolute;inset:0;rotate:-90deg"><circle cx="20" cy="20" r="17" fill="none" stroke="${b.col("track")}" stroke-width="3"/><circle cx="20" cy="20" r="17" fill="none" stroke="${b.col("countdown")}" stroke-width="3" pathLength="1" style="stroke-dasharray:1 1;animation:${b.tween("rg", "stroke-dashoffset:0", "stroke-dashoffset:1", tCount, ring, "linear")}"/></svg>${counts}</div>
</div>`;
  },
  form(d) {
    const o = [...(d.options || []), "", "", "", ""].slice(0, 4);
    return `<label>Question</label><input class="xbf-q" maxlength="160" value="${xbE(d.question || "")}" placeholder="Which planet is the largest?">
      ${o.map((x, k) => `<label>Option ${"ABCD"[k]}${k > 1 ? " (optional)" : ""}</label><span class="row" style="gap:10px;flex-wrap:nowrap"><input class="xbf-o" style="flex:1;min-width:0" maxlength="80" value="${xbE(x)}"><label class="check" style="margin:0;white-space:nowrap"><input type="radio" name="xbf-a" value="${k}" ${Number(d.answer || 0) === k ? "checked" : ""}> Right answer</label></span>`).join("")}
      <label>Countdown</label><span class="row" style="gap:6px"><input class="xbf-think" type="number" min="1" max="10" step="1" value="${xbE(d.think ?? 3)}" style="width:70px"><span class="muted" style="font-size:var(--size-small)">seconds before the answer</span></span>`;
  },
  read(root, old = {}) {   // (the answer's own moment, set in its JSON, stays)
    const q = (s) => root.querySelector(s), opts = [...root.querySelectorAll(".xbf-o")].map((x) => x.value.trim());
    const kept = opts.map((x, k) => [x, k]).filter(([x]) => x), pick = Number(root.querySelector('input[name="xbf-a"]:checked')?.value || 0);
    return { question: q(".xbf-q").value.trim(), options: kept.map(([x]) => x), answer: Math.max(0, kept.findIndex(([, k]) => k === pick)), think: Number(q(".xbf-think").value) || 3, ...(old.reveal ? { reveal: old.reveal } : {}) };
  },
});
