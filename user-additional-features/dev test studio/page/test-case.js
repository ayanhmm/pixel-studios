// Dev test studio: one test case. What it checks and why, where to start, the steps, what should be seen, and the results of its runs.
function dtsCasePage(main, id) {
  if (DTS.one?.id !== id) DTS.one = null;
  if (DTS.one) dtsCaseDraw(main); else main.innerHTML = `<div class="card nofold"><h2>Dev test studio</h2><div class="muted">Loading…</div></div>`;
  const was = JSON.stringify(DTS.one);
  return Promise.all([dtsAsk("GET", "cases/" + encodeURIComponent(id)), DTS.data ? 0 : dtsLoad()]).then(([c]) => {
    if (addOnDrawStale(DTS_ID) || dtsCaseNow() !== id) return;
    DTS.one = c; if (was !== JSON.stringify(c)) dtsCaseDraw(main);
  }).catch(() => { if (!addOnDrawStale(DTS_ID) && dtsCaseNow() === id) main.innerHTML = `<div class="card nofold"><h2>Dev test studio</h2>${emptyBox(`This test case isn't here any more. <a href="${dtsAddr()}">All test cases</a>`)}</div>`; });
}
const dtsFromText = { studio: "Comes with the studio", yours: "Yours", changed: "Comes with the studio, changed by you" };
const dtsShot = (id) => `<img alt="What was seen in this run" src="${esc(DTS.shots[id])}">`;
function dtsRunHtml(r) {
  return `<div class="dts-run"><span class="dts-dot" data-state="${esc(r.result)}" aria-hidden="true"></span><span class="grow"><b>${DTS_WORDS[r.result] || esc(r.result)}</b> <span class="muted">${esc(fmtWhen(r.at))} · ${esc(r.by)}</span>${r.reason ? `<div>${esc(r.reason)}</div>` : ""}
    ${r.screenshot ? `<div class="dts-shot" data-dts-shot="${esc(r.id)}">${DTS.shots[r.id] ? dtsShot(r.id) : `<button type="button" class="ghost small">Show the screenshot</button>`}</div>` : ""}</span>
    <button type="button" class="ghost small icon-only" data-dts-unrun="${esc(r.id)}" aria-label="Delete this result" data-tip="Delete this result">${lineIcon("trash", 16)}</button></div>`;
}
/** A description's last paragraph may say where the case comes from ("From history.md 2026-11-30."): that goes beside the page. */
function dtsWhy(text) {
  const parts = String(text || "").trim().split(/\n\s*\n/), last = parts.length > 1 && /^From /.test(parts.at(-1)) ? parts.pop() : "";
  return { why: parts.join("\n\n"), source: last.replace(/^From /, "").replace(/\.$/, "") };
}
const DTS_MARK = { pass: "✓", fail: "✕", blocked: "!", stale: "–" };
/** How it stands, in a coloured box: the last run, what it said, and the runs before it as dots. */
function dtsStandsHtml(c) {
  const state = dtsState(c), last = c.last, old = last && state === "stale" ? `Last time it ${last.result === "pass" ? "passed" : "was blocked"}. ` : "";
  const dots = c.results.slice(0, 12).reverse().map((r) => `<span class="dts-dot" data-state="${esc(r.result)}" data-tip="${DTS_WORDS[r.result] || esc(r.result)} · ${esc(fmtDate(r.at))}"></span>`).join("");
  return `<section class="dts-card dts-stands" data-state="${state}"><div class="dts-stands-top"><span class="dts-mark" aria-hidden="true">${DTS_MARK[state]}</span><div><b>${last ? DTS_WORDS[state] : "Never run"}</b>
      <div class="muted">${last ? `${old}${esc(fmtWhen(last.at))} · ${esc(last.by)}` : "Follow the steps, then record what you saw."}</div></div></div>
    ${last?.reason ? `<div class="dts-reason">${esc(last.reason)}</div>` : ""}
    <button type="button" id="dts-record">Record a result</button>
    ${c.results.length ? `<details class="dts-runs" ${DTS.open.has("runs:" + c.id) ? "open" : ""}><summary>${c.results.length} run${c.results.length === 1 ? "" : "s"}<span class="dts-dots" aria-hidden="true">${dots}</span></summary>${c.results.map(dtsRunHtml).join("")}</details>` : ""}</section>`;
}
function dtsCaseDraw(main) {
  const c = DTS.one, at = dtsFolderNow(), mates = dtsIn(at), n = mates.findIndex((x) => x.id === c.id), before = n > 0 ? mates[n - 1] : null, next = n >= 0 ? mates[n + 1] : null;
  const { why, source } = dtsWhy(c.description), folderLink = (f, name, cls = "") => `<a ${cls} href="${esc(dtsAddr(f))}" data-dts-folder="${esc(f)}">${esc(name)}</a>`;
  const crumbs = [folderLink("", "All test cases"), ...(at ? at.split("/").map((x, i, all) => folderLink(all.slice(0, i + 1).join("/"), x)) : [])].join(`<span aria-hidden="true">›</span>`);
  const stop = (kind, mark, title, html) => `<div class="dts-stop" data-kind="${kind}"><span class="dts-pin" aria-hidden="true">${mark}</span><div class="dts-stop-words">${title ? `<h4>${title}</h4>` : ""}${html}</div></div>`, words = (t) => `<div class="dts-text">${esc(t)}</div>`;
  const fact = (name, html) => html ? `<div class="dts-fact"><h4>${name}</h4><div>${html}</div></div>` : "";
  main.innerHTML = `<div class="card nofold dts-one"><h2>Dev test studio</h2>
    <div class="dts-way"><nav class="dts-crumbs" aria-label="Where this case is">${crumbs}</nav>${n >= 0 && mates.length > 1 ? `<div class="row dts-turn"><button type="button" class="ghost small icon-only" id="dts-before" aria-label="The case before" ${before ? `data-tip="${esc(short(before.name, 60))}"` : "disabled"}>←</button>
      <span class="muted">${n + 1} of ${mates.length}</span><button type="button" class="ghost small icon-only" id="dts-next" aria-label="The next case" ${next ? `data-tip="${esc(short(next.name, 60))}"` : "disabled"}>→</button></div>` : ""}</div>
    <div class="dts-title"><div><h3>${esc(c.name)}</h3>${why ? `<div class="dts-text muted">${esc(why)}</div>` : ""}</div>
      <div class="row dts-acts"><button type="button" class="ghost" id="dts-copy" data-tip="Words to paste into Claude Code, so it runs this case with the studio's MCP tools">Copy for an agent</button><button type="button" class="ghost" id="dts-edit">Edit</button>
        ${kebab([["dup", "Duplicate"], ...(c.from === "yours" ? [["del", "Delete", "danger"]] : c.from === "changed" ? [["del", "Undo my changes"]] : [])])}</div></div>
    <div class="dts-cols"><section class="dts-card dts-path" aria-label="What to do">
        ${c.start ? stop("start", lineIcon("home", 16), "Start here", words(c.start)) : ""}
        <ol class="dts-steps">${c.steps.map((s, i) => `<li>${stop("step", i + 1, "", words(s))}</li>`).join("")}</ol>
        ${stop("expect", lineIcon("eye", 17), "What you should see", words(c.expect))}
        ${c.clean_up ? stop("clean", lineIcon("trash", 16), "Then clean up", words(c.clean_up)) : ""}</section>
      <div class="dts-aside">${dtsStandsHtml(c)}
        <section class="dts-card dts-facts">${fact("Covers", c.covers.map((x) => `<span class="dts-chip">${esc(x)}</span>`).join(""))}
          ${fact("In folders", c.folders.map((f) => folderLink(f, f.replaceAll("/", " › "), 'class="dts-chip"')).join(""))}
          ${fact("Where it comes from", `${esc(dtsFromText[c.from] || "")}${source ? `<div class="muted">${esc(source)}</div>` : ""}`)}${fact("Its id, for an agent", `<code>${esc(c.id)}</code>`)}</section></div></div></div>`;
  dtsCaseWire(main, c, at, before, next);
}
function dtsCaseWire(main, c, at, before, next) {
  const on = (q, fn) => { const b = $(q, main); if (b) b.onclick = fn; };
  on("#dts-before", () => dtsGo(at, before.id));
  on("#dts-next", () => dtsGo(at, next.id));
  on("#dts-copy", (e) => copyText(dtsPrompt(at, c), e.currentTarget));
  on("#dts-edit", () => dtsForm({ was: c }));
  const more = { dup: async () => { const d = await dtsAsk("POST", `cases/${c.id}/duplicate`, {}); toast("Copied: this one is yours to change"); await dtsLoad(); dtsGo(at, d.id); }, del: async () => {
    if (!confirm(c.from === "yours" ? `Delete “${c.name}”? It goes to Recently deleted, under the folders.` : `Undo your changes to “${c.name}”? The case that comes with the studio is back; your version is gone.`)) return;
    await dtsAsk("DELETE", "cases/" + c.id); DTS.one = null; await dtsLoad();
    if (c.from === "yours") { toast("Moved to Recently deleted"); dtsGo(at); } else render();
  } };
  $(".dts-title", main).addEventListener("kebab", (e) => more[e.detail]?.());
  on("#dts-record", () => dtsResultForm(c));
  const runs = $(".dts-runs", main); if (runs) runs.addEventListener("toggle", () => DTS.open[runs.open ? "add" : "delete"]("runs:" + c.id));
  main.firstElementChild.addEventListener("click", async (e) => {
    const f = e.target.closest("a[data-dts-folder]"), shot = e.target.closest("[data-dts-shot] button"), un = e.target.closest("[data-dts-unrun]");
    if (f && !e.metaKey && !e.ctrlKey && !e.shiftKey) { e.preventDefault(); e.stopPropagation(); dtsGo(f.dataset.dtsFolder); }
    if (shot) { const box = shot.parentElement, d = await dtsAsk("GET", `cases/${c.id}/results/${box.dataset.dtsShot}/screenshot`); DTS.shots[box.dataset.dtsShot] = d.data; box.innerHTML = dtsShot(box.dataset.dtsShot); }
    if (un && confirm("Delete this result?")) { await dtsAsk("DELETE", `cases/${c.id}/results/${un.dataset.dtsUnrun}`); await dtsReread(c.id); }
  });
}
/** The case and the list again, after a result or a change. */
async function dtsReread(id) { DTS.one = await dtsAsk("GET", "cases/" + id); await dtsLoad(); if (dtsCaseNow() === id) dtsCaseDraw($("#main")); }

/** What a person saw when they followed the steps. */
function dtsResultForm(c) {
  modal(`<h2>Record a result</h2><div class="muted">${esc(c.name)}</div>
    <div class="dts-picks" role="radiogroup" aria-label="Result">${[["pass", "It showed what it should."], ["fail", "Something else happened."], ["blocked", "A step couldn't be done."]].map(([v, say]) => `<label class="dts-pick" data-state="${v}"><input type="radio" name="result" value="${v}" required><b>${DTS_WORDS[v]}</b><span class="muted">${say}</span></label>`).join("")}</div>
    <label class="dts-l"><b>In one line: what you saw</b> <span class="muted">needed unless it passed</span></label><input name="reason" maxlength="600">
    <label class="dts-l"><b>Screenshot</b> <span class="muted">PNG or JPEG, if you have one</span></label><input type="file" name="shot" accept="image/png,image/jpeg">
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save the result</button></div>`, async (fd) => {
    let run;
    try { run = await dtsAsk("POST", `cases/${c.id}/results`, { result: fd.get("result"), reason: fd.get("reason"), by: "You" }); } catch { return false; }
    const shot = fd.get("shot");
    if (shot?.size) try { await sendToStudio("POST", `${DTS_ID}/cases/${c.id}/results/${run.id}/screenshot`, shot, { "X-Filename": encodeURIComponent(shot.name) }); } catch { /* the result is saved; the error says why the picture isn't */ }
    toast("Result saved"); await dtsReread(c.id);
  });
}
