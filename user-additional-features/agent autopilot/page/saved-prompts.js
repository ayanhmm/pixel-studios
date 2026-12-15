// Auto-pilot: saved prompts (/name), sending and answering.
  // ---- saved prompts (2026-12-09): /name in the chat box; {field} in a prompt's text is filled from field=value
  // (or "quoted words") after the name, or the words after it when there's one field; what's missing is asked for.
  const promptFields = (t) => [...new Set([...t.matchAll(/\{([a-z0-9_ -]{1,30})\}/gi)].map((m) => m[1]))];
  function slashHints() {
    const box = $("#ap-slash"), v = $("#ap-input")?.value || "";
    if (!box) return;
    const m = /^\/([a-z0-9-]*)$/i.exec(v.trim()), list = m ? (AP.st?.settings?.prompts || []).filter((p) => p.name.startsWith(m[1].toLowerCase())) : [];
    box.hidden = !list.length;
    box.innerHTML = list.map((p) => `<button type="button" class="ghost small" data-slash="${esc(p.name)}" data-tip="${esc(p.text)}">/${esc(p.name)}${promptFields(p.text).length ? ` <span class="muted">${esc(promptFields(p.text).map((f) => f + "=…").join(" "))}</span>` : ""}</button>`).join("");
    $$("[data-slash]", box).forEach((b) => b.onclick = () => { const i = $("#ap-input"); i.value = AP.draft = `/${b.dataset.slash} `; i.focus(); slashHints(); });
  }
  function expandSlash(text) {   // → Promise of the text to send, or null (nothing sent)
    const m = /^\/([a-z0-9-]+)(?:\s+([\s\S]*))?$/i.exec(text);
    if (!m) return Promise.resolve(text);
    const p = (AP.st?.settings?.prompts || []).find((x) => x.name === m[1].toLowerCase());
    if (!p) { toast(`No saved prompt called /${m[1]} (Rules & prompts).`); return Promise.resolve(null); }
    const fields = promptFields(p.text), rest = (m[2] || "").trim(), vals = {};
    for (const [, k, q, w] of rest.matchAll(/([a-z0-9_-]+)=(?:"([^"]*)"|(\S+))/gi)) { const f = fields.find((x) => x.toLowerCase() === k.toLowerCase()); if (f) vals[f] = q ?? w; }
    if (fields.length === 1 && !Object.keys(vals).length && rest) vals[fields[0]] = rest;
    const fill = (v) => fields.reduce((t, f) => t.split(`{${f}}`).join(v[f]), p.text);
    const missing = fields.filter((f) => !vals[f]);
    if (!missing.length) return Promise.resolve(fill(vals));
    return new Promise((done) => {
      let sent = false;
      modal(`<h2>/${esc(p.name)}</h2><div class="muted" style="font-size:12px;margin-bottom:8px">${esc(p.text)}</div>
        ${fields.map((f, i) => `<label for="sp-${i}">${esc(f)}</label><input id="sp-${i}" name="f${i}" value="${esc(vals[f] || "")}" required ${i === fields.indexOf(missing[0]) ? "autofocus" : ""}>`).join("")}
        <div class="row" style="margin-top:14px;justify-content:flex-end;gap:6px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="ok">Send</button></div>`,
        (fd) => { fields.forEach((f, i) => { vals[f] = String(fd.get(`f${i}`) || "").trim(); }); sent = true; done(fill(vals)); }, { nodirty: true, onClose: () => { if (!sent) done(null); } });
    });
  }
  async function send() {
    const input = $("#ap-input");
    const text = await expandSlash(input.value.trim());
    if (!text) return;
    if (text !== input.value.trim()) { input.value = text; AP.draft = text; }
    askNotices();
    $("#ap-send").disabled = true;
    try {
      if (!AP.cid) {
        const c = await api("POST", "/chats", { text });
        AP.draft = ""; setDraft(""); AP.cid = c.id; prefs.apChat = c.id; savePrefs();
        AP.log = []; AP.since = 0; AP.chat = null;
        if (view.page === "autopilot") { history.replaceState(null, "", addr("autopilot", c.id)); view = parseHash(); }   // (2026-12-12) the new chat's own address
        await loadState(false); apDraw(); pollChat();
      } else {
        await api("POST", `/chats/${encodeURIComponent(AP.cid)}/message`, { text, since: AP.since });
        AP.draft = ""; setDraft(""); input.value = ""; pollChat();
      }
    } catch (e) { toast(e.message); $("#ap-send") && ($("#ap-send").disabled = false); }
  }
  // true when the studio took it (review 2026-12-15 #9: a Stop that failed must give its button back)
  async function apAct(what) { try { await api("POST", `/chats/${encodeURIComponent(AP.cid)}/${what}`, {}); pollChat(); return true; } catch (e) { toast(e.message); return false; } }
  async function answer(id, how, card) {
    try {
      const a = (AP.chat?.approvals || []).find((x) => x.id === id), body = { approval: id, how, since: AP.since };
      if (how === "deny") body.reason = $("[data-reason]", card)?.value.trim() || "";
      else { const args = card && editedArgs(card, a); if (args) body.args = args; }
      await api("POST", `/chats/${encodeURIComponent(AP.cid)}/answer`, body);
      delete AP.edits[id]; delete AP.reasons[id];
      pollChat();
    } catch (e) { toast(e.message); }
  }
