// ------------------------------------------------------------ Reviews (2026-12-09, owner)
// Comments pinned to a time on the video or on one scene ("hand floats here at 0:12"). The agent (Auto-pilot) fixes the open ones and
// marks them "picked by agent"; the owner marks them resolved, so the agent doesn't pick them again. Red = not picked yet, yellow =
// picked by the agent but not resolved, green = resolved. Every review has a thread of comments with the same two marks.
// Shown in a scene's panel (its own reviews) and on the Final video's panel (all of them), also for the post-production video.
const RV_UI = { drafts: {}, names: {}, ver: {}, pin: {}, open: {}, card: {}, edit: {}, filter: "all" };   // what is typed, whether the new one is pinned to the player's time, which threads are open
const mmss = (t) => { t = Math.max(0, Number(t) || 0); const m = Math.floor(t / 60), s = t - m * 60; return `${m}:${String(Math.floor(s)).padStart(2, "0")}${s % 1 >= 0.05 ? "." + String(Math.round((s % 1) * 10) % 10) : ""}`; };
const rvPlayer = () => $(".re-stage video");
const RV_STATE = { open: ["To do", "The agent hasn't picked this up yet"], picked: ["Picked by agent", "The agent says it fixed this: check it, then mark it resolved"], resolved: ["Resolved", "Done: the agent won't pick it again"] };
const rvStatus = (x) => x.resolved ? "resolved" : !x.picked || (x.comments || []).some((c) => c.by !== "agent" && !c.picked && !c.resolved) ? "open" : "picked";   // as the server works it out
function reviewsOf(r, clipId) { return (r.reviews || []).map((x) => ({ ...x, status: rvStatus(x) })).filter((x) => clipId === null || x.clip === clipId); }
function reviewsLabel(r, clipId) { return "Reviews"; }
const rvVersions = (r) => [["", "Final video"], ...(r.post_saves || []).map((x) => [x.id, x.name || "Post production video"])];   // what a review can be about
const rvVersionName = (r, id) => (rvVersions(r).find(([k]) => k === (id || "")) || ["", "Final video"])[1];
function reviewsPane(r, clipId) {   // clipId: a scene's id, "" for the whole video's own, null for every review (the Final video)
  const every = reviewsOf(r, clipId), key = clipId === null ? "" : clipId, scope = clipId === null ? "" : clipId;
  const list = RV_UI.filter === "all" ? every : every.filter((x) => x.status === RV_UI.filter);
  const pin = RV_UI.pin[key] !== false, draft = RV_UI.drafts[key] || "", nameDraft = RV_UI.names[key] || "";
  const nOpen = every.filter((x) => x.status === "open").length, nPick = every.filter((x) => x.status === "picked").length, nDone = every.filter((x) => x.status === "resolved").length;
  const chip = (k, label, n) => `<button type="button" class="rv-chip ${RV_UI.filter === k ? "on" : ""} ${k}" data-rvf="${k}" aria-pressed="${RV_UI.filter === k}">${label} <b>${n}</b></button>`;
  const versions = rvVersions(r), several = versions.length > 1 && !clipId;   // a version is for the whole video, not for one scene   // post production: which version a review is about
  const defVer = RV_UI.ver[key] ?? "";
  const verSel = (cls, cur) => several ? `<select class="${cls}" aria-label="Which version" data-tip="Which version this is about">${optionList(versions, cur)}</select>` : "";
  const card = (x) => {
    const scene = x.clip ? (r.clips || []).findIndex((c) => c.id === x.clip) : -1, st = RV_STATE[x.status] || RV_STATE.open;
    const where = x.clip ? (scene >= 0 ? `Scene ${scene + 1}` : "Scene (gone)") : "Whole video", title = x.name || short(x.text, 48);
    const open = RV_UI.card[x.id] ?? x.status !== "resolved", editing = RV_UI.edit[x.id];
    const comments = (x.comments || []).map((c) => `<div class="rv-c ${c.by === "agent" ? "agent" : ""} ${c.resolved ? "done" : c.picked && c.by !== "agent" ? "picked" : c.by === "agent" ? "" : "todo"}" data-cid="${esc(c.id)}">
        <div class="rv-c-h"><b>${c.by === "agent" ? "🤖 Agent" : "You"}</b><span class="muted">${esc(fmtDate(c.created))}</span><span class="grow"></span>
          ${c.by === "agent" ? "" : `<label class="rv-flag" data-tip="The agent has picked up this comment"><input type="checkbox" data-cflag="picked" ${c.picked ? "checked" : ""}> picked by agent</label>`}
          <label class="rv-flag" data-tip="Done with this comment"><input type="checkbox" data-cflag="resolved" ${c.resolved ? "checked" : ""}> resolved</label>
          <button type="button" class="ghost small icon-only rv-cdel" data-tip="Delete this comment" aria-label="Delete this comment">🗑</button></div>
        <div class="rv-c-t">${esc(c.text)}</div></div>`).join("");
    const body = editing ? `<div class="rv-edit-box"><input class="rv-e-name" maxlength="60" placeholder="Name (optional)" value="${esc(x.name || "")}" aria-label="Name">
          <textarea class="rv-e-text" rows="3" maxlength="2000" aria-label="The comment">${esc(x.text)}</textarea>
          <div class="rv-acts">${x.clip ? "" : verSel("rv-e-ver", x.version || "")}<label class="rv-flag">time <input class="rv-e-at" type="number" min="0" step="0.1" value="${x.at ?? ""}" placeholder="none" aria-label="Time in seconds" style="width:70px"> s</label><span class="grow"></span>
            <button type="button" class="small rv-e-save">Save</button><button type="button" class="ghost small rv-e-cancel">Cancel</button></div></div>`
      : `<div class="rv-text">${esc(x.text)}</div>`;
    return `<details class="rv-card rv-${esc(x.status)}" data-rv="${esc(x.id)}" ${open ? "open" : ""}>
      <summary class="rv-h">
        ${x.at != null ? `<button type="button" class="rv-time" data-tip="Jump the player to ${esc(mmss(x.at))}">▶ ${esc(mmss(x.at))}</button>` : `<span class="rv-time none" data-tip="Not pinned to a time">no time</span>`}
        <b class="rv-title">${esc(title)}</b><span class="grow"></span>
        ${several && !x.clip ? `<span class="rv-where" data-tip="The version this is about">${esc(rvVersionName(r, x.version))}</span>` : ""}<span class="rv-where">${esc(where)}</span>
        <span class="rv-badge" data-tip="${esc(st[1])}">${esc(st[0])}</span></summary>
      ${body}
      <div class="rv-acts">
        <label class="rv-flag" data-tip="Ticked when the agent has fixed it. Unticking sends it back to the agent."><input type="checkbox" data-flag="picked" ${x.picked ? "checked" : ""}> picked by agent</label>
        <label class="rv-flag" data-tip="Tick when you are happy with it: the agent won't pick it again."><input type="checkbox" data-flag="resolved" ${x.resolved ? "checked" : ""}> resolved</label>
        <span class="grow"></span>
        <button type="button" class="ghost small icon-only rv-now" data-tip="Pin it to the time the player is at now" aria-label="Use the player's time">📍</button>
        ${x.at != null ? `<button type="button" class="ghost small icon-only rv-notime" data-tip="Take the time off" aria-label="No time">⏱✕</button>` : ""}
        <button type="button" class="ghost small icon-only rv-edit" data-tip="Edit here" aria-label="Edit">✎</button>
        <button type="button" class="ghost small icon-only rv-del" data-tip="Delete this review" aria-label="Delete this review">🗑</button></div>
      <details class="rv-thread" ${RV_UI.open[x.id] ? "open" : ""}><summary>${(x.comments || []).length ? "Comments" : "Comment"}</summary>
        ${comments}
        <div class="rv-reply"><textarea rows="2" maxlength="2000" placeholder="Add to this thread (the agent picks it up again)…" aria-label="Add a comment"></textarea><button type="button" class="small rv-addc">Add comment</button></div></details></details>`;
  };
  return `<div class="rv-box" data-scope="${esc(scope)}" data-all="${clipId === null ? 1 : 0}">
    <div class="rv-top"><h3 class="re-h" style="margin:0">Reviews ${help("Leave notes on this video: what is wrong, where. Name a note, and pin it to a time ('hand floats here at 0:12') with 📍. With post production, say which version it is about. Tell Auto-pilot 'fix the open reviews': it fixes each red one, writes what it changed, and marks it picked by agent (yellow). You check it and tick resolved (green), and it never picks that one again. Not right yet? Add a comment in the same thread: it goes back to the agent. On a scene, you see that scene's notes; on the Final video, all of them.")}</h3>
      <span class="grow"></span><span class="rv-chips" role="group" aria-label="Show">${chip("all", "All", every.length)}${chip("open", "To do", nOpen)}${chip("picked", "Picked", nPick)}${chip("resolved", "Resolved", nDone)}</span></div>
    <div class="rv-new"><input class="rv-n-name" maxlength="60" placeholder="Name (optional)" value="${esc(nameDraft)}" aria-label="Name of the review">
      <textarea rows="2" maxlength="2000" placeholder="${clipId ? "A note about this scene…" : "A note about the whole video…"}" aria-label="New review">${esc(draft)}</textarea>
      <div class="rv-new-row"><label class="rv-flag" data-tip="Pin it to where the player is now"><input type="checkbox" class="rv-pin" ${pin ? "checked" : ""}> pin to <b class="rv-clock">${esc(mmss(rvPlayer()?.currentTime || 0))}</b></label>
        ${verSel("rv-n-ver", defVer)}<span class="grow"></span><button type="button" class="small rv-add">Add review</button></div></div>
    <div class="rv-list">${list.length ? list.map(card).join("") : `<div class="muted rv-empty">${every.length ? "None in this filter." : "No reviews yet. Write what should change; Auto-pilot can fix them all."}</div>`}</div></div>`;
}
// The panel is drawn again after each change (the new note's text and the open threads are kept). Editing happens on the card itself.
function wireReviews(r) {
  $$(".rv-box").forEach((box) => {
    if (box.dataset.wired) return; box.dataset.wired = "1";
    const scope = box.dataset.scope, all = box.dataset.all === "1", key = all ? "" : scope;
    const redraw = () => { const t = box.closest(".cs-pane, .fin-pane"); if (!t) return; const keep = t.scrollTop; box.outerHTML = reviewsPane(r, all ? null : scope); wireReviews(r); t.scrollTop = keep;
      $$(`.re-tab[data-ctab="cs-reviews"], .re-tab[data-ftab="reviews"]`).forEach((b) => { b.innerHTML = reviewsLabel(r, all ? null : scope); }); };
    const send = async (method, path, body) => { try { const res = await call(method, `reels/${r.id}/reviews${path}`, body); r.reviews = res.reviews; redraw(); } catch { /* the page shows the error */ } };
    const rid = (e) => e.target.closest(".rv-card")?.dataset.rv;
    $(".rv-new textarea", box).oninput = (e) => { RV_UI.drafts[key] = e.target.value; };
    $(".rv-n-name", box).oninput = (e) => { RV_UI.names[key] = e.target.value; };
    $(".rv-n-ver", box)?.addEventListener("change", (e) => { RV_UI.ver[key] = e.target.value; if (all) render(); });   // the player shows that version
    $(".rv-pin", box).onchange = (e) => { RV_UI.pin[key] = e.target.checked; };
    const tick = () => { const c = $(".rv-clock", box); if (c && document.body.contains(c)) { c.textContent = mmss(rvPlayer()?.currentTime || 0); setTimeout(tick, 400); } };
    tick();
    box.addEventListener("click", async (e) => {
      const t = e.target;
      if (t.closest(".rv-add")) {
        const text = (RV_UI.drafts[key] || "").trim(); if (!text) { toast("Write the note first"); return; }
        const body = { text, clip: all ? "" : scope }; if (RV_UI.names[key]?.trim()) body.name = RV_UI.names[key].trim();
        if ($(".rv-n-ver", box)) body.version = $(".rv-n-ver", box).value;
        const at = rvPlayer(); if (RV_UI.pin[key] !== false && at) body.at = Math.round(at.currentTime * 10) / 10;
        RV_UI.drafts[key] = ""; RV_UI.names[key] = ""; await send("POST", "", body); return;
      }
      const f = t.closest(".rv-chip"); if (f) { RV_UI.filter = f.dataset.rvf; redraw(); return; }
      const id = rid(e); if (!id) return;
      if (t.closest(".rv-time")) { e.preventDefault(); if (t.closest(".rv-time.none")) return; const x = (r.reviews || []).find((y) => y.id === id), v = rvPlayer(); if (v && x && x.at != null) { v.currentTime = x.at; v.scrollIntoView({ block: "nearest" }); } return; }
      if (t.closest(".rv-now")) { const v = rvPlayer(); if (!v) { toast("Open a video to pick its time"); return; } await send("POST", `/${id}`, { at: Math.round(v.currentTime * 10) / 10 }); return; }
      if (t.closest(".rv-notime")) { await send("POST", `/${id}`, { at: null }); return; }
      if (t.closest(".rv-edit")) { RV_UI.edit[id] = true; RV_UI.card[id] = true; redraw(); return; }
      if (t.closest(".rv-e-cancel")) { delete RV_UI.edit[id]; redraw(); return; }
      if (t.closest(".rv-e-save")) {
        const card = t.closest(".rv-card"), text = $(".rv-e-text", card).value.trim(); if (!text) { toast("The comment can't be empty"); return; }
        const at = $(".rv-e-at", card).value.trim(), body = { text, name: $(".rv-e-name", card).value.trim(), at: at === "" ? null : Number(at) };
        if ($(".rv-e-ver", card)) body.version = $(".rv-e-ver", card).value;
        delete RV_UI.edit[id]; await send("POST", `/${id}`, body); return;
      }
      if (t.closest(".rv-del")) { if (confirm("Delete this review and its thread?")) await send("DELETE", `/${id}`); return; }
      if (t.closest(".rv-cdel")) { await send("DELETE", `/${id}/comments/${t.closest(".rv-c").dataset.cid}`); return; }
      if (t.closest(".rv-addc")) { const ta = $(".rv-reply textarea", t.closest(".rv-card")), text = ta.value.trim(); if (!text) return; RV_UI.open[id] = true; await send("POST", `/${id}/comments`, { text, by: "owner" }); return; }
    });
    box.addEventListener("change", async (e) => {
      const f = e.target.dataset.flag, cf = e.target.dataset.cflag, id = rid(e); if (!id) return;
      RV_UI.open[id] = !!e.target.closest(".rv-thread")?.open;
      if (f) await send("POST", `/${id}`, { [f]: e.target.checked });
      else if (cf) await send("POST", `/${id}/comments/${e.target.closest(".rv-c").dataset.cid}`, { [cf]: e.target.checked });
    });
    box.addEventListener("toggle", (e) => { const el = e.target, id = el.closest?.(".rv-card")?.dataset.rv; if (!id) return; if (el.classList.contains("rv-thread")) RV_UI.open[id] = el.open; else if (el.classList.contains("rv-card")) RV_UI.card[id] = el.open; }, true);
  });
}
// The Final video's panel as tabs: the video, its Post production versions (page/post-saves.js), its Report (builds/video-report.js) and its Reviews.
function finalTabs(html, r) {
  const tabs = [["info", "Final video"], ...(postTabThere(r) ? [["post", "Post production"]] : []), ["report", "Report"], ["reviews", reviewsLabel(r, null)]];
  if (!tabs.some(([k]) => k === RE.ftab)) RE.ftab = "info";
  return tabBar(tabs, RE.ftab, { attr: "ftab", cls: "fin-tabs", label: "The final video" }) + `<div class="fin-pane" id="info" ${RE.ftab === "info" ? "" : "hidden"}>${html}</div><div class="fin-pane" id="post" ${RE.ftab === "post" ? "" : "hidden"}>${postTabThere(r) ? postSavesInfo(r) : ""}</div><div class="fin-pane" id="report" ${RE.ftab === "report" ? "" : "hidden"}>${reportPane(r)}</div><div class="fin-pane" id="reviews" ${RE.ftab === "reviews" ? "" : "hidden"}>${reviewsPane(r, null)}</div>`;
}
// The picked clip's panel as tabs along its top: each of its sections (Idea, Scene, Pictures, Voice, Prompt that's
// copied) becomes a tab, plus Clip details (how it was made and where its video came from). RE.ctab = the one shown.
function clipTabs(html, r, c) {
  const t = document.createElement("template"); t.innerHTML = html;
  const sec = t.content.querySelector(".re-sec");
  const secs = sec ? [...sec.querySelectorAll(":scope > details.pd-sec[id^='cs-']")] : [];
  if (!secs.length) return html;
  const panes = secs.map((d) => {
    const sum = d.querySelector(":scope > summary"), helps = [...sum.querySelectorAll(".help-i")];
    sum.querySelectorAll(".ep-hint, .help-i").forEach((x) => x.remove());
    const pane = document.createElement("div");
    pane.className = "cs-pane " + [...d.classList].filter((k) => k !== "pd-sec").join(" "); pane.id = d.id;
    sum.remove();
    if (helps.length) { const h = document.createElement("div"); h.className = "cs-help"; helps.forEach((x) => h.append(x)); pane.append(h); }
    pane.append(...d.childNodes);
    d.replaceWith(pane);
    return [d.id, sum.textContent.replace(/\s+/g, " ").trim()];
  });
  const details = [...sec.querySelectorAll(":scope > .c-detail")];
  if (details.length) {
    const pane = document.createElement("div"); pane.className = "cs-pane"; pane.id = "cs-details";
    details.forEach((x) => pane.append(x));
    [...sec.querySelectorAll(":scope > .cs-pane")].pop().after(pane);
    panes.push(["cs-details", "Clip details"]);
  }
  if (r && c) {   // (2026-12-09, owner) Reviews: this scene's notes
    const pane = document.createElement("div"); pane.className = "cs-pane"; pane.id = "cs-reviews"; pane.innerHTML = reviewsPane(r, c.id);
    sec.append(pane); panes.push(["cs-reviews", "Reviews"]);
  }
  if (!panes.some(([id]) => id === RE.ctab)) RE.ctab = panes[0][0];
  $$(".cs-pane", sec).forEach((x) => { x.hidden = x.id !== RE.ctab; });
  sec.firstElementChild.insertAdjacentHTML("afterend", tabBar(panes.map(([id, label]) => [id, id === "cs-reviews" ? reviewsLabel(r, c.id) : esc(label)]), RE.ctab, { attr: "ctab", cls: "cs-tabs" }));
  return t.innerHTML;
}
