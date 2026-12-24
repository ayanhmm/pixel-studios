// Page checks: Auto-pilot workflows in studio packs (2026-12-24): what goes into a pack, and what is made from one.
import { stand } from "./helpers.js";

const FLOW = { id: "wf-aa11bb22", name: "My flow", description: "d", tags: ["starter", "video"], inputs: [], built_in: false, links: [{ from: "n1", to: "n2" }],
  nodes: [{ id: "n1", kind: "start", name: "Start" }, { id: "n2", kind: "step", name: "Write", instruction: "Read gd-old111 first.", guides: ["gd-old111", "gd-gone22"], models: ["groq/x"], groups: ["building"], pause_before: false }] };
const json = (d) => ({ ok: true, status: 200, json: async () => d });

export default async function (check) {
  if (typeof SPK_KINDS === "undefined") return;   // (the studio packs add-on isn't here)
  const K = SPK_KINDS.workflows, was = { ...SPK_WF };
  await check("a workflow goes into a pack without your models, and names the guides it needs", async () => {
    const back = stand(["fetch"], [async () => json({ workflow: FLOW })]);
    try {
      const it = await K.export({ id: FLOW.id, title: FLOW.name, group: "1 step", tags: FLOW.tags }), txt = JSON.stringify(it.data), needs = await K.needs({ id: FLOW.id });
      return !/groq|built_in|wf-aa/.test(txt) && /Read gd-old111/.test(txt) && needs.sort().join() === "gd-gone22,gd-old111" || txt;
    } finally { back(); }
  });
  await check("every card put in a pack says what kind it is", async () => {
    const mv = await spkItem("movements", { id: "mv-1", title: "Nod", tags: [], card: { id: "mv-1", name: "Nod", steps: [] } }), g = await spkItem("guides", { id: "gd-1", title: "G", card: { title: "G", text: "x", by: "you" } });
    return mv.kind === "movements" && mv.data.name === "Nod" && g.kind === "guides" && g.data.text === "x" || JSON.stringify([mv, g]);
  });
  await check("one that comes with the studio, or has no steps, isn't offered", () => {
    const why = (more) => spkWhy("workflows", { card: { tags: [], steps: ["Write"], ...more } });
    return !why({}) && /comes with/.test(why({ built_in: true })) && /no steps/.test(why({ steps: [] })) && /studio pack/.test(why({ tags: ["from studio pack"] }));
  });
  await check("saved from a pack: its guide under the new id, a missing one off, and a step that builds waits for an OK", async () => {
    let sent = null; const back = stand(["fetch"], [async (u, o) => { sent = JSON.parse(o.body); return json({ workflow: { id: "wf-new" } }); }]);
    try {
      const id = await K.make({ title: "My flow", data: FLOW }, { items: [] }, { "gd-old111": "gd-new333" }), n = sent.nodes[1];
      return id === "wf-new" && n.guides.join() === "gd-new333" && /Read gd-new333/.test(n.instruction) && !("pause_before" in n) && !("models" in n) && !("id" in sent) && sent.tags.join() === "video,from studio pack" || JSON.stringify(sent);
    } finally { back(); }
  });
  await check("with Workflows off a pack's can't be ticked, and the page says how to turn them on", () => {
    try { Object.assign(SPK_WF, { list: [], on: false }); const off = K.blocked(); SPK_WF.on = true; const on = K.blocked(); SPK_WF.list = null; return /Site Settings/.test(off) && on === "" && /isn't in this studio/.test(K.blocked()) || off; }
    finally { Object.assign(SPK_WF, was); }
  });
}
