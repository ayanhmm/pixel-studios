// ------------------------------------------------------------ One camera setting per scene (2026-12-27)
// (owner: "merge" the Scene tab's Camera and the template editor's Cam tracker) A scene's camera is a camera block: Still, Push in,
// Pan… Camera → Cam tracker changes it (the scene's overrides.camera and its settings), and so does the Scene tab of a scene made on a
// video site, which has no template editor under its video. The
// studio writes the move into the prompt of a scene made on a video site (server: templates/CameraMoves.java).
// The old free words are kept as "Extra camera words": only a video site reads them, for a move the studio can't make itself.
// A video's or project's Camera (Setup → Visuals) is the move its NEW scenes start with; words typed there before still count as extra words.
const cameraBlocks = () => TPL().blocks.filter((b) => b.kind === "camera");
const cameraMove = (id) => cameraBlocks().find((b) => b.id === id) || null;
const cameraOption = (b, on, more = "") => `<option value="${esc(b.id)}" ${on ? "selected" : ""}>${esc(b.name)}${b.builtin ? "" : " (yours)"}${more}</option>`;
/** Setup's menu (a video's, or a project's default settings): first = what empty means. */
function cameraDefaultPick(value, first) {
  const typed = value && !cameraMove(value);
  return `<select data-ss="camera"><option value="">${esc(first)}</option>${cameraBlocks().map((b) => cameraOption(b, b.id === value)).join("")}${typed ? `<option value="${esc(value)}" selected>Words from before: “${esc(value)}”</option>` : ""}</select>`;
}
const cameraDefaultHelp = () => help("The camera move new scenes start with. Scenes you already have keep theirs: change one in its template editor → Camera → Cam tracker.");
/** The Scene tab's rows, for a scene made on a video site (2026-12-27, owner: one made on this Mac has its template editor under the video, so its camera is only there). above: the video's settings (its extra words from before may still apply). */
function sceneCameraFields(c, above) {
  const t = tplOf(c.template_effective), on = c.overrides?.camera || t?.slots.camera || "";
  const words = above.camera && !cameraMove(above.camera) ? above.camera : "";
  return `<label>Camera ${help("How the camera moves in this scene: the same setting as the template editor's Camera → Cam tracker, so a change in one shows in the other. For a scene made on a video site, the move is written into its prompt.")} ${fromCatalog("camera")}</label><span class="row" style="gap:6px"><select class="sc-cam" style="flex:1" aria-label="Camera">${t ? "" : `<option value="">None chosen</option>`}${cameraBlocks().map((b) => cameraOption(b, b.id === on, t?.slots.camera === b.id ? " · the template's" : "")).join("")}</select></span>
    <label>Extra camera words ${help("Only for a scene made on a video site: a move the studio can't make itself, added to the prompt after the move above. A scene made on this Mac doesn't use them.")}</label><input data-sc="camera" maxlength="80" value="${esc(c.camera || "")}" placeholder="${words ? esc(`Same as the video (${words})`) : "e.g. drone shot circling the palace"}">`;
}
/** What a scene keeps with this move picked: its own block, or none when it is its template's. */
function sceneCameraChange(c, id) {
  const overrides = { ...(c.overrides || {}) }, template_settings = { ...(c.template_settings || {}) };
  delete overrides.camera; delete template_settings.camera;   // (another move's strength and timing don't fit this one)
  if (id && id !== tplOf(c.template_effective)?.slots.camera) overrides.camera = id;
  return { overrides, template_settings };
}
/** A move picked in the Scene tab: saved on the scene at once. */
function pickSceneCamera({ r, c, i, base }, id) {
  const { overrides, template_settings } = sceneCameraChange(c, id);
  return editStep(`Changed the camera of ${clipLabel(c, i)} in “${short(r.title)}”`, base, { overrides, template_settings }, { overrides: c.overrides || {}, template_settings: c.template_settings || {} }, pagePath(), false).catch(() => {});
}
function wireSceneCamera(k) {
  $(".sc-cam", k.el)?.addEventListener("change", (e) => pickSceneCamera(k, e.target.value));
}
