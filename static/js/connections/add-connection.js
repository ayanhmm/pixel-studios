// ---- Connections → ＋ Create: one window for everything a Connections page can hold (2026-12-30, owner: "merge … 'Add a locally hosted
// tool or model' button into … 'Create' - the latter will now have multiple tabs"): Website, Open API, Quick setup and Your own model.
// The last two are the locally hosted models add-on's, through its addTabs(kind) → [{key, icon, label, html, wire(pane), save(fd)}];
// without the add-on both tabs stay and say who to ask. A website and an open API are one form, so what is typed stays when you switch.
// Only the open tab's boxes count: the others stand in a disabled <fieldset>.
const cnField = (label, input, what = "") => `<div class="cn-f"><label>${label}${what ? " " + help(what, { label: `About ${label}` }) : ""}</label>${input}</div>`;
const CN_HELP = "Website: a page you open and use, free or paid. Open API: a free service the studio asks directly, with no account. Quick setup: models the studio already knows how to run; nothing is downloaded until you say so. Your own model: any other tool or model on this computer.";
function siteForm(st, x) {
  const kind = siteKind(st), works = ["scoring", "background-removal"].includes(kind), api = st.type === "api";
  const pick = (name, label, opts) => `<select name="${name}" aria-label="${label}">${opts}</select>`;
  return `${x ? cnField("Type", pick("type", "Type", `<option value="website" ${api ? "" : "selected"}>Website</option><option value="api" ${api ? "selected" : ""}>Open API</option>`), "A website is a page you open and use. An open API is a free service asked directly, with no account.") : `<input type="hidden" name="type" value="${api ? "api" : "website"}">`}
    <div class="cn-sec"><div class="cn-two">
      ${cnField("Name", `<input name="name" aria-label="Name" required value="${esc(st.name)}" ${x ? "readonly" : ""} placeholder="My favourite generator">`)}
      ${cnField("Address", `<input name="url" aria-label="Address" required type="url" pattern="https?://.+" value="${esc(st.url)}">`, "The page the studio opens. For an open API, its documentation.")}
      ${cnField("Kind", pick("kind", "Kind", SITE_KINDS.map((k) => `<option value="${k}" ${kind === k ? "selected" : ""}>${SITE_KIND_WHAT[k]}</option>`).join("")), "It decides which Connections page it is on.")}
      <div class="site-media cn-f" ${works ? "" : "hidden"}><label>Works on</label>${pick("media", "Works on", Object.entries(MEDIUM_WORD).map(([k, l]) => `<option value="${k}" ${siteMedia(st)[0] === k ? "selected" : ""}>${l[0].toUpperCase() + l.slice(1)}</option>`).join(""))}</div>
      ${cnField("Plan", pick("plan", "Plan", ["free", "free + paid", "paid"].map((p) => `<option ${p === (st.plan || "free + paid") ? "selected" : ""}>${p}</option>`).join("")))}
      <div class="api-only cn-f" ${api ? "" : "hidden"}><label>Test address ${help("A small search that answers quickly, for its Test button. Left empty, the address above is used.", { label: "About Test address" })}</label><input name="test" aria-label="Test address" type="url" value="${esc(st.test || "")}" placeholder="https://api.example.org/search?q=cat"></div></div>
      ${cnField("Notes", `<textarea name="note" aria-label="Notes" rows="2" placeholder="Price, credits, watermark, what it's good at">${esc(st.note)}</textarea>`)}</div>
    <details class="ep-sec cn-more"><summary>Downloads</summary><div class="ep-body">
      ${cnField("Extra download domains", `<input name="domains" aria-label="Extra download domains" value="${esc((st.domains || []).join(", "))}" placeholder="cdn.example-video.com">`, "Only needed when the site's files come from another domain than its address and its downloads stay waiting. In Finder, the file's Get Info shows it under Where from. Separate several with commas.")}</div></details>
    <div class="row window-buttons cn-end">${x ? `<button type="button" class="danger" id="site-del">Remove</button><span class="grow"></span>` : ""}
      <button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save</button></div>`;
}
const siteStart = (kind, medium) => ({ name: "", url: "https://", note: "", domains: [], plan: "free + paid", kind, type: "website", ...(medium ? { media: [medium] } : {}) });
async function saveSite(fd, x) {
  const body = Object.fromEntries(fd);
  if (x) body.id = x.id;
  if (!["scoring", "background-removal"].includes(body.kind)) delete body.media;
  const page = connPageOf(body);   // show it in its own part of Connections
  const was = x && { id: x.id, name: x.name, url: x.url, note: x.note || "", plan: x.plan, kind: siteKind(x), type: x.type || "website", test: x.test || "", domains: (x.domains || []).join(", "), ...(x.media ? { media: x.media } : {}) };   // (code review 2026-12-08 #7) its "Works on" too
  let sid = x?.id;
  const saved = await act(x ? `Edited the site “${x.name}”` : `Added the site “${body.name}”`,
    async () => { const d = await call("POST", "sites", sid ? { ...body, id: sid } : body); sid = d.id; return d; },
    () => x ? call("POST", "sites", was) : call("DELETE", `sites/${sid}`), addr(page)).catch(() => null);
  if (!saved) return false;
  toast(`${saved.name} saved in ${KIND_INFO[siteKind(saved)][0]}`);
  go(page);
  setTimeout(() => { const card = $(`[data-site-tile="${CSS.escape(saved.id)}"]`); card?.scrollIntoView({ block: "center" }); card?.classList.add("flash"); }, 60);
}
function wireSiteForm(root) {
  const api = (on) => { $(".api-only", root).hidden = !on; }, type = $('[name="type"]', root);
  type.addEventListener("change", () => api(type.value === "api"));
  $('[name="kind"]', root).addEventListener("change", (e) => { $(".site-media", root).hidden = !["scoring", "background-removal"].includes(e.target.value); });
  return (k) => { type.value = k; api(k === "api"); };
}
// Change one of yours
function editSite(x) {
  modal(`<h2>Edit your ${x.type === "api" ? "open API" : "website"}</h2>${siteForm(x, x)}`, (fd) => saveSite(fd, x), { cls: "wide" });
  wireSiteForm($("#modal-body"));
  $("#site-del").addEventListener("click", async () => {
    if (!confirm(`Remove "${x.name}"? It moves to Recently deleted (⚙ ▾), where you can bring it back.`)) return;
    await call("DELETE", `sites/${x.id}`).then(() => $("#modal").close()).catch(() => {});
  });
}
// The two tabs of models on this computer: the add-on's, or what stands in for them
const localAddTabs = (kind) => localModels()?.addTabs(kind) || [["quick", "effects", "Quick setup"], ["own", "folder", "Your own model"]].map(([key, icon, label]) => ({ key, icon, label,
  html: `<p class="muted no-local-models">${NO_MODELS}</p><div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="cn-ask">Who to ask</button></div>`,
  wire: (pane) => { $(".cn-ask", pane).onclick = () => needAddOn("locally-hosted-models"); } }));
