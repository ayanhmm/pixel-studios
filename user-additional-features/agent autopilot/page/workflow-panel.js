// Auto-pilot → Workflows → Diagram, the panel under the diagram (2026-12-19; below it, not beside it, since 2026-12-26, owner): the picked node's settings (a step's instruction,
// tool groups, models, guides, inputs from any earlier step, output fields, pause; a condition's check; Start's run
// inputs), the picked link's (yes or no, send-back and how many times), several picked nodes, or, with nothing
// picked, the workflow's alerts and a summary, each in a side menu of symbols like the templates editor's (2026-12-26, owner). Typing saves half a second after the last key; the
// panel isn't drawn again meanwhile.
  const wfOpts = (pairs, on) => pairs.map(([v, l]) => `<option value="${esc(v)}" ${String(v) === String(on ?? "") ? "selected" : ""}>${esc(l)}</option>`).join("");
  const wfName = (id) => { const n = wfNode(id); return n ? (n.name || n.id) : id ? `${id} (gone)` : "…"; };
  // the nodes a node can read from: Start and every node a run passes before it (along forward links)
  function wfEarlier(id) {
    const w = WF.cur;
    return (w.nodes || []).filter((n) => n.id !== id && n.kind !== "condition" && wfReaches(w, n.id, id));
  }
  // a node's fields: Start's are the run's inputs, a step's its output
  const wfFieldsOf = (n) => !n ? [] : n.kind === "start" ? (WF.cur.inputs || []) : (n.output || []);

  // (2026-12-19, owner: "improve the ui … to be more sophisticated", "change its layout to tab based") the panel has a header
  // (what it is, its name, its buttons) and tabs: a step's Setup, Data and Tools, a condition's Check and Ways, and with
  // nothing picked the workflow's Alerts and About. The tab picked stays while you click around (one per kind), and the panel
  // keeps its scroll when it's drawn again for the same node and tab (after a save, or after a node is moved).
  const WF_PTABS = { step: [["setup", "Setup", "aspects"], ["prompts", "Prompts", "script"], ["data", "Data", "link"], ["tools", "Tools", "blocks"]], condition: [["check", "Check", "target"], ["ways", "Ways", "branch"]], overview: [["alerts", "Alerts", "warn"], ["about", "About", "help"]] };
  const WF_KIND_IC = { start: "▶", step: "●", condition: "◆", link: "→", many: "⧉", overview: "≡" };
  function wfPTab(kind) { const t = (WF.ptab = WF.ptab || {})[kind]; return WF_PTABS[kind]?.some(([k]) => k === t) ? t : WF_PTABS[kind]?.[0][0] || ""; }
  const wfPTabs = (kind, counts = {}) => tabBar(WF_PTABS[kind].map(([k, l, ic]) => [k, sideTab(ic, l, counts[k])]), wfPTab(kind), { attr: "wfptab", cls: "mk-side", label: "Settings" });
  // the side menu and the open tab's sections beside it
  const wfSided = (kind, counts, body) => `<div class="mk-sided wfp-sided">${wfPTabs(kind, counts)}<div class="wfp-body">${body}</div></div>`;
  const wfHead = (kind, title, sub, acts = "") => `<div class="wfp-head"><span class="wfp-kind k-${kind}" aria-hidden="true">${WF_KIND_IC[kind] || "●"}</span>
    <div class="wfp-ht"><div class="wfp-k">${esc(sub)}</div><h3>${esc(title)}</h3></div>${acts ? `<span class="wfp-acts">${acts}</span>` : ""}</div>`;
  const wfSec = (title, body, helpText = "") => `<section class="wfp-sec">${title ? `<div class="wfp-st">${title}${helpText ? " " + help(helpText) : ""}</div>` : ""}${body}</section>`;
  const wfAlertList = (al) => al.map((a) => `<div class="wf-alert ${esc(a.level)}">${a.level === "must" ? "⚠ " : ""}${esc(a.text)}</div>`).join("");

  function wfPanelDraw() {
    const p = $("#wf-panel"); if (!p || !WF.cur) return;
    WF.picks = wfPicks();
    const w = WF.cur, ro = wfRO(), dis = ro ? "disabled" : "", link = WF.link >= 0 && w.links?.[WF.link];
    const picked = link ? [] : [...WF.sel].map(wfNode).filter(Boolean);
    const kind = link ? "link" : picked.length > 1 ? "many" : picked.length ? picked[0].kind : "overview";
    if (kind === "overview" && WF.showAlerts) (WF.ptab = WF.ptab || {}).overview = "alerts";   // the header's alerts button
    const key = `${kind}:${WF.link}:${picked.map((n) => n.id).join(",")}:${wfPTab(kind)}`, top = p.dataset.key === key ? p.scrollTop : 0;
    p.dataset.key = key;
    if (link) wfLinkPanel(p, link, dis);
    else if (kind === "many") wfManyPanel(p, picked, ro);
    else if (kind === "overview") wfOverview(p);
    else { wfNodePanel(p, picked[0], dis, ro); wfPanelWire(p, picked[0]); }
    $$("[data-wfptab]", p).forEach((b) => b.onclick = () => { WF.ptab[kind] = b.dataset.wfptab; if (kind === "overview") WF.showAlerts = false; wfPanelDraw(); });
    p.scrollTop = top;
  }

  function wfManyPanel(p, picked, ro) {
    p.innerHTML = wfHead("many", `${picked.length} nodes picked`, "Several nodes")
      + wfSec("", `<div class="wfp-chips">${picked.map((n) => `<span class="wfp-chip k-${esc(n.kind)}">${esc(n.name || n.id)}</span>`).join("")}</div>
        <div class="row" style="gap:6px;margin-top:10px;flex-wrap:wrap"><button type="button" class="ghost small" id="wfp-copy">⧉ Copy (⌘C)</button>
        ${ro ? "" : `<button type="button" class="ghost small" id="wfp-dup">Duplicate (⌘D)</button><button type="button" class="ghost small danger" id="wfp-del">Delete</button>`}</div>`);
    $("#wfp-copy").onclick = () => wfCopySel();
    $("#wfp-dup") && ($("#wfp-dup").onclick = () => { const c = wfCopySel(); if (c) wfPaste(c); });
    $("#wfp-del") && ($("#wfp-del").onclick = () => wfDeleteSel());
  }

  function wfNodePanel(p, n, dis, ro) {
    const al = wfAlertsOf(n.id), must = al.filter((a) => a.level === "must").length;
    const acts = ro || n.kind === "start" ? "" : `<button type="button" class="ghost small icon-only" id="wfp-dup" aria-label="Duplicate" data-tip="Duplicate (⌘D)">⧉</button><button type="button" class="ghost small icon-only" id="wfp-del" aria-label="Delete this node" data-tip="Delete (Delete key)">🗑</button>`;
    const head = wfHead(n.kind, n.name || (n.kind === "start" ? "Start" : "Untitled"), wfKind(n) + (must ? ` · ⚠ ${must} to fix` : al.length ? ` · ${al.length} alert${al.length === 1 ? "" : "s"}` : ""), acts);
    const name = `<label>Name</label><input data-f="name" maxlength="60" value="${esc(n.name || "")}" ${dis}>`;
    if (n.kind === "start") { p.innerHTML = `${head}<div class="wfp-body">${wfSec("", wfAlertList(al) + name)}${wfStartBody(dis)}</div>`; return; }
    if (n.kind === "condition") {
      const tab = wfPTab("condition"), linked = (WF.cur.links || []).filter((l) => l.from === n.id).length;
      p.innerHTML = head + wfSided("condition", { check: al.length, ways: linked }, tab === "ways" ? wfCondWays(n) : wfSec("", wfAlertList(al) + name) + wfCondBody(n, dis));
      return;
    }
    const tab = wfPTab("step"), io = (n.inputs || []).length + (n.output || []).length, tools = (n.groups || []).length + (n.models || []).length + (n.guides || []).length;
    const body = tab === "data" ? wfStepData(n, dis) : tab === "tools" ? wfStepTools(n, dis) : tab === "prompts" ? wfStepPrompts(n, dis) : wfSec("", wfAlertList(al) + name) + wfStepSetup(n, dis);
    p.innerHTML = head + wfSided("step", { setup: al.length, prompts: (n.prompts || []).length, data: io, tools }, body);
  }

  function wfOverview(p) {
    const w = WF.cur, al = WF.alerts, tab = wfPTab("overview"), ns = w.nodes || [];
    const must = al.filter((a) => a.level === "must").length;
    const count = (k) => ns.filter((n) => n.kind === k).length;
    const body = tab === "about"
      ? `${w.description ? wfSec("", `<div class="muted wfp-desc">${esc(w.description)}</div>`) : ""}
        ${wfSec("", `<div class="wfp-stats">${[["Steps", count("step")], ["Conditions", count("condition")], ["Links", (w.links || []).length], ["Run inputs", (w.inputs || []).length]].map(([l, v]) => `<div><b>${v}</b><span>${l}</span></div>`).join("")}</div>`)}
        ${wfSec("Keys", `<div class="wfp-keys"><span><kbd>⌘C</kbd> <kbd>⌘V</kbd> copy, paste</span><span><kbd>⌘D</kbd> duplicate</span><span><kbd>⌘A</kbd> pick all</span><span><kbd>Delete</kbd> remove</span><span><kbd>Esc</kbd> pick none</span></div>`)}
        <div class="muted wf-hint">Click a node or a link to set it up. The ＋ after the last node (or after the node you picked) adds a step or a condition.</div>`
      : wfSec("", al.length ? al.map((a, i) => `<button type="button" class="wf-alert ${esc(a.level)}" data-al="${i}">${a.level === "must" ? "⚠ " : ""}${a.node ? `<b>${esc(wfName(a.node))}:</b> ` : ""}${esc(a.text)}</button>`).join("") : `<div class="wfp-ok">✓ No alerts: it's ready to run.</div>`,
        "What this workflow's checks found. Red (must fix): a run can't start until it's fixed, such as a step with no instruction, an input from a field no earlier step gives, or a condition without its yes way. Amber (worth a look): it runs, but maybe not as meant, such as a step nothing leads to.");
    p.innerHTML = wfHead("overview", w.name, "Workflow") + wfSided("overview", { alerts: al.length }, body);
    if (must) p.querySelector('[data-wfptab="alerts"]')?.classList.add("wfp-must");
    $$("[data-al]", p).forEach((b) => b.onclick = () => { const a = al[+b.dataset.al]; if (a?.node && wfNode(a.node)) { WF.sel = new Set([a.node]); WF.link = -1; wfDiagramDraw(); wfPanelDraw(); } });
  }

  function wfLinkPanel(p, l, dis) {
    const a = wfNode(l.from), cond = a?.kind === "condition";
    p.innerHTML = wfHead("link", `${wfName(l.from)} → ${wfName(l.to)}`, l.back ? "Send-back link" : cond ? `Link · the ${l.when || "yes"} way` : "Link",
      dis ? "" : `<button type="button" class="ghost small icon-only" id="wfp-del" aria-label="Delete this link" data-tip="Delete (Delete key)">🗑</button>`)
      + wfSec("", `${cond ? `<label>Taken when the condition is</label><select data-l="when" ${dis}>${wfOpts([["yes", "Yes"], ["no", "No"]], l.when || "yes")}</select>` : ""}
      <label class="check" style="margin-top:10px"><input type="checkbox" role="switch" data-l="back" ${l.back ? "checked" : ""} ${dis || (cond || l.back ? "" : "disabled")}> Send back ${help("A send-back link goes to an earlier step to do its work again (such as Review sending a draft back to Write). It's taken at most the times you set; after that the run stops and says so, or goes on with the last try if you choose that, so it can't loop for ever. Only a condition can send back, so the run knows when to: put a condition (such as “approved is no”) before it.")}</label>
      ${!cond && !l.back ? `<div class="muted small">Only a condition can send back: put one before this link.</div>` : ""}
      ${l.back ? `<label>At most this many times</label><input type="number" min="1" max="5" data-l="max" value="${esc(l.max || 2)}" style="width:80px" ${dis}>
        <label>After the last time</label><select data-l="at_limit" ${dis}>${wfOpts([["", "Stop and tell me"], ["go on", "Go on with the last try"]], l.at_limit || "")}</select>` : ""}`);
    $("#wfp-del") && ($("#wfp-del").onclick = () => wfDeleteSel());
    $$("[data-l]", p).forEach((el) => el.onchange = () => wfChange(() => {
      const k = el.dataset.l;
      if (k === "back") { if (el.checked) { l.back = true; l.max = l.max || 2; } else { delete l.back; delete l.max; delete l.at_limit; } }
      else if (k === "max") l.max = Math.max(1, Math.min(5, Math.round(+el.value || 2)));
      else if (k === "at_limit") { if (el.value) l.at_limit = el.value; else delete l.at_limit; }
      else {   // yes or no: the condition's other way takes the one this had (2026-12-25: both could end up the same)
        const was = l.when || "yes", other = (WF.cur.links || []).find((x) => x !== l && x.from === l.from && (x.when || "yes") === el.value);
        l.when = el.value; if (other) other.when = was;
      }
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
    return wfSec("Run inputs", wfFieldRows(WF.cur.inputs || [], "inputs", dis, "Input"), "What you're asked for when you press Run (such as the video's topic). Any step can read them: pick Start in its inputs.");
  }
  function wfCondBody(n, dis) {
    const from = wfEarlier(n.id), src = wfNode(n.from), fields = wfFieldsOf(src);
    return wfSec("Check", `<label>Read from</label><select data-f="from" ${dis}><option value="">Pick a step…</option>${wfOpts(from.map((x) => [x.id, x.name || x.id]), n.from)}</select>
      <label>Field</label><select data-f="field" ${dis}><option value="">Pick a field…</option>${wfOpts(fields.map((f) => [f.name, f.name]), n.field)}</select>
      <div class="row" style="gap:6px;margin-top:8px"><select data-f="op" aria-label="Comparison" ${dis}>${wfOpts(Object.entries(OP_TEXT), n.op || "is")}</select>
        ${/empty/.test(n.op) ? "" : `<input data-f="value" value="${esc(n.value || "")}" placeholder="true, 3, done…" aria-label="Value" class="grow" ${dis}>`}</div>`,
      "Reads one field of an earlier step's output (or a run input from Start) and goes the yes way or the no way. Link the yes way first: drag the ● to a node, then again for the no way.");
  }
  function wfCondWays(n) {
    const ways = (WF.cur.links || []).filter((l) => l.from === n.id);
    const way = (k) => { const l = ways.find((x) => (x.when || "yes") === k); return l ? `<b>${esc(wfName(l.to))}</b>${l.back ? ` <span class="muted">(sends back, at most ${esc(l.max || 2)}×${l.at_limit ? ", then goes on" : ""})</span>` : ""}` : `<span class="wf-al-should">not linked yet</span>`; };
    return wfSec("Where it goes", `<div class="wfp-way yes"><span>Yes</span>${way("yes")}</div><div class="wfp-way no"><span>No</span>${way("no")}</div>
      <div class="muted wf-hint" style="margin-top:8px">Drag this node's ● onto another node: the first link is the yes way, the second the no way. Click a link to change it.</div>`);
  }
  function wfStepSetup(n, dis) {
    return wfSec("Instruction", `<textarea data-f="instruction" rows="7" maxlength="8000" placeholder="Plan the video: a title, the outline and the project it goes in." ${dis}>${esc(n.instruction || "")}</textarea>`,
      "What this step does, in your words. The step's chat gets it with its inputs and the output it must hand over.")
      + wfSec("How it runs", `<label class="check"><input type="checkbox" role="switch" data-f="pause_before" ${n.pause_before ? "checked" : ""} ${dis}> ⏸ Wait for my OK before it starts ${help("The run waits at this step until you press OK under Chats. On by default for steps that may build or delete.")}</label>
      <div class="ap-kv"><span>Most tool calls ${help("Empty: Auto-pilot's usual limit (Site Settings → Auto-pilot → Limits).")}</span><input type="number" min="1" max="200" data-f="max_steps" value="${esc(n.max_steps || "")}" style="width:80px" ${dis}></div>
      <label class="check"><input type="checkbox" role="switch" data-f="fresh" ${n.fresh ? "checked" : ""} ${dis}> Fresh eyes ${help("For a step that judges something as a stranger would. Its chat isn't told your instructions, the brief, or that an earlier try was sent back; it sees only its own inputs. When a send-back runs it again, a new reader starts from nothing. Leave its tool groups unticked, so it can't look anything up.")}</label>
      <div class="ap-kv"><span>Reads line by line ${help("One of its inputs is shown one line at a time. Before each next line it must say whether it would swipe away and what it expects next, so it can't peek at the ending. What it said at each line goes on with its output.")}</span><select data-f="one_by_one" aria-label="Reads line by line" ${dis}>${wfOpts([["", "No"], ...[...new Set([...(n.inputs || []).map((i) => i.field).filter((f) => f && f !== "*"), ...(n.one_by_one ? [n.one_by_one] : [])])].map((f) => [f, f])], n.one_by_one || "")}</select></div>`);
  }
  // (2026-12-20, owner: "in workflow builder right tab, also add a 'prompts tab' - to allow user to also add step wise prompts")
  // prompts the step does one after another, after its instruction; the server puts them in the step's brief as a numbered list
  function wfStepPrompts(n, dis) {
    const list = n.prompts || [], last = list.length - 1;
    return wfSec("Prompts, in order", `<div class="wf-prompts">${list.map((t, i) => `<div class="wf-prow" data-pr="${i}">
        <span class="wf-pnum" aria-hidden="true">${i + 1}</span>
        <textarea data-pc="text" rows="3" maxlength="4000" aria-label="Prompt ${i + 1}" placeholder="Then…" ${dis}>${esc(t)}</textarea>
        ${dis ? "" : `<span class="wf-pacts"><button type="button" class="ghost small icon-only" data-pc="up" aria-label="Move prompt ${i + 1} up" ${i ? "" : "disabled"}>↑</button><button type="button" class="ghost small icon-only" data-pc="down" aria-label="Move prompt ${i + 1} down" ${i < last ? "" : "disabled"}>↓</button><button type="button" class="ghost small icon-only" data-pc="x" aria-label="Remove prompt ${i + 1}">✕</button></span>`}</div>`).join("")}
      ${list.length ? "" : `<div class="muted" style="font-size:var(--size-small)">No prompts: the step does its instruction in one go.</div>`}
      ${dis ? "" : `<button type="button" class="ghost small" id="wfp-padd">＋ Prompt</button>`}</div>`,
      "Optional. Break the step into prompts it does one after another, in this order, after the instruction under Setup (such as “Write the outline”, then “Write the script from it”). A step with prompts doesn't need an instruction.");
  }
  function wfStepData(n, dis) {
    const earlier = wfEarlier(n.id);
    // an optional input may also come from a later step (notes sent back to this step, such as a Review's)
    const later = (WF.cur.nodes || []).filter((x) => x.id !== n.id && x.kind === "step" && !earlier.some((e) => e.id === x.id));
    const fromOpts = (inp) => [...earlier.map((x) => [x.id, x.name || x.id]), ...(inp.optional || later.some((x) => x.id === inp.from) ? later.map((x) => [x.id, `${x.name || x.id} (later: sent back)`]) : [])];
    const fieldSel = (inp) => { const src = wfNode(inp.from); return `<select data-c="field" aria-label="Field" ${dis}>${wfOpts([["*", "All of it"], ...wfFieldsOf(src).map((f) => [f.name, f.name])], inp.field || "*")}</select>`; };
    return wfSec("Inputs", `<div class="wf-fields">${(n.inputs || []).map((inp, i) => `<div class="wf-frow" data-fl="inputs" data-i="${i}">
          <select data-c="from" aria-label="From" ${dis}>${wfOpts([...(wfNode(inp.from) ? [] : [[inp.from, `${inp.from} (gone)`]]), ...fromOpts(inp)], inp.from)}</select>${fieldSel(inp)}
          <label class="check"><input type="checkbox" data-c="optional" ${inp.optional ? "checked" : ""} ${dis}> optional</label>
          ${dis ? "" : `<button type="button" class="ghost small icon-only" data-c="x" aria-label="Remove this input">✕</button>`}</div>`).join("")}
        ${dis ? "" : earlier.length ? `<button type="button" class="ghost small" data-add="step-inputs">＋ Input</button>` : `<div class="muted" style="font-size:var(--size-small)">Link a step before this one to read its output.</div>`}</div>`,
      "What this step reads: any field of any step that runs before it, its whole output (All of it), or a run input from Start. Optional: the step starts without it, and it may come from a later step that sends work back (for example a Review step's notes).")
      + wfSec("Output", wfFieldRows(n.output || [], "output", dis, "Field"), "The fields this step must hand over. Its chat ends with them, they're checked (type, and needed ones there) and a step that can't give them is nudged once, then the run stops at that gate. Steps after it read them.");
  }
  function wfStepTools(n, dis) {
    const st = AP.st || {}, groups = st.groups || [], models = st.models || [], guides = S.guides || [];
    // (2026-12-24, owner) a search box above the tool groups and the models: it hides the ones that don't match (kept across the panel's redraws)
    const find = (kind, what) => `<input type="search" class="wf-find" data-find="${kind}" value="${esc((WF.toolFind || {})[kind] || "")}" placeholder="Search ${what}" aria-label="Search ${what}">`;
    return wfSec("Tool groups", `${find("groups", "tool groups")}<div class="wf-checks" data-finds="groups">${groups.map((g) => g.installed === false
        ? `<button type="button" class="ghost small wf-notyet" data-need="${esc(g.id)}" data-tip="${esc((g.needs ? "Needs " + g.needs + ". " : "") + ADDON_ASK)}">${esc(g.name)} · not installed</button>`
        : `<label class="check"><input type="checkbox" data-arr="groups" value="${esc(g.id)}" ${(n.groups || []).includes(g.id) ? "checked" : ""} ${dis}> ${esc(g.name)}</label>`).join("")}</div>`,
      "What this step's chat may do; it can't use any other tool. Groups you set to Never or Ask me under Permissions stay that way.")
      + wfSec("Models", `${find("models", "models")}<div class="wf-checks" data-finds="models">${models.length ? models.map((m) => `<label class="check"><input type="checkbox" data-arr="models" data-most="5" value="${esc(m.pm)}" ${(n.models || []).includes(m.pm) ? "checked" : ""} ${dis}> ${esc(m.label)}${m.ready === false ? ` <span class="badge error">no key</span>` : ""}</label>`).join("") : `<span class="muted" style="font-size:var(--size-small)">No models yet: add one under Connections → AI agents.</span>`}
        ${(n.models || []).filter((pm) => !models.some((m) => m.pm === pm)).map((pm) => `<label class="check"><input type="checkbox" data-arr="models" value="${esc(pm)}" checked ${dis}> ${esc(pm)} <span class="badge error">gone</span></label>`).join("")}</div>`,
      "Up to 5, tried in this order for this step. None picked: Auto-pilot's own lists (Site Settings → Auto-pilot → Models).")
      + wfSec("Guides", `<div class="wf-checks wf-scroll">${guides.length ? guides.map((g) => `<label class="check"><input type="checkbox" data-arr="guides" data-most="5" value="${esc(g.id)}" ${(n.guides || []).includes(g.id) ? "checked" : ""} ${dis}> ${esc(g.title || g.id)}</label>`).join("") : `<span class="muted" style="font-size:var(--size-small)">No guides yet (Instructions → Guides).</span>`}${(n.guides || []).filter((id) => !guides.some((g) => g.id === id)).map((id) => `<label class="check"><input type="checkbox" data-arr="guides" value="${esc(id)}" checked ${dis}> ${esc(id)} <span class="muted">(not in your Guides)</span></label>`).join("")}</div>`,
      "Up to 5 of your guides, read by this step's chat before it starts.");
  }

  // ---------------------------------------------------------------- wiring
  function wfPanelWire(p, n) {
    $("#wfp-del") && ($("#wfp-del").onclick = () => wfDeleteSel());
    $("#wfp-dup") && ($("#wfp-dup").onclick = () => { const c = wfCopySel(); if (c) wfPaste(c); });
    // the search boxes of the Tools tab work for a read-only workflow too (they only hide what doesn't match)
    $$("[data-find]", p).forEach((box) => {
      const kind = box.dataset.find, list = $(`[data-finds="${kind}"]`, p);
      const apply = () => {
        const words = box.value.toLowerCase().split(/\s+/).filter(Boolean);
        (WF.toolFind = WF.toolFind || {})[kind] = box.value;
        $$(".check, .wf-notyet", list).forEach((el) => { const t = el.textContent.toLowerCase(); el.hidden = !words.every((w) => t.includes(w)); });
      };
      box.oninput = apply; apply();
    });
    $$("[data-need]", p).forEach((b) => b.onclick = () => modal(`<h2>${esc(b.textContent.replace(/ · .*/, ""))} isn't installed</h2><div style="font-size:var(--size-note);margin:8px 0">${esc(b.dataset.tip)}</div><div class="row" style="justify-content:flex-end"><button value="cancel" formnovalidate>OK</button></div>`, () => {}, { nodirty: true, popup: true }));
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
    // step-wise prompts: typing saves (the panel stays), moving or taking one out draws the panel again
    $("#wfp-padd") && ($("#wfp-padd").onclick = () => {
      if ((n.prompts || []).length >= 20) { toast("At most 20 prompts."); return; }
      wfChange(() => (n.prompts = n.prompts || []).push(""));
      setTimeout(() => $$(".wf-prow textarea", p).pop()?.focus(), 0);
    });
    $$("[data-pr]", p).forEach((row) => {
      const i = +row.dataset.pr;
      $$("[data-pc]", row).forEach((el) => {
        const c = el.dataset.pc, list = () => (n.prompts = n.prompts || []);
        if (c === "text") { el.oninput = () => wfChange(() => { list()[i] = el.value; }, { panel: false }); return; }
        el.onclick = () => wfChange(() => {
          const l = list();
          if (c === "x") l.splice(i, 1);
          else { const j = c === "up" ? i - 1 : i + 1; if (j >= 0 && j < l.length) [l[i], l[j]] = [l[j], l[i]]; }
          if (!l.length) n.prompts = undefined;
        });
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
