// Publishing to Instagram: its part of the publishing add-on's pages (its name is the studio's): the mark, colour and
// numbers, accounts connected with a token, a video's caption, the project's caption template and the Connect
// Instagram guide.
(() => {
  let seq = 0;   // each Instagram mark gets its own gradient id
  function icon(size = 18) {   // drawn here (no downloads)
    const g = "igg" + (++seq);
    return `<svg class="pf-icon" width="${size}" height="${size}" viewBox="0 0 24 24" role="img" aria-label="Instagram">
    <defs><radialGradient id="${g}" cx="0.28" cy="1.05" r="1.2">
      <stop offset="0" stop-color="#fdd835"/><stop offset="0.25" stop-color="#fb8c00"/><stop offset="0.5" stop-color="#e91e63"/>
      <stop offset="0.75" stop-color="#c2185b"/><stop offset="1" stop-color="#6a1b9a"/></radialGradient></defs>
    <rect x="1.5" y="1.5" width="21" height="21" rx="6" fill="url(#${g})"/>
    <rect x="5.6" y="5.6" width="12.8" height="12.8" rx="3.8" fill="none" stroke="#fff" stroke-width="1.7"/>
    <circle cx="12" cy="12" r="3.1" fill="none" stroke="#fff" stroke-width="1.7"/><circle cx="16.3" cy="7.7" r="0.95" fill="#fff"/></svg>`;
  }

  function add() {
    modal(`
    <h2>Add an Instagram account</h2>
    <div class="muted">A Business or Creator account linked to a Facebook Page. Get its user ID and a 60-day token as in How to use → "Connect Instagram" (one token per account).</div>
    <label>Name in the studio (optional)</label><input name="name" placeholder="e.g. Main page">
    <label>Instagram user ID (number)</label><input name="ig_user_id" required>
    <label>Access token</label><input name="access_token" type="password" autocomplete="off" required>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Add &amp; test</button></div>`,
    async (fd) => {
      const r = await call("POST", "accounts/instagram", Object.fromEntries(fd)).catch(() => null);
      if (!r) return false;
      prefs.dashaccinstagram = r.account.id; savePrefs();
      toast(`Added ${r.account.label}`);
      render();
    });
  }

  ADDONS["publishing-instagram"] = {
    color: "#d6609a", icon, noun: "account", one: "an Instagram account",
    stats: [["views", "Views"], ["reach", "Reach"], ["likes", "Likes"], ["comments", "Comments"], ["shares", "Shares"], ["saved", "Saves"]],
    note: "Vertical videos of 3 s–15 min, up to 300 MB. Landscape videos belong on YouTube. Stay under 50 posts a day per account.",
    add,
    // the account's card in the dashboard
    cardSummary: "Name, token, test or remove", saveLabel: "Save &amp; test", focus: "#ig-token",
    removeNote: "The token is deleted from this Mac.",
    cardFields: (a) => `<label>Instagram user ID (number)</label><input id="ig-id" value="${esc(a.ig_user_id)}">
      <label>Access token ${a.connected ? "(saved; paste a new one to replace it)" : ""}</label><input id="ig-token" type="password" autocomplete="off" placeholder="${a.connected ? "••••••••" : "paste token"}">
      <div class="muted" style="font-size:12px;margin-top:4px">Token: Graph API Explorer with <code>instagram_basic</code>, <code>instagram_content_publish</code>, <code>pages_show_list</code>, <code>pages_read_engagement</code>, <code>instagram_manage_insights</code>, then extended to 60 days (How to use → "Connect Instagram").</div>`,
    saveBody: (body) => { body.ig_user_id = $("#ig-id").value; if ($("#ig-token").value) body.access_token = $("#ig-token").value; },
    warning: (a) => a.connected && a.expires_soon ? `<div class="alert warn" style="margin:10px 0 0">
      <b>This token is ${a.token_age_days} days old.</b> Long-lived tokens stop working after about ${a.token_lifetime_days} days.
      Make a new one now (steps 3 and 5 of "Connect Instagram") and paste it below, so posting doesn't stop.</div>` : "",
    alert: (c) => c.connected && c.expires_soon ? { cls: "warn", key: `soon:${c.id}:${c.token_saved}`,
      html: `<b>The Instagram token for ${esc(c.label)} is ${c.token_age_days} days old</b> and stops working after about ${c.token_lifetime_days} days. Renew it now so posting doesn't stop.`,
      actions: [["Renew token", "reconnect"]] } : null,
    // a video's row
    editLabel: "caption",
    editor: (d) => `<label>Caption</label><textarea class="d-field" data-k="caption" data-lib rows="4">${esc(d.caption)}</textarea>`,
    statsMore: (st) => ({
      cell: st.ig_reels_avg_watch_time != null ? `<div><b>${(st.ig_reels_avg_watch_time / 1000).toFixed(1)} s</b> <span class="muted">avg watch</span></div>` : "",
      info: st.insights_error ? " · views/reach need the <code>instagram_manage_insights</code> permission" : "",
      below: st.problem ? `<div class="err">Instagram: ${esc(st.problem)}</div>` : "",   // (code review 2026-12-08 #31) this post's own problem
    }),
    scheduleChoice: () => `<span class="muted" style="font-size:12px">Instagram can't schedule through its API, so Pixel Studios posts it then: keep it running.</span>`,
    uploadWhat: () => "public Reel",
    // Edit project
    projectDefaults: { caption_template: "{title}\n\n#aivideo" },
    projectForm: (st) => ({
      hint: "caption template",
      html: `<label>Caption template ({title} = video title, {script} = its script)</label><textarea name="caption_template" data-lib rows="3">${esc(st.caption_template)}</textarea>`,
    }),
  };

  // the guide (⚙ ▾ → How to use → Connect Instagram), second in the row of guides
  DOC_PAGES.instagram = { title: "Connect Instagram", file: "instagram",
    blurb: "Every step, from switching to a Creator account to pasting the token, plus what to do when something goes wrong. The same as <code>user-additional-features/publishing/user-accessible-dashboards/instagram/docs/CONNECT-INSTAGRAM.md</code>." };
  docQuery.instagram = "";
  // (review 2026-12-23) the factory, not one of its answers: icon() gives each mark its own gradient id, but a single
  // answer kept here was drawn in two places (the guide tab and the page's heading), so both held id "igg1".
  GUIDES.splice(1, 0, ["help-instagram", "instagram", "Connect Instagram", () => icon(20)]);
  docsShown = "";   // a guide on screen is drawn again, with this one in its row
  renderAlerts();
})();
