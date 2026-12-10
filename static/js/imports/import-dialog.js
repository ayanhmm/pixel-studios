// ---- Export: the whole video as one JSON document (static/video-format.json says what each part is)
async function exportVideo(r) {
  const doc = await call("GET", `reels/${r.id}/export`).catch(() => null);
  if (!doc) return;
  const text = JSON.stringify(doc, null, 2), name = `${(r.title || "video").replace(/[\\/:*?"<>|]+/g, " ").trim().slice(0, 80) || "video"}.json`;
  modal(`<h2>Export “${esc(short(r.title))}”</h2>
    <div class="muted">The whole video as JSON: its title, script, setup, templates, music and audio, captions, crop and watermark, its images and every scene. Import it into another video (⤓), keep it, or give it to an AI agent to change and give back. <a href="/video-format.json" target="_blank" rel="noopener">What each part is ↗</a></div>
    <textarea class="ex-json" rows="16" readonly spellcheck="false" style="margin-top:10px;font-family:ui-monospace,monospace;font-size:12px">${esc(text)}</textarea>
    <div class="row" style="margin-top:12px;justify-content:flex-end;gap:8px"><button type="button" class="ghost ex-copy">Copy</button><button type="button" class="ex-dl">Download ${esc(name)}</button><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {});
  const root = $("#modal-body");
  root.dataset.nodirty = "1";
  $(".ex-copy", root).onclick = () => copyToast(text, "Copied");
  $(".ex-dl", root).onclick = () => { const a = document.createElement("a"); a.href = URL.createObjectURL(new Blob([text], { type: "application/json" })); a.download = name; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 2000); };
}

// ---- Import from JSON: one pop-up for the three ways in (2026-12-01): into a video (⤓ Import), a new video in a project
// (New video → Import from JSON) and a new project (New project → Import from JSON). Paste it, load a file, load another
// video, or make it from a plain script; the server checks it first (every problem with a fix to choose), then Import
// makes it. cfg says what differs: its tabs, its format, what Check and Import call.
let VIDEO_FORMAT = null, PROJECT_FORMAT = null;
const loadFormats = async (project) => {
  [VIDEO_FORMAT, PROJECT_FORMAT] = await Promise.all([VIDEO_FORMAT || fetch("/video-format.json").then((x) => x.json()).catch(() => ({})),
    !project ? PROJECT_FORMAT : PROJECT_FORMAT || fetch("/project-format.json").then((x) => x.json()).catch(() => ({}))]);
};
const IMPORT_MAX_CHARS = { video: 2e6, project: 8e6 };   // (code review 2026-12-08 #48) as the studio takes them (Import.MAX_CHARS, ×4 for a project)
// Along the top of the New video and New project pop-ups: "Set it up" (this pop-up) | "Import from JSON" (its button's class: cls).
const importNav = (cls, tip, data = "") => `<nav class="re-tabs imp-tabs" role="tablist" aria-label="How to make it"><button type="button" role="tab" class="re-tab on" aria-selected="true">Set it up</button><button type="button" role="tab" class="re-tab ${cls}" ${data}aria-selected="false" data-tip="${tip}">Import from JSON</button></nav>`;
function jsonImportDialog(cfg) {
  const st = cfg.state, project = cfg.kind === "project";
  st.check = null;
  const body = () => {
    if (st.tab === "format") return `<div class="imp-format">${project ? (PROJECT_FORMAT ? formatTable(PROJECT_FORMAT) + `<p class="muted" style="font-size:12px">Each video in <code>videos</code> is in the video format:</p>${VIDEO_FORMAT ? formatTable(VIDEO_FORMAT) : ""}` : `<div class="muted">Loading…</div>`)
        : VIDEO_FORMAT ? formatTable(VIDEO_FORMAT) : `<div class="muted">Loading…</div>`}</div>
      <div class="row" style="margin-top:10px;gap:8px"><button type="button" class="ghost small imp-copy-format">Copy the format</button><button type="button" class="ghost small imp-copy-example">Copy an example</button><a href="/${cfg.kind}-format.json" target="_blank" rel="noopener" class="small">Open it ↗</a>${project ? `<a href="/video-format.json" target="_blank" rel="noopener" class="small">The video format ↗</a>` : ""}</div>`;
    const others = cfg.others?.() || [];
    const pre = st.tab === "file" ? `<label class="ghost-btn small" style="margin-top:8px">Choose a .json file…<input type="file" class="imp-file" accept=".json,application/json" hidden></label>`
      : st.tab === "video" ? `<div class="row" style="gap:8px;margin-top:8px"><select class="imp-from" style="flex:1">${others.map((x) => `<option value="${esc(x.id)}">${esc(x.title)} · ${esc(projectOf(x.project)?.name || "")}</option>`).join("")}</select><button type="button" class="ghost small imp-load" ${others.length ? "" : "disabled"}>Load it</button></div>
          <div class="muted" style="font-size:12px;margin-top:4px">${cfg.videoHint}</div>`
      : st.tab === "script" ? `<textarea class="imp-script" rows="6" placeholder="Paste a script: each paragraph (a blank line between) becomes a scene, spoken as its narration." style="margin-top:8px"></textarea>
          <div class="row" style="margin-top:6px"><button type="button" class="ghost small imp-make">Make scenes from it</button></div>` : "";
    return `${pre}<textarea class="imp-json" rows="${cfg.rows || 14}" spellcheck="false" placeholder='${cfg.placeholder}' style="margin-top:8px;font-family:ui-monospace,monospace;font-size:12px">${esc(st.text)}</textarea>
      <div class="imp-err err" style="font-size:12px"></div>
      ${cfg.options ? cfg.options() : ""}
      <div class="imp-check">${st.check ? checkView(st.check) + (st.check.blocked ? `<div class="err" style="font-size:12px">${esc(st.check.blocked)}</div>` : "") : ""}</div>`;
  };
  modal(`<h2>${cfg.title}</h2>
    ${tabBar(cfg.tabs, st.tab, { attr: "imp", cls: "imp-tabs", label: "Import from" })}
    <div class="imp-body"></div>
    <div class="row" style="margin-top:12px;justify-content:space-between;gap:8px"><span class="muted" style="font-size:12px">Checked first: ${cfg.makes ? "nothing is made" : "nothing changes"} until you press Import.</span>
      <span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="ghost imp-go-check">Check</button><button type="button" class="imp-go" disabled>Import</button></span></div>`, () => {}, { cls: "wide", nodirty: true });
  const m = $("#modal"), root = $("#modal-body");
  const unchecked = () => { st.check = null; $(".imp-check", root).innerHTML = ""; $(".imp-go", root).disabled = true; };
  const parse = () => {
    const t = ($(".imp-json", root)?.value ?? st.text).trim();
    st.text = t;
    if (!t) { $(".imp-err", root).textContent = "Paste or load some JSON first."; return null; }
    try { const d = JSON.parse(t); if (!d || typeof d !== "object" || Array.isArray(d)) throw new Error(`it must be an object, {…}: a ${cfg.kind}`); $(".imp-err", root).textContent = ""; return d; }
    catch (e) { $(".imp-err", root).textContent = `That isn't valid JSON: ${e.message}`; return null; }
  };
  const copy = (what, text) => copyToast(text, `Copied ${what}`);
  const draw = () => {
    $(".imp-body", root).innerHTML = body();
    $(".imp-go", root).disabled = !st.check || !!st.check.blocked || st.tab === "format";
    $(".imp-go-check", root).hidden = st.tab === "format";
    $(".imp-json", root)?.addEventListener("input", unchecked);
    cfg.wireOptions?.(root, { draw, unchecked });
    onFiles($(".imp-file", root), async ([f]) => { if (!f) return; const max = IMPORT_MAX_CHARS[project ? "project" : "video"];
      if (f.size > 4 * max) return toast(`That file is over ${fmtBytes(4 * max)}`);
      const text = await f.text();
      if (text.length > max) return toast(`That's too long to be a ${project ? "project" : "video"} (over ${fmtBytes(max)})`);
      st.text = text; st.check = null; draw(); toast(`Loaded ${f.name}: press Check`); });
    $(".imp-load", root)?.addEventListener("click", async () => {
      const d = await call("GET", `reels/${$(".imp-from", root).value}/export`).catch(() => null);
      if (!d) return;
      (d.scenes || []).forEach((x) => { delete x.id; });   // new scenes (into a video: its scenes in order), not the other video's
      st.text = JSON.stringify(d, null, 2); st.check = null; draw(); toast("Loaded: press Check");
    });
    $(".imp-make", root)?.addEventListener("click", () => {
      const t = $(".imp-script", root).value.trim();
      if (!t) return toast("Paste a script first.");
      const scenes = t.split(/\n\s*\n/).map((x) => x.trim()).filter(Boolean).map((x) => ({ narration: x }));
      st.text = JSON.stringify({ format: "pixel-studios-video", version: 1, script: t, scenes }, null, 2); st.check = null; draw();
      toast(`${scenes.length} scene${scenes.length === 1 ? "" : "s"}: press Check`);
    });
    $(".imp-copy-format", root)?.addEventListener("click", () => copy(project ? "the formats (project and video)" : "the format", JSON.stringify(project ? { project: PROJECT_FORMAT, video: VIDEO_FORMAT } : VIDEO_FORMAT, null, 2)));
    $(".imp-copy-example", root)?.addEventListener("click", () => copy("an example", JSON.stringify((project ? PROJECT_FORMAT : VIDEO_FORMAT)?.examples?.[0] || {}, null, 2)));
  };
  wireTabBar(root, "imp", async (k) => {
    if (k === "setup") { m.close(); cfg.setup(); return; }
    if ($(".imp-json", root)) st.text = $(".imp-json", root).value;
    st.tab = k; draw();
    if (st.tab === "format" && (!VIDEO_FORMAT || (project && !PROJECT_FORMAT))) { await loadFormats(project); draw(); }
  });
  const choices = () => Object.fromEntries($$("[data-issue]", root).map((x) => [x.dataset.issue, x.value]));
  $(".imp-go-check", root).onclick = async () => {
    const doc = parse();
    if (!doc) return;
    const d = await cfg.check(doc).catch(() => null);
    if (!d) return;
    st.check = d;
    $(".imp-check", root).innerHTML = checkView(d) + (d.blocked ? `<div class="err" style="font-size:12px">${esc(d.blocked)}</div>` : "");
    $(".imp-go", root).disabled = !!d.blocked;
  };
  $(".imp-go", root).onclick = async () => {
    const doc = parse();
    if (!doc) return;
    const b = $(".imp-go", root); b.disabled = true; b.textContent = "Importing…";
    const ok = await cfg.apply(doc, choices()).catch(() => null);
    b.textContent = "Import";
    if (!ok) { b.disabled = false; return; }
    m.close();
    st.text = ""; st.check = null;
    ok();   // its own toast and where to go
  };
  draw();
}
// ⤓ Import into this video: its scenes in order (or by id) or after its own; undo puts the video back as it was.
const IMP = { tab: "paste", text: "", mode: "update", extra: false, check: null };
function importVideo(r) {
  jsonImportDialog({ state: IMP, kind: "video", title: `Import into “${esc(short(r.title))}”`, rows: 12,
    tabs: [["paste", "Paste JSON"], ["file", "JSON file"], ["video", "Another video"], ["script", "Plain script"], ["format", "Format"]],
    others: () => S.reels.filter((x) => x.id !== r.id), videoHint: "Its setup, images and scenes are loaded below (without its scenes' ids, so they're put into this video's scenes in order).",
    placeholder: '{"title": "…", "scenes": [{"narration": "…"}]}',
    options: () => `<div class="row" style="gap:8px;margin-top:8px;flex-wrap:wrap"><label class="b-range">Scenes <select class="imp-mode"><option value="update" ${IMP.mode === "update" ? "selected" : ""}>Put into this video's scenes, in order (or by id), and add the rest</option><option value="append" ${IMP.mode === "append" ? "selected" : ""}>Add them after this video's scenes</option></select></label>
        <label class="check" ${IMP.mode === "update" ? "" : "hidden"}><input type="checkbox" class="imp-extra" ${IMP.extra ? "checked" : ""}> Remove this video's scenes the JSON doesn't have</label></div>`,
    wireOptions: (root, { draw, unchecked }) => {
      $(".imp-mode", root)?.addEventListener("change", (e) => { IMP.mode = e.target.value; IMP.text = $(".imp-json", root).value; IMP.check = null; draw(); });
      $(".imp-extra", root)?.addEventListener("change", (e) => { IMP.extra = e.target.checked; unchecked(); });
    },
    check: (doc) => call("POST", `reels/${r.id}/import`, { doc, apply: false, mode: IMP.mode, remove_extra: IMP.extra }),
    apply: async (doc, choices) => {
      const before = await call("GET", `reels/${r.id}/export`);
      let res = null;
      await act(`Imported into “${short(r.title)}”`, async () => { res = await call("POST", `reels/${r.id}/import`, { doc, apply: true, mode: IMP.mode, remove_extra: IMP.extra, choices }); return res; },
        () => call("POST", `reels/${r.id}/import`, { doc: before, apply: true, mode: "update", remove_extra: true }));
      const left = (res.issues || []).filter((x) => String(x.id).startsWith("apply:"));
      return () => toast(left.length ? `Imported, but ${left.length} part${left.length === 1 ? "" : "s"} couldn't be saved: ${left[0].problem}` : "Imported");
    } });
}
// New video → Import from JSON: a whole video (its setup, images, music and every scene) in this project, then opened.
const VIMP = { tab: "paste", text: "", check: null };
document.addEventListener("click", (e) => { const b = e.target.closest("#modal-body .nv-import"); if (b) { const p = projectOf(b.dataset.pid); $("#modal").close(); if (p) importNewVideo(p); } });
function importNewVideo(p) {
  jsonImportDialog({ state: VIMP, kind: "video", makes: true, title: `New video in “${esc(p.name)}” from JSON`, setup: () => newVideoDialog(p),
    tabs: [["setup", "Set it up"], ["paste", "Paste JSON"], ["file", "JSON file"], ["video", "Another video"], ["format", "Format"]],
    others: () => S.reels, videoHint: "A copy of its setup, images and scenes, as a new video here.",
    placeholder: '{"title": "…", "setup": {…}, "images": […], "scenes": [{"narration": "…"}]}',
    check: (doc) => call("POST", "reels/import", { project_id: p.id, doc, apply: false }),
    apply: async (doc, choices) => {
      const d = await call("POST", "reels/import", { project_id: p.id, doc, apply: true, choices });
      const left = d.issues || [];
      return () => { toast(`Made “${d.reel?.title}”${left.length ? `; ${left.length} part${left.length === 1 ? "" : "s"} couldn't be saved: ${left[0].problem}` : ""}`); if (d.reel?.id) go(p.id, d.reel.id); };
    } });
}
// New project → Import from JSON: a whole project (its settings, common images and every video with its scenes), then opened.
const PIMP = { tab: "paste", text: "", check: null };
document.addEventListener("click", (e) => { if (e.target.closest("#modal-body .ep-import")) { $("#modal").close(); importProject(); } });
function importProject() {
  jsonImportDialog({ state: PIMP, kind: "project", makes: true, title: "New project from JSON", setup: () => editProject(null),
    tabs: [["setup", "Set it up"], ["paste", "Paste JSON"], ["file", "JSON file"], ["format", "Format"]],
    placeholder: '{"project": {"name": "…", "site": "Kling"}, "images": […], "videos": [{"title": "…", "scenes": […]}]}',
    check: (doc) => call("POST", "projects/import", { doc, apply: false }),
    apply: async (doc, choices) => {
      const d = await call("POST", "projects/import", { doc, apply: true, choices });
      const left = (d.issues || []).filter((x) => String(x.id).includes("apply")), n = (d.summary?.video_ids || []).length;
      return () => { toast(`Made “${d.summary?.project}” with ${n} video${n === 1 ? "" : "s"}${left.length ? `; ${left.length} part${left.length === 1 ? "" : "s"} couldn't be saved: ${left[0].problem}` : ""}`); if (d.project?.id) go(d.project.id); };
    } });
}
// What a check found: what would change, then each problem with its fix (a choice when there's more than one).
function checkView(d) {
  const s = d.summary || {}, n = (k) => Number(s[k]) || 0;
  const bits = s.video != null ? [`a new video “${s.video}”`, `${n("scenes_new")} scene${n("scenes_new") === 1 ? "" : "s"}`, n("images_added") ? `${n("images_added")} image${n("images_added") === 1 ? "" : "s"}` : "", (s.settings || []).length ? `its ${s.settings.join(", ")}` : ""].filter(Boolean)
    : s.project != null ? [`a new project “${s.project}”`, n("images_added") ? `${n("images_added")} image${n("images_added") === 1 ? "" : "s"}` : "",
    `${n("videos")} video${n("videos") === 1 ? "" : "s"}${n("scenes") ? ` with ${n("scenes")} scene${n("scenes") === 1 ? "" : "s"}` : ""}`].filter(Boolean) : [(s.settings || []).length ? `settings: ${s.settings.join(", ")}` : "", n("images_added") ? `${n("images_added")} image${n("images_added") === 1 ? "" : "s"} added` : "", n("images_updated") ? `${n("images_updated")} changed` : "",
    n("scenes_updated") ? `${n("scenes_updated")} scene${n("scenes_updated") === 1 ? "" : "s"} changed` : "", n("scenes_new") ? `${n("scenes_new")} new` : "", n("scenes_removed") ? `${n("scenes_removed")} removed` : "", n("scenes_kept") ? `${n("scenes_kept")} of this video's kept as they are` : ""].filter(Boolean);
  const issues = d.issues || [];
  return `<div class="imp-sum"><b>${s.project != null || s.video != null ? "It will make:" : bits.length ? "It will change:" : "Nothing to change."}</b> ${esc(bits.join(" · "))}</div>
    ${issues.length ? `<div class="imp-issues"><b>${issues.length} thing${issues.length === 1 ? "" : "s"} to know</b>${issues.map((x) => `<div class="imp-issue"><div><span class="muted">${esc(x.where)}</span> ${esc(x.problem)}</div>
      ${(x.choices || []).length > 1 ? `<select data-issue="${esc(x.id)}">${x.choices.map((c) => `<option value="${esc(c.value)}" ${c.value === x.chosen ? "selected" : ""}>${esc(c.label)}</option>`).join("")}</select>`
        : (x.choices || []).length === 1 ? `<span class="muted" style="font-size:12px">${esc(x.choices[0].label)}</span>` : ""}</div>`).join("")}</div>` : `<div class="tp-ok">✓ No problems found.</div>`}`;
}
// The format as a table: each field's place, its type and what it does (from static/video-format.json).
function formatTable(schema) {
  const rows = [];
  const walk = (node, path) => {
    for (const [k, v] of Object.entries(node.properties || {})) {
      const t = v.enum ? v.enum.filter((x) => x !== "" && x !== null).map((x) => JSON.stringify(x)).join(" | ") : [].concat(v.type || (v.const != null ? "const" : "")).join(" or ");
      rows.push(`<tr><td><code>${esc(path + k)}</code></td><td class="muted">${esc(t)}</td><td>${esc(v.description || "")}</td></tr>`);
      if (v.properties) walk(v, `${path}${k}.`);
      if (v.items?.properties) walk(v.items, `${path}${k}[].`);
    }
  };
  walk(schema, "");
  return `<p class="muted" style="font-size:12px;margin:8px 0">${esc(schema.description || "")}</p><table class="imp-table"><thead><tr><th>Field</th><th>Type</th><th>What it does</th></tr></thead><tbody>${rows.join("")}</tbody></table>`;
}
