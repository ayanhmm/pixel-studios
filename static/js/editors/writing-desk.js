// ------------------------------------------------------------ The writing desk (in the Script card; a pop-up where no page box)
// Tools for writing by hand: insert a scene heading, a VO or on-screen line, a pause or an emotion, a split marker; an
// outline of the scenes (click one to jump to it) with each one's words and speaking time; words, characters and the
// whole script's speaking time as you type; find and replace; text size and spellcheck. What you type is kept on this
// Mac as a draft until it's saved (closing by mistake loses nothing); ⌘S or Save saves it to the video.
const DESK_WPS = 2.5;   // words a second, as scenes are timed
const WD_EMOJIS = [["Faces", "😀 😂 😮 🤯 😱 🥹 😎 🤔 😍 😴"], ["Science", "🔬 🧪 🧬 ⚛️ 🔭 🧠 🦠 💊 🩺 🧲"], ["Nature", "🍌 🌍 🌱 🔥 💧 ⚡ 🌞 🌙 🌊 🐾"],
  ["Signs", "✅ ❌ ⚠️ ❓ ❗ 💯 🎯 ⭐ ✨ 🚀"], ["Pointing", "👉 👇 👆 ➡️ ⬇️ 👍 👏 🙏 💪 🙌"], ["Things", "📱 💡 📈 📉 ⏰ 💰 🎬 🎵 📚 🏆"]];
