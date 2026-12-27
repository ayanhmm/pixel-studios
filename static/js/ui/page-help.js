// ---- The top bar's "?" on every page (2026-12-17, the owner: on many pages the "?" showed nothing). A page whose own
// heading has a "?" (help(…)) keeps that text; every other page gets the text here, so the "?" always says something.
// renderTopbar (ui/tooltips.js) asks pageHelpText() when the page's heading brought no "?" of its own.
const PAGE_HELP = {
  home: "The front page: how many projects and videos you have, how many are built and posted, and quick ways in: + New video (or + New project), All generations and the Idea Board. The menu on the left opens every other part of the studio; Take the tour shows the main steps.",
  workshop: "Every tool you make things with. Press a card to open the tool, or one of its buttons to start that right away. The column on the left keeps all the tools one click apart while you work.",
  projects: "Every project, in your own order and folders. A project keeps one site, one shape and one look, so its videos match. Click a project to open it, drag it to put it in order or into a folder, and use + New folder to group them.",
  dashboards: "Where finished videos are posted: your Instagram accounts and YouTube channels, what was posted and how it is doing. Click one to open its dashboard.",
  "dash-instagram": "Your Instagram accounts: add one with ＋ Add account, then post a finished video from its page. What was posted, and how it is doing, shows here.",
  "dash-youtube": "Your YouTube channels: add one with ＋ Add channel, then post a finished video from its page. What was posted, and how it is doing, shows here.",
  project: "One project: its videos, and the settings every video in it shares (the site that makes it, its shape, where it is posted, and the words added to every prompt). ＋ makes a new video, Edit project changes the settings, and ⬇ Export as one file backs it up.",
  video: "One video: its scenes in order, each with its idea, prompt, clip or template, words and sound, and the finished video once it is built. Make or pick each scene, then Compile joins them into the video to post. Each part's own ? says more.",
  template: "One template: how a scene made by the studio looks and moves, a block for each part (layout, kinetics, characters, title text, captions, cam tracker, transition, sound) with its own settings, and a preview with sample pictures. Built-in templates can't be changed: duplicate one to make it yours.",
};
// The text for the page on screen, or "" when there is nothing better than the guide.
function pageHelpText() {
  const pg = view.page, plain = (h) => { const t = String(h || "").replace(/<[^>]+>/g, "").replace(/\s+/g, " ").trim(); return t.charAt(0).toUpperCase() + t.slice(1) + (/[.!?]$/.test(t) ? "" : "."); };
  const c = CONN_PAGE[pg], k = c && typeof KIND_INFO === "object" ? KIND_INFO[c.kind] : null;
  if (k) return plain(k[1]) + " “Go to instructions” below has the steps.";
  if (pg === "addon") {   // (2026-12-19) an add-on's page may add its own words (ADDONS[id].help: the 3D player's, which was a line on its page)
    const a = ADDON_INFO[view.reelId] || (S.addons || []).find((x) => x.id === view.reelId), own = addOn(view.reelId)?.help;
    if (a?.what || own) return [a?.what ? plain(a.what) : "", own ? plain(own) : ""].filter(Boolean).join(" ");
  }
  if (pg === "template") return PAGE_HELP.template;
  if (PAGE_HELP[pg]) return PAGE_HELP[pg];
  if (reelOf(view.reelId)) return PAGE_HELP.video;
  if (projectOf(pg)) return PAGE_HELP.project;
  if (ADDON_PAGES[pg] && ADDON_INFO[pg]?.what) return plain(ADDON_INFO[pg].what);
  return "";
}
// The "?" for the top bar: the page's own, else this page's text, else a pointer to the guide (never an empty one).
const pageHelpButton = () => help(pageHelpText() || "The How to use guide (“Go to instructions” under each page’s ?, or /help) explains every part of the studio, step by step.");
