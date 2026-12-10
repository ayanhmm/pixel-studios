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
  $("#home-new").onclick = () => first ? go(first.id) : editProject(null);
}

