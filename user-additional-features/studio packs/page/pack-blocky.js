// Studio packs: Blocky prop sets (2026-12-25, the owner: "remove the whole set option and add those sets as studio packs").
// An item is a recipe of the Blocky prop maker ({recipe, values?, name}); importing makes it again as a 3D thing (tags blocky prop, prop,
// from studio pack) through the add-on's own makeProp. Without the Blocky world maker add-on they can't be made. Names start with spk.
const spkBlocky = () => ADDONS["blocky-world"]?.makeProp ? ADDONS["blocky-world"] : null;
SPK_KINDS.blocky = { label: "Blocky props", icon: "🧱", lib: false,
  cards: () => [],   // made by hand into packs: a recipe each (a prop you built block by block has no recipe to share)
  have: (t) => (S.images || []).some((x) => (x.tags || []).includes("blocky prop") && spkSame(x.name, t)),
  blocked: () => spkBlocky() ? "" : "The Blocky world maker add-on isn't in this studio, so blocky props can't be made.",
  shown: (d) => `${esc(short(d.what || "", 120))}<div class="muted">${esc(d.recipe || "")}</div>`,
  make: async (it, pack) => { const bw = spkBlocky(); if (!bw) throw new Error("the Blocky world maker add-on isn't here");
    const d = it.data, im = await bw.makeProp(d.recipe, d.values || {}, d.name || it.title, ["from " + SPK_TAG]); if (!im) throw new Error(`“${it.title}” was not made`); return im.id; } };
SPK_ORDER.push("blocky");

// Blocky worlds (2026-12-25, 3D worlds): an item is a land's recipe ({world: {biome, water, centre, time, weather, view, shape, size, seed…}, name, what});
// importing builds it again as a picture to use behind a scene, with its recipe kept so it opens as a 3D place (🧊 Walk around it).
SPK_KINDS.blockyworld = { label: "Blocky worlds", icon: "🌍", lib: false,
  cards: () => [],
  have: (t) => (S.images || []).some((x) => (x.tags || []).includes("blocky world") && spkSame(x.name, t)),
  blocked: () => ADDONS["blocky-world"]?.makeWorld ? "" : "The Blocky world maker add-on isn't in this studio, so blocky worlds can't be made.",
  shown: (d) => `${esc(short(d.what || "", 120))}<div class="muted">${esc([d.world?.biome, d.world?.centre, d.world?.time, d.world?.weather !== "clear" ? d.world?.weather : ""].filter(Boolean).join(" · "))}</div>`,
  make: async (it, pack) => { const bw = ADDONS["blocky-world"]; if (!bw?.makeWorld) throw new Error("the Blocky world maker add-on isn't here");
    const d = it.data, im = await bw.makeWorld({ ...(d.world || {}), name: d.name || it.title }, { tags: ["from " + SPK_TAG], description: d.what || undefined }); if (!im?.id) throw new Error(`“${it.title}” was not made`); return im.id; } };
SPK_ORDER.push("blockyworld");
