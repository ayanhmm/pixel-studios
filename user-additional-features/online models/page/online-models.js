// ---- The online models add-on's page part (2027-01-01): models at a company's own computers, answered with your key. What can
// be connected comes from the add-on's folders (S.config.online_models); what is connected is listed with the other models
// (S.local_models, online: true), so a voice card offers both. The key is only ever sent to the studio, never shown again.
const omOffered = () => S.config?.online_models || [];
const omMine = () => (S.local_models || []).filter((x) => x.online);
const omWord = (x) => x.has_key ? `<span class="badge ready">connected</span>` : `<span class="badge error">no key</span>`;
const omPic = (x, size) => modelPic(x, x.role === "voice" ? "mic" : "chip", size);   // its logo
let OM_LINE = { text: "", style: "", voice: "" };   // what was last typed to try, kept while the page is open

// ---- ＋ Create → Agents: a row for each, on its own page or folded under "For other pages"
function omRow(d) {
  return `<div class="lm-q">${omPic(d)}
    <span class="lm-q-text"><span><b>${esc(d.name)}</b> ${help(d.about, { label: `About ${d.name}` })}</span><span class="lm-q-facts muted">online · ${d.has_shared_key ? `uses your ${esc(d.company)} key` : "needs your key"}${d.not_confirmed ? " · not confirmed yet" : ""}</span></span>
    <button type="button" class="small" data-om="${esc(d.id)}" aria-label="${d.connected ? "Open" : "Connect"} ${esc(d.name)}">${d.connected ? "Open" : "Connect"}</button></div>`;
}
// (2027-01-01) what a model works on: its "media" (a scorer of videos, a remover for pictures); without any, pictures
const omMedia = (d) => [].concat(d.media || "image");
const omFits = (d, kind) => d.show_in === kind && (!CONN_MEDIUM || omMedia(d).includes(CONN_MEDIUM));
function omRows(kind) {
  const all = omOffered(), here = all.filter((d) => omFits(d, kind)), others = all.filter((d) => !here.includes(d));
  return `${here.length ? `<div class="lm-qs om-qs">${here.map(omRow).join("")}</div>` : `<p class="muted lm-none">None for this page yet.</p>`}
    ${others.length ? `<details class="ep-sec cn-more om-others"><summary>For other pages</summary><div class="ep-body lm-qs">${others.map(omRow).join("")}</div></details>` : ""}`;
}
const omWireRows = (root, kind) => $$("[data-om]", root).forEach((b) => b.onclick = () => {
  const d = omOffered().find((x) => x.id === b.dataset.om), x = omMine().find((y) => y.from === d.id);
  if (x) omOpen(x.id); else omConnect(d, kind);
});

// (2027-01-01) models that make something you keep are made from their card's Make tab, never tested (each is paid)
const OM_MAKERS = ["video-maker", "clipper", "music", "render"];
const omMakes = (d) => OM_MAKERS.includes(d.role) || (d.role === "cutout" && omMedia(d).includes("video"));

// ---- Trying a voice: the same boxes while connecting and on its card; any other model gets one small test
function omTry(d) {
  if (omMakes(d)) return `<p class="muted">It makes something you keep, so it isn't tested here: make it from its card's Make tab once it's added. Its cost shows before anything is made.</p>`;
  if (d.role !== "voice") return omTest(d);
  if (!d.voices?.length) return `<p class="muted">Its voices come from your ${esc(d.company)} account: add it with your key, then try them on its card.</p>`;
  return `<label for="om-text">Words</label><textarea id="om-text" rows="3" placeholder="Write a line to hear it">${esc(OM_LINE.text)}</textarea>
    <div class="cn-two"><div class="cn-f"><label for="om-style">How to say it</label><input id="om-style" maxlength="300" placeholder="frightened, whispering" value="${esc(OM_LINE.style)}"></div>
      <div class="cn-f"><label for="om-voice">Voice</label><select id="om-voice">${d.voices.map((v) => `<option value="${esc(v)}" ${v === OM_LINE.voice ? "selected" : ""}>${esc(v)}${d.voice_says?.[v] ? ` · ${esc(d.voice_says[v].toLowerCase())}` : ""}</option>`).join("")}</select></div></div>
    <div class="row om-go-row"><button type="button" class="small om-go">Make the voice</button><span class="muted om-say" aria-live="polite"></span></div>
    <div class="om-out" hidden><audio controls></audio><button type="button" class="ghost small om-keep">Save to Library</button></div>`;
}
function omTest(d) {
  const words = ["image", "score", "embedder"].includes(d.role);
  return `${words ? `<label for="om-text">Words</label><textarea id="om-text" rows="2" placeholder="${d.role === "image" ? "A red apple on a wooden table" : "A short test"}"></textarea>` : ""}
    <p class="muted om-small">${esc(omTestSays(d))}</p>
    <div class="row om-go-row"><button type="button" class="small om-go">Send a small test</button><span class="muted om-say" aria-live="polite"></span></div>
    <div class="om-out" hidden><img class="om-test-pic" alt="What it made"></div>`;
}
const omTestSays = (d) => ({ timing: "It sends a second of silence and shows what comes back.", cutout: "It sends a small picture of a red circle to cut out.",
  score: "It asks for a score of the words.", embedder: "It asks for the numbers of the words.", image: "It asks for one picture." })[d.role] || "It sends one small request.";
