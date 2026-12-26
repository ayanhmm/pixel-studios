// ------------------------------------------------------------ Instructions (README.md and docs/guide/ for people, agents/ for agents)
const DOCS = {};          // kind -> {text, updated}
let docsShown = "";       // what #main currently shows, so the 2-second refresh doesn't reset scroll or search
const docQuery = { human: "", agents: "", ideas: "", inbox: "", clipping: "" };
// Each Instructions page: its title, a line about it, and where its text comes from (a whole guide, or one "## " part of the
// guide: README.md's opening and docs/guide/*.md, joined by the server).
const DOC_PAGES = {
  human: { title: "How to use Pixel Studios", file: "human", blurb: "The full guide, the same as <code>docs/guide/</code> in the app folder." },
  agents: { title: "Instructions for AI agents", file: "agents",
    blurb: "What an AI agent (for example Claude Code) needs to run the studio for you: what it may and may not do, the API, and a recipe. The same as the <code>user-additional-features/agent autopilot/agents</code> folder in the app folder (start at <code>agents/main.md</code>)." },
  ideas: { title: "Idea Board", file: "human", section: "Idea Board", blurb: "How to keep ideas, notes and pictures for later, and turn one into a video. Part of the guide in <code>docs/guide/</code>." },
  clipping: { title: "Clipping projects", file: "human", section: "Clipping projects",
    blurb: "How to make shorts from long videos with the clipping sites, and which videos you're allowed to clip. Part of the guide in <code>docs/guide/</code>." },
  inbox: { title: "AI Scripts", file: "human", section: "AI Scripts", blurb: "How AI agents hand you scripts, and how you review them and make videos. Part of the guide in <code>docs/guide/</code>." },
  catalog: { title: "Connections", file: "human", section: ["Connections", "Config files", "Sound: music and voiceovers", "Openverse", "Captions: a captioned version"],
    blurb: "Connections' pages: video, clipping and caption sites, your audio and images, Openverse, and models on your own Mac. Part of the guide in <code>docs/guide/</code>." },
  local: { title: "Local models", file: "human", section: "Local models", blurb: "Add tools and models that run on your own Mac: roles, the folder each model lives in, pixel-host.json, testing, and step-by-step setups for the ones on this Mac. The guide of the locally hosted models add-on (<code>user-additional-features/locally hosted models/guide/</code>); without it, <code>docs/guide/08-local-models.md</code> says what is missing." },
  drawing: { title: "Drawing desk", file: "human", section: "Drawing desk", blurb: "How to draw characters, places and things that move: the tools, the layers, a first character step by step. Part of the guide in <code>docs/guide/</code>." },
  templates: { title: "Catalog: templates", file: "human", section: "Templates", blurb: "The Catalog section: how scenes the studio makes look and move: blocks, templates, what they need, and using them on projects, videos and scenes. Part of the guide in <code>docs/guide/</code>." },
};
// The guides, in the order of the row at the top of the page: [page, DOC_PAGES key, label, logo]. (Connect Instagram is
// added by the Instagram publishing add-on.)
const GUIDES = [["help", "human", "How to use", appIcon("how-to-use", 20)],
  ["help-clipping", "clipping", "Clipping projects", appIcon("video-clipping", 20)], ["help-ideas", "ideas", "Idea Board", appIcon("idea-board", 20)],
  ["help-inbox", "inbox", "AI Scripts", appIcon("script-inbox", 20)], ["help-templates", "templates", "Catalog", appIcon("templates", 20)], ["help-drawing-desk", "drawing", "Drawing desk", appIcon("images", 20)], ["help-catalog", "catalog", "Connections", appIcon("catalog", 20)], ["help-local", "local", "Local models", appIcon("local-models", 20)], ["help-agents", "agents", "For AI agents", appIcon("ai-agents", 20)]];
// One "## <name>…" part of a guide, up to the next "## ".
function docSection(text, name) {
  if (Array.isArray(name)) return name.map((n) => docSection(text, n)).join("\n\n");   // several sections, in this order
  const lines = text.split("\n"), start = lines.findIndex((l) => l.startsWith("## " + name));
  if (start < 0) return text;
  let end = lines.findIndex((l, i) => i > start && l.startsWith("## "));
  if (end < 0) end = lines.length;
  return lines.slice(start, end).join("\n");
}

