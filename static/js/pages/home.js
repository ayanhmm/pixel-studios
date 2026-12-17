// ------------------------------------------------------------ Home: the front page (kept short on purpose)
function renderHome() {
  const built = S.reels.filter((r) => r.final_file).length;
  const posted = S.reels.filter(postedAnywhere).length;
  const first = S.projects[0];
  $("#main").innerHTML = `
    <section class="home-hero">
      <img src="/logo.svg" alt="" width="72" height="72">
      <div>
        <h2>Make short AI videos, keep them in one place, post them everywhere.</h2>
        <p class="muted">Use free AI video sites by hand, and Pixel Studios does the rest: it picks up your downloads, crops and joins the clips, and publishes to Instagram and YouTube.</p>
        <div class="home-actions">
          <button id="home-new">${first ? "+ New video" : "+ New project"}</button>
          <button class="ghost" data-go="all">All generations</button>
          <button class="ghost" data-go="ideas">Idea Board</button>
          <a class="tour-link" href="/intro.html">Take the tour →</a>
        </div>
      </div>
    </section>
    <div class="home-stats">
      <div><b>${S.projects.length}</b><span>projects</span></div>
      <div><b>${S.reels.length}</b><span>videos</span></div>
      <div><b>${built}</b><span>built</span></div>
      <div><b>${posted}</b><span>posted</span></div>
    </div>
    <div class="home-grid">
      <div class="card"><h3>🎬 Make</h3><p class="muted">Each project keeps one site, one shape and one look, so its videos match.</p></div>
      <div class="card"><h3>🗂 Organise</h3><p class="muted">Clips are filed by site and video. Ideas wait on the Idea Board until you use them.</p></div>
      <div class="card"><h3>🚀 Publish</h3><p class="muted">Send finished videos to your Instagram accounts and YouTube channels from the dashboards.</p></div>
    </div>
    <div class="card">
      <h3>Getting started</h3>
      <ol class="home-steps">
        <li>Pick a site in <a href="/sites">Video</a> (or <a href="/clip-sites">Clipping</a> to cut long videos into shorts) and make a project for it.</li>
        <li>Add a video, copy each clip's prompt to the site, and download the result. It's picked up by itself.</li>
        <li>Build the video, then post it from the <a href="/dash-instagram">Instagram</a> or <a href="/dash-youtube">YouTube</a> dashboard.</li>
      </ol>
      <p class="muted">More help: <a href="/help">How to use</a>.</p>
    </div>`;
  $$("[data-go]", $("#main")).forEach((b) => b.onclick = () => go(b.dataset.go));
  $("#home-new").onclick = () => first ? homeNewVideo() : editProject(null);
}
// (2026-12-17, owner) Home's + New video makes a new video. It went to the first project in the list, which looked like a
// random project opening. One project: its New video pop-up at once; more: which project first (the one used last on top).
function homeNewVideo() {
  const ps = S.projects || [];
  if (ps.length === 1) return newVideoDialog(ps[0]);
  const last = (p) => reelsOf(p.id).reduce((m, r) => (r.created || "") > m ? r.created || "" : m, p.created || "");
  const sorted = [...ps].sort((a, b) => last(b).localeCompare(last(a)) || String(a.name).localeCompare(String(b.name)));
  modal(`<h2>New video</h2><label>In which project?</label>
    <select name="project" class="hn-project">${sorted.map((p) => `<option value="${esc(p.id)}">${esc(p.name)}</option>`).join("")}</select>
    <div class="muted" style="font-size:12px;margin-top:4px">A project keeps one site, one shape and one look, so its videos match.</div>
    <div class="row" style="justify-content:flex-end;gap:8px;margin-top:14px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save" data-save>Next</button></div>`,
  (fd) => { const p = projectOf(String(fd.get("project") || "")); if (p) setTimeout(() => newVideoDialog(p), 0); return true; }, { nodirty: true });
}

