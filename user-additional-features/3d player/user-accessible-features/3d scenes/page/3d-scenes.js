// 3D scenes: the Workshop page and the registration (2026-12-26, owner: "characters inside the town with camera cuts"). A saved one is a picture of the library
// with a scene in it; the 3D player plays it behind a scene (3d player/page/stages/). Registers ADDONS["3d-scenes"]. Names start with sc3.
function sc3Page(main) {
  const mine = (S.images || []).filter((x) => x.scene3d), sizes = (x) => { const s = x.scene3d; return `${sc3Secs(s.seconds || 0)} · ${s.shots.length} ${s.shots.length === 1 ? "shot" : "shots"} · ${s.cast.length || "nobody"} ${s.cast.length ? "in it" : "in it yet"}`; };
  const list = workshopCards("3d-scenes", mine, { card: (x) => madeCard(x, { details: esc(sizes(x)), actions: cardButtons([["s3-edit", "Edit"], ["s3-again", "Start from this one", "A new 3D scene that begins as a copy of this one"]]) }),
    fields: [["preview", "Picture"], ["details", "Length, shots and cast"], ["actions", "Buttons (edit, start from this one)"]], empty: "Nothing yet: make your first 3D scene.", placeholder: "Search your 3D scenes…" });
  workshopPage(main, { title: "3D scenes", buttons: [{ cls: "s3-new", label: "Make a 3D scene", run: () => sc3Desk() }],
    about: "A town, your 3D characters walking and talking in it, and a camera that cuts from one view to the next. Pick a saved one as a scene's background and it plays there. Each 3D scene is one place; a video can use several.",
    list, items: mine, acts: { ".s3-edit": (x) => sc3Desk({ image: x }), ".s3-again": (x) => sc3Desk({ scene: x.scene3d }) } });
}
ADDONS["3d-scenes"] = { page: sc3Page, build: (opts) => sc3Desk(opts), make: (...a) => sc3Make(...a), sections: ["Make a 3D scene"] };
if (typeof nameTabSymbols === "function") nameTabSymbols({ "scene desk": "film", "3d scenes": "film" });
