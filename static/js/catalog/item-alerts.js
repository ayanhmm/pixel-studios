// (The switches carry data-nodirty: a list drawn again takes them off the page before the pop-up looks where they were. ✎ Edit marks itself changed.)
// ---- Alerts of a picture, a sound, a video or a made video (2026-12-29, owner: "extract this into its own tab … titled 'alerts'", "enable/disable
// alerts or add alerts of his own", "add above feature to sounds/videos/clips editor"). The studio's own are worked out each time (x.warnings: on,
// x.warnings_off: turned off); what the owner decided is kept on the item: alerts {all_off, off: [kind…], own: [{id, text, off, scene_id}]}
// (catalog/Alerts.java). The rows, the box to add one and the changes are the same for all; ✎ Edit's Alerts tab is here too, the clips editor's
// window is builds/video-alerts.js.
const ownAlerts = (al) => al?.own || [];
const alertsCopy = (al) => ({ all_off: !!al?.all_off, off: [...(al?.off || [])], on: [...(al?.on || [])], own: ownAlerts(al).map((o) => ({ ...o })) });   // (2027-01-01) on: alerts that start off, turned on
/** As it is saved: null when there is nothing to say (every alert on, none of one's own). */
const alertsSaved = (al) => al.all_off || al.off.length || al.on?.length || al.own.length ? { ...(al.all_off ? { all_off: true } : {}), ...(al.off.length ? { off: al.off } : {}), ...(al.on?.length ? { on: al.on } : {}), ...(al.own.length ? { own: al.own } : {}) } : null;
/** One alert: a switch, its name, its words. key: what turning it off names (own: the id of the owner's own). lines: the same kind may say several things. */
const alertRow = ({ key, own = "", kind, lines, on, fix = null }, allOff) => `<li data-nodirty class="al-row ${on && !allOff ? "" : "is-off"}"><input type="checkbox" role="switch" class="al-sw" ${own ? `data-own="${esc(own)}"` : `data-key="${esc(key)}"`} ${on ? "checked" : ""} ${allOff ? "disabled" : ""} aria-label="${esc(kind)}: on or off">
    <span class="al-t"><b>${esc(kind)}</b>${lines.map((l) => `<span>${esc(l)}</span>`).join("")}</span>${typeof alertFixButton === "function" ? alertFixButton(fix) : ""}${own ? `<button type="button" class="ghost small al-del" data-own="${esc(own)}" data-tip="Delete this alert of yours">Delete</button>` : ""}</li>`;
const ALERT_EG = { made: "e.g. The second scene is too fast: slow it down", picture: "e.g. Its left hand is drawn wrong: don't show it close up", sound: "e.g. It clicks at the end: fade it out", video: "e.g. A logo shows in its last second: leave that part out" };
const alertAdd = (what, scenes = "") => `<div class="al-add" ${what === "made" ? "data-nodirty" : ""}><label>Add an alert of your own</label><div class="al-add-row"><input class="al-new" maxlength="300" placeholder="${esc(ALERT_EG[what] || "What it should say")}" aria-label="Your alert">${scenes}<button type="button" class="ghost small al-go">Add</button></div></div>`;
const alertAll = (al, what) => `<label class="check al-all" data-nodirty><input type="checkbox" role="switch" class="al-allsw" ${al.all_off ? "" : "checked"}><span>Alerts for this ${what}<small class="muted">Off: it shows no alerts at all, and none come back until you turn this on.</small></span></label>`;
/** The switches, Add and Delete inside root: each changes al and calls changed(what: "switch" | "list"). */
function wireAlerts(root, al, changed) {
  root.addEventListener("change", (e) => {
    const t = e.target;
    if (t.matches(".al-allsw")) { al.all_off = !t.checked; return changed("list"); }
    if (!t.matches(".al-sw")) return;
    if (t.dataset.own) { const o = al.own.find((x) => x.id === t.dataset.own); if (o) { if (t.checked) delete o.off; else o.off = true; } }
    else al.off = t.checked ? al.off.filter((k) => k !== t.dataset.key) : [...new Set([...al.off, t.dataset.key])];
    t.closest(".al-row").classList.toggle("is-off", !t.checked);
    changed("switch");
  });
  const add = () => {
    const box = $(".al-new", root), text = box.value.trim(); if (!text) { toast("Write what the alert says first."); return box.focus(); }
    if (al.own.length >= studioLimit("own-alerts")) return toast(`At most ${studioLimit("own-alerts")} alerts of your own here.`);
    const scene = $(".al-scene", root)?.value || "";
    al.own.push({ id: `a-${Date.now().toString(36)}`, text, ...(scene ? { scene_id: scene } : {}) });
    changed("list"); $(".al-new", root)?.focus();
  };
  root.addEventListener("click", (e) => {
    if (e.target.closest(".al-go")) add();
    const d = e.target.closest(".al-del"); if (d) { al.own = al.own.filter((x) => x.id !== d.dataset.own); changed("list"); }
  });
  root.addEventListener("keydown", (e) => { if (e.key === "Enter" && e.target.matches(".al-new")) { e.preventDefault(); add(); } });   // Enter adds it, it doesn't close the pop-up
}

/** ✎ Edit's Alerts tab. al: a copy of its choices (alertsCopy), changed here and kept by Save. */
function itemAlertsHtml(x, al, what) {
  const found = [...(x.warnings || []).filter((w) => !w.own), ...(x.warnings_off || [])], kinds = [...new Set(found.map((w) => w.kind))];
  const rows = [...kinds.map((k) => ({ key: k, kind: k, lines: found.filter((w) => w.kind === k).map((w) => w.text), on: !al.off.includes(k) })),
    ...al.own.map((o) => ({ own: o.id, kind: "Your alert", lines: [o.text], on: !o.off }))];
  return `${rows.length || al.all_off ? alertAll(al, what) : ""}${rows.length ? `<ul class="al-list">${rows.map((r) => alertRow(r, al.all_off)).join("")}</ul>` : `<div class="al-none">This ${what} has no alerts.</div>`}${alertAdd(what)}
    <div class="muted al-say">${what === "picture" ? "Alerts that are on show as ⚠ on its card, and in the alerts of each video whose scenes show it as a character." : "Alerts that are on show as ⚠ on its card."} Press Save to keep your changes.</div>`;
}
function wireItemAlerts(pane, x, al, what) {
  const draw = () => { pane.innerHTML = itemAlertsHtml(x, al, what); };
  wireAlerts(pane, al, (w) => { MODAL.dirty = true; if (w === "list") draw(); });
  draw();
}
/** ⚠ on a card of the Library: the alerts that are on, in its tip. */
const alertBadge = (x) => (x.warnings || []).length ? `<span class="badge im-warn" data-ct="warnings" data-tip="${esc(x.warnings.map((w) => `${w.kind}: ${w.text}`).join("\n"))}" aria-label="${x.warnings.length} alert${x.warnings.length === 1 ? "" : "s"}">⚠ ${x.warnings.length}</span>` : "";
