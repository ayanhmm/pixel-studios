// Auto-pilot → Workflows → Diagram, the right panel (2026-12-19): the picked node's settings (a step's instruction,
// tool groups, models, guides, inputs from any earlier step, output fields, pause; a condition's check; Start's run
// inputs), the picked link's (yes or no, send-back and how many times), several picked nodes, or, with nothing
// picked, the workflow's alerts. Typing saves half a second after the last key; the panel isn't drawn again meanwhile.
  const wfOpts = (pairs, on) => pairs.map(([v, l]) => `<option value="${esc(v)}" ${String(v) === String(on ?? "") ? "selected" : ""}>${esc(l)}</option>`).join("");
  const wfName = (id) => { const n = wfNode(id); return n ? (n.name || n.id) : id ? `${id} (gone)` : "…"; };
  // the nodes a node can read from: Start and every node a run passes before it (along forward links)
  function wfEarlier(id) {
    const w = WF.cur;
    return (w.nodes || []).filter((n) => n.id !== id && n.kind !== "condition" && wfReaches(w, n.id, id));
  }
  // a node's fields: Start's are the run's inputs, a step's its output
  const wfFieldsOf = (n) => !n ? [] : n.kind === "start" ? (WF.cur.inputs || []) : (n.output || []);

  function wfPanelDraw() {
    const p = $("#wf-panel"); if (!p || !WF.cur) return;
    const w = WF.cur, ro = wfRO(), dis = ro ? "disabled" : "";
    if (WF.link >= 0 && w.links?.[WF.link]) return wfLinkPanel(p, w.links[WF.link], dis);
    const picked = [...WF.sel].map(wfNode).filter(Boolean);
    if (picked.length > 1) {
      p.innerHTML = `<h3>${picked.length} nodes picked</h3><div class="muted" style="font-size:12px">${picked.map((n) => esc(n.name || n.id)).join(", ")}</div>
        <div class="row" style="gap:6px;margin-top:10px;flex-wrap:wrap"><button type="button" class="ghost small" id="wfp-copy">⧉ Copy (⌘C)</button>
        ${ro ? "" : `<button type="button" class="ghost small" id="wfp-dup">Duplicate (⌘D)</button><button type="button" class="ghost small danger" id="wfp-del">Delete</button>`}</div>`;
      $("#wfp-copy").onclick = () => wfCopySel();
      $("#wfp-dup") && ($("#wfp-dup").onclick = () => { const c = wfCopySel(); if (c) wfPaste(c); });
      $("#wfp-del") && ($("#wfp-del").onclick = () => wfDeleteSel());
      return;
    }
    if (!picked.length) return wfOverview(p);
    const n = picked[0], al = wfAlertsOf(n.id);
    const head = `<div class="row between"><h3>${esc(wfKind(n))}</h3>${ro || n.kind === "start" ? "" : `<span class="row" style="gap:4px"><button type="button" class="ghost small icon-only" id="wfp-dup" aria-label="Duplicate" data-tip="Duplicate (⌘D)">⧉</button><button type="button" class="ghost small icon-only" id="wfp-del" aria-label="Delete this node" data-tip="Delete (Delete key)">🗑</button></span>`}</div>
      ${al.map((a) => `<div class="wf-alert ${esc(a.level)}">${a.level === "must" ? "⚠ " : ""}${esc(a.text)}</div>`).join("")}
      <label>Name</label><input data-f="name" maxlength="60" value="${esc(n.name || "")}" ${dis}>`;
    p.innerHTML = head + (n.kind === "start" ? wfStartBody(dis) : n.kind === "condition" ? wfCondBody(n, dis) : wfStepBody(n, dis));
    wfPanelWire(p, n);
  }

  function wfOverview(p) {
    const w = WF.cur, al = WF.alerts;
    p.innerHTML = `<h3>${esc(w.name)}</h3>${w.description ? `<div class="muted" style="font-size:12px">${esc(w.description)}</div>` : ""}
      <div class="side-title" style="margin-top:12px">Alerts ${help("What this workflow's checks found. Red (must fix): a run can't start until it's fixed, such as a step with no instruction, an input from a field no earlier step gives, or a condition without its yes way. Amber (worth a look): it runs, but maybe not as meant, such as a step nothing leads to.")}</div>
      ${al.length ? al.map((a, i) => `<button type="button" class="wf-alert ${esc(a.level)}" data-al="${i}">${a.level === "must" ? "⚠ " : ""}${a.node ? `<b>${esc(wfName(a.node))}:</b> ` : ""}${esc(a.text)}</button>`).join("") : `<div class="muted">✓ No alerts: it's ready to run.</div>`}
      <div class="muted wf-hint" style="margin-top:12px">Click a node or a link to set it up.</div>`;
    $$("[data-al]", p).forEach((b) => b.onclick = () => { const a = al[+b.dataset.al]; if (a?.node && wfNode(a.node)) { WF.sel = new Set([a.node]); WF.link = -1; wfDiagramDraw(); wfPanelDraw(); } });
  }

  function wfLinkPanel(p, l, dis) {
    const a = wfNode(l.from), cond = a?.kind === "condition";
    p.innerHTML = `<div class="row between"><h3>Link</h3>${dis ? "" : `<button type="button" class="ghost small icon-only" id="wfp-del" aria-label="Delete this link" data-tip="Delete (Delete key)">🗑</button>`}</div>
      <div class="muted">${esc(wfName(l.from))} → ${esc(wfName(l.to))}</div>
      ${cond ? `<label>Taken when the condition is</label><select data-l="when" ${dis}>${wfOpts([["yes", "Yes"], ["no", "No"]], l.when || "yes")}</select>` : ""}
      <label class="check" style="margin-top:10px"><input type="checkbox" data-l="back" ${l.back ? "checked" : ""} ${dis || (cond || l.back ? "" : "disabled")}> Send back ${help("A send-back link goes to an earlier step to do its work again (such as Review sending a draft back to Write). It's taken at most the times you set; after that the run stops and says so, so it can't loop for ever. Only a condition can send back, so the run knows when to: put a condition (such as “approved is no”) before it.")}</label>
      ${!cond && !l.back ? `<div class="muted small">Only a condition can send back: put one before this link.</div>` : ""}
      ${l.back ? `<label>At most this many times</label><input type="number" min="1" max="5" data-l="max" value="${esc(l.max || 2)}" style="width:80px" ${dis}>` : ""}`;
    $("#wfp-del") && ($("#wfp-del").onclick = () => wfDeleteSel());
    $$("[data-l]", p).forEach((el) => el.onchange = () => wfChange(() => {
      const k = el.dataset.l;
      if (k === "back") { if (el.checked) { l.back = true; l.max = l.max || 2; } else { delete l.back; delete l.max; } }
      else if (k === "max") l.max = Math.max(1, Math.min(5, Math.round(+el.value || 2)));
      else l[k] = el.value;
    }));
  }

  // ---------------------------------------------------------------- the three kinds
  // a list of fields ({name, type, required, description}): Start's run inputs and a step's output
  function wfFieldRows(list, key, dis, what) {
    return `<div class="wf-fields">${list.map((f, i) => `<div class="wf-frow" data-fl="${key}" data-i="${i}">
        <input data-c="name" value="${esc(f.name)}" placeholder="name" aria-label="${what} ${i + 1} name" pattern="[a-z][a-z0-9_]*" ${dis}>
        <select data-c="type" aria-label="Type" ${dis}>${wfOpts(WF_TYPES.map(([v, l]) => [v, l.replace(/ \(.*/, "")]), f.type)}</select>
        <label class="check" data-tip="Must be given"><input type="checkbox" data-c="required" ${f.required !== false ? "checked" : ""} ${dis}> needed</label>
        ${dis ? "" : `<button type="button" class="ghost small icon-only" data-c="x" aria-label="Remove ${esc(f.name || "field")}">✕</button>`}
        <input data-c="description" class="wf-fdesc" value="${esc(f.description || "")}" placeholder="what it holds (the model reads this)" aria-label="Description" ${dis}></div>`).join("")}
      ${dis ? "" : `<button type="button" class="ghost small" data-add="${key}">＋ ${what}</button>`}</div>`;
  }
  function wfStartBody(dis) {
    return `<div class="side-title" style="margin-top:12px">Run inputs ${help("What you're asked for when you press Run (such as the video's topic). Any step can read them: pick Start in its inputs.")}</div>
      ${wfFieldRows(WF.cur.inputs || [], "inputs", dis, "Input")}`;
  }
  function wfCondBody(n, dis) {
    const from = wfEarlier(n.id), src = wfNode(n.from), fields = wfFieldsOf(src);
    const ways = (WF.cur.links || []).filter((l) => l.from === n.id);
    const way = (k) => { const l = ways.find((x) => (x.when || "yes") === k); return l ? esc(wfName(l.to)) : `<span class="wf-al-should">not linked yet</span>`; };
    return `<div class="side-title" style="margin-top:12px">Check ${help("Reads one field of an earlier step's output (or a run input from Start) and goes the yes way or the no way. Link the yes way first: drag the ● to a node, then again for the no way.")}</div>
      <label>Read from</label><select data-f="from" ${dis}><option value="">Pick a step…</option>${wfOpts(from.map((x) => [x.id, x.name || x.id]), n.from)}</select>
      <label>Field</label><select data-f="field" ${dis}><option value="">Pick a field…</option>${wfOpts(fields.map((f) => [f.name, f.name]), n.field)}</select>
      <div class="row" style="gap:6px"><select data-f="op" aria-label="Comparison" ${dis}>${wfOpts(Object.entries(OP_TEXT), n.op || "is")}</select>
        ${/empty/.test(n.op) ? "" : `<input data-f="value" value="${esc(n.value || "")}" placeholder="true, 3, done…" aria-label="Value" class="grow" ${dis}>`}</div>
      <div class="ap-kv" style="margin-top:10px"><span>Yes →</span><span>${way("yes")}</span></div><div class="ap-kv"><span>No →</span><span>${way("no")}</span></div>`;
  }
  function wfStepBody(n, dis) {
    const st = AP.st || {}, groups = st.groups || [], models = st.models || [], guides = S.guides || [];
    const earlier = wfEarlier(n.id);
    // an optional input may also come from a later step (notes sent back to this step, such as a Review's)
    const later = (WF.cur.nodes || []).filter((x) => x.id !== n.id && x.kind === "step" && !earlier.some((e) => e.id === x.id));
    const fromOpts = (inp) => [...earlier.map((x) => [x.id, x.name || x.id]), ...(inp.optional || later.some((x) => x.id === inp.from) ? later.map((x) => [x.id, `${x.name || x.id} (later: sent back)`]) : [])];
    const fieldSel = (inp) => { const src = wfNode(inp.from); return `<select data-c="field" aria-label="Field" ${dis}>${wfOpts([["*", "All of it"], ...wfFieldsOf(src).map((f) => [f.name, f.name])], inp.field || "*")}</select>`; };
    return `<label>Instruction ${help("What this step does, in your words. The step's chat gets it with its inputs and the output it must hand over.")}</label>
      <textarea data-f="instruction" rows="5" maxlength="8000" placeholder="Plan the video: a title, the outline and the project it goes in." ${dis}>${esc(n.instruction || "")}</textarea>
      <div class="side-title" style="margin-top:12px">Inputs ${help("What this step reads: any field of any step that runs before it, its whole output (All of it), or a run input from Start. Optional: the step starts without it, and it may come from a later step that sends work back (for example a Review step's notes).")}</div>
      <div class="wf-fields">${(n.inputs || []).map((inp, i) => `<div class="wf-frow" data-fl="inputs" data-i="${i}">
          <select data-c="from" aria-label="From" ${dis}>${wfOpts([...(wfNode(inp.from) ? [] : [[inp.from, `${inp.from} (gone)`]]), ...fromOpts(inp)], inp.from)}</select>${fieldSel(inp)}
          <label class="check"><input type="checkbox" data-c="optional" ${inp.optional ? "checked" : ""} ${dis}> optional</label>
          ${dis ? "" : `<button type="button" class="ghost small icon-only" data-c="x" aria-label="Remove this input">✕</button>`}</div>`).join("")}
        ${dis ? "" : earlier.length ? `<button type="button" class="ghost small" data-add="step-inputs">＋ Input</button>` : `<div class="muted" style="font-size:12px">Link a step before this one to read its output.</div>`}</div>
      <div class="side-title" style="margin-top:12px">Output ${help("The fields this step must hand over. Its chat ends with them, they're checked (type, and needed ones there) and a step that can't give them is nudged once, then the run stops at that gate. Steps after it read them.")}</div>
      ${wfFieldRows(n.output || [], "output", dis, "Field")}
      <div class="side-title" style="margin-top:12px">Tool groups ${help("What this step's chat may do; it can't use any other tool. Groups you set to Never or Ask me under Permissions stay that way.")}</div>
      <div class="wf-checks">${groups.map((g) => g.installed === false
        ? `<button type="button" class="ghost small wf-notyet" data-need="${esc(g.id)}" data-tip="${esc((g.needs ? "Needs " + g.needs + ". " : "") + ADDON_ASK)}">${esc(g.name)} · not installed</button>`
        : `<label class="check"><input type="checkbox" data-arr="groups" value="${esc(g.id)}" ${(n.groups || []).includes(g.id) ? "checked" : ""} ${dis}> ${esc(g.name)}</label>`).join("")}</div>
      <div class="side-title" style="margin-top:12px">Models ${help("Up to 5, tried in this order for this step. None picked: Auto-pilot's own lists (Site Settings → Auto-pilot → Models).")}</div>
      <div class="wf-checks">${models.length ? models.map((m) => `<label class="check"><input type="checkbox" data-arr="models" data-most="5" value="${esc(m.pm)}" ${(n.models || []).includes(m.pm) ? "checked" : ""} ${dis}> ${esc(m.label)}${m.ready === false ? ` <span class="badge error">no key</span>` : ""}</label>`).join("") : `<span class="muted" style="font-size:12px">No models yet: add one under Connections → AI agents.</span>`}
        ${(n.models || []).filter((pm) => !models.some((m) => m.pm === pm)).map((pm) => `<label class="check"><input type="checkbox" data-arr="models" value="${esc(pm)}" checked ${dis}> ${esc(pm)} <span class="badge error">gone</span></label>`).join("")}</div>
      <div class="side-title" style="margin-top:12px">Guides ${help("Up to 5 of your guides, read by this step's chat before it starts.")}</div>
      <div class="wf-checks wf-scroll">${guides.length ? guides.map((g) => `<label class="check"><input type="checkbox" data-arr="guides" data-most="5" value="${esc(g.id)}" ${(n.guides || []).includes(g.id) ? "checked" : ""} ${dis}> ${esc(g.title || g.id)}</label>`).join("") : `<span class="muted" style="font-size:12px">No guides yet (Instructions → Guides).</span>`}</div>
      <label class="check" style="margin-top:12px"><input type="checkbox" data-f="pause_before" ${n.pause_before ? "checked" : ""} ${dis}> ⏸ Wait for my OK before it starts ${help("The run waits at this step until you press OK under Chats. On by default for steps that may build or delete.")}</label>
      <div class="ap-kv"><span>Most tool calls ${help("Empty: Auto-pilot's usual limit (Site Settings → Auto-pilot → Limits).")}</span><input type="number" min="1" max="200" data-f="max_steps" value="${esc(n.max_steps || "")}" style="width:80px" ${dis}></div>`;
  }

  // ---------------------------------------------------------------- wiring
  function wfPanelWire(p, n) {
    $("#wfp-del") && ($("#wfp-del").onclick = () => wfDeleteSel());
    $("#wfp-dup") && ($("#wfp-dup").onclick = () => { const c = wfCopySel(); if (c) wfPaste(c); });
    $$("[data-need]", p).forEach((b) => b.onclick = () => modal(`<h2>${esc(b.textContent.replace(/ · .*/, ""))} isn't installed</h2><div style="font-size:13px;margin:8px 0">${esc(b.dataset.tip)}</div><div class="row" style="justify-content:flex-end"><button value="cancel" formnovalidate>OK</button></div>`, () => {}, { nodirty: true, popup: true }));
    if (wfRO()) return;
    // plain fields: text saves as you type (the panel stays), a pick saves and draws the panel again
    $$("[data-f]", p).forEach((el) => {
      const k = el.dataset.f, typed = el.matches("input:not([type=checkbox]), textarea");
      const set = () => {
        if (el.type === "checkbox") n[k] = el.checked;
        else if (k === "max_steps") { const v = Math.round(+el.value); if (v >= 1 && v <= 200) n[k] = v; else delete n[k]; }
        else n[k] = el.value;
        if (k === "from" && n.kind === "condition") n.field = "";
      };
      if (typed) el.oninput = () => wfChange(set, { panel: false }); else el.onchange = () => wfChange(set);
    });
    // a group, model or guide ticked on or off
    $$("[data-arr]", p).forEach((el) => el.onchange = () => {
      const k = el.dataset.arr, most = +el.dataset.most || 99, list = n[k] || [];
      if (el.checked && list.length >= most) { el.checked = false; toast(`At most ${most}.`); return; }
      wfChange(() => { n[k] = el.checked ? [...list, el.value] : list.filter((x) => x !== el.value); if (k === "groups" && (el.value === "building" || el.value === "deleting") && el.checked) n.pause_before = true; });
    });
    // rows of a list: inputs, output, Start's run inputs
    const listOf = (key) => key === "inputs" && n.kind === "start" ? (WF.cur.inputs = WF.cur.inputs || []) : (n[key] = n[key] || []);
    $$("[data-fl]", p).forEach((row) => {
      const key = row.dataset.fl, i = +row.dataset.i;
      $$("[data-c]", row).forEach((el) => {
        const c = el.dataset.c;
        if (c === "x") { el.onclick = () => wfChange(() => listOf(key).splice(i, 1)); return; }
        const set = () => { const f = listOf(key)[i]; if (!f) return; f[c] = el.type === "checkbox" ? el.checked : el.value; if (c === "from") f.field = "*"; };
        if (el.matches("input:not([type=checkbox])")) el.oninput = () => wfChange(set, { panel: false }); else el.onchange = () => wfChange(set);
      });
    });
    $$("[data-add]", p).forEach((b) => b.onclick = () => wfChange(() => {
      const k = b.dataset.add;
      if (k === "step-inputs") { const e = wfEarlier(n.id); (n.inputs = n.inputs || []).push({ from: e[e.length - 1].id, field: "*", optional: false }); return; }
      const list = listOf(k); if (list.length >= 20) { toast("At most 20."); return; }
      let i = list.length + 1; while (list.some((f) => f.name === "field_" + i)) i++;
      list.push({ name: k === "inputs" && n.kind === "start" ? (list.length ? "input_" + i : "topic") : "field_" + i, type: "text", required: true, description: "" });
    }));
  }
