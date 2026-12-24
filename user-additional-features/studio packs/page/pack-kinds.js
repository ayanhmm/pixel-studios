// Studio packs: what a pack can hold (2026-12-24). One entry per kind of thing: which of your cards could go in a pack, how one is
// written into a pack (spk.export), how it is told that you have it already (spk.have) and how it is made again for you (spk.make).
// Importing goes through the studio's own routes (the same as pressing Create), then tags the card so its source says it came
// from a studio pack. Names start with spk.
const SPK_TAG = "studio pack";   // the tag and source every imported card carries ("studio pack"; the pack's name is in the card's note or tags)
const spkApi = (method, path, body) => fetch("/api/" + path, { method, headers: body ? { "Content-Type": "application/json" } : {}, body: body ? JSON.stringify(body) : undefined })
  .then(async (r) => { const d = await r.json().catch(() => ({})); if (!r.ok) throw new Error(d.error || `error ${r.status}`); return d; });
const spkSame = (a, b) => (a || "").trim().toLowerCase() === (b || "").trim().toLowerCase();
const spkDrop = (o, keys = ["_v", "_at", "id", "created", "updated", "project", "by"]) => Object.fromEntries(Object.entries(o).filter(([k, v]) => !keys.includes(k) && v != null && v !== ""));
const SPK_MINE = ["code", "claude generated", "auto-pilot"];   // pictures we drew or generated ourselves (Openverse, Commons, Lottie… are not ours to give)
const spkMv = (txt) => [...new Set(String(txt).match(/mv-[0-9a-f]{6,16}/g) || [])];   // the movements a template names

