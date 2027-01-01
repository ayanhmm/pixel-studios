// ---- "Any other online model" (2027-01-01, the owner): one he adds himself, at a web address, with his key. The row sits under
// Your own model on the Agents tab of ＋ Create (the studio puts it there: connections/online-models.js); the form needs a Test
// that worked, with exactly what is typed, before Add. The key belongs to the address: a new address needs the key again.
const omOwnCfg = () => S.config?.own_online_models || { formats: [], roles: [] };
const omRoleName = (id) => omOwnCfg().roles.find((r) => r.id === id)?.name || id;
const omOwnRoleFor = (kind) => (omOwnCfg().roles.find((r) => r.show_in === kind) || omOwnCfg().roles[0] || {}).id || "";
const OM_MEDIA = [["image", "Pictures"], ["video", "Videos"], ["audio", "Sounds"]];
const omMediaRole = (role) => role === "score" || role === "cutout";
// The boxes, as typed; x is the saved one on its card
function omOwnFields(x, kind) {
  const role = x?.role || omOwnRoleFor(kind), media = x?.media?.[0] || CONN_MEDIUM || "image";
  return `<label for="om-own-name">Name</label><input id="om-own-name" maxlength="60" required value="${esc(x?.name || "")}" placeholder="What you call it">
    <div class="cn-two"><div class="cn-f"><label for="om-own-role">What it does</label><select id="om-own-role">${omOwnCfg().roles.map((r) => `<option value="${esc(r.id)}" ${r.id === role ? "selected" : ""}>${esc(r.name)}</option>`).join("")}</select></div>
      <div class="cn-f om-own-media" ${omMediaRole(role) ? "" : "hidden"}><label for="om-own-media">Works on</label><select id="om-own-media">${OM_MEDIA.map(([k, n]) => `<option value="${k}" ${k === media ? "selected" : ""}>${n}</option>`).join("")}</select></div></div>
    <label for="om-own-address">Web address</label><input id="om-own-address" type="url" inputmode="url" spellcheck="false" maxlength="300" required value="${esc(x?.address || "")}" placeholder="https://api.example.com/v1">
    <label for="om-key">${x ? "New key" : "Key"}</label><input id="om-key" type="password" autocomplete="off" spellcheck="false" maxlength="400" placeholder="${x ? "Only to change it, or with a new address" : "Paste it here"}">
    <div class="cn-two"><div class="cn-f"><label for="om-own-model">Model name</label><input id="om-own-model" maxlength="200" spellcheck="false" value="${esc(x?.model || "")}" placeholder="As the company writes it"></div>
      <div class="cn-f"><label for="om-own-format">Request format</label><select id="om-own-format"></select></div></div>
    <p class="muted om-small om-own-about"></p>
    <div class="om-own-voices" hidden><label for="om-own-voices">Its voices</label><input id="om-own-voices" maxlength="2000" spellcheck="false" value="${esc((x?.voices || []).join(", "))}" placeholder="alloy, verse"></div>
    <div class="alert warn om-know">The key goes only to the address above, never anywhere else. What the model is asked goes to that company: its own terms say what it does with it, and what it costs.</div>`;
}
const omOwnTyped = (root) => {
  const role = $("#om-own-role", root).value;
  return { name: $("#om-own-name", root).value, role, address: $("#om-own-address", root).value.trim(), model: $("#om-own-model", root).value,
    format: $("#om-own-format", root).value, voices: $("#om-own-voices", root).value, ...(omMediaRole(role) ? { media: [$("#om-own-media", root).value] } : {}) };
};
// The formats that can do the chosen role; the voices box only for a voice
function omOwnRoleChanged(root, keep) {
  const role = $("#om-own-role", root).value, sel = $("#om-own-format", root), now = keep || sel.value;
  const fit = omOwnCfg().formats.filter((f) => f.roles.includes(role));
  sel.innerHTML = fit.map((f) => `<option value="${esc(f.id)}" ${f.id === now ? "selected" : ""}>${esc(f.name)}</option>`).join("");
  const f = fit.find((x) => x.id === sel.value) || fit[0];
  $(".om-own-about", root).textContent = f ? f.about : "";
  $(".om-own-voices", root).hidden = role !== "voice";
  if (role === "voice" && !$("#om-own-voices", root).value) $("#om-own-voices", root).value = f?.id === "openai" ? "alloy" : "";
  $(".om-own-media", root).hidden = !omMediaRole(role);
}
const omOwnTestBox = () => `<div class="row om-go-row"><button type="button" class="small om-own-test">Test</button><span class="muted om-say" aria-live="polite"></span></div>
    <div class="om-out" hidden><audio controls hidden></audio><img class="om-own-pic" alt="What it made" hidden></div>`;