function addConnection(kind, medium = "", tab = "") {
  const sites = SITE_KINDS.includes(kind), local = localAddTabs(kind);   // (Semantic index holds embedders only, no websites)
  const tabs = [...(sites ? [["website", "link", "Website"], ["api", "connections", "Open API"]] : []), ...local.map((x) => [x.key, x.icon, x.label])];
  let at = tabs.some(([k]) => k === tab) ? tab : tabs[0][0];
  modal(`<h2>Add a connection ${help(CN_HELP, { label: "About the tabs" })}</h2>
    ${tabBar(tabs.map(([k, ic, l]) => [k, `${lineIcon(ic, 18)} ${l}`]), at, { attr: "cnadd", cls: "imp-tabs cn-tabs", label: "Ways to add" })}
    ${sites ? `<fieldset class="cn-pane" data-cn="site">${siteForm(siteStart(kind, medium))}</fieldset>` : ""}
    ${local.map((x) => `<fieldset class="cn-pane" data-cn="${x.key}">${x.html}</fieldset>`).join("")}`,
  (fd) => ["website", "api"].includes(at) ? saveSite(fd) : local.find((x) => x.key === at)?.save?.(fd) ?? false, { cls: "wide", onClose: () => local.forEach((x) => x.closed?.()) });
  const root = $("#modal-body"), setType = sites && wireSiteForm($('[data-cn="site"]', root));
  const show = (k) => {
    at = k; const site = ["website", "api"].includes(k); if (site) setType(k);
    $$(".cn-pane", root).forEach((p) => { p.hidden = p.disabled = p.dataset.cn !== (site ? "site" : k); });
  };
  local.forEach((x) => x.wire?.($(`[data-cn="${x.key}"]`, root)));
  wireTabBar(root, "cnadd", show); show(at);
  showFoldedFault(root);
}
// A box that needs a look is never hidden in a closed fold
const showFoldedFault = (root) => root.addEventListener("invalid", (e) => { const d = e.target.closest("details"); if (d) d.open = true; }, true);