function inlineMd(t) {
  const codes = [];
  t = esc(t).replace(/`([^`]+)`/g, (_, c) => `\u0000${codes.push(c) - 1}\u0000`);
  // a link to a heading in another docs/guide/ file ("06-x.md#part") points at that heading on this same joined page here
  t = t.replace(/\[([^\]]+)\]\(([^)\s]+)\)/g, (_, txt, url) => `<a href="${url.replace(/^[\w-]+\.md(?=#)/, "")}" ${/^https?:/.test(url) ? 'target="_blank" rel="noopener"' : ""}>${txt}</a>`)
    .replace(/&lt;(https?:\/\/[^\s&]+)&gt;/g, '<a href="$1" target="_blank" rel="noopener">$1</a>')
    .replace(/\*\*([^*]+)\*\*/g, "<b>$1</b>")
    .replace(/(^|[\s(])\*([^*\s][^*]*)\*/g, "$1<i>$2</i>")
    .replace(/(^|[\s(])_([^_\s][^_]*)_(?=[\s).,;:!?]|$)/g, "$1<i>$2</i>");
  return t.replace(/\u0000(\d+)\u0000/g, (_, i) => `<code>${codes[i]}</code>`);
}

const headingId = (t) => "h-" + t.toLowerCase().replace(/<[^>]+>/g, "").replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");

function mdToHtml(md) {
  const lines = md.replace(/\r/g, "").split("\n");
  const out = [];
  let i = 0;
  const listStack = [];   // [{type, indent}]
  const closeLists = (indent = -1) => { while (listStack.length && listStack[listStack.length - 1].indent > indent) out.push(`</li></${listStack.pop().type}>`); };
  while (i < lines.length) {
    const line = lines[i];
    if (/^```/.test(line)) {
      closeLists();
      const buf = [];
      for (i++; i < lines.length && !/^```/.test(lines[i]); i++) buf.push(lines[i]);
      out.push(`<pre class="md-code"><code>${esc(buf.join("\n"))}</code></pre>`);
      i++; continue;
    }
    const h = line.match(/^(#{1,4})\s+(.*)$/);
    if (h) { closeLists(); const html = inlineMd(h[2]); out.push(`<h${h[1].length} id="${headingId(html)}">${html}</h${h[1].length}>`); i++; continue; }
    if (/^---+\s*$/.test(line)) { closeLists(); out.push("<hr>"); i++; continue; }
    const img = line.match(/^!\[([^\]]*)\]\(([^)\s]+)\)\s*$/);
    if (img) {   // (pictures are written ../../static/guide/<file> so GitHub shows them; the studio serves them at /guide/<file>) a picture, or a short screen recording (.mp4: plays only when you press play, like every video here)
      closeLists();
      const src = esc(img[2].replace(/^(\.\.\/)+static\/guide\//, "/guide/")), cap = img[1] ? `<figcaption>${inlineMd(img[1])}</figcaption>` : "";
      out.push(/\.mp4$/i.test(img[2])
        ? `<figure class="md-fig md-rec"><video src="${src}" poster="${src.replace(/\.mp4$/i, "-poster.jpg")}" controls muted playsinline preload="none"></video>${cap}</figure>`
        : `<figure class="md-fig"><a href="${src}" target="_blank" rel="noopener"><img src="${src}" alt="${esc(img[1])}" loading="lazy"></a>${cap}</figure>`);
      i++; continue;
    }
    if (/^\|/.test(line) && /^\|[\s:|-]+\|\s*$/.test(lines[i + 1] || "")) {
      closeLists();
      const cells = (l) => l.replace(/^\||\|\s*$/g, "").split(/(?<!\\)\|/).map((c) => inlineMd(c.trim().replace(/\\\|/g, "|")));
      const head = cells(line);
      i += 2;
      const rows = [];
      while (i < lines.length && /^\|/.test(lines[i])) rows.push(cells(lines[i++]));
      out.push(`<table class="md-table"><thead><tr>${head.map((c) => `<th>${c}</th>`).join("")}</tr></thead><tbody>${rows.map((r) => `<tr>${r.map((c) => `<td>${c}</td>`).join("")}</tr>`).join("")}</tbody></table>`);
      continue;
    }
    if (/^>\s?/.test(line)) {
      closeLists();
      const buf = [];
      while (i < lines.length && /^>\s?/.test(lines[i])) buf.push(lines[i++].replace(/^>\s?/, ""));
      out.push(`<blockquote>${inlineMd(buf.join(" "))}</blockquote>`);
      continue;
    }
    const li = line.match(/^(\s*)([-*]|\d+\.)\s+(.*)$/);
    if (li) {
      const indent = li[1].length, type = /\d/.test(li[2]) ? "ol" : "ul";
      const top = listStack[listStack.length - 1];
      if (!top || indent > top.indent) { out.push(`<${type}>`); listStack.push({ type, indent }); }
      else { closeLists(indent); out.push("</li>"); }
      let text = li[3];
      while (i + 1 < lines.length && /^\s{2,}\S/.test(lines[i + 1]) && !/^\s*([-*]|\d+\.)\s/.test(lines[i + 1])) text += " " + lines[++i].trim();
      out.push(`<li>${inlineMd(text)}`);
      i++; continue;
    }
    if (!line.trim()) { if (listStack.length && /^\s+([-*]|\d+\.)\s/.test(lines[i + 1] || "")) { i++; continue; } closeLists(); i++; continue; }
    closeLists();
    const buf = [line];
    while (i + 1 < lines.length && lines[i + 1].trim() && !/^(#{1,4}\s|```|\||>|---|\s*([-*]|\d+\.)\s)/.test(lines[i + 1])) buf.push(lines[++i]);
    const para = inlineMd(buf.join(" ")), topic = para.match(/^<b>([^<]{1,70}?):<\/b>\s*([\s\S]*)$/);
    out.push(topic ? `<div class="md-topic"><div class="md-topic-h">${topic[1]}</div><p>${topic[2].replace(/^[a-z]/, (c) => c.toUpperCase())}</p></div>` : `<p>${para}</p>`);
    i++;
  }
  closeLists();
  return out.join("\n");
}

