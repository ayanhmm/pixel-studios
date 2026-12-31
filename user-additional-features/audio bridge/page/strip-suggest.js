// ---- Audio bridge: Suggest cuts. Every scene not left alone ends a whole number of beats after it starts (every 1, 2, 4 or 8
// beats), the fewest that make it at least the shortest length. Preview shows the new ends dashed on the strip; Apply
// saves them as one step ↶ takes back; Cancel leaves the scenes as they are.
const ABS_EVERY = [1, 2, 4, 8];
function absSuggest(host, P, cv, apply) {
  const keep = new Set(P.scenes.filter((x) => x.fixed).map((x) => x.id));
  host.innerHTML = `<div class="abs-grid">
      <label>A cut every <select data-abs-every>${ABS_EVERY.map((n) => `<option value="${n}" ${n === 2 ? "selected" : ""}>${n === 1 ? "beat" : `${n} beats`}</option>`).join("")}</select></label>
      <label>Shortest scene <input type="number" min="0.5" max="60" step="0.5" value="1.5" data-abs-short aria-label="The shortest a scene may be, in seconds"> s</label></div>
    <fieldset class="abs-keep"><legend>Leave these scenes alone</legend>${P.scenes.map((x) => `<label class="check"><input type="checkbox" value="${esc(x.id)}" ${keep.has(x.id) ? "checked" : ""} ${x.fixed ? "disabled" : ""}> ${absName(x.name)}</label>`).join("")}</fieldset>
    <div class="row abs-acts"><button type="button" class="small" data-sg="preview">Preview</button><button type="button" class="small" data-sg="apply" hidden>Apply</button><button type="button" class="ghost small" data-sg="cancel" hidden>Cancel</button></div>
    <p class="abs-say muted" aria-live="polite"></p>`;
  const btn = (k) => host.querySelector(`[data-sg="${k}"]`), say = (t) => { host.querySelector(".abs-say").textContent = t; };
  const showing = (on) => { btn("apply").hidden = btn("cancel").hidden = !on; if (!on) { P.preview = null; absDraw(P, cv); } };
  host.onclick = async (e) => {
    const b = e.target.closest("[data-sg]");
    if (!b) return;
    if (b.dataset.sg === "cancel") { showing(false); say(""); return; }
    if (b.dataset.sg === "apply") { if (P.preview) apply(P.preview); return; }
    const body = { every: Number(host.querySelector("[data-abs-every]").value), shortest: Number(host.querySelector("[data-abs-short]").value) || 1.5,
      keep: [...host.querySelectorAll(".abs-keep input:checked")].map((i) => i.value) };
    const o = await sendToStudio("POST", absUrl(P.rid, "suggest"), body).catch(() => null);
    if (!o) return;
    P.preview = P.scenes.map((x, i) => o.lengths[x.id] ?? P.lengths[i]);
    const moved = P.preview.filter((l, i) => Math.abs(l - P.lengths[i]) > 1e-3).length;
    say(moved ? "The dashed lines show where the scenes would end." : "These scenes already end where it would suggest.");
    absDraw(P, cv);
    showing(moved > 0);
  };
}
