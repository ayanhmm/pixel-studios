// Page checks: looking a video over (2026-12-26): the overview sheet's frames and its picture, and what the report says was used.
export default async function (check) {
  const flat = (colour) => { const cv = document.createElement("canvas"); cv.width = 220; cv.height = 390; const g = cv.getContext("2d"); g.fillStyle = colour; g.fillRect(0, 0, 220, 390); return cv; };

  await check("the overview sheet tells a still scene from a moving one, and its picture has a row for each made scene", () => {
    const same = frameChange(flat("#345"), flat("#345")), other = frameChange(flat("#000"), flat("#fff")), r = { id: "r-t", title: "T", clips: [{ id: "a", narration: "One" }, { id: "b", narration: "Two" }, { id: "c", narration: "Not made" }] };
    const cv = overviewPicture(r, new Map([["a", [0, 1, 2, 3].map(() => flat("#a33"))], ["b", [flat("#3a3")]]]));
    return (same === 0 && other > 0.99 && cv.height === 2 * 398 + 8 && cv.width === 200 + 4 * 228 + 8) || JSON.stringify([same, other, cv.width, cv.height]);
  });

  await check("the report names what a video uses once each, leaves out what it doesn't use, and never fails on an old video", () => {
    const r = { id: "r-t", project: "", clips: [{ id: "a", voice: { voice_name: "Asha", model: "nope" }, rendered: { by: "Studio" }, file: "x.mp4" }, { id: "b", voice: { voice_name: "Asha" }, file: "y.mp4", source_name: "My clip" }] };
    const used = Object.fromEntries(videoUsed(r)), bare = videoUsed({ id: "r-u", clips: [] });
    return (used.Voices.join() === "Asha" && used["Scenes made by"].join() === "Studio,My clip" && !("Music" in used) && !("3D scenes" in used) && Array.isArray(bare)) || JSON.stringify([used, bare]);
  });
}
