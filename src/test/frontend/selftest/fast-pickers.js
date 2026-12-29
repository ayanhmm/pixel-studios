// Page checks: the fast pickers (2026-12-28). A long list draws 40 cards at a time and the next 40 as it scrolls (or on
// Show more), typing waits a moment and draws once, the studio's paged search answers and a late answer is dropped, the
// page's own match stays with a calm line when the studio can't be reached, and ticked items stay ticked off screen.
import { wait } from "./helpers.js";
export default async function (check) {
  if (typeof PICK_PER === "undefined") return;
  const body = () => document.querySelector("#modal-body"), close = async () => { const m = document.querySelector("#modal"); if (m.open) m.close(); await wait(50); };
  const made = Array.from({ length: 1200 }, (_, i) => ({ id: "fp-" + i, name: `made-up ${i % 3 ? "river" : "temple"} ${i}` }));
  const open = (more = {}) => pickDialog({ title: "Test", items: made, text: (x) => x.name, key: "fp", per: PICK_PER,
    draw: (xs) => xs.map((x) => `<label><input type="checkbox" value="${x.id}" ${more.multi?.includes?.(x.id) ? "checked" : ""}><button type="button" data-fp="${x.id}">${x.name}</button></label>`).join(""),
    body: (l) => `<input data-pk-q><div data-pk-list>${l}</div>`, foot: `<button value="ok">Done</button><button value="cancel">Close</button>`, ...more });
  const cards = () => body().querySelectorAll("[data-fp]").length;
  await check("a picker with 1,200 things draws 40 cards, and Show more draws the next 40", async () => {
    const got = open(); await wait(50);
    const first = cards(); body().querySelector("[data-pk-more]")?.click(); await wait(50);
    const after = cards(); await close(); await got;
    return (first === 40 && after === 80) || JSON.stringify({ first, after });
  });
  await check("typing five letters quickly draws the list once, with only the things that match", async () => {
    const got = open(); await wait(50);
    const box = body().querySelector("[data-pk-list]"), q = body().querySelector("[data-pk-q]"); let draws = 0;
    const mo = new MutationObserver(() => draws++); mo.observe(box, { childList: true });
    for (const v of ["t", "te", "tem", "temp", "temple"]) { q.value = v; q.dispatchEvent(new Event("input")); await wait(30); }
    await wait(PICK_WAIT + 150); mo.disconnect();
    const names = [...box.querySelectorAll("[data-fp]")].map((b) => b.textContent), ok = names.length === 40 && names.every((n) => n.includes("temple"));
    await close(); await got;
    return (draws === 1 && ok) || JSON.stringify({ draws, n: names.length });
  });
  await check("a ticked thing that is not on screen is still ticked when Done is pressed", async () => {
    const got = open({ multi: ["fp-1100"] }); await wait(50);
    body().querySelector('input[value="fp-3"]').click();
    body().requestSubmit(body().querySelector('button[value="ok"]'));
    const ids = await got;
    return (JSON.stringify(ids) === JSON.stringify(["fp-3", "fp-1100"])) || JSON.stringify(ids);
  });
  await check("the studio's page is used, and an answer that comes after newer typing is dropped", async () => {
    const asked = [], got = open({ find: (q, f, page) => { asked.push(q); const n = asked.length; return wait(n === 2 ? 400 : 20).then(() => (n === 2 ? { items: made.slice(0, 40), total: 1200 } : { items: made.filter((x) => x.name.includes(q || "")).slice(0, 2), total: 2 })); } });
    await wait(80); const q = body().querySelector("[data-pk-q]");
    q.value = "slow"; q.dispatchEvent(new Event("input")); await wait(PICK_WAIT + 50);
    q.value = "temple 3"; q.dispatchEvent(new Event("input")); await wait(PICK_WAIT + 600);
    const names = [...body().querySelectorAll("[data-fp]")].map((b) => b.textContent), more = !!body().querySelector("[data-pk-more]"); await close(); await got;
    return (names.length === 2 && names.every((n) => n.includes("temple 3")) && !more) || JSON.stringify({ names, asked });
  });
  await check("when the studio can't be reached, the picker shows its own match and says so calmly", async () => {
    const got = open({ find: async () => null }); await wait(80);
    const q = body().querySelector("[data-pk-q]"); q.value = "river 7"; q.dispatchEvent(new Event("input")); await wait(PICK_WAIT + 100);
    const line = body().querySelector(".pk-away")?.textContent || "", n = cards(), ok = [...body().querySelectorAll("[data-fp]")].every((b) => b.textContent.includes("river") && b.textContent.includes("7"));
    await close(); await got;
    return (line === FIND_AWAY && n > 0 && ok) || JSON.stringify({ line, n });
  });
  await check("the picture and sound pickers open with at most 40 cards, from the studio's search, and pick what is pressed", async () => {
    const pics = (S.images || []).filter((x) => !x.hidden), got = pickImage({ noneLabel: "No picture" }); await wait(400);
    const n = body().querySelectorAll("[data-ip]").length, more = !!body().querySelector("[data-pk-more]"), id = body().querySelector("[data-ip]")?.getAttribute("data-ip");
    if (id) { document.querySelector("#ip-nobg").checked = false; body().querySelector(`[data-ip="${CSS.escape(id)}"]`).click(); }
    else await close();
    const picked = await got;
    const sounds = (S.audio || []).filter((a) => !a.hidden), got2 = pickAudio(); await wait(400);
    const m = body().querySelectorAll("[data-ap]").length; body().querySelector("[data-pk-none]")?.click(); await close(); await got2;
    return (n === Math.min(40, pics.length) && more === pics.length > 40 && (!id || picked === id) && m === Math.min(40, sounds.length)) || JSON.stringify({ n, pics: pics.length, more, picked, id, m, sounds: sounds.length });
  });
}