// A guide's mark. (review 2026-12-23) It may be a function, so a mark whose drawing carries its own ids (the Instagram
// one has a gradient) is drawn afresh wherever it shows: one kept answer drawn twice put the same id on the page twice.
const guideIcon = (ic) => (typeof ic === "function" ? ic() : ic) || "";
// The row of guides at the top of a guide's page.
const guideTabs = (kind) => `<nav class="guide-tabs" aria-label="Guides"><a href="/home" class="guide-tab guide-home"><img src="/logo.svg" alt="" width="20" height="20"><span>Home</span></a>${GUIDES.map(([pg, k, label, ic]) =>
  `<a href="/${pg}" class="guide-tab ${k === kind ? "on" : ""}" ${k === kind ? 'aria-current="page"' : ""}>${guideIcon(ic)}<span>${esc(label)}</span></a>`).join("")}</nav>`;
async function renderDocs(kind) {
  const page = DOC_PAGES[kind];
  const off = kind === "agents" && !agentsOn();
  if (!off && (!DOCS[page.file] || docsShown === "")) {
    const at = location.pathname, left = () => location.pathname !== at;   // another page may be open by the time it comes: then it isn't drawn over that one
    try { DOCS[page.file] = await (await fetch(`/api/docs/${page.file}`)).json(); }
    catch { if (!left()) $("#main").innerHTML = `<div class="empty">Couldn't load the guide.</div>`; return; }
    if (left()) return;
  }
  if (docsShown === kind) return;   // already on screen: keep scroll position and search
  docsShown = kind;
  const whole = off ? { text: "" } : DOCS[page.file];
  const doc = { ...whole, text: page.section ? docSection(whole.text, page.section) : whole.text };
  const agentPath = `${S.config.app_dir || ""}/${AGENT_DOCS}/main.md`;
  const handoff = `Read ${agentPath} and follow it, and my own instructions in ${S.config.app_dir || ""}/user-data/work/user-instructions.md (follow every one there). Pixel Studios runs at http://127.0.0.1:${location.port || 80}. Never post anything unless I ask for that specific video and platform.`;
  const icon = guideIcon((GUIDES.find(([, k]) => k === kind) || [])[3]);
  $("#main").innerHTML = `
    ${guideTabs(kind)}
    <div class="doc-hero">
      <div class="doc-hero-ic">${icon.replace(/width="20" height="20"/g, 'width="34" height="34"')}</div>
      <div class="doc-hero-t"><h2>${esc(page.title)}</h2><div class="doc-hero-blurb">${page.blurb}</div>
      ${off ? noAgentNote() : kind === "agents" ? `
        <label class="doc-hand-l">Paste this to your AI agent to hand it the job</label>
        <div class="full-prompt doc-hand" id="handoff">${esc(handoff)}</div>
        <div class="row" style="margin-top:10px;gap:8px"><button class="small" id="copy-handoff">Copy this message</button>
          <button class="ghost small" id="copy-guide">Copy the whole guide</button></div>`
      : `<div class="doc-search-row"><span class="doc-search-ic" aria-hidden="true">⌕</span><input id="doc-search" type="search" placeholder="Search this guide…" value="${esc(docQuery[kind])}" data-nodirty>
        <span class="muted" style="font-size:var(--size-small)" id="doc-count"></span></div>`}</div>
    </div>
    ${kind === "agents" ? "" : `<div class="docs-layout">
      <nav class="doc-toc" id="doc-toc"></nav>
      <article class="md doc-article" id="doc-body">${doc.text.trim() ? mdToHtml(doc.text) : `<p class="muted">The guide files (<code>README.md</code> and <code>docs/guide/</code>) aren't in this copy of Pixel Studios.</p>`}</article>
    </div>`}`;
  $("#copy-handoff")?.addEventListener("click", () => copyToast(handoff, "Copied: paste it to your agent"));
  $("#copy-guide")?.addEventListener("click", () => copyToast(doc.text, "Whole guide copied"));
  if (kind === "agents") return;   // the agents' guide is for agents: the page only hands it over
  const body = $("#doc-body");
  // group the article into sections at each h2, so search can show only the matching ones
  const sections = [];
  let cur = null;
  // every part from an h2 on folds (closed at first); the opening lines before the first h2 stay as they are
  let num = 0;
  [...body.childNodes].forEach((n) => {
    if (n.nodeName === "H2") {   // a chapter: a card with its number, title and the start of its first paragraph
      cur = document.createElement("details"); cur.className = "doc-sec";
      const sum = document.createElement("summary"), t = document.createElement("span"), sub = document.createElement("span");
      sum.innerHTML = `<span class="ds-n">${++num}</span>`; t.className = "ds-t"; sub.className = "ds-sub";
      body.insertBefore(cur, n); t.append(n, sub); sum.append(t); sum.insertAdjacentHTML("beforeend", `<span class="ds-chev" aria-hidden="true">›</span>`);
      cur.appendChild(sum);
      const inner = document.createElement("div"); inner.className = "ds-body"; cur.appendChild(inner); cur._inner = inner;
      sections.push(cur);
      return;
    }
    if (!cur) { cur = document.createElement("section"); cur.className = "doc-lead"; body.insertBefore(cur, n); sections.push(cur); }
    (cur._inner || cur).appendChild(n);
  });
  sections.forEach((s) => {   // the preview line under each chapter's title
    const p = s._inner && [...s._inner.querySelectorAll("p, li")].find((x) => x.textContent.trim().length > 30);
    if (p) { const tx = p.textContent.replace(/\s+/g, " ").trim(); $(".ds-sub", s).textContent = tx.length > 150 ? tx.slice(0, 148).replace(/\s+\S*$/, "") + "…" : tx; }
  });
  let n2 = 0;
  $("#doc-toc").innerHTML = `<div class="doc-toc-h">Contents</div>` + [...body.querySelectorAll("h2, h3")]
    .map((h) => `<a href="#" data-to="${esc(h.id)}" class="${h.tagName === "H3" ? "sub" : ""}">${h.tagName === "H2" ? `<span class="toc-n">${++n2}</span>` : ""}<span>${esc(h.textContent)}</span></a>`).join("");   // (code review 2026-12-08 #46) a heading's words as text
  const markToc = () => $$("#doc-toc a").forEach((a) => { const d = document.getElementById(a.dataset.to)?.closest("details"); a.classList.toggle("open", !!d?.open && !a.classList.contains("sub")); });
  sections.forEach((s) => s.tagName === "DETAILS" && s.addEventListener("toggle", markToc));
  $$("#doc-body a[href^='#']").forEach((a) => a.onclick = (e) => {   // a link in the text to another heading ("#auto-pilot-…", GitHub's address for it)
    const h = document.getElementById("h-" + decodeURIComponent(a.getAttribute("href").slice(1)));
    if (!h) return;   // not on this page (a page may show only some parts of the guide): left alone
    e.preventDefault();
    const d = h.closest("details");
    if (d) d.open = true;
    h.scrollIntoView({ behavior: "smooth", block: "start" });
  });
  $$("[data-to]").forEach((a) => a.onclick = (e) => {   // open the part it's in, then go to it
    e.preventDefault();
    const h = document.getElementById(a.dataset.to), d = h?.closest("details");
    if (d) d.open = true;
    h?.scrollIntoView({ behavior: "smooth", block: "start" });
  });
  const search = () => {
    const q = $("#doc-search").value.trim().toLowerCase();
    docQuery[kind] = q;
    body.querySelectorAll("mark").forEach((m) => m.replaceWith(m.textContent));
    body.normalize();
    let shown = 0;
    sections.forEach((s) => {
      const hit = wordsMatch(q, s.textContent);
      s.hidden = !hit;
      if (s.tagName === "DETAILS") s.open = !!(hit && q);   // a search opens the parts it found; clearing it closes them again
      if (hit) shown++;
      if (hit && q) {
        const walker = document.createTreeWalker(s, NodeFilter.SHOW_TEXT);
        const nodes = [];
        while (walker.nextNode()) nodes.push(walker.currentNode);
        const words = searchWords(q).want;
        nodes.forEach((node) => {
          let t = node;
          for (;;) {   // each place a wanted word stands, the nearest first
            const low = t.textContent.toLowerCase(), hits = words.map((w) => [low.indexOf(w), w.length]).filter(([i]) => i >= 0).sort((x, y) => x[0] - y[0] || y[1] - x[1]);
            if (!hits.length) return;
            const mid = t.splitText(hits[0][0]); t = mid.splitText(hits[0][1]);
            const m = document.createElement("mark"); m.textContent = mid.textContent; mid.replaceWith(m);
          }
        });
      }
    });
    $("#doc-count").textContent = !q ? "" : shown ? `${shown} section${shown === 1 ? "" : "s"} match` : NOTHING;
  };
  $("#doc-search").oninput = search;
  if (docQuery[kind]) search();
}

