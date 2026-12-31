// ---- Post production: a tab of the Final video's panel (2026-12-31, owner: "inside final video timeline > side tab"; it was a card of its own at
// the end of the timeline). The versions saved in the film editor with Save, each kept as a video of its own (reel.post_saves, newest first;
// 2026-12-08, owner). While the tab is open the player shows the picked version. The Final video doesn't change.
const PS_PICK = {};   // video id → the version shown (not saved)
const postSavePick = (r) => (r.post_saves || []).find((x) => x.id === PS_PICK[r.id]) || (r.post_saves || [])[0];
const postTabThere = (r) => !!(ADDONS["film-editor"] || (r.post_saves || []).length);
// The version the player shows in place of the Final video: the one picked in this tab, or the one a new review is about
const postShown = (r) => RE.ftab === "post" ? postSavePick(r) : RE.ftab === "reviews" ? (r.post_saves || []).find((x) => x.id === RV_UI.ver[""]) : null;
function postSavesInfo(r) {
  const list = r.post_saves || [], on = postSavePick(r);
  return `<div class="re-sec"><h3 class="re-h">Post production ${help("Versions saved from the Film editor under the video with Save: each is the edit as it was then, kept as a video of its own. The Final video (the one that's posted) doesn't change; Export in the editor makes the edit the Final video.")}</h3>
    ${list.length ? list.map((x) => `<div class="row ps-row" style="gap:6px;margin-top:6px;align-items:center">
        <button type="button" class="ghost small ps-pick grow" data-ps="${esc(x.id)}" aria-pressed="${x.id === on?.id}" style="text-align:left">🎞 <b>${esc(x.name)}</b> <span class="muted" style="font-size:var(--size-small)">${esc(secs(x.duration || 0))} s · ${esc(fmtDate(x.built))}</span></button>
        <a class="ghost-btn small icon-only" href="/user-data/${esc(x.file)}" target="_blank" rel="noopener" data-tip="Open it in a new tab" aria-label="Open">↗</a>
        <button type="button" class="ghost small icon-only ps-reveal" data-ps="${esc(x.id)}" data-tip="Show in Finder" aria-label="Show in Finder">📂</button>
        <button type="button" class="ghost small icon-only ps-del" data-ps="${esc(x.id)}" data-tip="Delete this version (it goes to Recently deleted)" aria-label="Delete">🗑</button></div>`).join("")
      : `<div class="muted">Nothing saved yet. Open Film editor under the video and press Save: each save is kept here as a version.</div>`}
    </div>`;
}
