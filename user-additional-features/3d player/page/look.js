// look.html?model=<a 3D picture's id or name>&views=front,right,back,top&variant=<name> (2026-12-10, owner: "agents should also be
// able to set these angles when previewing the objects"). A view is a name below, or H:V or H:V:L in degrees: H turns the model
// (-180 to 180, as the Horizontal slider), V looks from above (90) or below (-90), L leans it over (-180 to 180, + to the right). The title becomes "ready" when drawn.
(async () => {
  const NAMES = { front: [0, 0], right: [90, 0], left: [-90, 0], back: [180, 0], top: [0, 90], bottom: [0, -90], "three-quarter": [35, 25] };
  const q = new URLSearchParams(location.search), grid = document.getElementById("grid");
  try {
    const views = (q.get("views") || "front,right,back,top").split(",").map((v) => v.trim()).filter(Boolean).slice(0, 12).map((v) => {
      const at = NAMES[v] || (/^-?\d+(\.\d+)?(:-?\d+(\.\d+)?){1,2}$/.test(v) ? v.split(":").map(Number) : null);
      if (!at) throw new Error(`“${v}” isn't a view: use ${Object.keys(NAMES).join(", ")}, or H:V like 45:30, or with a lean 45:30:15`);
      return { label: NAMES[v] ? v : "", turn: Math.max(-180, Math.min(180, at[0])), tilt: Math.max(-90, Math.min(90, at[1])), roll: Math.max(-180, Math.min(180, at[2] || 0)) };
    });
    const want = String(q.get("model") || ""), state = await fetch("/api/state?light=1").then((r) => r.json());
    const all = (state.images || []).filter((x) => x.model);
    const pic = all.find((x) => x.id === want) || all.find((x) => String(x.name).toLowerCase() === want.toLowerCase());
    if (!pic) throw new Error(`no 3D picture “${want}”. There are: ${all.map((x) => `${x.name} (${x.id})`).join(", ") || "none"}`);
    const variant = q.get("variant"), look = variant ? (pic.variants || []).find((v) => v.model && (v.id === variant || String(v.name).toLowerCase() === variant.toLowerCase())) : pic;
    if (!look) throw new Error(`“${pic.name}” has no 3D variant “${variant}”`);
    const buffer = await PS3D.fetchModel(`/user-data/${look.model}`), cols = views.length > 4 ? 3 : Math.min(2, views.length), shots = [];
    for (const v of views) {
      await offScreen(512, 512, async (host) => {
        const stage = await PS3D.stage(host, { buffer, still: true, view: { turn: v.turn, tilt: v.tilt, roll: v.roll, spin: 0 } });
        shots.push({ url: stage.poster(512), label: `${v.label ? v.label + " · " : ""}horizontal ${v.turn}° · vertical ${v.tilt}°${v.roll ? ` · lean ${v.roll}°` : ""}` });
        stage.dispose();
      });
    }
    grid.style.gridTemplateColumns = `repeat(${cols}, 400px)`;
    grid.textContent = "";
    for (const s of shots) {
      const f = document.createElement("figure"), i = new Image(), c = document.createElement("figcaption");
      i.src = s.url; i.alt = s.label; c.textContent = s.label; f.append(i, c); grid.append(f);
      await i.decode();
    }
    document.title = "ready";
  } catch (e) {
    grid.textContent = "✗ " + (e?.message || e);
    document.title = "error";
  }
})();