function omWireTry(root, from, more) {
  if (!$("#om-voice", root)) return omWireTest(root, from, more);
  const say = $(".om-say", root), out = $(".om-out", root), go = $(".om-go", root), keep = $(".om-keep", root);
  const typed = () => { OM_LINE = { text: $("#om-text", root).value, style: $("#om-style", root).value, voice: $("#om-voice", root).value }; return OM_LINE; };
  let made = null;
  go.onclick = async () => {
    const line = { ...typed() };
    go.disabled = true; say.className = "muted om-say"; say.textContent = "Making it…"; out.hidden = true;
    const r = await fetch("/api/online-models/try", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ from, ...line, ...more() }) }).catch(() => null);
    const d = r ? await r.json().catch(() => ({})) : {};
    go.disabled = false;
    if (!r?.ok) { say.className = "err om-say"; say.textContent = d.error || "The studio didn't answer. Try again."; return; }
    say.textContent = ""; made = { ...line, audio: d.audio }; out.hidden = false; keep.disabled = false; keep.textContent = "Save to Library";
    const player = $("audio", out); player.src = d.audio; player.play().catch(() => {});
  };
  keep.onclick = async () => {
    keep.disabled = true;
    const file = new File([await (await fetch(made.audio)).blob()], "voice.wav", { type: "audio/wav" });
    const name = `${made.voice}: ${short(made.text.trim(), 50)}`;
    const a = await upload(`audio/upload?kind=voice&tags=${encodeURIComponent("generated voice")}&name=${encodeURIComponent(name)}`, file).catch(() => null);
    keep.disabled = !!a; if (a) { keep.textContent = "Saved"; toast(`Saved “${name}” to Library → Audio`); refresh(true); }
  };
}
function omWireTest(root, from, more) {
  const go = $(".om-go", root), say = $(".om-say", root), out = $(".om-out", root);
  if (!go) return;
  go.onclick = async () => {
    go.disabled = true; say.className = "muted om-say"; say.textContent = "Asking…"; out.hidden = true;
    const r = await fetch("/api/online-models/try", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ from, text: $("#om-text", root)?.value || "", ...more() }) }).catch(() => null);
    const d = r ? await r.json().catch(() => ({})) : {};
    go.disabled = false;
    if (!r?.ok) { say.className = "err om-say"; say.textContent = d.error || "The studio didn't answer. Try again."; return; }
    say.className = "ok om-say"; say.textContent = d.said || (d.image ? "It answered with a picture." : "It answered.");
    if (d.image) { $("img", out).src = d.image; out.hidden = false; }
  };
}
const omModelPick = (d, now) => `<select id="om-model">${d.models.map((m) => `<option value="${esc(m.id)}" ${m.id === now ? "selected" : ""}>${esc(m.name)}</option>`).join("")}</select>`;
const omKeyBox = (label) => `<label for="om-key">${label}</label><input id="om-key" type="password" autocomplete="off" spellcheck="false" maxlength="400" placeholder="Paste it here">`;
const omKnow = (d) => `<div class="alert warn om-know">${esc(d.privacy)} ${esc(d.money)}</div>`;
// (2027-01-01) "Before you connect": price, free limit, commercial use and data use, each as read on the company's own page
function omFacts(d) {
  const f = d.facts;
  if (!f) return omKnow(d);
  const row = (k, label) => f[k] ? `<div class="om-fact"><b>${label}</b> <span>${esc(f[k])}</span></div>` : "";
  const when = new Date(`${f.checked}T12:00:00Z`).toLocaleDateString(undefined, { day: "numeric", month: "short", year: "numeric" });
  const links = Object.entries(f.links || {}).map(([k, u]) => `<a href="${esc(u)}" target="_blank" rel="noopener">${esc({ price: "Prices", terms: "Terms", data: "Privacy" }[k] || k)} ↗</a>`).join("");
  const copied = Object.values(f).some((v) => typeof v === "string" && /copy of/.test(v));
  return `<div class="om-facts"><h4>Before you connect</h4>${d.not_confirmed ? `<p class="om-unsure">${esc(d.not_confirmed)}</p>` : ""}${row("price", "Price")}${row("free", "Free")}${row("commercial", "For your videos")}${row("data", "Your data")}
    <p class="muted om-small">Read on ${esc(d.company)}'s own pages on ${esc(when)}.${copied ? " A fact that says “copy of” came from a stored copy of the page, on the date it gives." : ""} Prices change: check them before you spend. ${links}</p></div>`;
}
const omFields = (d, saved = {}) => (d.fields || []).map((f) => `<label for="om-f-${esc(f.id)}">${esc(f.name)}</label>
  <input id="om-f-${esc(f.id)}" data-om-field="${esc(f.id)}" autocomplete="off" spellcheck="false" maxlength="200" value="${esc(saved[f.id] || "")}" placeholder="${esc(f.hint)}">`).join("");