// (2026-12-20, owner: "add the writing desk directly on the script page rather than as a pop up button") inline: the
// Script card's box it's drawn in (its text goes in the page's #r-script, Save or leaving the desk saves it); without it,
// the pop-up as before. What's typed and not saved yet outlives the page being drawn again: video id → the text.
const WD_LIVE = {};
const WD_AT = { reel: "", clip: "", top: 0 };   // (2026-12-31, owner: open "with that particular scene selected") the scene the desk shows, and how far down it is
let WD_REFOCUS = null;   // {id, sel}: the cursor to put back once a save from the keyboard has redrawn the page
function writingDesk(r, inline = null) {
  const key = "desk:" + r.id, saved = inline ? r.script ?? "" : $("#r-script")?.value ?? r.script ?? "";
  let draft = null; try { draft = localStorage.getItem(key); } catch { /* private mode */ }
  const live = inline && WD_LIVE[r.id] != null && WD_LIVE[r.id] !== saved ? WD_LIVE[r.id] : null, start = live ?? saved;
  const hasDraft = live == null && draft != null && draft !== saved;
  const size = Number(prefs.deskSize) || 17, spell = prefs.deskSpell !== false;
  const body = `${hasDraft ? `<div class="alert warn wd-draft" style="margin-top:8px;font-size:var(--size-small)">You have unsaved writing from before. <button type="button" class="small wd-restore">Bring it back</button> <button type="button" class="ghost small wd-discard">Throw it away</button></div>` : ""}
    <div class="wd-bar">
      <button type="button" class="ghost small icon-only wd-undo" data-tip="Undo (⌘Z)" aria-label="Undo">↶</button>
      <button type="button" class="ghost small icon-only wd-redo" data-tip="Redo (⇧⌘Z)" aria-label="Redo">↷</button>
      <span class="wd-sep"></span>
      <button type="button" class="ghost small" data-ins="scene" data-tip="A new scene heading where the cursor is (every scene is numbered again)">＋ Scene</button>
      <button type="button" class="ghost small" data-ins="vo" data-tip="A voiceover line: what's spoken">VO:</button>
      <button type="button" class="ghost small" data-ins="text" data-tip="Words shown big on the video">On-screen:</button>
      <button type="button" class="ghost small" data-ins="visual" data-tip="What's shown in the scene (not spoken)">Visual:</button>
      <button type="button" class="ghost small" data-ins="pause" data-tip="A short pause in the voice (expressive voices)">Pause</button>
      <button type="button" class="ghost small wd-emo" data-tip="How the line is said: put a dialogue delivery at its start (expressive voices)">Delivery</button>
      <button type="button" class="ghost small" data-ins="split" data-tip="A split marker: ⑂ Split into clips cuts the script here">--- Split</button>
      <span class="wd-emoji-wrap"><button type="button" class="ghost small wd-emoji-btn" data-tip="Put in an emoji (or press ⌃⌘Space for all of them)" aria-label="Emoji">😀</button>
        <div class="wd-emoji" hidden>${WD_EMOJIS.map(([g, xs]) => `<div class="wd-eg"><span class="muted">${g}</span>${xs.split(" ").map((e) => `<button type="button" data-emoji="${e}">${e}</button>`).join("")}</div>`).join("")}
          <div class="muted" style="font-size:var(--size-tiny);margin-top:4px">All emojis: ⌃⌘Space</div></div></span>
      <span class="grow"></span>
      <button type="button" class="ghost small icon-only wd-find-btn" data-tip="Find and replace (⌘F)" aria-label="Find and replace">🔍</button>
      <button type="button" class="ghost small icon-only" data-size="-1" data-tip="Smaller text" aria-label="Smaller text">A−</button>
      <button type="button" class="ghost small icon-only" data-size="1" data-tip="Bigger text" aria-label="Bigger text">A+</button>
      <button type="button" class="ghost small wd-spell ${spell ? "on" : ""}" aria-pressed="${spell}" data-tip="Spellcheck on or off (off is quieter for Hindi and Hinglish)">abc✓</button>
    </div>
    <div class="wd-find" hidden><input class="wd-q" placeholder="Find" aria-label="Find"><input class="wd-r" placeholder="Replace with" aria-label="Replace with">
      <button type="button" class="ghost small wd-next">Next</button><button type="button" class="ghost small wd-rep">Replace</button><button type="button" class="ghost small wd-all">Replace all</button><span class="muted wd-found" style="font-size:var(--size-small)"></span></div>
    <div class="wd-main">
      <aside class="wd-outline" aria-label="Scenes"><div class="wd-ol-h">Scenes</div><div class="wd-ol"></div></aside>
      <div class="wd-editor" style="font-size:${size}px"><div class="wd-doc" contenteditable="true" spellcheck="${spell}" role="textbox" aria-multiline="true" aria-label="Script" data-ph="Scene 1 (Hook): …"></div>
        ${inline ? "" : `<textarea name="script" hidden></textarea>`}</div>
    </div>`;
  const saveText = async (t) => {
    const done = () => {   // (code review 2026-12-08 #46) a draft count still waiting is dropped; writing typed after Save stays a draft
      clearTimeout(doc._t);
      try { const now = field.value; if (now !== t) localStorage.setItem(key, now); else localStorage.removeItem(key); } catch { /* */ }
      const box = $("#r-script"); if (box) box.value = t; return true; };
    if (t === (r.script ?? "")) return done();
    // (2026-12-20) the video's copy takes the new text before the save redraws the page, so the desk drawn again counts it
    // as saved (it came back as "changed", Save on, and the page stopped updating); put back if the save fails
    if (inline) WD_LIVE[r.id] = t;   // the page may be drawn again while it asks
    const ask = await askScriptScenes(r, t).catch(() => ({ go: false }));
    if (!ask.go) return false;
    const was = r.script ?? "", full = REELS_FULL.get(r.id), setTo = (x) => { r.script = x; if (full && full !== r) full.script = x; };
    setTo(t); if (inline) delete WD_LIVE[r.id];
    // Undo sends the old script: a scene the edit added goes again. One it removed is in Recently deleted, so that has no Undo.
    return (ask.remove ? call("POST", `reels/${r.id}`, { script: t, remove_scenes: true })
      : editStep(`Changed the script of “${short(r.title)}”`, `reels/${r.id}`, { script: t }, { script: was, remove_scenes: true })).then(done)
      .catch(() => { setTo(was); if (inline) WD_LIVE[r.id] = t; return false; }); };
  if (inline) inline.innerHTML = `<div class="wd-head"><b>Writing desk</b><span class="grow"></span><span class="muted wd-stats"></span><button type="button" class="ghost small" id="split-script" data-tip="Split the script into parts, one clip for each">Split into clips</button></div>${body}
    <div class="row" style="margin-top:8px;justify-content:space-between"><span class="muted" style="font-size:var(--size-small)">⌘S or leaving the desk saves · ⌘Z undo, ⇧⌘Z redo · drafts are kept on this Mac until saved</span>
      <button type="button" class="small wd-save" disabled>Save</button></div>`;
  else modal(`<div class="wd-head"><h2 style="margin:0">Writing desk</h2><span class="muted wd-title">${esc(short(r.title, 70))}</span><span class="grow"></span><span class="muted wd-stats"></span></div>
    ${body}
    <div class="row" style="margin-top:10px;justify-content:space-between"><span class="muted" style="font-size:var(--size-small)">⌘S saves · ⌘Z undo, ⇧⌘Z redo · drafts are kept on this Mac until saved</span>
      <span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button value="save">Save</button></span></div>`,
  (fd) => saveText(String(fd.get("script") ?? "")), { cls: "wide script-pop" });
  const root = inline || $("#modal-body"), doc = $(".wd-doc", root), field = inline ? $("#r-script") || inline.appendChild(Object.assign(document.createElement("textarea"), { hidden: true })) : $('textarea[name="script"]', root), ed = $(".wd-editor", root);

  // ---- the page: one line of the script per block, its parts shown in their own style (the text itself is unchanged)
  const lineHtml = (l) => {
    if (/^\s*(scene\b|#)/i.test(l)) return `<div class="dl dl-scene">${esc(l) || "<br>"}</div>`;
    if (/^\s*---\s*$/.test(l)) return `<div class="dl dl-split">${esc(l)}</div>`;
    const mm = /^(\s*)(vo|voice ?over|on-?screen|visual)(\s*:)/i.exec(l), os = mm && /^o/i.test(mm[2]), vis = mm && /^vi/i.test(mm[2]);
    const head = mm ? `${esc(mm[1])}<span class="tk ${vis ? "tk-vis" : os ? "tk-os" : "tk-vo"}">${esc(mm[2] + mm[3])}</span>` : "";
    const body = esc(mm ? l.slice(mm[0].length) : l)
      .replace(/^(\s*)(\([a-z][a-z0-9 _.-]*\))/i, '$1<span class="tk tk-emo">$2</span>')
      .replace(/\[pause[^\]]*\]/gi, (x) => `<span class="tk tk-pause">${x}</span>`);
    return `<div class="dl${vis ? " dl-vis" : os ? " dl-os" : mm ? " dl-vo" : ""}">${head}${body || (head ? "" : "<br>")}</div>`;
  };
  const getText = () => [...doc.childNodes].map((n) => n.nodeName === "BR" ? "" : n.nodeType === 1 && n.querySelector("div") ? n.innerText.replace(/\n$/, "") : n.textContent).join("\n");
  const lines = () => [...doc.childNodes];
  const offsetOf = (node, off) => {   // a place in the page as a count of characters into the script
    let total = 0;
    if (node === doc) { lines().slice(0, off).forEach((ln) => { total += (ln.textContent || "").length + 1; }); return Math.max(0, total - (off >= lines().length && off ? 1 : 0)); }
    for (const ln of lines()) {
      if (ln === node || ln.contains(node)) { const rg = document.createRange(); rg.setStart(ln, 0); rg.setEnd(node, off); return total + rg.toString().length; }
      total += (ln.textContent || "").length + 1;
    }
    return total;
  };
  const getSel = () => { const sl = getSelection(); if (!sl.rangeCount || !doc.contains(sl.anchorNode)) return lastSel;
    const a = offsetOf(sl.anchorNode, sl.anchorOffset), b = offsetOf(sl.focusNode, sl.focusOffset); return [Math.min(a, b), Math.max(a, b)]; };
  const deep = (el, o) => { const w = document.createTreeWalker(el, NodeFilter.SHOW_TEXT); let n, last = null; while ((n = w.nextNode())) { last = n; if (o <= n.length) return [n, o]; o -= n.length; } return last ? [last, last.length] : [el, 0]; };
  const placeOf = (o) => { let acc = 0; for (const ln of lines()) { const L = (ln.textContent || "").length; if (o <= acc + L) return deep(ln, o - acc); acc += L + 1; } const ln = lines().at(-1); return ln ? deep(ln, (ln.textContent || "").length) : [doc, 0]; };
  const setSel = (a, b = a) => { const [n1, o1] = placeOf(a), [n2, o2] = placeOf(b), rg = document.createRange(); rg.setStart(n1, o1); rg.setEnd(n2, o2); const sl = getSelection(); sl.removeAllRanges(); sl.addRange(rg); lastSel = [a, b]; };
  let lastSel = [0, 0];
  const facts = sceneFacts(r);   // under each scene's heading, from the scene itself: not part of the text
  const showFacts = (text) => { for (const h of r.clips?.length ? scriptScenes(r, text) : []) { const ln = doc.childNodes[h.line]; if (ln?.dataset) ln.dataset.facts = facts.get(h.id)?.words || "not a scene of the video yet"; } };
  const draw = (text, a, b = a) => { doc.innerHTML = text.split("\n").map(lineHtml).join(""); showFacts(text); doc.classList.toggle("empty", !text); field.value = text; if (a != null) setSel(a, b); };
  // ---- undo and redo: the page keeps its own history (typing close together is one step)
  const hist = [{ text: start, sel: [0, 0] }]; let hi = 0, lastPush = 0;
  const push = (text, sel, merge) => {
    if (hist[hi].text === text) { hist[hi].sel = sel; return; }
    hist.splice(hi + 1);
    if (merge && hi > 0 && Date.now() - lastPush < 900) hist[hi] = { text, sel }; else { hist.push({ text, sel }); hi = hist.length - 1; }
    lastPush = merge ? Date.now() : 0;
    buttons();
  };
  const buttons = () => { $(".wd-undo", root).disabled = hi === 0; $(".wd-redo", root).disabled = hi >= hist.length - 1; };
  const goTo = (k) => { if (k < 0 || k >= hist.length) return; hi = k; doc.focus(); draw(hist[k].text, ...hist[k].sel); lastPush = 0; buttons(); changed(); };
  const undo = () => goTo(hi - 1), redo = () => goTo(hi + 1);
  // ---- changes: typed (redrawn in place, the cursor kept), or made by a button
  const changed = () => { root.dispatchEvent(new Event("input", { bubbles: true })); clearTimeout(doc._t); doc._t = setTimeout(stats, 150); unsaved(); };
  const unsaved = () => {   // inline: changes not saved yet (Save comes on; a redraw in the background waits)
    if (!inline) return;
    const d = getText() !== saved; inline.classList.toggle("dirty", d); const save = $(".wd-save", root); if (save) save.disabled = !d;   // (the desk may have been left meanwhile)
  };
  let composing = false;
  const typed = () => { if (composing) return; const text = getText(), sel = getSel(); draw(text, ...sel); push(text, sel, true); changed(); };
  doc.addEventListener("compositionstart", () => { composing = true; });   // Hindi and other input methods: wait until the letter is finished
  doc.addEventListener("compositionend", () => { composing = false; typed(); });
  doc.addEventListener("input", (e) => { if (!e.isComposing) typed(); });
  const edit = (text, a, b = a) => { doc.focus(); draw(text, a, b); push(text, [a, b], false); changed(); };
  doc.addEventListener("paste", (e) => { e.preventDefault(); insert(e.clipboardData.getData("text/plain").replace(/\r\n?/g, "\n")); });
  doc.addEventListener("drop", (e) => e.preventDefault());
  doc.addEventListener("keyup", () => { lastSel = getSel(); }); doc.addEventListener("mouseup", () => { lastSel = getSel(); });
  doc.addEventListener("keydown", (e) => {
    const k = e.key.toLowerCase();
    if ((e.metaKey || e.ctrlKey) && k === "z") { e.preventDefault(); e.stopPropagation(); e.shiftKey ? redo() : undo(); }
    if ((e.metaKey || e.ctrlKey) && k === "y") { e.preventDefault(); e.stopPropagation(); redo(); }
    if (e.key === "Tab" && !e.shiftKey) { e.preventDefault(); insert("    "); }   // (code review 2026-12-08 #43) Shift+Tab moves on, out of the desk
  });
  $(".wd-undo", root).onclick = undo; $(".wd-redo", root).onclick = redo;

  const words = (t) => t.trim().split(/\s+/).filter(Boolean).length;
  // What's spoken: not scene headings, ---, On-screen: or Visual: lines, nor anything under a "# Notes" heading (sources, credits).
  const isNotes = (l) => /^\s*#+\s*notes\b/i.test(l);
  const notNotes = (ls) => { let inNotes = false; return ls.filter((l) => { if (/^\s*(scene\b|#)/i.test(l)) inNotes = isNotes(l); return !inNotes; }); };
  const spoken = (t) => notNotes(t.split("\n")).filter((l) => !/^\s*(scene\b|#|---|on-?screen\s*:|visual\s*:)/i.test(l)).map((l) => l.replace(/^\s*(vo|voice ?over)\s*:\s*/i, "").replace(/\[pause[^\]]*\]|\([a-z][^)]*\)/gi, "")).join(" ");
  const heads = (t) => { const out = []; let at = 0; t.split("\n").forEach((l, n) => { if (/^\s*(scene\b|#)/i.test(l)) out.push({ title: l.trim().replace(/^#+\s*/, ""), line: n, at }); at += l.length + 1; }); return out; };
  // the picked scene: its heading's line in the text, its mark in the list, and the text scrolled to it (the page itself stays still)
  const lineOf = (id) => (id && scriptScenes(r, getText()).find((h) => h.id === id)?.line) ?? -1;
  const mark = (b) => { $$(".wd-ol-i", root).forEach((x) => x.toggleAttribute("aria-current", x === b)); const l = b?.closest(".wd-outline"); if (l) l.scrollTop += b.getBoundingClientRect().top - l.getBoundingClientRect().top - l.clientHeight / 3; };
  const toLine = (n, behavior = "auto") => { const ln = lines()[n]; if (ln?.getBoundingClientRect) ed.scrollTo({ top: ed.scrollTop + ln.getBoundingClientRect().top - ed.getBoundingClientRect().top - 8, behavior }); };
  const stats = () => {
    const t = getText(), sec = Math.round(words(spoken(t)) / DESK_WPS);
    $(".wd-stats", root).textContent = `${words(t)} words · ${t.length} characters · about ${sec >= 60 ? `${Math.floor(sec / 60)} min ${sec % 60} s` : `${sec} s`} spoken`;
    const hs = heads(t), ls = t.split("\n"), of = new Map(scriptScenes(r, t).map((h) => [h.line, facts.get(h.id)]));
    $(".wd-ol", root).innerHTML = hs.length ? hs.map((h, i) => { const body = ls.slice(h.line + 1, hs[i + 1]?.line ?? ls.length).join("\n");
      if (isNotes(ls[h.line])) return `<button type="button" class="wd-ol-i wd-ol-notes" data-at="${h.at}" data-line="${h.line}"><b>Notes</b><span class="muted">not spoken</span></button>`;
      return `<button type="button" class="wd-ol-i" data-at="${h.at}" data-line="${h.line}"><b>${esc(short(h.title, 34))}</b><span class="muted">${words(spoken(body))} words · ${t === saved && of.get(h.line) ? Math.round(of.get(h.line).secs * 10) / 10 : Math.round(words(spoken(body)) / DESK_WPS)} s</span></button>`; }).join("")
      : `<div class="muted" style="font-size:var(--size-small)">Start a line with “Scene” (＋ Scene) and the scenes show here.</div>`;
    $$(".wd-ol-i", root).forEach((b) => b.onclick = () => { doc.focus(); setSel(Number(b.dataset.at)); mark(b); toLine(Number(b.dataset.line), "smooth"); });
    if (inline) mark($(`.wd-ol-i[data-line="${lineOf(WD_AT.clip)}"]`, root));
    try { if (t !== saved) localStorage.setItem(key, t); else localStorage.removeItem(key); } catch { /* */ }
    if (inline) { if (t !== saved) WD_LIVE[r.id] = t; else delete WD_LIVE[r.id]; }
  };
  // ---- the toolbar
  const insert = (text, atLineStart = false) => {
    const t = getText(); let [a, b] = getSel();
    if (atLineStart) { a = b = t.lastIndexOf("\n", a - 1) + 1; }
    edit(t.slice(0, a) + text + t.slice(b), a + text.length);
  };
  const newLine = (text) => { const t = getText(), [a] = getSel(), before = t.slice(0, a); insert((before && !before.endsWith("\n") ? "\n" : "") + text); };
  const renumber = () => {   // every "Scene n" heading numbered again from 1, in order (the cursor stays where it was)
    let k = 0; const t = getText(), [a] = getSel(), fix = (x) => x.replace(/^(\s*)scene\s+\d+/gim, (y, sp) => `${sp}Scene ${++k}`);
    const before = fix(t.slice(0, a)), after = fix(t.slice(a));
    if (before + after !== t) { draw(before + after, before.length); hist[hi] = { text: before + after, sel: [before.length, before.length] }; field.value = before + after; changed(); }
  };
  $$("[data-ins]", root).forEach((b) => b.onclick = () => {
    const k = b.dataset.ins;
    if (k === "scene") { newLine(`${getText().trim() ? "\n" : ""}Scene 0: `); renumber(); }
    if (k === "vo") newLine("VO: ");
    if (k === "text") newLine("On-screen: ");
    if (k === "visual") newLine("Visual: ");
    if (k === "pause") insert(" [pause 0.6] ");
    if (k === "split") newLine("---\n");
  });
  $(".wd-emo", root).onclick = async () => {   // the line's delivery goes after its "VO:", in place of the one it has
    const t = getText(), at = t.lastIndexOf("\n", getSel()[0] - 1) + 1, end = (t.indexOf("\n", at) + 1 || t.length + 1) - 1, m = /^(\s*(?:VO\s*:\s*)?)(?:\(\s*([^)\d]*?)\s*([\d.]+)?\s*\)\s*)?(.*)$/i.exec(t.slice(at, end));
    const n = await pickDelivery({ owners: [reelProject(r), r].filter(Boolean), cur: m[2]?.toLowerCase() || "-" });
    if (!n || getText() !== t) return;
    const head = `${m[1]}(${n}${m[3] ? " " + m[3] : ""}) `;
    edit(t.slice(0, at) + head + m[4] + t.slice(end), at + head.length);
  };
  const pal = $(".wd-emoji", root);
  $(".wd-emoji-btn", root).onclick = (e) => { e.stopPropagation(); pal.hidden = !pal.hidden; };
  $$("[data-emoji]", pal).forEach((b) => b.onclick = () => { insert(b.dataset.emoji); pal.hidden = true; });
  root.addEventListener("click", (e) => { if (!e.target.closest(".wd-emoji-wrap")) pal.hidden = true; });
  $$("[data-size]", root).forEach((b) => b.onclick = () => { prefs.deskSize = Math.min(28, Math.max(12, (Number(prefs.deskSize) || 17) + Number(b.dataset.size))); savePrefs(); ed.style.fontSize = prefs.deskSize + "px"; });
  $(".wd-spell", root).onclick = (e) => { prefs.deskSpell = !(prefs.deskSpell !== false); savePrefs(); doc.spellcheck = prefs.deskSpell; e.currentTarget.classList.toggle("on", prefs.deskSpell); e.currentTarget.setAttribute("aria-pressed", String(prefs.deskSpell)); };
  // ---- find and replace (not case-sensitive)
  const fb = $(".wd-find", root), q = $(".wd-q", root), rp = $(".wd-r", root);
  const reOf = () => new RegExp(q.value.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"), "gi");
  const found = () => { $(".wd-found", root).textContent = q.value ? `${(getText().match(reOf()) || []).length} found` : ""; };
  const next = () => { if (!q.value) return; const t = getText(), re = reOf(); re.lastIndex = getSel()[1]; let m0 = re.exec(t); if (!m0) { re.lastIndex = 0; m0 = re.exec(t); }
    if (m0) { doc.focus(); setSel(m0.index, m0.index + m0[0].length); getSelection().getRangeAt(0).startContainer.parentElement?.scrollIntoView({ block: "nearest" }); } };
  $(".wd-find-btn", root).onclick = () => { fb.hidden = !fb.hidden; if (!fb.hidden) { const [a, b] = getSel(); q.value = getText().slice(a, b) || q.value; q.focus(); found(); } };
  q.oninput = found; q.onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); next(); } };
  $(".wd-next", root).onclick = next;
  $(".wd-rep", root).onclick = () => { const t = getText(), [a, b] = lastSel; if (q.value && t.slice(a, b).toLowerCase() === q.value.toLowerCase()) { edit(t.slice(0, a) + rp.value + t.slice(b), a + rp.value.length); } next(); found(); };
  $(".wd-all", root).onclick = () => { if (!q.value) return; const t = getText(), n = (t.match(reOf()) || []).length; edit(t.replace(reOf(), () => rp.value), 0); toast(`Replaced ${n}`); found(); };   // (code review 2026-12-08 #46) "$" in the replacement is plain text, as in Replace
  root.addEventListener("keydown", (e) => {
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "f") { e.preventDefault(); $(".wd-find-btn", root).click(); }
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "s") { e.preventDefault(); e.stopPropagation(); root.querySelector(inline ? ".wd-save" : 'button[value="save"]').click(); }
  });
  $(".wd-restore", root)?.addEventListener("click", () => { edit(draft, 0); $(".wd-draft", root).remove(); });
  $(".wd-discard", root)?.addEventListener("click", () => { try { localStorage.removeItem(key); } catch { /* */ } $(".wd-draft", root).remove(); });
  draw(start, null); buttons(); stats();
  if (!inline) { setTimeout(() => { doc.focus(); setSel(0); }, 0); return; }
  unsaved();
  // (2026-12-20) ⌘S while writing: the page drawn again after the save puts the cursor back where it was
  if (WD_REFOCUS?.id === r.id) { const at = WD_REFOCUS.sel; WD_REFOCUS = null; doc.focus(); try { setSel(...at); } catch { /* the text changed under it */ } }
  const save = async () => {   // Save, ⌘S, or leaving the desk with changes
    const t = getText(); if (t === saved || inline._saving) return;
    if (doc.contains(document.activeElement) || doc === document.activeElement) WD_REFOCUS = { id: r.id, sel: getSel() };
    inline._saving = true; inline.classList.remove("dirty"); $(".wd-save", root).disabled = true;
    const ok = await saveText(t).catch(() => false); inline._saving = false;
    if (!ok && inline.isConnected) unsaved();
  };
  $(".wd-save", root).onclick = save;
  $("#split-script", root).onclick = () => inline.classList.contains("dirty") ? toast("Save the script first.") : splitScript(r);
  // drawn again for the same scene: where it was; opened, or another scene picked in the timeline: at that scene
  const stay = WD_AT.reel === r.id && WD_AT.clip === RE.sel;
  if (!stay) { Object.assign(WD_AT, { reel: r.id, clip: RE.sel, top: 0 }); mark($(`.wd-ol-i[data-line="${lineOf(RE.sel)}"]`, root)); toLine(lineOf(RE.sel)); } else ed.scrollTop = WD_AT.top;
  ed.addEventListener("scroll", () => { WD_AT.top = ed.scrollTop; });
  inline.addEventListener("focusout", (e) => { if (!inline.contains(e.relatedTarget)) save(); });
}

