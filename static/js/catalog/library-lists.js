// What the Image library and the Video library show (2026-12-27, owner: "show 3D scenes in the Video library instead of the Image
// library, keeping how they are stored"). A 3D scene is kept as a picture that carries scene3d (3d player/page/stages/): it stays in
// S.images, so every scene, pack and backup that names it works as before; only these two lists put it with the videos.
const libraryImages = () => (S.images || []).filter((x) => !x.scene3d);
const libraryScenes = () => (S.images || []).filter((x) => x.scene3d);
/** Your video files, then your 3D scenes, each with its length as a file has. */
const libraryVideos = () => [...(S.videos || []), ...libraryScenes().map((x) => ({ ...x, duration: x.scene3d.seconds || 0 }))];
const sceneShots = (x) => `${x.scene3d.shots.length} shot${x.scene3d.shots.length === 1 ? "" : "s"}`;
/** It plays on its card while the pointer rests on it; the 3D player stops by itself once the box is gone. */
function playSceneOn(pic, x) {
  let wait = 0;
  pic.addEventListener("mouseenter", () => { const player = addOn("3d-player"); if (!player?.backdrop) return;
    clearTimeout(wait); wait = setTimeout(() => { if (!pic.isConnected || $(".vid-scene", pic)) return; const box = document.createElement("div"); box.className = "vid-hover vid-scene"; box.innerHTML = player.backdrop(x.scene3d); pic.append(box); player.mount(box); }, 350); });
  pic.addEventListener("mouseleave", () => { clearTimeout(wait); $(".vid-scene", pic)?.remove(); });
}