// Test: a small request of its role, nothing kept. onDone(ok) tells the form whether Add may be pressed.
function omOwnWireTest(root, id, onDone) {
  const go = $(".om-own-test", root), say = $(".om-say", root), out = $(".om-out", root);
  go.onclick = async () => {
    go.disabled = true; say.className = "muted om-say"; say.textContent = "Testing…"; out.hidden = true;
    const typed = omOwnTyped(root);
    const r = await fetch("/api/online-models/try", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ own: typed, key: $("#om-key", root).value, ...(id ? { id } : {}) }) }).catch(() => null);
    const d = r ? await r.json().catch(() => ({})) : {};
    go.disabled = false;
    if (!r?.ok) { say.className = "err om-say"; say.textContent = d.error || "The studio didn't answer. Try again."; onDone?.(null); return; }
    say.textContent = d.said || "It works.";
    const player = $("audio", out), pic = $(".om-own-pic", out);
    player.hidden = !d.audio; pic.hidden = !d.image; out.hidden = !d.audio && !d.image;
    if (d.audio) { player.src = d.audio; player.play().catch(() => {}); }
    if (d.image) pic.src = d.image;
    onDone?.(JSON.stringify([typed, $("#om-key", root).value]));
  };
}
// ＋ Create → Agents → Your own model → Any other online model
function omOwnAdd(kind) {
  let passed = "";
  modal(`<button type="button" class="ghost small om-back">‹ All models</button>
    <h2 class="lm-one"><span class="lm-q-ic" aria-hidden="true">${lineIcon("globe", 32)}</span> Any other online model</h2><p class="muted">A model at a company's own computers, asked at its web address with your key.</p>
    <div class="cn-sec">${omOwnFields(null, kind)}</div>
    <div class="cn-sec"><h3>Test it first</h3>${omOwnTestBox()}</div>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save" class="om-own-add" disabled>Add</button></div>`,
  async () => {
    const root = $("#modal-body"), x = await call("POST", "online-models", { own: omOwnTyped(root), key: $("#om-key", root).value }).catch(() => null);
    if (!x) return false;
    toast(`${x.name} added`);
    await refresh(true);
  }, { cls: "wide" });
  const root = $("#modal-body"), add = $(".om-own-add", root);
  const now = () => JSON.stringify([omOwnTyped(root), $("#om-key", root).value]);
  $(".om-back", root).onclick = () => addConnection(kind, CONN_MEDIUM, "local");
  $("#om-own-role", root).onchange = () => { omOwnRoleChanged(root); add.disabled = passed !== now(); };
  $("#om-own-format", root).onchange = () => omOwnRoleChanged(root);
  root.addEventListener("input", () => { add.disabled = passed !== now(); add.title = add.disabled ? "Test it first, with what is typed now" : ""; });
  omOwnRoleChanged(root);
  add.title = "Test it first, with what is typed now";
  omOwnWireTest(root, "", (ok) => { passed = ok || ""; add.disabled = passed !== now(); add.title = add.disabled ? "Test it first, with what is typed now" : ""; });
}
// Its card: Test, Usage notes, Settings (the same boxes), Remove
function omOwnOpen(x) {
  const pane = (k, html) => `<div data-ompane="${k}" ${k === "test" ? "" : "hidden"}>${html}</div>`;
  modal(`<h2 class="lm-one">${omPic(x, 36)} ${esc(x.name)} ${omWord(x)}</h2><p class="muted">${esc(omRoleName(x.role))} · ${esc(x.company)}</p>
    ${tabBar([["test", "Test"], ["notes", "Usage notes"], ["settings", "Settings"], ["remove", "Remove"]], "test", { attr: "omtab", cls: "lm-tabs", label: x.name })}
    ${pane("test", `<p class="muted om-small">One small request with the saved key. What you change on Settings is tested there first.</p><div class="om-own-saved">${omOwnTestBox()}</div>`)}
    ${pane("notes", usageNotesBox(x))}
    ${pane("settings", `${omOwnFields(x)}${omOwnTestBox()}<div class="row om-go-row"><button type="button" class="small om-own-save">Save</button></div>${omLimitsBox()}`)}
    ${pane("remove", `<p class="muted">Takes it out of Connections and deletes its key from this computer. What it made stays. Anything that names it can't use it until you pick another.</p>
      <button type="button" class="danger small om-del">Remove from Connections</button>`)}
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {}, { cls: "wide", nodirty: true });
  const root = $("#modal-body"), settings = $("[data-ompane=settings]", root), save = (body) => call("POST", `online-models/${encodeURIComponent(x.id)}`, body);
  wireTabBar(root, "omtab", () => {}, { panes: ["[data-ompane]", "data-ompane"] });
  omLimitsWire(root, x);
  // the Test tab asks with what is saved: the settings' boxes as they were drawn
  const saved = { name: x.name, role: x.role, address: x.address, model: x.model, format: x.format, voices: (x.voices || []).join(", "), ...(x.media ? { media: x.media } : {}) };
  const t = $(".om-own-saved", root), go = $(".om-own-test", t), say = $(".om-say", t), out = $(".om-out", t);
  go.onclick = async () => {
    go.disabled = true; say.className = "muted om-say"; say.textContent = "Testing…"; out.hidden = true;
    const r = await fetch("/api/online-models/try", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ own: saved, id: x.id }) }).catch(() => null);
    const d = r ? await r.json().catch(() => ({})) : {};
    go.disabled = false;
    if (!r?.ok) { say.className = "err om-say"; say.textContent = d.error || "The studio didn't answer. Try again."; return; }
    say.textContent = d.said || "It works.";
    const player = $("audio", out), pic = $(".om-own-pic", out);
    player.hidden = !d.audio; pic.hidden = !d.image; out.hidden = !d.audio && !d.image;
    if (d.audio) { player.src = d.audio; player.play().catch(() => {}); }
    if (d.image) pic.src = d.image;
  };
  usageNotesWire($("[data-ompane=notes]", root), x, (text) => save({ usage_notes: text }));
  $("#om-own-role", settings).onchange = () => omOwnRoleChanged(settings);
  $("#om-own-format", settings).onchange = () => omOwnRoleChanged(settings);
  omOwnRoleChanged(settings, x.format);
  omOwnWireTest(settings, x.id);
  $(".om-own-save", settings).onclick = () => {
    const key = $("#om-key", settings).value, body = { ...omOwnTyped(settings), ...(key ? { key } : {}) };
    save(body).then(() => { $("#om-key", settings).value = ""; toast("Saved"); }).catch(() => {});
  };
  $(".om-del", root).onclick = () => { if (confirm(`Remove “${x.name}” from Connections? Its key is deleted from this computer.`)) call("DELETE", `online-models/${encodeURIComponent(x.id)}`).then(() => $("#modal").close()).catch(() => {}); };
}
const omOwnWire = (root, kind) => { const b = $(".om-own-go", root); if (b) b.onclick = () => omOwnAdd(kind); };