const SPK_KINDS = {
  guides: { label: "Guides", icon: "📖", lib: true }, styles: { label: "Creation styles", icon: "🎨", lib: true }, instructions: { label: "Agent instructions", icon: "🧭", lib: true },
  images: { label: "Pictures", icon: "🖼", lib: false,
    cards: () => (S.images || []).filter((x) => x.kind === "svg" && SPK_MINE.includes(String(x.source || "").toLowerCase())).map((x) => ({ id: x.id, title: x.name, group: (x.tags || [])[0] || "", tags: x.tags || [], card: x })),
    have: (t) => (S.images || []).some((x) => spkSame(x.name, t)),
    export: async (c) => { const svg = await fetch("/" + String(c.card.url).replace(/^\//, "")).then((r) => r.text());
      const scores = (c.card.accuracy || []).filter((a) => a.by === "user" && !a.invalid).map((a) => ({ score: a.score, note: a.output || "" }));   // your own accuracy scores go along (a scorer's are tied to this Mac)
      return { ref: c.id, title: c.title, group: c.group, tags: c.tags, origin: String(c.card.source || ""), data: { name: c.card.name, svg, description: c.card.description || "", tags: c.tags, ...(scores.length ? { scores } : {}) } }; },
    make: async (it, pack) => { const d = it.data, made = await spkApi("POST", "images/code", { name: d.name, svg: d.svg, tags: d.tags || [] });
      await spkApi("POST", "images/" + made.id, { description: d.description || undefined, tags: [...new Set([...(d.tags || []), "from " + SPK_TAG])].slice(0, 12), sources: [...(made.sources || ["svg code"]), `${SPK_TAG}: ${pack.name}`] });
      for (const a of d.scores || []) await spkApi("POST", `images/${made.id}/score`, { via: "user", score: a.score, note: a.note || "" });   // accuracy scores, as your own
      return made.id; } },
  captions: { label: "Captions & hashtags", icon: "#️⃣", lib: false,
    cards: () => (S.library || []).filter((x) => (x.kind === "caption" || x.kind === "hashtags") && !x.demo && !(x.tags || []).includes("from " + SPK_TAG)).map((x) => ({ id: x.id, title: x.name, group: x.kind, tags: x.tags || [], card: x })),
    have: (t) => (S.library || []).some((x) => spkSame(x.name, t)),
    export: async (c) => ({ ref: c.id, title: c.title, group: c.group, tags: c.tags, data: { kind: c.card.kind, name: c.card.name, text: c.card.text, tags: c.card.tags || [] } }),
    make: async (it) => (await spkApi("POST", "library", { kind: it.data.kind, name: it.data.name, text: it.data.text, tags: [...new Set([...(it.data.tags || []), "from " + SPK_TAG])].slice(0, 12) })).id },
  sounds: { label: "Sounds", icon: "🔊", lib: false,
    cards: () => [],   // sounds are put in a pack by hand for now (a file each, in the pack's files/ folder)
    have: (t) => (S.audio || []).some((x) => spkSame(x.name, t)),
    make: async (it, pack) => { const d = it.data, f = await spkApi("GET", `studio-packs/packs/${encodeURIComponent(pack.id)}/files/${encodeURIComponent(d.file)}`);
      const bin = Uint8Array.from(atob(f.base64), (ch) => ch.charCodeAt(0));
      const r = await fetch(`/api/audio/upload?kind=${encodeURIComponent(d.kind || "effect")}&name=${encodeURIComponent(d.name)}`, { method: "POST", headers: { "X-Filename": d.file }, body: bin });
      const made = await r.json(); if (!r.ok) throw new Error(made.error || "the sound was not saved");
      await spkApi("POST", "audio/" + made.id, { description: d.description || "", note: d.note || "", source: d.source || "", aliases: d.aliases || [], tags: [...new Set([...(d.tags || []), "from " + SPK_TAG])].slice(0, 12), sources: [`${SPK_TAG}: ${pack.name}`] });
      return made.id; } },
  shapes: { label: "Drawing-desk shapes", icon: "🧩", lib: false,
    cards: () => [],   // made by hand into packs for now; imported with the drawing desk's own route
    have: (t) => (window.__spkShapes || []).some((n) => spkSame(n, t)),
    make: async (it) => { await spkApi("POST", "drawing-desk/packs/import", { pack: it.data }); return it.title; } },
  movements: { label: "Movements", icon: "🏃", lib: false,
    cards: () => (S.movements || []).filter((x) => !x.builtin && String(x.id || "").startsWith("mv-")).map((x) => ({ id: x.id, title: x.name, group: (x.tags || [])[0] || "", tags: x.tags || [], card: x })),
    have: (t) => (S.movements || []).some((x) => !x.builtin && spkSame(x.name, t)),
    export: async (c) => ({ ref: c.id, title: c.title, group: c.group, tags: c.tags, data: spkDrop(c.card, ["_v", "_at", "id", "created", "updated", "type", "builtin"]) }),
    make: async (it, pack) => { const made = await spkApi("POST", "movements", { ...it.data, tags: [...new Set([...(it.data.tags || []), "from " + SPK_TAG])].slice(0, 12) }); return made.id; } },
  templates: { label: "Templates", icon: "🧩", lib: false,
    cards: () => (TPL().templates || []).filter((x) => !x.builtin).map((x) => ({ id: x.id, title: x.name, group: "", tags: tplTagsOf ? tplTagsOf(x) : [], card: x })),
    have: (t) => (TPL().templates || []).some((x) => !x.builtin && spkSame(x.name, t)),
    needs: (c) => spkMv(JSON.stringify(c.card)),   // the movements it uses: they go in the pack too, and are imported first
    export: async (c) => ({ ref: c.id, title: c.title, group: "", tags: c.tags, data: spkDrop(c.card, ["_v", "_at", "id", "created", "builtin", "updated"]) }),
    make: async (it, pack, ids) => { let txt = JSON.stringify(it.data);
      const map = { ...(ids || {}) };   // its movements, under their new ids; one you already had (same name) is used as it is
      for (const m of (pack.items || []).filter((x) => x.kind === "movements" && !map[x.ref])) { const mine = (S.movements || []).find((y) => !y.builtin && spkSame(y.name, m.title)); if (mine) map[m.ref] = mine.id; }
      for (const [old, now] of Object.entries(map)) txt = txt.split(old).join(now);
      const d = JSON.parse(txt); d.tags = [...new Set([...(d.tags || []), "from " + SPK_TAG])].slice(0, 12); return (await spkApi("POST", "templates", d)).id; } },
};
// ---- Only your own work goes in a pack (2026-12-24, owner): what you added yourself, or made with your own Auto-pilot or MCP tools.
// spkWhy(kind, card) is "" when a card may go in a pack, else the reason it may not. Pictures from online libraries (Openverse,
// Wikimedia Commons, LottieFiles…) and cards that came from samples or from another pack are never offered; the server checks again.
const SPK_OWN_PICS = ["code", "claude generated", "auto-pilot", "upload", "generated by", "3d characters", "3d model", "mcp"];
const SPK_THEIRS = /openverse|commons|lottie|kenney|wikimedia|sample|studio pack|^pack:/i;
function spkWhy(kind, c) {
  const x = c.card || {}, from = String(kind === "images" ? x.source : x.by || "");
  if (kind === "images") {
    if (x.credit || x.creator || x.license || x.license_url || x.openverse_id || x.landing || x.commons_title) return "someone else's picture (it has a credit or licence)";
    if (SPK_THEIRS.test(from) || !SPK_OWN_PICS.some((p) => from.toLowerCase().startsWith(p))) return `from “${from || "unknown"}”, not made by you`;
  } else if (SPK_KINDS[kind]?.lib && SPK_THEIRS.test(from)) return "it came from a sample or another pack";
  if ((x.tags || []).includes("from " + SPK_TAG)) return "it came from a studio pack";
  return "";
}
const SPK_RULE = "Only things you made yourself, or made with your own Auto-pilot or MCP tools, can go in a pack.";
// A card's preview (HTML) for the pop-up of a pack's items: text as text, pictures drawn, sounds playable.
const spkSvgImg = (svg, h = 220) => `<img alt="" style="max-width:100%;max-height:${h}px;background:#fff;border-radius:6px" src="data:image/svg+xml;charset=utf-8,${encodeURIComponent(String(svg).replace(/\{ID\}/g, "x"))}">`;
async function spkPreview(it, pack) {
  const d = it.data || {}, t = (x) => `<div style="white-space:pre-wrap;margin:6px 0">${esc(x || "")}</div>`, tags = (it.tags || d.tags || []).length ? `<div class="muted" style="font-size:12px">Tags: ${esc((it.tags || d.tags).join(", "))}</div>` : "";
  let body = "";
  if (SPK_KINDS[it.kind]?.lib || it.kind === "captions") body = `${d.group || d.header || it.group ? `<div class="muted">${esc(d.group || d.header || it.group)}</div>` : ""}${t(d.text)}`;
  else if (it.kind === "images") body = `<div style="text-align:center">${spkSvgImg(d.svg, 300)}</div>${t(d.description)}${(d.scores || []).length ? `<div class="muted">Accuracy score: ${(d.scores || []).map((s) => s.score).join(", ")}</div>` : ""}`;
  else if (it.kind === "shapes") body = (d.categories || []).map((c) => `<div class="side-title">${esc(c.name)} <span class="muted">${(c.shapes || []).length}</span></div><div style="display:flex;flex-wrap:wrap;gap:6px">${(c.shapes || []).slice(0, 16).map((s) => `<span title="${esc(s.name)}">${spkSvgImg(s.svg, 70)}</span>`).join("")}</div>`).join("");
  else if (it.kind === "sounds") { const f = await spkApi("GET", `studio-packs/packs/${encodeURIComponent(pack.id)}/files/${encodeURIComponent(d.file)}`);
    body = `<audio controls style="width:100%" src="data:audio/mpeg;base64,${f.base64}"></audio>${t(d.description)}<div class="muted" style="font-size:12px">${esc(d.note || "")}</div>`; }
  else if (it.kind === "movements") body = `${t(d.description)}<div class="muted">${(d.steps || []).length} step${(d.steps || []).length === 1 ? "" : "s"}${d.once ? " · plays once" : ""}</div><pre style="max-height:240px;overflow:auto;font-size:11px">${esc(JSON.stringify(d.steps || [], null, 1).slice(0, 3000))}</pre>`;
  else if (it.kind === "templates") body = `${t(d.note)}<div class="muted">Parts</div><pre style="max-height:260px;overflow:auto;font-size:11px">${esc(JSON.stringify(d.slots || {}, null, 1).slice(0, 3000))}</pre>`;
  return `<h2>${esc(it.title)}</h2><div class="muted" style="font-size:12px">${esc(SPK_KINDS[it.kind]?.label || it.kind)} · from the pack “${esc(pack.name)}”</div>${body}${tags}
    <div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`;
}
const SPK_ORDER = ["guides", "styles", "instructions", "captions", "shapes", "sounds", "images", "movements", "templates"];   // imported in this order: a template's movements first
const spkLibHave = (kind, t) => (LIBS[kind]?.items() || []).some((x) => spkSame(x.title, t));
if (typeof fetch === "function") fetch("/api/drawing-desk/packs").then((r) => r.json()).then((d) => { window.__spkShapes = (d.packs || []).flatMap((p) => [p.name, String(p.file || "").replace(/\.json$/, "")]).filter(Boolean); }).catch(() => {});
const spkHave = (kind, t) => SPK_KINDS[kind]?.lib ? spkLibHave(kind, t) : !!SPK_KINDS[kind]?.have?.(t);
