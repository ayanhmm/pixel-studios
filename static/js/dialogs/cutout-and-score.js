// ---- Remove background: with a connection from Connections → Background removal. A model on this Mac does it at once;
// a website or open API is opened, and the next picture downloaded from it (or one added by hand) is kept.
const siteMedia = (x) => x?.media?.length ? x.media : ["image"];   // what a scorer or remover works on
const removers = (medium = "image") => sitesOfKind("background-removal").filter((s) => siteMedia(s).includes(medium));
const scorersFor = (kind) => sitesOfKind("scoring").filter((s) => siteMedia(s).includes(kind === "images" ? "image" : kind === "audio" ? "audio" : "video"));
// What a connection picked in a list is (2026-11-29): where it runs, its plan, its note, its limit, its last Test or
// whether it's running, and a link to it in Connections. Shown under each tool list (Remove background, Accuracy score,
// Generate).
function connInfo(id) {
  const x = siteOf(id);
  if (!x) return "";
  const lm = x.local ? (S.local_models || []).find((m) => m.id === x.id) : null, t = lm ? lm.last_test : x.last_test;
  const where = x.local ? "On this Mac" : x.type === "api" ? "Open API" : "Website";
  const state = lm ? `<span class="badge ${lm.status === "running" ? "ready" : lm.status === "error" ? "error" : ""}">${esc(lm.status || "stopped")}</span>` : "";
  const test = t ? `<span class="${t.ok ? "" : "err"}">${t.ok ? "✓" : "✕"} last Test ${esc(fmtDate(t.at))}${t.ms != null ? ` (${Math.round(t.ms)} ms)` : ""}${!t.ok && (t.error || t.message) ? `: ${esc(short(t.error || t.message, 90))}` : ""}</span>` : `<span class="muted">${x.local || x.type === "api" ? "not tested yet" : ""}</span>`;
  return `<div class="conn-info"><div class="row" style="gap:6px;flex-wrap:wrap"><b>${esc(x.name)}</b><span class="badge">${where}</span>${x.plan ? `<span class="badge">${esc(x.plan)}</span>` : ""}${state}
      ${limitOf(x) ? `<span class="muted">${esc(limitText(x))}</span>` : ""}<span class="grow"></span><a class="small" href="${addr(connPageOf(x))}" data-tip="Open it in Connections (its card has Test, settings and more)">In Connections ↗</a>${!x.local && x.url ? `<a class="small" href="${safeHref(x.url)}" target="_blank" rel="noopener">Its page ↗</a>` : ""}</div>
    ${x.note ? `<div class="muted">${esc(short(x.note, 300))}</div>` : ""}${test ? `<div style="margin-top:2px">${test}</div>` : ""}</div>`;
}
const connOptions = (list) => {   // on this Mac first, then open APIs, then websites
  const g = [["On this Mac", list.filter((s) => s.local)], ["Open APIs", list.filter((s) => !s.local && s.type === "api")], ["Websites", list.filter((s) => !s.local && s.type !== "api")]].filter(([, xs]) => xs.length);
  return g.map(([l, xs]) => `<optgroup label="${l}">${optionList(xs)}</optgroup>`).join("");
};
function cutoutPanel(x) {
  const have = (x.variants || []).filter((y) => y.cutout_by), list = removers(), wait = x.cutout_wait;
  return `<div class="muted" style="font-size:var(--size-note);margin:8px 0">Cuts “${esc(x.name)}” out of its background, so it can be a prop (a scene's thing or character). The result is kept as its variant <b>No background</b> (the Variants tab): choosing it “without its background” uses that variant.</div>
    <div class="cut-have-box">${cutHave(have)}</div>
    ${wait ? `<div class="alert warn cut-wait" style="margin:8px 0">Waiting for the picture from <b>${esc(siteOf(wait.site)?.name || wait.site)}</b>: remove the background there and download the result; it's picked up from your Downloads. <button type="button" class="ghost small cut-stop">Stop waiting</button></div>` : ""}
    ${list.length ? `<label>Remove it with</label><select class="cut-via" name="cut-via"><option value="">Choose a background remover…</option>${connOptions(list)}</select>
      <div class="muted cut-about" style="font-size:var(--size-small);margin-top:4px"></div>
      <div class="row" style="gap:8px;margin-top:10px;flex-wrap:wrap"><button type="button" class="cut-go" disabled>Remove background</button>
        <label class="cut-clean-on" data-tip="Afterwards, opens small gaps the remover missed (between hair), softens the edge and takes away specks. The uncleaned cut-out is kept."><input type="checkbox" class="cut-clean-sw" role="switch" ${cutCleanOn() ? "checked" : ""}> Clean after removal</label>
        <label class="ghost-btn small" style="cursor:pointer">Add the result by hand…<input type="file" class="cut-file" accept="image/png,image/webp,image/gif" hidden></label><span class="muted cut-note" style="font-size:var(--size-small)"></span></div>`
    : `<div class="empty">No background removers for pictures yet: add one in <a href="/connections/image/background-removal">Connections → Image based → Background removal</a> (Apple Vision runs on this Mac).</div>`}`;
}
// (2026-12-29) The cut-outs it has, each with Clean up (cutout-clean.js); and the Clean after removal switch, off at
// first and remembered on this computer.
const cutHave = (have) => have.length ? `<div class="cut-have">${have.map((y) => `<figure><img src="/${esc(y.url)}" alt=""><figcaption>${esc(y.name)} · ${esc(fmtDate(y.created))}${y.source ? ` · ${esc(y.source)}` : ""}${y.cleaned ? " · cleaned" : ""}</figcaption>
    <button type="button" class="ghost small cut-clean" data-variant="${esc(y.id)}" aria-label="Clean up ${esc(y.name)}">Clean up</button></figure>`).join("")}</div>` : "";
const cutCleanOn = () => store.get("pixelstudios-cut-clean") === "1";
function wireCutoutPanel(box, x, onDone) {
  if (!box) return;
  const go = $(".cut-go", box), note = $(".cut-note", box);
  let now = x;   // the picture as it stands after a cut-out or a clean-up here
  const showHave = (im) => { now = im || now; $(".cut-have-box", box).innerHTML = cutHave((now.variants || []).filter((y) => y.cutout_by)); };
  $(".cut-clean-sw", box)?.addEventListener("change", (e) => store.set("pixelstudios-cut-clean", e.target.checked ? "1" : "0"));
  box.addEventListener("click", (e) => {
    const b = e.target.closest(".cut-clean");
    if (b) cleanCutoutView(box, now, b.dataset.variant, (im) => showHave(im));
  });
  const cleanAfter = async (im, variant) => {   // a cut-out from a website or added by hand: cleaned once it's here
    if (!cutCleanOn() || !variant) return im;
    const d = await call("POST", `images/${im.id}/cutout/clean`, { variant }).catch((e) => { showError(e.message); return null; });
    return d?.image || im;
  };
  box.addEventListener("change", (e) => {
    if (e.target.name !== "cut-via") return;
    const s = siteOf(e.target.value);
    go.disabled = !s;
    if ($(".cut-about", box)) $(".cut-about", box).innerHTML = s ? `<div class="muted" style="margin-bottom:4px">${s.local ? "Done at once, on this Mac." : "It opens in a new tab: remove the background there and download the result."}</div>${connInfo(s.id)}` : "";
  });
  $(".cut-stop", box)?.addEventListener("click", () => call("POST", `images/${x.id}/cutout/cancel`).then(() => { $(".cut-wait", box)?.remove(); }).catch(() => {}));
  const done = (im, variant) => { toast(`“${im.name}” has its variant without its background`); showHave(im); onDone(im, variant); };
  go?.addEventListener("click", async () => {
    const via = $(".cut-via", box)?.value;
    if (!via) return;
    go.disabled = true; note.textContent = siteOf(via)?.local ? "Removing the background on this Mac…" : "";
    note.classList.remove("err");
    const tab = siteOf(via)?.local ? null : tabNow();
    const d = await call("POST", `images/${x.id}/cutout`, { via, ...(cutCleanOn() && siteOf(via)?.local ? { clean: true } : {}) }).catch((e) => { note.textContent = "✕ " + (e?.message || "It didn't work"); note.classList.add("err"); return null; });
    go.disabled = false;
    if (!d || (d.image && !d.waiting) || !d.url) tab?.close();
    if (!d) return;
    note.textContent = "";
    if (d.image && !d.waiting) return done(d.image, d.variant);
    if (tab) tab.go(d.url); else window.open(d.url, "_blank", "noopener");
    note.textContent = `${siteOf(via)?.name || "The site"} is open: remove the background there and download the result. It's picked up from your Downloads (or add it by hand).`;
    const t0 = Date.now(), seen = new Set((x.variants || []).map((y) => y.id));
    const tick = setInterval(() => {   // the watcher keeps it; the page hears of it on its next refresh
      const got = mediaOf("images", x.id), v = (got?.variants || []).find((y) => y.cutout_by && !seen.has(y.id));
      if (v) { clearInterval(tick); note.textContent = ""; cleanAfter(got, v.id).then((im) => done(im, v.id)); }
      else if (!document.body.contains(box)) clearInterval(tick);
      else if (Date.now() - t0 > 30 * 60 * 1000) { clearInterval(tick); showError(`No picture came from ${siteOf(via)?.name || "the site"} in 30 minutes: download it there and add it by hand, or try another remover.`); }
    }, 1500);
  });
  onFiles($(".cut-file", box), async ([f]) => {
    if (!f) return;
    const via = $(".cut-via", box)?.value || x.cutout_wait?.site || "";
    note.textContent = "Adding it…";
    note.classList.remove("err");
    const d = await upload(`images/${x.id}/cutout/upload?via=${encodeURIComponent(via)}`, f).catch((e) => { note.textContent = "✕ " + (e?.message || "It didn't work"); note.classList.add("err"); return null; });
    if (d) note.textContent = "";
    if (d?.image) done(await cleanAfter(d.image, d.variant), d.variant);
  });
}
// The picture to use when one is wanted without its background: itself when it has none (an SVG, an animation, a see-through
// PNG), else its cut-out; with none yet, a pop-up offers to remove it (null when that's cancelled or still being made).
// (2026-12-03) Its variant without a background: answered as "<image id>~<variant id>" (pickParts splits it).
const pickParts = (v) => { const [id, variant = ""] = String(v || "").split("~"); return { id, variant }; };
const fromImageQ = (v) => { const { id, variant } = pickParts(v); return `from_image=${encodeURIComponent(id)}${variant ? `&variant=${encodeURIComponent(variant)}` : ""}`; };
function noBgOf(id) {
  const x = mediaOf("images", id);
  if (!x || x.transparent === true || x.kind !== "picture") return Promise.resolve(id);
  const have = (x.variants || []).filter((y) => y.cutout_by || y.transparent).sort((a, b) => (b.created || "").localeCompare(a.created || ""))[0];
  if (have) return Promise.resolve(`${id}~${have.id}`);
  return new Promise((resolve) => {
    let got = null;
    modal(`<h2>Remove the background of “${esc(x.name)}”?</h2><div class="muted" style="font-size:var(--size-note)">It has a background, and there's no copy of it without one yet. Pick how to remove it: the copy is kept (hidden) and used here.</div>
      <div class="cut-pop">${cutoutPanel(x)}</div>
      <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button type="button" class="ghost cut-anyway">Use it with its background</button></div>`, () => {},
    { cls: "wide", nodirty: true, onClose: () => resolve(got) });
    const m = $("#modal"), root = $("#modal-body");
    $(".cut-anyway", root).onclick = () => { got = id; m.close(); };
    wireCutoutPanel($(".cut-pop", root), x, (im, variant) => { got = variant ? `${x.id}~${variant}` : im.id; m.close(); });
  });
}

