// Studio packs: Auto-pilot workflows (2026-12-24, the owner: "add the ability to download/save agent workflows as well in the
// studio packs"). Saved into Auto-pilot → Workflows as a workflow of your own, through Auto-pilot's own route. Without that
// add-on there are none to share, and a pack's can't be saved. Names start with spk, as in pack-kinds.js.
const SPK_WF = { list: null, on: false };   // Auto-pilot's workflows (null: not asked yet, or no Auto-pilot)
const spkGd = (x) => [...new Set(JSON.stringify(x).match(/gd-[a-z0-9]{4,16}/g) || [])];   // the guides a workflow names
const spkWfFull = async (id) => (await spkApi("GET", "autopilot/workflows/" + encodeURIComponent(id))).workflow;
/** Asks Auto-pilot for its workflows; true when the answer changed what the page shows. */
async function spkWfLoad() {
  const was = JSON.stringify(SPK_WF), d = await spkApi("GET", "autopilot/workflows").catch(() => null);
  Object.assign(SPK_WF, { list: d?.workflows || null, on: !!d?.on });
  return JSON.stringify(SPK_WF) !== was;
}
SPK_KINDS.workflows = { label: "Auto-pilot workflows", icon: "🤖", lib: false,
  cards: () => (SPK_WF.list || []).map((w) => ({ id: w.id, title: w.name, group: `${(w.steps || []).length} step${(w.steps || []).length === 1 ? "" : "s"}`, tags: w.tags || [], card: w })),
  have: (t) => (SPK_WF.list || []).some((w) => spkSame(w.name, t)),
  why: (w) => w.built_in ? "it comes with the studio" : (w.steps || []).length ? "" : "it has no steps yet",
  blocked: () => !SPK_WF.list ? "Auto-pilot isn't in this studio, so workflows can't be saved." : SPK_WF.on ? "" : "Workflows are off. Turn them on in Site Settings → Auto-pilot → Workflows to save these.",
  shown: (d) => { const steps = (d.nodes || []).filter((n) => n.kind === "step").map((n) => n.name || "Step");
    return `${esc(short(d.description || "", 160))}<div class="muted">${esc(steps.join(" → "))}</div>`; },
  needs: async (c) => spkGd(await spkWfFull(c.id)),   // the guides its steps read go in the pack too
  // The steps themselves: not which models you prefer (another studio has its own), nor its runs.
  export: async (c) => { const w = await spkWfFull(c.id), nodes = (w.nodes || []).map((n) => spkDrop(n, ["models"]));
    return { ref: c.id, title: c.title, group: c.group, tags: c.tags, origin: "you", data: { name: w.name, description: w.description || "", tags: w.tags || [], inputs: w.inputs || [], nodes, links: w.links || [] } }; },
  // Its guides under their new ids (one you already had by that title is used); one that isn't here is taken off its steps.
  // A step that may build or delete always waits for your OK, whatever the pack says: you can turn that off yourself.
  make: async (it, pack, ids) => {
    const map = { ...(ids || {}) };
    for (const g of (pack.items || []).filter((x) => x.kind === "guides" && !map[x.ref])) { const mine = (LIBS.guides?.items() || []).find((y) => spkSame(y.title, g.title)); if (mine) map[g.ref] = mine.id; }
    let txt = JSON.stringify(it.data); for (const [old, now] of Object.entries(map)) txt = txt.split(old).join(now);
    const d = JSON.parse(txt), here = new Set([...(LIBS.guides?.items() || []).map((g) => g.id), ...Object.values(map)]);
    const nodes = (d.nodes || []).map((n) => { const m = { ...n, ...(n.guides ? { guides: n.guides.filter((g) => here.has(g)) } : {}) }; delete m.models; if (m.pause_before !== true) delete m.pause_before; return m; });
    const made = await spkApi("POST", "autopilot/workflows", { name: d.name, description: d.description || "", tags: [...new Set([...(d.tags || []).filter((t) => t !== "starter"), "from " + SPK_TAG])].slice(0, 20), inputs: d.inputs || [], nodes, links: d.links || [] });
    return made.workflow.id; } };
SPK_ORDER.push("workflows");   // last: after the guides its steps read
