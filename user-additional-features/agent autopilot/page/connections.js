// Auto-pilot: Connections → AI agents.
  // ================================================================ Connections → AI agents
  const PLAN_BADGE = { free: "ready", paid: "waiting", local: "ready" };
  const provIcon = (p, size = 44) => { const letter = ([...(p.name || "?")][0] || "?").toUpperCase(); let h = 7; for (const ch of p.name || "") h = (h * 31 + ch.charCodeAt(0)) >>> 0;
    return `<span class="avatar letter" style="width:${size}px;height:${size}px;background:hsl(${h % 360} 55% 48%);font-size:${Math.round(size * 0.46)}px">${esc(letter)}</span>`; };
  function providers() { return AP.st?.providers || []; }
  // A provider not saved yet: one the add-on's config file knows (id), or any other address
  const newProvider = (id = "") => { const x = (AP.st?.presets || []).find((y) => y.id === id);
    return x ? { name: x.name, style: x.style, url: x.url, plan: x.plan, keys_at: x.keys_at, preset: x.id, models: [], usage_notes: x.usage_notes, usage_notes_default: x.usage_notes } : { name: "", style: "openai", url: "https://", plan: "free + paid", models: [] }; };
  const freePresets = () => { const used = new Set(providers().map((p) => p.preset).filter(Boolean)); return (AP.st?.presets || []).filter((x) => !used.has(x.id)); };
  // Drawn by the page every Connections tab shares (static/js/connections/connection-page.js); the cards and their pop-up are ours.
  function agentsPage() {
    const draw = (sections) => connPage({ kind: "llm", local: false, create: () => provModal(newProvider()), sections });
    if (!AP.st) { draw([{ title: "Your providers", cards: [], empty: "Loading…" }]); loadState(false).then(() => { if (CONN_PAGE[view.page]?.kind === "llm") agentsPage(); }); return; }
    const mine = providers();
    const usage = Object.fromEntries((USAGE?.outlook || []).map((o) => [o.pm, o]));
    const card = (p) => { const n = (p.models || []).filter((m) => !m.disabled).length, req = (p.models || []).reduce((t, m) => t + (usage[p.id + "/" + m.id]?.requests || 0), 0);
      return `<button type="button" class="site-tile ap-prov" data-prov="${esc(p.id)}" data-tip="${esc(p.url)}">${provIcon(p)}<span class="st-name">${esc(p.name)}</span>
        <span class="badge ${PLAN_BADGE[p.plan] || ""}">${esc(p.plan)}</span>
        <span class="st-used ${p.plan === "local" || p.has_key ? "" : "err"}">${p.plan === "local" ? "on this Mac" : p.has_key ? "key saved" : "no key yet"} · ${n} model${n === 1 ? "" : "s"}</span>
        <span class="st-used ${p.last_test ? (p.last_test.ok ? "" : "err") : "muted"}">${p.last_test ? (p.last_test.ok ? `✓ answered in ${p.last_test.ms} ms` : "✕ test failed") : "not tested yet"}${req ? ` · ${req} today` : ""}</span></button>`; };
    const add = (x) => `<button type="button" class="site-tile ap-preset" data-preset="${esc(x.id)}">${provIcon(x)}<span class="st-name">${esc(x.name)}</span><span class="badge ${PLAN_BADGE[x.plan] || ""}">${esc(x.plan)}</span><span class="st-used muted">＋ Add</span></button>`;
    const other = `<button type="button" class="site-tile ap-preset" data-preset=""><span class="avatar letter" style="width:44px;height:44px;background:var(--no-face);font-size:var(--size-big)">＋</span><span class="st-name">Other</span><span class="st-used muted">any OpenAI-style address</span></button>`;
    draw([{ title: "Your providers", cards: mine.map(card), empty: "None yet: ＋ Create, or add one below." },
      { title: "Add a provider", from: "from the add-on's config file", cards: [...freePresets().map(add), other] }]);
    $$("[data-prov]").forEach((b) => b.onclick = () => provModal(mine.find((p) => p.id === b.dataset.prov)));
    $$("[data-preset]").forEach((b) => b.onclick = () => provModal(newProvider(b.dataset.preset)));
    if (!USAGE) loadUsage().then(() => { if (CONN_PAGE[view.page]?.kind === "llm" && !$("#modal").open) agentsPage(); });
  }
  // A provider's pop-up: Details (name, address, key), Models (fetch the list, what each can do, limits, prices), Test.
  function provModal(p, tab = "details") {
    const isNew = !p.id, models = (p.models || []).map((m) => ({ ...m }));
    const local = /^https?:\/\/(127\.0\.0\.1|localhost|\[::1\]|[^/]*\.localhost)(:|\/|$)/i.test(p.url || "");
    const modelRow = (m, i) => `<tr data-mi="${i}"><td><input data-k="id" value="${esc(m.id)}" aria-label="Model id"></td><td><input data-k="label" value="${esc(m.label || "")}" placeholder="(its id)" aria-label="Shown as"></td>
      <td><input type="checkbox" data-k="tools" ${m.tools !== false ? "checked" : ""} aria-label="Uses tools"></td><td><input type="checkbox" data-k="vision" ${m.vision ? "checked" : ""} aria-label="Sees pictures"></td>
      <td><input type="number" min="0" data-k="context" value="${m.context || ""}" placeholder="?" aria-label="Context tokens"></td><td><input type="number" min="0" data-k="rpd" value="${m.rpd || ""}" placeholder="?" aria-label="Requests per day"></td>
      <td><input type="number" min="0" step="0.01" data-k="price_in" value="${m.price_in || ""}" placeholder="0" aria-label="Price in"></td><td><input type="number" min="0" step="0.01" data-k="price_out" value="${m.price_out || ""}" placeholder="0" aria-label="Price out"></td>
      <td><select data-k="memory" aria-label="Memory">${[["", "as provider"], ["none", "none"], ["prefix", "prefix"], ["explicit", "explicit"]].map(([v, t]) => `<option value="${v}" ${(m.memory || "") === v ? "selected" : ""} ${v === "explicit" && p.style !== "gemini" ? "disabled" : ""}>${t}</option>`).join("")}</select></td>
      <td><input type="checkbox" data-k="paid" ${m.paid ? "checked" : ""} aria-label="Paid"></td><td><input type="checkbox" data-k="disabled" ${m.disabled ? "checked" : ""} aria-label="Off"></td><td><button type="button" class="ghost icon-btn small" data-mdel="${i}" aria-label="Remove model">×</button></td></tr>`;
    const t = p.last_test;
    modal(`<h2>${isNew ? "Add a provider" : esc(p.name)}</h2>
      ${tabBar([["details", "Details"], ["notes", "Usage notes"], ["models", "Models"], ["test", "Test"]], tab, { attr: "pvtab", label: "Provider" })}
      <div class="pv-pane" data-pane="details">
        ${isNew ? `<div data-nodirty><label>Provider</label><select id="pv-which" aria-label="Provider">${optionList([["", "Your own address"], ...freePresets()], p.preset || "")}</select></div>` : ""}
        <label>Name</label><input name="name" value="${esc(p.name)}" maxlength="60" required>
        <div class="row" style="gap:10px"><div class="grow"><label>API style ${help("agent-autopilot.provider.style")}</label>
          <select name="style">${["openai", "anthropic", "gemini"].map((s) => `<option ${p.style === s ? "selected" : ""}>${s}</option>`).join("")}</select></div>
          <div class="grow"><label>Plan ${help("agent-autopilot.provider.plan")}</label>
          <select name="plan">${["free", "free + paid", "paid"].map((s) => `<option ${p.plan === s ? "selected" : ""}>${s}</option>`).join("")}</select></div></div>
        <label>Memory ${help("agent-autopilot.provider.memory")}</label>
        <select name="memory">${optionList([["none", "none: send everything"], ["prefix", "prefix: the provider caches the steady start"], ["explicit", "explicit: a saved copy (Gemini)"]], p.memory || "none")}</select>
        <label>Address</label><input name="url" value="${esc(p.url)}" required placeholder="https://…/v1">
        ${p.style === "gemini" && !local ? `<div class="muted" style="font-size:var(--size-small);margin-top:8px">Google's free tier: your prompts may be used to improve Google's products. Paid use is not.</div>` : ""}${local ? `<div class="muted" style="font-size:var(--size-small);margin-top:8px">On this Mac: most local servers need no key. Paste one only if yours asks for it (FreeLLMAPI: its unified API key, copied from the FreeLLMAPI app).</div>` : ""}<label>Key${local ? " (optional)" : ""} ${help("agent-autopilot.provider.key")}</label>
        <div class="row" style="gap:6px"><input name="key" type="password" autocomplete="off" spellcheck="false" placeholder="${p.has_key ? "paste another key to add it" : "paste your key"}"></div>
        ${p.has_key ? `<div class="muted" style="font-size:var(--size-small);margin-top:4px">${p.key_count || 1} key${(p.key_count || 1) === 1 ? "" : "s"} saved ${help("agent-autopilot.provider.keys-saved")}</div>
          <div class="row" style="gap:4px;flex-wrap:wrap;margin-top:4px">${Array.from({ length: p.key_count || 1 }, (_, i) => `<button type="button" class="ghost small pv-rmkey" data-n="${i + 1}" data-tip="Remove key ${i + 1}" aria-label="Remove key ${i + 1}">🗑 ${i + 1}</button>`).join("")}</div>` : ""}
        ${p.keys_at && !local ? `<div class="muted" style="font-size:var(--size-small);margin-top:4px">Get a key: ${outLink(p.keys_at)}</div>` : ""}
        <label class="ap-switch" style="margin-top:10px"><input type="checkbox" name="disabled" ${p.disabled ? "checked" : ""}> Turned off (Auto-pilot doesn't use it)</label></div>
      <div class="pv-pane" data-pane="notes" hidden>${usageNotesBox(p)}</div>
      <div class="pv-pane" data-pane="models" hidden>
        <div class="row" style="gap:6px;margin:8px 0"><button type="button" class="ghost small" id="pv-fetch" data-tip="Ask the provider which models it has (needs the key saved first), then tick the ones to add or Add all">Fetch the list</button><span class="muted" style="font-size:var(--size-small)" id="pv-fetch-out"></span></div>
        <div id="pv-found"></div>
        <div class="pv-models"><table><thead><tr><th>Model id ${help("agent-autopilot.provider.model-id")}</th><th>Shown as ${help("agent-autopilot.provider.shown-as")}</th><th>Tools ${help("agent-autopilot.provider.tools")}</th><th>Sees ${help("agent-autopilot.provider.sees")}</th><th>Context ${help("agent-autopilot.provider.context")}</th><th>Per day ${help("agent-autopilot.provider.per-day")}</th><th>In ${help("agent-autopilot.provider.price-in")}</th><th>Out ${help("agent-autopilot.provider.price-out")}</th><th>Memory ${help("agent-autopilot.provider.model-memory")}</th><th>Paid ${help("agent-autopilot.provider.paid")}</th><th>Off ${help("agent-autopilot.provider.off")}</th><th></th></tr></thead>
          <tbody id="pv-rows">${models.map(modelRow).join("")}</tbody></table></div>
        <div class="row" style="gap:6px;margin-top:6px"><input id="pv-newid" placeholder="Add a model by its id" style="max-width:280px"><button type="button" class="ghost small" id="pv-add">＋ Add</button></div></div>
      <div class="pv-pane" data-pane="test" hidden>
        <div class="muted" style="font-size:var(--size-small);margin:8px 0">Asks one model to reply “OK” (a few tokens). Save first if you changed anything.</div>
        <div class="row" style="gap:6px"><select id="pv-tmodel">${models.filter((m) => !m.disabled).map((m) => `<option value="${esc(m.id)}">${esc(m.label || m.id)}</option>`).join("")}</select><button type="button" class="small" id="pv-test" ${isNew ? "disabled data-tip=\"Save it first\"" : ""}>▶ Test</button></div>
        <div id="pv-tout" style="margin-top:8px">${testBox(t)}</div></div>
      <div class="row" style="margin-top:14px;gap:6px">${isNew ? "" : `<button type="button" class="ghost small danger" id="pv-remove">Remove provider</button>`}<span class="grow"></span>
        <button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="ok">${isNew ? "Add" : "Save"}</button></div>`, async (fd) => {
      readRows();
      const body = { id: p.id || "", preset: p.preset || "", keys_at: p.keys_at || "", name: fd.get("name"), style: fd.get("style"), url: fd.get("url"), plan: fd.get("plan"), memory: fd.get("memory"), disabled: fd.get("disabled") === "on", models, last_test: p.last_test };
      if (usageNotesTyping(root)) body.usage_notes = $(".un-text", root).value;
      const key = (fd.get("key") || "").trim();
      if (key) { body.key = key; if (p.has_key) body.add_key = true; }   // (2026-12-09) a key pasted for a provider that has one is added (several share the load)
      try { await api("POST", "/providers", body); await loadState(false); agentsPage(); toast(isNew ? "Added. Pick its models, then Test." : "Saved."); }
      catch (e) { toast(e.message); return false; }
    }, { cls: "wide" });
    const root = $("#modal-body");
    $$("[data-pvtab]", root).forEach((b) => b.onclick = () => { readRows(); $$("[data-pvtab]", root).forEach((x) => { x.classList.toggle("on", x === b); x.setAttribute("aria-selected", String(x === b)); }); $$(".pv-pane", root).forEach((x) => { x.hidden = x.dataset.pane !== b.dataset.pvtab; }); if (b.dataset.pvtab === "test") fillTestModels(); });
    if (isNew) $$(".un-save", root).forEach((b) => { b.hidden = true; });   // a new provider's notes are saved with it (Add)
    usageNotesWire($("[data-pane=notes]", root), p, async (text) => { const d = await api("POST", `/providers/${encodeURIComponent(p.id)}/notes`, { usage_notes: text }).catch((e) => { toast(e.message); return null; }); if (d) loadState(false); return d; });
    function readRows() { $$("#pv-rows tr", root).forEach((tr) => { const m = models[+tr.dataset.mi]; if (!m) return; $$("[data-k]", tr).forEach((i) => { m[i.dataset.k] = i.type === "checkbox" ? i.checked : i.type === "number" ? (+i.value || 0) : i.value.trim(); }); }); }
    function redrawRows() { $("#pv-rows", root).innerHTML = models.map(modelRow).join(""); wireRows(); }
    function wireRows() { $$("[data-mdel]", root).forEach((b) => b.onclick = () => { readRows(); models.splice(+b.dataset.mdel, 1); redrawRows(); }); }
    function fillTestModels() { $("#pv-tmodel", root).innerHTML = models.filter((m) => !m.disabled && m.id).map((m) => `<option value="${esc(m.id)}">${esc(m.label || m.id)}</option>`).join(""); }
    const addModel = (id) => { id = id.trim(); if (id && !models.some((m) => m.id === id)) models.push({ id, ...guessModel(id) }); };
    wireRows();
    // (2026-12-16) a saved copy is only built for the gemini style: the option is off for the others (with its reason in the ? text)
    $("#pv-which", root)?.addEventListener("change", (e) => provModal(newProvider(e.target.value)));   // its name, address and style are filled in
    const memSel = $("[name=memory]", root), styleSel = $("[name=style]", root);
    const syncMem = () => { const g = styleSel.value === "gemini"; memSel.querySelector("[value=explicit]").disabled = !g; if (!g && memSel.value === "explicit") memSel.value = "prefix"; };
    styleSel.onchange = syncMem; syncMem();
    $("#pv-add", root).onclick = () => { readRows(); addModel($("#pv-newid", root).value); $("#pv-newid", root).value = ""; redrawRows(); };
    $("#pv-fetch", root).onclick = async () => {
      if (isNew) { $("#pv-fetch-out", root).textContent = "Save it (with its key) first."; return; }
      $("#pv-fetch-out", root).textContent = "Asking…";
      try { const r = await api("POST", `/providers/${encodeURIComponent(p.id)}/models`, {}); readRows(); found = (r.models || []).filter((id) => !models.some((m) => m.id === id)); $("#pv-fetch-out", root).textContent = `${(r.models || []).length} found, ${found.length} not in your list yet.`; drawFound(); }
      catch (e) { $("#pv-fetch-out", root).textContent = e.message; }
    };
    // (2026-12-09, owner) what Fetch found: tick the ones to add, or Add all (all shown, when filtered); Save keeps them
    let found = [];
    function drawFound() {
      const box = $("#pv-found", root);
      if (!found.length) { box.innerHTML = ""; return; }
      box.innerHTML = `<div class="pv-found"><div class="row" style="gap:6px;flex-wrap:wrap"><input type="search" id="pv-ffilter" placeholder="Filter, e.g. gemini" aria-label="Filter the models found" style="max-width:220px">
          <button type="button" class="small" id="pv-addall">Add all</button><button type="button" class="ghost small" id="pv-addtick">Add ticked</button><button type="button" class="ghost small" id="pv-fclose">Close</button></div>
        <div class="pv-flist">${found.map((id) => `<label class="pv-fi"><input type="checkbox" value="${esc(id)}"> ${esc(id)}</label>`).join("")}</div></div>`;
      const shown = () => $$(".pv-fi", box).filter((l) => !l.hidden);
      const label = () => { const f = $("#pv-ffilter", box).value.trim(); $("#pv-addall", box).textContent = f ? `Add all ${shown().length} shown` : `Add all ${found.length}`; };
      const add = (ids) => { readRows(); ids.forEach(addModel); found = found.filter((id) => !ids.includes(id)); redrawRows(); drawFound();
        $("#pv-fetch-out", root).textContent = `${ids.length} added${found.length ? `, ${found.length} left` : ""}. Save to keep them; untick Tools or tick Sees as each model can.`; };
      $("#pv-ffilter", box).oninput = (e) => { const f = e.target.value.trim().toLowerCase(); $$(".pv-fi", box).forEach((l) => { l.hidden = !!f && !l.textContent.toLowerCase().includes(f); }); label(); };
      $("#pv-addall", box).onclick = () => add(shown().map((l) => $("input", l).value));
      $("#pv-addtick", box).onclick = () => { const ids = $$(".pv-fi input:checked", box).map((i) => i.value); if (!ids.length) { toast("Tick some first, or Add all."); return; } add(ids); };
      $("#pv-fclose", box).onclick = () => { found = []; drawFound(); };
      label();
    }
    $("#pv-test", root).onclick = async () => {
      $("#pv-tout", root).innerHTML = `<span class="muted">Asking…</span>`;
      try { const r = await api("POST", `/providers/${encodeURIComponent(p.id)}/test`, { model: $("#pv-tmodel", root).value }); p.last_test = r.test || r; $("#pv-tout", root).innerHTML = testBox(p.last_test); loadState(false); }
      catch (e) { $("#pv-tout", root).innerHTML = `<div class="err">${esc(e.message)}</div>`; }
    };
    $$(".pv-rmkey", root).forEach((b) => b.onclick = async () => {
      if (!confirm(`Remove key ${b.dataset.n} of ${p.name}? Auto-pilot can't use it until you paste it again.`)) return;
      try { const r = await api("POST", `/providers/${encodeURIComponent(p.id)}/key`, { remove: +b.dataset.n }); p.has_key = r.has_key; p.key_count = r.key_count; await loadState(false); toast("Key removed."); provModal({ ...p, models }, "details"); } catch (e) { toast(e.message); }
    });
    $("#pv-remove", root) && ($("#pv-remove", root).onclick = async () => {
      if (!confirm(`Remove ${p.name} and its saved key? Jobs that list its models skip them.`)) return;
      try { await api("DELETE", `/providers/${encodeURIComponent(p.id)}`); $("#modal").close(); await loadState(false); agentsPage(); } catch (e) { toast(e.message); }
    });
    if (tab !== "details") $(`[data-pvtab=${tab}]`, root)?.click();
  }
  const testBox = (t) => t ? `<div class="row" style="gap:8px;flex-wrap:wrap"><span class="badge ${t.ok ? "ready" : "error"}">${t.ok ? "works" : "problem"}</span><span class="muted" style="font-size:var(--size-small)">${esc(fmtWhen(t.at))} · ${esc(t.model || "")} · ${t.ms} ms${t.tokens ? ` · ${t.tokens} tokens` : ""}</span></div>
    ${t.error ? `<div class="err" style="font-size:var(--size-small);margin-top:4px">${esc(t.error)}</div>` : ""}${t.preview ? `<pre class="api-test-pre">${esc(t.preview)}</pre>` : ""}` : `<span class="muted" style="font-size:var(--size-small)">Not tested yet.</span>`;


// (2026-12-09, found adding Google AI Studio: all 50 models came in as "can't see pictures", and its speech, image and music
// models as chat models) A model's likely abilities from its id, so nobody has to tick boxes; still changeable by hand.
function guessModel(id) {
  const s = id.toLowerCase();
  if (/(tts|image|imagen|veo|lyria|transcribe|whisper|embed|aqa|robotics|computer-use|deep-research|banana|guard|moderation|rerank)/.test(s)) return { tools: false, vision: false, disabled: true };
  const vision = /(gemini|gemma-?3|gemma-?4|vision|[-_]vl\b|vl-|omni|gpt-4o|gpt-4\.1|gpt-5|claude|pixtral|llava|llama-?4|llama-3\.2-(11|90)b|qwen.*vl)/.test(s);
  return { tools: true, vision };
}