// ---- Accuracy score: how well it matches its name and description, judged by a connection from Connections → Scoring.
// A scorer on this Mac is asked at once; a website or open API is opened with the name and description copied, and what
// it said is pasted back and kept.
// Accuracy score (2026-12-17, owner: your own scores, scores left out or deleted, one value from 0 to 100). Each kept
// score shows as said and on 0 to 100; "Leave out" keeps it but doesn't count it; Delete removes it.
function scorePanel(kind, x) {
  const list = scorersFor(kind), past = x.accuracy || [], what = MEDIA_KINDS[kind][0], v = accValue({ accuracy: past }, "");
  const counted = past.filter((s) => accPercent(s) != null).length;
  const row = (s) => { const pc = accPercent(s), key = s.id || s.at;
    return `<details class="clip-prompt sc-row ${s.invalid ? "sc-invalid" : ""}" data-sc="${esc(key)}"><summary><b>${s.score != null ? esc(String(+Number(s.score).toFixed(3))) : "—"}</b>${pc != null || s.invalid ? ` <span class="muted">${s.invalid ? "left out" : `${esc(String(pc))} of 100`}</span>` : ""} by ${esc(s.by_name || s.by)} · ${esc(fmtDate(s.at))}</summary><pre class="sc-out">${esc(s.output)}</pre>
      <div class="row" style="gap:6px;margin-top:6px"><button type="button" class="ghost small sc-invalid-btn" data-tip="${s.invalid ? "Count this score again" : "Keep it here, but don't count it in the accuracy (a wrong or unfair score)"}">${s.invalid ? "↺ Count again" : "⊘ Leave out"}</button><button type="button" class="ghost small danger sc-del" data-tip="Remove this score">Delete</button></div></details>`; };
  return `<div class="muted" style="font-size:var(--size-note);margin:8px 0">Sends its name${x.description ? " and description" : ""} with the ${MEDIA_KINDS[kind][0]} to a scorer, and keeps what it says. You can give your own score too, as often as you like.${x.description ? "" : " <b>Add a description in Details first</b> for a fairer score."}</div>
    ${past.length ? `<div class="sc-total"><span class="sc-ring" style="--at:${v == null ? 0 : Number(v)}"><b>${v == null ? "–" : esc(String(v))}</b></span><span><b>${v == null ? "Unscored" : "Accuracy, of 100"}</b><br><span class="muted">${v == null ? "no score that counts" : `the average of ${counted} score${counted === 1 ? "" : "s"}`}</span></span></div><div class="sc-past">${past.map(row).join("")}</div>` : ""}
    <div class="sc-mine"><label>Your score <span class="muted" style="font-weight:400">0 to 100, how well it matches its name and description</span></label>
      <div class="row" style="gap:8px;flex-wrap:wrap"><input type="number" class="sc-mine-n" min="0" max="100" step="1" placeholder="e.g. 85" style="width:90px" data-nodirty aria-label="Your score, 0 to 100"><input type="text" class="sc-mine-note grow" maxlength="2000" placeholder="A note (optional): why" data-nodirty aria-label="A note about your score"><button type="button" class="small sc-mine-go">Keep your score</button></div></div>
    ${list.length ? `<div class="sc-ask"><label>Ask a scorer <span class="muted" style="font-weight:400">a tool that says how well this ${what} matches</span></label><select class="sc-via"><option value="">Choose a scorer…</option>${connOptions(list)}</select>
      <div class="sc-about"></div>
      <div class="sc-site" hidden><div class="row" style="gap:8px;margin-top:8px"><button type="button" class="ghost small sc-site-open">Copy name &amp; description, open it ↗</button></div>
        <label>What it said</label><textarea class="sc-out-in" rows="3" placeholder="Paste its score or answer, e.g. 0.82"></textarea></div>
      <div class="row" style="gap:8px;margin-top:10px"><button type="button" class="sc-go" disabled>Score it</button><span class="muted sc-note" style="font-size:var(--size-small)"></span></div></div>`
    : `<div class="empty">No scorers for ${what}s yet: see <a href="/connections/${kind === "images" ? "image" : kind === "audio" ? "audio" : "video"}/scoring">Connections → ${kind === "images" ? "Image" : kind === "audio" ? "Audio" : "Video"} based → Scoring</a>.</div>`}`;
}
function wireScorePanel(box, kind, x) {
  const again = async (accuracy) => {
    await refresh(true).catch(() => {});
    const fresh = { ...(mediaOf(kind, x.id) || x), accuracy };
    box.innerHTML = scorePanel(kind, fresh);
    wireScorePanel(box, kind, fresh);
  };
  $$(".sc-row", box).forEach((r) => {
    const key = r.dataset.sc, s = (x.accuracy || []).find((e) => (e.id || e.at) === key);
    $(".sc-invalid-btn", r).onclick = () => call("POST", `${kind}/${x.id}/score/${encodeURIComponent(key)}`, { invalid: !s?.invalid }).then((d) => again(d.accuracy || [])).catch((e) => showError(e.message));
    $(".sc-del", r).onclick = () => { if (confirm("Delete this score? Leave out keeps it without counting it.")) call("DELETE", `${kind}/${x.id}/score/${encodeURIComponent(key)}`).then((d) => again(d.accuracy || [])).catch((e) => showError(e.message)); };
  });
  $(".sc-mine-go", box).onclick = () => {
    const raw = $(".sc-mine-n", box).value.trim(), n = Number(raw);
    if (raw === "" || !(n >= 0 && n <= 100)) return toast("Your score is a number from 0 to 100");
    call("POST", `${kind}/${x.id}/score`, { via: "user", score: n, note: $(".sc-mine-note", box).value.trim() })
      .then((d) => { toast(`Your score kept: ${n}`); return again(d.accuracy || []); }).catch((e) => showError(e.message));
  };
  const via = $(".sc-via", box);
  if (!via) return;
  const go = $(".sc-go", box), note = $(".sc-note", box), text = `${x.name}${x.description ? ". " + x.description : ""}`;
  via.onchange = () => { const s = siteOf(via.value); $(".sc-site", box).hidden = !s || !!s.local; go.disabled = !s; go.textContent = s?.local ? "Score it now" : "Keep this score"; $(".sc-about", box).innerHTML = s ? connInfo(s.id) : ""; };
  $(".sc-site-open", box).onclick = () => { copyText(text); const u = siteOf(via.value)?.url || ""; if (/^https?:\/\//i.test(u)) window.open(u, "_blank", "noopener"); toast("Name and description copied: upload the file there and paste it"); };
  go.onclick = async () => {
    const s = siteOf(via.value);
    if (!s.local && !$(".sc-out-in", box).value.trim()) return toast("Paste what it said first");
    go.disabled = true; note.textContent = s.local ? `Asking ${s.name}…` : "";
    note.classList.remove("err");
    const d = await call("POST", `${kind}/${x.id}/score`, { via: s.id, ...(s.local ? {} : { output: $(".sc-out-in", box).value }) }).catch((e) => { note.textContent = "✕ " + (e?.message || "It didn't work"); note.classList.add("err"); return null; });
    go.disabled = false;
    if (!d) return;
    note.textContent = "";
    toast(`Score kept${d.score.score != null ? `: ${+Number(d.score.score).toFixed(3)}` : ""}`);
    await again(d.accuracy);
  };
}
