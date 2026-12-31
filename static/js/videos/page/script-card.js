// ---- The video's script: a card beside Video music (2026-12-31, owner: "remove the Script tab, and add this button here"). It holds the
// writing desk (editors/writing-desk.js), Split into clips and, for clipping, the long video's link and credit. The video's title and Delete
// video, which were on that tab, are in Setup → Details. Opened from a scene, the desk shows that scene's part of the script.
// Something is written: more than the headings of scenes that say nothing yet
const scriptWritten = (r) => !!(r.script || "").replace(/^\s*(scene|clip|shot)\s*\d+\s*$/gim, "").trim();
function videoScriptTool(r) {
  const written = scriptWritten(r);
  return { id: "re-script-sec", cls: "re-script-sec", icon: "script", name: "Script", todo: !written,
    state: !written ? "Nothing written yet" : r.clips.length ? "Every scene's words" : "Written, no scenes yet",
    help: help("Voiceover, on-screen text and notes of the whole video, as plain text. It opens at the scene picked in the timeline. The script and the scenes are always the same: change a scene and its lines change here; change a line here and its scene changes (Visual is what is shown, On-screen the big words, VO what is spoken, with its delivery and pauses). A new heading adds a scene, moving a block moves its scene, and taking one out asks first. The small line under a heading (when it plays, its template, voice and sounds) is read from the scene and isn't part of the text. It is saved as script.md in the video's folder."),
    body: `<div class="re-script" data-nodirty>
      ${r.kind === "clipping" ? `<input id="r-source" type="url" value="${esc(r.source_url || "")}" placeholder="Long video to clip: https://…" aria-label="Long video to clip">
        <input id="r-credit" value="${esc(r.credit || "")}" placeholder="Credit line${reelProject(r)?.credit ? ": " + esc(reelProject(r).credit) : ""}" aria-label="Credit line">` : ""}
      <div class="wd-inline" role="group" aria-label="Writing desk"></div><textarea id="r-script" hidden aria-label="The script">${esc(r.script)}</textarea></div>` };
}
function wireScriptCard(r) {
  const desk = $("#re-script-sec .wd-inline"), sec = desk?.closest("details");
  if (!desk) return;
  lazySection(sec, () => writingDesk(r, desk));
  sec.addEventListener("toggle", () => { if (!sec.open) WD_AT.reel = ""; });   // opened again: at the picked scene again
}
// Setup → Details: the video's name, and deleting it
const videoDetails = (r) => `<div class="re-sec"><details class="pd-sec" id="su-details"><summary>Details</summary><div class="ss-grid"><label for="r-title">Title</label><input id="r-title" value="${esc(r.title)}"></div>
  <div class="row" style="margin-top:12px"><button type="button" class="danger small" id="del-reel">Delete video</button></div></details></div>`;