const omFieldsOf = (root) => Object.fromEntries($$("[data-om-field]", root).map((i) => [i.dataset.omField, i.value.trim()]));

// ---- Connecting one: its key, a line to try, then Add
function omConnect(d, kind) {
  modal(`<button type="button" class="ghost small om-back">‹ All models</button>
    <h2 class="lm-one">${omPic(d, 36)} ${esc(d.name)}</h2><p class="muted">${esc(d.about)}.</p>
    <div class="cn-sec"><h3>Your key</h3><p class="muted om-small">Use a key made for this. <a href="${esc(d.keys_at)}" target="_blank" rel="noopener">Get one from ${esc(d.company)} ↗</a></p>
      ${d.has_shared_key ? `<p class="muted om-small">It uses the ${esc(d.company)} key you already added. Paste one here only to change it.</p>` : ""}
      ${omKeyBox("Key")}${omFields(d)}<label for="om-model">Model</label>${omModelPick(d)}${omFacts(d)}</div>
    <div class="cn-sec"><h3>${omMakes(d) ? "Making" : "Try it first"}</h3>${omTry(d)}</div>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Add</button></div>`,
  async () => {
    const x = await call("POST", "online-models", { from: d.id, key: $("#om-key").value, model: $("#om-model").value, fields: omFieldsOf($("#modal-body")) }).catch(() => null);
    if (!x) return false;
    toast(d.role === "voice" ? `${d.name} added: pick it on a voice card` : omMakes(d) ? `${d.name} added: make things from its card` : `${d.name} added: pick it where it's used`);
    await refresh(true);
  }, { cls: "wide" });
  const root = $("#modal-body");
  $(".om-back", root).onclick = () => addConnection(kind, CONN_MEDIUM, "local");
  omWireTry(root, d.id, () => ({ key: $("#om-key", root).value, model: $("#om-model", root).value, fields: omFieldsOf(root) }));
}

