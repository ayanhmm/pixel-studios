// What the checks share.
// Safari refuses more than 100 address changes in 10 seconds (2026-12-27: 12 checks failed on it, since the checks open pages faster than
// a person does). There, a check starts only when it has room for its own (the most any one makes is 44). Chrome isn't slowed.
const SAFARI = navigator.vendor.startsWith("Apple"), CHANGED = [];
if (SAFARI) for (const k of ["pushState", "replaceState"]) { const real = history[k].bind(history); history[k] = (...a) => { CHANGED.push(Date.now()); return real(...a); }; }
export async function addressRoom() { while (CHANGED.length > 50 && CHANGED.at(-51) > Date.now() - 10500) await wait(100); }
export const wait = (ms) => new Promise((r) => setTimeout(r, ms));
export const GLB_AT = new URLSearchParams(location.search).get("glb");   // read now: a check below moves to another page

export const draw = (slots, settings, more = {}) => sceneDoc(slots, settings, { place: SAMPLE.place, chars: SAMPLE.chars.slice(0, 2).map(svgChar), things: [], text: "Hello there", narration: "one two three", ...more }, { duration: 5, preview: true });
export const base = () => { const t = (TPL().templates || []).find((x) => x.id === "two-characters") || TPL().templates[0]; return { slots: { ...t.slots }, settings: JSON.parse(JSON.stringify(t.settings || {})) }; };
export const stand = (names, fns) => { const was = names.map((n) => window[n]); names.forEach((n, i) => { window[n] = fns[i]; }); return () => names.forEach((n, i) => { window[n] = was[i]; }); };
export const desk = async (script, fn) => {   // the writing desk on a stand-in video; its save is stood in for
  const r = { id: "selftest-desk", title: "Desk check", script }, back = stand(["call", "refresh"], [async () => ({}), async () => {}]);
  try { localStorage.removeItem("desk:" + r.id); writingDesk(r); await wait(30); return await fn($("#modal-body")); }
  finally { back(); if ($("#modal").open) $("#modal").close(); localStorage.removeItem("desk:" + r.id); }
};
