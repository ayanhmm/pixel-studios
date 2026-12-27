// Dev test studio: the form of a test case: a new one, or a change (one that comes with the studio is kept as your own copy).
// (2026-12-27, owner: one Create instead of Create and Report a problem) A new case can start as a problem you saw: a slider asks
// what went wrong, and saving also records today's failed run.
const DTS_BUGS = "Bugs you reported";
function dtsForm({ was = null, folders = [] } = {}) {
  const c = was || { name: "", description: "", start: "", steps: [], expect: "", clean_up: "", covers: [], folders }, all = DTS.data?.folders || [];
  const area = (name, label, hint, value, rows, need = false) => `<label class="dts-l"><b>${label}</b> <span class="muted">${hint}</span></label><textarea name="${name}" rows="${rows}" ${need ? "required" : ""}>${esc(value)}</textarea>`;
  modal(`<h2>${was ? "Edit test case" : "New test case"}</h2>
    ${was?.from === "studio" ? `<div class="muted">This case comes with the studio. Saving keeps your own version of it; you can undo your changes later.</div>` : ""}
    ${was ? "" : `<div class="dts-saw"><label class="check"><input type="checkbox" role="switch" id="dts-saw"> <span><b>I saw this go wrong</b><br><span class="muted">It is saved as failed today, so it is checked again once it is fixed.</span></span></label>
      <div id="dts-saw-more" hidden><label class="dts-l"><b>What went wrong</b> <span class="muted">in one line</span></label><input name="wrong" maxlength="600"></div></div>`}
    ${area("start", "Starting point", "the page to open, and what must be there first", c.start, 2)}
    ${area("steps", "Steps", "one thing to do on each line, 3 to 8 lines", c.steps.join("\n"), 7, true)}
    ${area("expect", "What you should see", "so clear that anyone can tell a pass from a fail", c.expect, 3, true)}
    ${area("clean_up", "Clean up", "what to delete afterwards", c.clean_up, 2)}
    <div class="dts-two"><div><label class="dts-l"><b>Folders</b> <span class="muted">one on each line; a / puts one inside another</span></label><textarea name="folders" rows="3" placeholder="Workshop/Drawing desk">${esc(c.folders.join("\n"))}</textarea>
      ${all.length ? `<select id="dts-add-folder" data-nodirty aria-label="Add one of the folders">${optionList([["", "Add one of your folders…"], ...all.map((f) => [f, f.replaceAll("/", " › ")])], "")}</select>` : ""}</div>
      <div><label class="dts-l"><b>Parts it covers</b> <span class="muted">one on each line</span></label><textarea name="covers" rows="3" placeholder="Drawing desk">${esc(c.covers.join("\n"))}</textarea></div></div>
    ${detailsBoard({ name: c.name, nameMax: 140, namePlaceholder: "A crop's Cancel leaves the picture as it was", about: c.description, aboutHint: "what it checks, and why it is here", aboutMax: 4000, say: "What it is called, and why it exists" })}
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${was ? "Save" : "Create test case"}</button></div>`, async (fd) => {
    const d = detailsOf($("#modal-body")), f = (k) => String(fd.get(k) || ""), saw = !!$("#dts-saw")?.checked, wrong = saw ? f("wrong").trim() : "";
    const body = { name: d.name || wrong.slice(0, 140), description: d.about || wrong, start: f("start"), steps: f("steps"), expect: f("expect"), covers: f("covers"), folders: f("folders"), clean_up: f("clean_up") };
    let one;
    try {
      one = await dtsAsk("POST", was ? "cases/" + was.id : "cases", { ...body, by: "You" });
      if (saw) await dtsAsk("POST", `cases/${one.id}/results`, { result: "fail", reason: wrong, by: "You" });
    } catch { return false; }
    toast(was ? "Saved" : saw ? "Created, and marked as failed today" : "Test case created");
    if (was) return dtsReread(was.id);
    await dtsLoad(); dtsGo(one.folders[0] || "", one.id);
  }, { cls: "wide" });
  const saw = $("#dts-saw"), folder = $('#modal-body [name="folders"]'), lines = () => folder.value.split("\n").map((x) => x.trim()).filter(Boolean);
  if (saw) saw.onchange = () => {   // a problem also goes in its own folder, where you can see it and take it out
    const w = $('#modal-body [name="wrong"]'); $("#dts-saw-more").hidden = !saw.checked; w.required = saw.checked; if (saw.checked) w.focus();
    folder.value = [...lines().filter((x) => x !== DTS_BUGS), ...(saw.checked ? [DTS_BUGS] : [])].join("\n");
  };
  const add = $("#dts-add-folder");
  if (add) add.onchange = () => { const t = $('#modal-body [name="folders"]'); if (add.value && !t.value.split("\n").includes(add.value)) t.value = [t.value.trim(), add.value].filter(Boolean).join("\n"); add.value = ""; MODAL.dirty = true; };
}
