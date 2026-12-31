// ---- Script | Produce (2026-12-31, owner: "this should not be a button i feel rather than a slider or something"): the video's stage, one switch
// at the start of the timeline's row in place of "Back to script only" and "Start making clips". Nothing is deleted either way; Undo takes it back.
function stageSwitch(r) {
  const now = r.stage === "script" ? "script" : "making", b = (k, label, tip) => `<button type="button" role="radio" class="seg-b ${now === k ? "on" : ""}" aria-checked="${now === k}" data-stage="${k}" data-tip="${tip}">${label}</button>`;
  return `<span class="seg re-stage-pick" role="radiogroup" aria-label="Stage of this video">${b("script", "Script", "Write the story and scenes. The making tools are hidden, and nothing is deleted.")}${b("making", "Produce", "Build scenes, add voices and music, and compile.")}</span>`;
}
function wireStage(r) {
  const now = r.stage === "script" ? "script" : "making", name = short(r.title);
  const pick = async (to) => {
    if (to === now) return;
    if (to === "script") { KEEP_OPEN.add("re-script-sec"); await editStep(`Moved “${name}” back to script`, `reels/${r.id}`, { stage: "script" }, { stage: r.stage || "making" }, pagePath(), false).catch(() => {}); return; }
    // what is typed in the writing desk goes with it; leaving out a scene asks first, as Save does
    const was = r.script ?? "", script = $("#r-script")?.value ?? was, ask = script === was ? { go: true } : await askScriptScenes(r, script).catch(() => ({ go: false }));
    if (!ask.go) return;
    await editStep(`Started making “${name}”`, `reels/${r.id}`, { stage: "making", ...(script === was ? {} : { script, ...(ask.remove ? { remove_scenes: true } : {}) }) },
      { stage: "script", ...(script === was ? {} : { script: was, remove_scenes: true }) }, pagePath(), false).then(() => { delete WD_LIVE[r.id]; }).catch(() => {});
  };
  $$("#main [data-stage]").forEach((b) => { b.onclick = () => pick(b.dataset.stage); });
}
