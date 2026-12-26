// ---- Captions & hashtags: texts you reuse (user-data/branding/library/). Any caption, description or tags box has "＃ Insert ▾".
const libList = () => S.library || [];
const LIB_SORTS = { name: ["Name A–Z", (a, b) => a.name.localeCompare(b.name)], newest: ["Newest first", (a, b) => (b.created || b.updated || "").localeCompare(a.created || a.updated || "")] };
const LIB_FILTERS = { all: ["All", () => true], mine: ["Yours", (x) => !x.demo], demo: ["Examples", (x) => !!x.demo] };
function renderLibrary(kind = "hashtags") {
  const items = libList().filter((x) => x.kind === kind), word = kind === "hashtags" ? "hashtag set" : "caption";
  // (2026-12-01) tags, like the other cards: a filter by tag, and the tags on each card
  const tf = tagFilter("lib-" + kind, items, (x) => x.tags || []);
  const ctl = cardControls("lib-" + kind, LIB_SORTS, LIB_FILTERS, tf.list, (x) => [x.name, x.text, ...(x.tags || [])].join(" "));
  const group = (kind) => ctl.list.filter((x) => x.kind === kind);
  const demos = items.filter((x) => x.demo);
  const item = (x) => `<div class="lib-card" data-lib-id="${esc(x.id)}">
    <div class="row between"><b class="lib-name">${esc(x.name)}</b><span class="row" style="gap:4px">${x.demo ? `<span class="badge" data-ct="example" data-tip="An example to show how it works: edit it or remove it">example</span>` : ""}
      ${kebab([["copy", "📋 Copy"], ["edit", "✎ Edit"], ["del", "🗑 Delete", "danger"]])}</span></div>
    <div class="lib-text" data-ct="text">${esc(x.text)}</div><div class="ct-wrap" data-ct="tags">${tagLine(x)}</div>${ctWhen(x)}
    </div>`;
  $("#main").innerHTML = `
    <div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>${kind === "hashtags" ? "Hashtags" : "Captions"}</h2>${help(kind === "hashtags" ? "Hashtag sets you reuse. Every caption, description and tags box in the studio has ＃ Insert ▾ to add one where the cursor is (in a tags box, as plain comma-separated tags). Kept in user-data/branding/library/." : "Captions and lines you reuse: sign-offs, calls to follow, whole captions. Every caption and description box in the studio has ＃ Insert ▾ to add one where the cursor is. Kept in user-data/branding/library/.")}</div>
      <span class="row" style="gap:6px">${demos.length && kind !== "caption" ? `<button type="button" class="ghost small" id="l-undemo" data-tip="Remove the ${demos.length} example ${word}s the studio started with">Remove examples</button>` : ""}
        <button type="button" class="icon-only" id="l-new" data-tip="Add a ${word}" aria-label="Add a ${word}">＋</button></span></div></div>
    ${items.length ? (tf.html || `<details class="im-filter"><summary>🏷 Filter by tag: <b>All</b></summary><div class="muted" style="font-size:var(--size-small);padding:6px 10px">No tags yet: give a ${word} tags with ✎ Edit (its ⋮ menu), then pick one here.</div></details>`) + ctl.html : ""}
    ${!items.length ? `<div class="empty">No ${word}s yet: press <b>＋</b> to add one.</div>`
      : !ctl.list.length ? emptyBox() : `<div class="card-grid lib-grid" data-ct-page="${kind === "caption" ? "captions" : "hashtags"}">${ctl.list.map(item).join("")}</div>`}`;
  pageTabs();
  ctl.wire();
  wireTagFilter("lib-" + kind, () => renderLibrary(kind));
  $("#l-new").onclick = () => libDialog(null, kind);
  $("#l-undemo")?.addEventListener("click", () => act(`Removed the ${demos.length} example ${word}s`, async () => { for (const x of demos) await call("DELETE", `library/${x.id}`); },
    async () => { for (const x of demos) await call("POST", "library", { kind: x.kind, name: x.name, text: x.text, tags: x.tags || [], demo: true }); }, pagePath()).catch(() => {}));
  $$(".lib-card").forEach((card) => {
    const x = libList().find((y) => y.id === card.dataset.libId);
    card.addEventListener("kebab", (e) => {
      if (e.detail === "copy") copyToast(x.text, "Copied");
      if (e.detail === "edit") libDialog(x);
      if (e.detail === "del") act(`Deleted “${x.name}” from the library`, () => call("DELETE", `library/${x.id}`),
        () => call("POST", "library", { kind: x.kind, name: x.name, text: x.text, tags: x.tags || [], ...(x.demo ? { demo: true } : {}) }), pagePath()).catch(() => {});
    });
  });
}
// ＋ (Captions & hashtags) adds one; Edit changes one. Same pop-up.
function libDialog(x, kind = "hashtags") {
  const k0 = x?.kind || kind;
  modal(`<h2>${x ? `Edit “${esc(x.name)}”` : k0 === "caption" ? "Add a caption" : "Add a hashtag set"}</h2>
    <label>Kind</label><select name="kind"><option value="hashtags" ${k0 === "caption" ? "" : "selected"}>Hashtag set</option><option value="caption" ${k0 === "caption" ? "selected" : ""}>Caption or line</option></select>
    <label>Name</label><input name="name" maxlength="60" required value="${esc(x?.name || "")}" placeholder="e.g. Nature hashtags">
    <label>Text</label><textarea name="text" rows="5" required placeholder="#wildlife #nature #shorts">${esc(x?.text || "")}</textarea>
    <div class="muted l-count" style="font-size:var(--size-small)"></div>
    <label>Tags</label>${tagEditor("tags", (x?.tags || []).join(", "))}
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save</button></div>`,
  async (fd) => {
    const body = { kind: String(fd.get("kind")), name: String(fd.get("name") || "").trim(), text: String(fd.get("text") || "").trim(), tags: String(fd.get("tags") || "").split(",").map((t) => t.trim()).filter(Boolean) };
    if (x) return editStep(`Edited “${x.name}” in the library`, "library", { id: x.id, ...body, demo: false }, { id: x.id, kind: x.kind, name: x.name, text: x.text, tags: x.tags || [], demo: !!x.demo }, pagePath(), false).then(() => true).catch(() => false);
    let id = "";
    return act(`Saved “${body.name}” in the library`, async () => { const d = await call("POST", "library", id ? { ...body, id } : body); id = d.id; },
      () => call("DELETE", `library/${id}`), pagePath()).then(() => { toast("Saved"); return true; }).catch(() => false);
  });
  const root = $("#modal-body"), t = $("[name=text]", root), k = $("[name=kind]", root);
  wireTagEditors(root, () => [...new Set(libList().flatMap((y) => y.tags || []))].sort());   // offers the tags the library already has
  const count = () => { $(".l-count", root).textContent = `${t.value.length} characters${k.value === "hashtags" ? ` · ${(t.value.match(/#[\p{L}\p{N}_]+/gu) || []).length} hashtags (Instagram allows 30, about 5 work best)` : ""}`; };
  t.oninput = count; k.onchange = count; count();
}
// "＃ Insert ▾" next to every box marked data-lib: pick a saved text and it's added where the cursor is.
function libButtons(root = document) {
  $$("[data-lib]", root).forEach((f) => {
    if (f.nextElementSibling?.classList.contains("lib-ins")) return;
    f.insertAdjacentHTML("afterend", `<div class="lib-ins"><button type="button" class="ghost small lib-btn" data-tip="Add a saved caption or hashtag set">＃ Insert ▾</button><div class="lib-menu" hidden></div></div>`);
  });
}
document.addEventListener("click", (e) => {
  const btn = e.target.closest(".lib-btn"), pick = e.target.closest("[data-lib-pick]");
  $$(".lib-menu").forEach((m) => { if (!m.parentElement.contains(e.target)) m.hidden = true; });
  if (btn) {
    const m = btn.nextElementSibling;
    m.innerHTML = libList().length ? ["hashtags", "caption"].map((k) => { const xs = libList().filter((x) => x.kind === k); return xs.length ? `<div class="menu-label">${k === "hashtags" ? "Hashtag sets" : "Captions and lines"}</div>`
      + xs.map((x) => `<button type="button" data-lib-pick="${esc(x.id)}">${esc(x.name)}<span class="menu-hint">${esc(short(x.text, 28))}</span></button>`).join("") : ""; }).join("")
      : `<div class="muted" style="font-size:var(--size-small);padding:6px 8px">Nothing saved yet: add some in <a href="/hashtags">Resources → Branding</a>.</div>`;
    m.hidden = !m.hidden;
  }
  if (pick) {
    const x = libList().find((y) => y.id === pick.dataset.libPick), f = pick.closest(".lib-ins").previousElementSibling;
    const at = f.selectionStart ?? f.value.length, before = f.value.slice(0, at), after = f.value.slice(f.selectionEnd ?? at);
    const sep = f.tagName === "INPUT" ? (before && !/[,\s]$/.test(before) ? ", " : "") : (before && !/\s$/.test(before) ? "\n\n" : "");
    const add = f.tagName === "INPUT" && /tags/.test(f.name + (f.dataset.k || "")) ? x.text.replace(/#/g, "").split(/[\s,]+/).filter(Boolean).join(", ") : x.text;
    f.value = before + sep + add + after;
    f.focus();
    f.dispatchEvent(new Event("input", { bubbles: true }));
    f.dispatchEvent(new Event("change", { bubbles: true }));
    pick.closest(".lib-menu").hidden = true;
  }
});