// ------------------------------------------------------------ tab bars
// A row of tabs: items [[key, label (html), extra attributes?]], `on` the current key; each tab carries data-<attr>=key.
// cls: the bar's classes after re-tabs; label: its aria-label; navAttrs: more attributes on the bar; after: html at its end.
const tabBar = (items, on, { attr, cls = "", label = "", navAttrs = "", after = "" }) => `<nav class="re-tabs${cls ? " " + cls : ""}" role="tablist"${label ? ` aria-label="${esc(label)}"` : ""}${navAttrs ? " " + navAttrs : ""}>${items.map(([k, l, extra]) => `<button type="button" role="tab" class="re-tab ${k === on ? "on" : ""}" data-${attr}="${esc(k)}" aria-selected="${k === on}"${extra ? " " + extra : ""}>${l}</button>`).join("")}${after}</nav>`;
// The same row where each tab is a page of its own: items [[key, label (html), address, extra attributes?]].
const linkTabs = (items, on, { cls = "", label = "" } = {}) => `<nav class="re-tabs sub-nav${cls ? " " + cls : ""}"${label ? ` aria-label="${esc(label)}"` : ""}>${items.map(([k, l, href, extra]) =>
  `<a href="${href}" class="re-tab ${k === on ? "on" : ""}"${k === on ? ' aria-current="page"' : ""}${extra ? " " + extra : ""}>${l}</a>`).join("")}</nav>`;
// Wires the tabs (data-<attr>) inside root: a click marks that tab (on, aria-selected), shows its pane if the tabs switch
// panes (panes: [selector, the attribute naming a pane's tab], looked for in panesIn, else root) and calls onPick(key)
// (which may draw everything again instead). Returns pick(key), to do the same from code.
function wireTabBar(root, attr, onPick, { panes = null, panesIn = null } = {}) {
  if (!root) return () => {};
  const tabs = $$(`[data-${attr}]`, root);
  const pick = (k) => {
    tabs.forEach((x) => { const me = x.getAttribute(`data-${attr}`) === k; x.classList.toggle("on", me); x.setAttribute("aria-selected", String(me)); });
    if (panes) $$(panes[0], panesIn || root).forEach((p) => { p.hidden = p.getAttribute(panes[1]) !== k; });
    return onPick?.(k);
  };
  tabs.forEach((b) => b.onclick = () => pick(b.getAttribute(`data-${attr}`)));
  return pick;
}

