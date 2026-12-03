// Publishing to YouTube: its part of the publishing add-on's pages (its name is the studio's): the mark, colour and
// numbers, the Google app and signing channels in, a video's title and settings, and the project's YouTube settings.
(() => {
  const icon = (size = 18) => `<svg class="pf-icon" width="${size}" height="${size}" viewBox="0 0 24 24" role="img" aria-label="YouTube">
    <rect x="1" y="4.5" width="22" height="15" rx="4.2" fill="#ff0033"/><path d="M9.75 8.6v6.8L15.6 12z" fill="#fff"/></svg>`;
  const kindLabel = (r) => r.youtube_kind === "short" ? "Short" : "Video";

  function add() {
    if (!S.youtube_client?.has_client) return googleAppDialog(true);
    return modal(`
      <h2>Add a YouTube channel</h2>
      <div class="muted">A Google tab opens: choose the account (or brand account) that owns the channel, and allow. You come back here and the channel is added. Do this once per channel.</div>
      <label>Name in the studio (optional)</label><input name="name" placeholder="e.g. Nature channel">
      <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Sign in with Google</button></div>`,
    async (fd) => {
      const tab = tabNow();
      const r = await call("POST", "accounts/youtube", { name: fd.get("name") }).catch(() => null);
      if (!r) { tab.close(); return false; }
      tab.go(r.auth_url);
      toast("Finish signing in in the new tab");
    });
  }

  function googleAppDialog(thenAdd) {
    const c = S.youtube_client || {};
    modal(`
    <h2>Google app for YouTube</h2>
    <div class="muted">All your channels sign in through one free app you make in Google Cloud. Set it up once:</div>
    <ol class="muted" style="font-size:12px;margin:8px 0 0 18px;padding:0">
      <li>At console.cloud.google.com make a project and turn on <b>YouTube Data API v3</b>.</li>
      <li><b>OAuth consent screen</b>: External, add your Google accounts as test users, then <b>Publish app</b> (in Testing, sign-ins expire every 7 days).</li>
      <li><b>Credentials → Create OAuth client ID → Desktop app</b>. Paste its client ID and secret here.</li></ol>
    <label>OAuth client ID</label><input name="client_id" value="${esc(c.client_id || "")}" placeholder="…apps.googleusercontent.com" required>
    <label>Client secret ${c.has_client ? "(saved; leave empty to keep it)" : ""}</label><input name="client_secret" type="password" autocomplete="off">
    ${c.has_client && accountsOf("youtube").length ? `<div class="alert warn" style="margin-top:10px;font-size:12px">Changing to a <b>different</b> app means every channel must sign in again.</div>` : ""}
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save</button></div>`,
    async (fd) => {
      const r = await call("POST", "youtube/client", Object.fromEntries(fd)).catch(() => null);
      if (!r) return false;
      toast(r.changed ? "Saved. Sign each channel in again (Sign in again)." : "Google app saved");
      if (thenAdd) setTimeout(() => add(), 50);
    });
  }

  function editor(d) {
    const cats = { 1: "Film & Animation", 2: "Autos & Vehicles", 10: "Music", 15: "Pets & Animals", 17: "Sports", 19: "Travel & Events", 20: "Gaming", 22: "People & Blogs", 23: "Comedy", 24: "Entertainment", 25: "News & Politics", 26: "Howto & Style", 27: "Education", 28: "Science & Technology" };
    return `
    <label>Title (max 100 characters)</label><input class="d-field" data-k="title" maxlength="100" value="${esc(d.title)}">
    <label>Description</label><textarea class="d-field" data-k="description" data-lib rows="4">${esc(d.description)}</textarea>
    <label>Tags, comma-separated</label><input class="d-field" data-k="tags" data-lib value="${esc(d.tags)}">
    <div class="row">
      <div><label>Visibility</label><select class="d-field" data-k="privacy">${["public", "unlisted", "private"].map((v) => `<option ${v === d.privacy ? "selected" : ""}>${v}</option>`).join("")}</select></div>
      <div><label>Category</label><select class="d-field" data-k="category">${Object.entries(cats).map(([k, v]) => `<option value="${k}" ${String(k) === String(d.category) ? "selected" : ""}>${v}</option>`).join("")}</select></div>
    </div>
    <label class="check"><input type="checkbox" class="d-field" data-k="synthetic" ${d.synthetic ? "checked" : ""}> Disclose as altered or synthetic (realistic AI) content</label>
    <label class="check"><input type="checkbox" class="d-field" data-k="made_for_kids" ${d.made_for_kids ? "checked" : ""}> Made for kids</label>`;
  }

  // Edit project → YouTube: title, description and tags, the thumbnail template (saved after the project), visibility…
  function projectForm(st, p) {
    const cats = { 1: "Film & Animation", 10: "Music", 15: "Pets & Animals", 17: "Sports", 19: "Travel & Events", 20: "Gaming", 22: "People & Blogs", 23: "Comedy", 24: "Entertainment", 26: "Howto & Style", 27: "Education", 28: "Science & Technology" };
    const tt = { file: null, remove: false, from: "" };
    const html = `<label>Title template</label><input name="yt_title_template" value="${esc(st.yt_title_template || "{title}")}">
    <label>Description template</label><textarea name="yt_description_template" data-lib rows="3">${esc(st.yt_description_template ?? "")}</textarea>
    <label>Tags, comma-separated</label><input name="yt_tags" data-lib value="${esc(st.yt_tags ?? "")}">
    <label>Thumbnail template <span class="muted" style="font-weight:400">(a picture; each video's title is written over it)</span></label>
    <div class="row" style="gap:10px">${st.yt_thumb?.image ? `<img class="thumb-pre small" src="/user-data/${esc(st.yt_thumb.image)}" alt="">` : ""}
      <label class="small" style="margin:0;cursor:pointer;color:var(--accent)">${st.yt_thumb?.image ? "Change picture…" : "Choose a picture…"}<input type="file" id="tt-file" accept="image/png,image/jpeg,image/webp,image/heic" hidden></label>
      ${st.yt_thumb?.image ? `<button type="button" class="ghost small" id="tt-del">Remove</button>` : ""}
      ${(S.images || []).length ? `<select name="tt_from" style="width:auto"><option value="">or one from your images…</option>${(S.images || []).map((x) => `<option value="${esc(x.id)}">${esc(x.name)}</option>`).join("")}</select>` : ""}
      <span class="muted" id="tt-note" style="font-size:12px"></span></div>
    <div class="row" style="gap:12px;margin-top:6px">
      <label class="b-range">Title colour <input type="color" name="tt_color" value="${esc(st.yt_thumb?.color || "#ffffff")}" style="width:44px;height:28px;padding:2px"></label>
      <label class="b-range">Title at <select name="tt_place">${["top", "middle", "bottom"].map((x) => `<option ${x === (st.yt_thumb?.place || "bottom") ? "selected" : ""}>${x}</option>`).join("")}</select></label>
      <span class="muted" style="font-size:12px">Videos without a thumbnail of their own get: <b>${esc(TMODE_NAMES[thumbModeOf(st)])}</b> (Default settings → Thumbnails)</span>
      ${p ? `<button type="button" class="ghost small" id="tt-mode" data-tip="Open this project's Default settings → Thumbnails">Change it</button>` : ""}</div>
    <div class="row">
      <div><label>Visibility</label><select name="yt_privacy">${["public", "unlisted", "private"].map((v) => `<option ${v === (st.yt_privacy || "public") ? "selected" : ""}>${v}</option>`).join("")}</select></div>
      <div><label>Category</label><select name="yt_category">${Object.entries(cats).map(([k, v]) => `<option value="${k}" ${String(k) === String(st.yt_category || "22") ? "selected" : ""}>${v}</option>`).join("")}</select></div>
    </div>
    <label class="check"><input type="checkbox" name="yt_synthetic" ${st.yt_synthetic !== false ? "checked" : ""}> Disclose as altered or synthetic (realistic AI) content</label>
    <label class="check"><input type="checkbox" name="yt_made_for_kids" ${st.yt_made_for_kids ? "checked" : ""}> Made for kids</label>`;
    return {
      hint: "title, description, tags, visibility", html,
      collect(body, fd) {
        body.yt_thumb_style = { color: body.tt_color, place: body.tt_place };   // whether it's used: Default settings → Thumbnails (thumb_mode)
        tt.from = body.tt_from;
        ["tt_color", "tt_place", "tt_from"].forEach((k) => delete body[k]);
        body.yt_synthetic = fd.get("yt_synthetic") === "on";
        body.yt_made_for_kids = fd.get("yt_made_for_kids") === "on";
      },
      wire() {
        onFiles($("#tt-file"), ([f]) => { tt.file = f || null; tt.remove = false; $("#tt-note").textContent = tt.file ? tt.file.name + " (saved when you press Save)" : ""; });
        $("#tt-del")?.addEventListener("click", () => { tt.remove = true; tt.file = null; $("#tt-note").textContent = "Removed when you press Save"; });
        $("#tt-mode")?.addEventListener("click", async () => {   // to the project's Default settings → Thumbnails (asks first if this has changes)
          await closeModal();
          if ($("#modal").open) return;
          PJ_TAB = "defaults"; go(p.id);
          setTimeout(() => { const d = $("#pd-thumb"); if (d) { d.open = true; d.scrollIntoView({ block: "center" }); } }, 50);
        });
      },
      async saved(project) {   // the template picture, once the project is saved
        if (tt.file) await upload(`projects/${project.id}/thumbnail`, tt.file).catch(() => {});
        else if (tt.from) await call("POST", `projects/${project.id}/thumbnail-from`, { image: tt.from }).catch(() => {});
        else if (tt.remove) await call("DELETE", `projects/${project.id}/thumbnail`).catch(() => {});
        else return false;
        return true;
      },
    };
  }

  ADDONS["publishing-youtube"] = {
    color: "#e5604f", icon, noun: "channel", one: "a YouTube channel",
    stats: [["views", "Views"], ["likes", "Likes"], ["comments", "Comments"]],
    note: "Vertical videos up to 3 minutes become <b>Shorts</b>; landscape or longer ones become <b>normal videos</b>. YouTube decides this from the video itself. Daily limit: 100 uploads for all channels together (one Google app).",
    add,
    menuButtons: () => `<button class="acct-tab plain" id="yt-app" title="The Google Cloud app all channels sign in through">⚙ Google app</button>`,
    wireMenu: () => $("#yt-app")?.addEventListener("click", () => googleAppDialog()),
    emptyNote: () => S.youtube_client?.has_client ? "" : `<div class="muted" style="margin-top:6px">First, set up the Google app that all your channels sign in through.</div>`,
    // the channel's card in the dashboard
    cardSummary: "Name, sign in again, test or remove", saveLabel: "Save name", focus: "#yt-resign",
    removeNote: "The sign-in is revoked at Google and deleted from this Mac.",
    cardFields: (a) => `<div class="muted" style="font-size:12px;margin-top:6px">Channel: <b>${esc(a.channel_title || "–")}</b>${a.channel_id ? ` (${esc(a.channel_id)})` : ""}. "Sign in again" opens Google; choose this channel's account.</div>`,
    cardButtons: () => `<button class="ghost" id="yt-resign">Sign in again</button>`,
    wireCard: (base) => $("#yt-resign")?.addEventListener("click", async () => {
      const tab = tabNow();
      const r = await call("POST", `${base}/signin`).catch(() => null);
      if (r?.auth_url) { tab.go(r.auth_url); toast("Finish signing in in the new tab, choosing this channel"); } else tab.close();
    }),
    // a video's row
    badge: (r) => `<span class="badge">${kindLabel(r)}</span>`,
    editLabel: "title, description and settings", editor,
    statsMore: (st) => ({
      info: st.privacy ? ` · ${esc(st.privacy)}${st.upload_status && st.upload_status !== "processed" ? ", " + esc(st.upload_status) : ""}` : "",
      below: st.problem ? `<div class="err">YouTube: ${esc(st.problem)}</div>` : "",
    }),
    scheduleLine: (x) => x.schedule?.mode === "youtube" ? `<div class="sched-line">⏰ On YouTube as private; YouTube makes it public on <b>${esc(whenText(x.schedule.at))}</b>.</div>` : "",
    scheduleChoice: (r) => `<label class="check" style="margin:0"><input type="radio" name="s-mode-${esc(r.id)}" value="studio" checked> Pixel Studios uploads it then (keep it running)</label>
          <label class="check" style="margin:0"><input type="radio" name="s-mode-${esc(r.id)}" value="youtube"> Upload now as private; YouTube makes it public then (works with this Mac off)</label>`,
    scheduleAsk: (r, a, at, mode) => mode === "youtube" ? `Upload "${r.title}" to ${a?.label || "YouTube"} now as private, to go public on ${whenText(at)}?` : "",
    scheduledSay: (mode) => mode === "youtube" ? "Uploading as private; YouTube will publish it then." : "",
    uploadWhat: (r, d) => `${kindLabel(r)}, ${d.privacy}`,
    // a video's thumbnail section, and Edit project
    thumbHelp: "Sent with the YouTube upload. Load the video above to see the frame while you slide. YouTube takes custom thumbnails only from verified channels, and Shorts mostly ignore them; if it refuses, the video is still posted and the dashboard says so.",
    projectDefaults: { yt_title_template: "{title}", yt_description_template: "{title}\n\n{script}\n\n#aivideo", yt_tags: "ai video", yt_privacy: "public", yt_category: "22", yt_synthetic: true, yt_made_for_kids: false },
    projectForm,
  };
  renderAlerts();
})();
