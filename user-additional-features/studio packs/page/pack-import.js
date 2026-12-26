// Studio packs: bringing cards of a pack into your own (2026-12-24; 2026-12-26 one place for the page's Import button and Auto-pilot's import_studio_pack).
/** p: the whole pack; picks: the places in its list of the cards to bring in. A card you have already (the same name) is passed over. → {made: [new ids], failed: ["title: why"]}.
 *  opts.instructionsOn false: agent instructions come in switched off (Auto-pilot asked for them: you read them first). */
async function spkImport(p, picks, { instructionsOn = true } = {}) {
  const made = [], failed = [], ids = {}, want = new Set(picks.filter((i) => p.items[i] && !spkHave(p.items[i].kind, p.items[i].title)));   // ids: a movement's or guide's old id → its new one, for the templates and workflows that use it
  // a workflow brings the pack's guides its steps read, when you haven't got them
  for (const i of [...want]) if (p.items[i].kind === "workflows") for (const g of spkGd(p.items[i].data)) { const at = p.items.findIndex((x) => x.kind === "guides" && x.ref === g); if (at >= 0 && !spkHave("guides", p.items[at].title)) want.add(at); }
  for (const i of [...want].sort((a, b) => SPK_ORDER.indexOf(p.items[a].kind) - SPK_ORDER.indexOf(p.items[b].kind) || a - b)) {
    const it = p.items[i], k = SPK_KINDS[it.kind], lib = LIBS[it.kind];
    try {
      if (!k) throw new Error("this studio doesn't know that kind of card");
      let id;
      if (k.lib) {
        if (!lib) throw new Error(`this studio has no “${it.kind}” cards`);
        id = (await spkApi("POST", lib.api, { ...it.data, by: `studio pack: ${p.name}`, ...(it.kind === "instructions" ? { enabled: instructionsOn } : {}) }))?.id;
      } else id = await k.make(it, p, ids);
      if (["guides", "movements"].includes(it.kind) && it.ref && id) ids[it.ref] = id;
      made.push(id || it.title);
    } catch (e) { failed.push(`${it.title}: ${e.message}`); }
  }
  return { made, failed };
}