// ---- Its section on a Connections page, and its card
function omSection(kind) {
  // (2027-01-01) one of his own that scores or cuts out shows on the page of what it works on; the rest only on a kind's own page
  const here = omMine().filter((x) => omFits(x, kind));
  return !here.length ? "" : connTitleRow("Online models", "with your key", help("connections.add.online", { label: "About online models" }))
    + connCards(here.map((x) => `<button type="button" class="site-tile lm-tile" data-om-tile="${esc(x.id)}">${omPic(x)}<span class="st-name">${esc(x.name)}</span>${omWord(x)}<span class="st-used">${x.own ? esc(x.company) : x.voices ? `${x.voices.length} voices` : esc(x.company)}</span></button>`));
}
const omWire = () => $$("[data-om-tile]").forEach((b) => b.onclick = () => omOpen(b.dataset.omTile));
function omOpen(id) {
  const x = omMine().find((y) => y.id === id);
  if (!x) return;
  if (x.own) return omOwnOpen(x);
  const pane = (k, html) => `<div data-ompane="${k}" ${k === "test" ? "" : "hidden"}>${html}</div>`;
  modal(`<h2 class="lm-one">${omPic(x, 36)} ${esc(x.name)} ${omWord(x)}</h2>
    ${tabBar([omMakes(x) ? ["test", "Make"] : ["test", "Test"], ["notes", "Usage notes"], ["settings", "Settings"], ["remove", "Remove"]], "test", { attr: "omtab", cls: "lm-tabs", label: x.name })}
    ${pane("test", omMakes(x) ? omMake(x) : omTry(x))}
    ${pane("notes", usageNotesBox(x))}
    ${pane("settings", `<label for="om-model">Model</label>${omModelPick(x, x.model)}
      ${x.fields?.length ? `${omFields(x, x.saved_fields)}<button type="button" class="small om-savefields">Save</button>` : ""}
      ${omKeyBox("New key")}<div class="row om-go-row"><button type="button" class="small om-newkey">Change the key</button><a href="${esc(x.keys_at)}" target="_blank" rel="noopener">Your keys ↗</a><a href="${esc(x.limits_at)}" target="_blank" rel="noopener">Your limits ↗</a></div>${omLimitsBox()}${omFacts(x)}`)}
    ${pane("remove", `<p class="muted">Takes it out of Connections and deletes its key from this computer. Voices already made stay. A voice card that names it can't speak until you pick another.</p>
      <button type="button" class="danger small om-del">Remove from Connections</button>`)}
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {}, { cls: "wide", nodirty: true });
  const root = $("#modal-body"), save = (body) => call("POST", `online-models/${encodeURIComponent(id)}`, body);
  wireTabBar(root, "omtab", () => {}, { panes: ["[data-ompane]", "data-ompane"] });
  omLimitsWire(root, x);
  if (omMakes(x)) omWireMake(root, x); else omWireTry(root, x.from, () => ({ model: $("#om-model", root).value }));
  $(".om-savefields", root)?.addEventListener("click", () => save({ fields: omFieldsOf($("[data-ompane=settings]", root)) }).then(() => toast("Saved")).catch(() => {}));
  usageNotesWire($("[data-ompane=notes]", root), x, (text) => save({ usage_notes: text }));
  $("#om-model", root).onchange = (e) => save({ model: e.target.value }).then(() => toast("Saved")).catch(() => {});
  $(".om-newkey", root).onclick = () => save({ key: $("#om-key", root).value }).then(() => { $("#om-key", root).value = ""; toast("Key changed"); }).catch(() => {});
  $(".om-del", root).onclick = () => { if (confirm(`Remove “${x.name}” from Connections? Its key is deleted from this computer.`)) call("DELETE", `online-models/${encodeURIComponent(id)}`).then(() => $("#modal").close()).catch(() => {}); };
}
// ---- (2027-01-01) the Make tab: what it will cost first, then Make; what comes back waits a day to be saved to the Library
function omMake(x) {
  const res = Object.keys(x.rates?.[x.model]?.per_second || {}).filter((r) => r !== "*");
  const box = {
    "video-maker": `<label for="om-prompt">What to make</label><textarea id="om-prompt" rows="3" maxlength="4000" placeholder="A boat on a calm lake at dawn, slow push in"></textarea>
      <div class="cn-two"><div class="cn-f"><label for="om-secs">Seconds</label><input id="om-secs" type="number" min="1" max="15" value="${x.rates?.[x.model]?.default_seconds || 5}"></div>
      ${res.length ? `<div class="cn-f"><label for="om-res">Size</label><select id="om-res">${res.map((r) => `<option ${r === x.rates[x.model].default_resolution ? "selected" : ""}>${esc(r)}</option>`).join("")}</select></div>` : ""}
      <div class="cn-f"><label for="om-aspect">Shape</label><select id="om-aspect"><option value="9:16">Tall 9:16</option><option value="16:9">Wide 16:9</option></select></div></div>
      <label for="om-pic">Start from a picture (optional)</label><input id="om-pic" type="file" accept="image/png,image/jpeg">`,
    music: `<label for="om-prompt">What to make</label><textarea id="om-prompt" rows="3" maxlength="4000" placeholder="Calm flute over soft strings, slow"></textarea>
      <div class="cn-two"><div class="cn-f"><label for="om-secs">Seconds</label><input id="om-secs" type="number" min="3" max="600" value="30"></div>
      <div class="cn-f"><label class="check"><input id="om-instr" type="checkbox" checked> No singing</label></div></div>`,
    clipper: `<label for="om-url">The long video's address</label><input id="om-url" type="url" maxlength="2000" placeholder="https://… or a YouTube address">`,
    // (2027-01-01, the owner's answer) fal reads the video from the web: the studio doesn't upload yours for it, so it asks for a link
    cutout: `<label for="om-url">The video's address</label><input id="om-url" type="url" maxlength="2000" placeholder="https://…">
      <p class="muted om-small">${esc(x.company)} reads the video from a public https link, so the studio doesn't upload yours. Put it somewhere anyone with the link can open it, then paste the link here.</p>`,
    render: `<label for="om-json">${esc(x.company)}'s JSON</label><textarea id="om-json" rows="8" spellcheck="false" placeholder="{ … }"></textarea>`,
  }[x.role] || "";
  return `${box}<p class="om-cost muted" aria-live="polite"></p>
    <div class="row om-go-row"><button type="button" class="small om-make">Make it</button><span class="muted om-say" aria-live="polite"></span></div>
    <div class="om-made"></div>`;
}
function omWireMake(root, x) {
  const say = $(".om-say", root), cost = $(".om-cost", root), made = $(".om-made", root), go = $(".om-make", root);
  let pic = "";
  const ask = () => {
    const a = {};
    if ($("#om-prompt", root)) a.prompt = $("#om-prompt", root).value;
    if ($("#om-secs", root)) a.seconds = +$("#om-secs", root).value;
    if ($("#om-res", root)) a.resolution = $("#om-res", root).value;
    if ($("#om-aspect", root)) a.aspect = $("#om-aspect", root).value;
    if ($("#om-instr", root)) a.instrumental = $("#om-instr", root).checked;
    if ($("#om-url", root)) a.video_url = $("#om-url", root).value.trim();
    if ($("#om-json", root)) { try { a.json = JSON.parse($("#om-json", root).value || "null"); } catch { a.json = null; } }
    if (pic) a.image = pic;
    return a;
  };
  const path = `online-models/${encodeURIComponent(x.id)}/make`;
  const price = async () => {
    const r = await fetch(`/api/${path}`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ ...ask(), estimate: true }) }).catch(() => null);
    const d = r?.ok ? await r.json().catch(() => ({})) : {};
    cost.textContent = d.cost ? `${d.cost} ${x.company} charges your account when you press Make it.` : x.facts?.free?.startsWith("Yes") ? "" : `${x.company} may charge for this: see Settings for its prices.`;
  };
  $$("input, select", root).forEach((i) => i.addEventListener("change", price));
  $("#om-pic", root)?.addEventListener("change", (e) => { const f = e.target.files[0]; if (!f) { pic = ""; return; } const rd = new FileReader(); rd.onload = () => { pic = rd.result; }; rd.readAsDataURL(f); });
  price();
  go.onclick = async () => {
    go.disabled = true; say.className = "muted om-say"; say.textContent = "Making it… this can take a few minutes."; made.innerHTML = "";
    const r = await fetch(`/api/${path}`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(ask()) }).catch(() => null);
    const d = r ? await r.json().catch(() => ({})) : {};
    go.disabled = false;
    if (!r?.ok) { say.className = "err om-say"; say.textContent = d.error || "The studio didn't answer. Try again."; return; }
    say.className = "ok om-say"; say.textContent = d.files.length > 1 ? `${d.files.length} clips made. They wait a day to be saved.` : "Made. It waits a day to be saved.";
    made.innerHTML = d.files.map((f, i) => `<div class="om-made-one" data-made="${esc(f.name)}"><span class="om-made-name">${esc(f.title || `${x.name} ${i + 1}`)}${f.seconds ? ` · ${Math.round(f.seconds)} s` : ""}</span>
      <button type="button" class="ghost small om-see">${f.type.startsWith("audio/") ? "Listen" : "Watch"}</button><button type="button" class="small om-save">Save to Library</button></div>`).join("");
    $$(".om-made-one", made).forEach((row) => {
      const name = row.dataset.made, file = d.files.find((f) => f.name === name);
      $(".om-see", row).onclick = async () => {
        const got = await call("GET", `online-models/made/${encodeURIComponent(name)}`).catch(() => null);
        if (!got) return;
        $(".om-player", row)?.remove();
        row.insertAdjacentHTML("beforeend", file.type.startsWith("audio/") ? `<audio class="om-player" controls src="${got.data}"></audio>` : `<video class="om-player" controls playsinline src="${got.data}"></video>`);
      };
      $(".om-save", row).onclick = async (e) => {
        e.target.disabled = true;
        const v = await call("POST", `online-models/made/${encodeURIComponent(name)}/save`, { name: file.title || `${x.name}: ${short(ask().prompt || "made online", 40)}` }).catch(() => null);
        if (v) { e.target.textContent = "Saved"; toast(`Saved to Library → ${file.type.startsWith("audio/") ? "Audio" : "Videos"}`); refresh(true); } else e.target.disabled = false;
      };
    });
  };
}
ADDONS["online-models"] = { section: omSection, wire: omWire, rows: omRows, wireRows: omWireRows, wireOwn: (root, kind) => omOwnWire(root, kind) };
