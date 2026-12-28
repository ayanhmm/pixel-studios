// ------------------------------------------------------------ The template editor under Camera → Video style (2026-12-27)
// (owner, 2026-12-27: "lets allow chosing this in templates editor > blocks side menu > new tab"; since the same day inside Camera: "video
// style, transitions options inside the camera option") Camera's side menu picks a video style (the video styles add-on's: Silent Film, Paper Cutout Puppet…) for this
// template's scenes, or for this one scene, with the style's own settings below it. The draft keeps it in
// st.video_style ("" = the level above's, "none" = no style, else a style's id) and st.video_style_settings (only the
// settings changed from the style's own). Without the add-on the tab stays and says who to ask (no disappearing features).
const TPE_STYLE = "video_style";
const tpeStyleOwn = (st) => !!(st.video_style || Object.keys(st.video_style_settings || {}).length);
// what its entry in Camera's side menu says on hover (part-panes.js, grid.js)
const tpeStyleTip = (st, scene) => { const name = ADDONS["video-styles"]?.styleName?.(st.video_style) || "";
  return `Video style: a whole look for ${scene ? "this scene" : "this template's scenes"}, like a silent film or paper cutout puppets${name ? ` (now ${name})` : ""}`; };
// its contents box, filled by wireTpeStyle
const tpeStyleInsp = (ed) => `<aside class="tpe-insp card"><div class="re-pane-h tpe-insp-h">${lineIcon("filmstrip", 18)} Video style</div><div class="tpe-pane">${withInstruction(ed, TPE_STYLE, "Video style", `<div class="tpe-style-pane"></div>`)}</div></aside>`;
// ed.styleAbove(): what empty follows, nearest first (a scene: its template, its video, its project; a template: nothing)
function wireTpeStyle(root, ed, changed) {
  const host = $(".tpe-style-pane", root);
  if (!host) return;
  const vsx = ADDONS["video-styles"];
  if (!vsx?.editorPane) {
    host.innerHTML = `<div class="vst-missing card nofold" style="margin:6px 0"><b>Video styles is an add-on that isn't installed here.</b><div class="muted" style="margin-top:4px">${esc(typeof ADDON_ASK === "string" ? ADDON_ASK : "Contact the app administrator to get it.")}</div><button type="button" class="ghost small" style="margin-top:6px">More about it</button></div>`;
    $("button", host).onclick = () => needAddOn("video-styles");
    return;
  }
  vsx.editorPane(host, { own: { video_style: ed.st.video_style || "", video_style_settings: ed.st.video_style_settings || {} }, above: ed.styleAbove?.() || [], scene: ed.mode === "scene", ro: ed.ro,
    ...(ed.mode === "scene" ? { has3d: !!ed.content?.()?.stage3d } : {}),   // (2026-12-28) a style made for 3D scenes says when this scene has none
    onChange: (v) => { ed.st.video_style = v.video_style; ed.st.video_style_settings = v.video_style_settings; $(`.tpe-iside [data-side="${TPE_STYLE}:"]`, root)?.classList.toggle("own", tpeStyleOwn(ed.st));
      $(".tpe-grid > .tpe-parts [data-part=camera]", root)?.classList.toggle("own", tpeStyleOwn(ed.st) || partOwn(ed, "camera") || partOwn(ed, "transition")); changed(); } });
}
// what the preview draws with: the draft's style over what it follows (the add-on works it out; without it, nothing)
function tpeStyleSettings(ed) {
  const v = ADDONS["video-styles"]?.forDraft?.(ed.st, ed.styleAbove?.() || [], ed.styleIds?.() || []);
  return v === undefined ? {} : { video_style: v };
}
// the draft's two fields as they are saved: empty ones as null (the level above's)
const tpeStyleBody = (st) => ({ video_style: st.video_style || null, video_style_settings: Object.keys(st.video_style_settings || {}).length ? st.video_style_settings : null });
