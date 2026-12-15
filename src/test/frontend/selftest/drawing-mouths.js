// Page checks: the drawing desk's nine lip-sync mouth shapes (2026-12-16, owner): the ready-made "Mouth shapes" group and the
// button that makes all nine from the character's mouth: one undo step, no duplicates when run again, a ready-made mouth to
// start from when there is none, and the original mouth left alone. Skipped when the desk add-on isn't there.
import { wait } from "./helpers.js";

const LETTERS = "abcdefghx".split("");
export default async function (check) {
  if (typeof drawBoard !== "function") return;
  const board = async () => { await drawBoard("character"); await wait(60); };
  const count = (k) => document.querySelector(`#modal-body g[data-layer="${k}"]`)?.childElementCount ?? -1;
  const nine = () => LETTERS.map((k) => count(`mouth-${k}`));
  const done = async () => { if ($("#modal").open) $("#modal").close(); await wait(30); };
  const asked = [], confirmWas = window.confirm;
  const stubConfirm = () => { asked.length = 0; window.confirm = (m) => { asked.push(m); return true; }; };

  await check("Ready-made shapes has a Mouth shapes group: all nine at once, then A to H and X, closed at first", async () => {
    await board();
    const cats = $(".dc-cats", $("#modal-body")), i = [...cats.options].findIndex((o) => o.textContent === "Mouth shapes");
    const first = cats.value !== String(i);
    cats.value = String(i); cats.dispatchEvent(new Event("change", { bubbles: true }));
    const names = $$(".dc-pre", $("#modal-body")).map((b) => b.dataset.tip);
    await done();
    return (i > 0 && first && names.length === 10 && /^All nine/.test(names[0]) && names[1].startsWith("A:") && names[9].startsWith("X:")) || JSON.stringify([i, first, names]);
  });

  await check("All nine at once puts each shape on its own lip-sync layer, with X the one you're on", async () => {
    await board();
    const cats = $(".dc-cats", $("#modal-body"));
    cats.value = String([...cats.options].findIndex((o) => o.textContent === "Mouth shapes")); cats.dispatchEvent(new Event("change", { bubbles: true }));
    $(".dc-pre", $("#modal-body")).click(); await wait(40);
    const got = nine(), layer = $(".dc-layers", $("#modal-body")).value;
    await done();
    return got.every((n) => n === 1) && layer === "mouth-x" || JSON.stringify([got, layer]);
  });

  await check("the button makes the nine from the mouth, keeps the original, and ↶ takes them back in one step", async () => {
    await board(); stubConfirm();
    const root = $("#modal-body");
    $(".dc-start", root).click(); await wait(40);
    const orig = [count("mouth-closed"), count("mouth-open")], details = $(".dc-mouths", root), wasClosed = !details.open;
    $(".dc-mouth-make", root).click(); await wait(40);
    const made = nine(), kept = [count("mouth-closed"), count("mouth-open")], row = $$(".dc-mpv:not([disabled])", root).length;
    $(".dc-undo", root).click(); await wait(20);
    const undone = nine(); $(".dc-redo", root).click(); await wait(20);
    const redone = nine();
    window.confirm = confirmWas; await done();
    return wasClosed && made.every((n) => n >= 1) && JSON.stringify(kept) === JSON.stringify(orig) && row === 9 && undone.every((n) => n === 0) && redone.every((n) => n >= 1) && asked.length === 0
      || JSON.stringify({ wasClosed, made, orig, kept, row, undone, redone, asked });
  });

  await check("making them again asks first and replaces its own layers: no duplicates", async () => {
    await board(); stubConfirm();
    const root = $("#modal-body");
    $(".dc-start", root).click(); await wait(40);
    $(".dc-mouth-make", root).click(); await wait(40);
    const first = nine(); $(".dc-mouth-make", root).click(); await wait(40);
    const again = nine();
    window.confirm = confirmWas; await done();
    return asked.length === 1 && /nine mouth shapes/.test(asked[0]) && JSON.stringify(first) === JSON.stringify(again) || JSON.stringify({ asked, first, again });
  });

  await check("a drawing with no mouth is offered a ready-made one to start from, as one undo step", async () => {
    await board(); stubConfirm();
    const root = $("#modal-body");
    $(".dc-mouth-make", root).click(); await wait(40);
    const made = nine(), mouth = [count("mouth-closed"), count("mouth-open")], ask = asked.filter((m) => /no mouth/.test(m)).length;
    $(".dc-undo", root).click(); await wait(20);
    const after = [...nine(), count("mouth-closed"), count("mouth-open")];
    window.confirm = confirmWas; await done();
    return ask === 1 && made.every((n) => n >= 1) && mouth.every((n) => n >= 1) && after.every((n) => n === 0) || JSON.stringify({ asked, made, mouth, after });
  });

  await check("a shape in the row opens its layer with its drawing picked, to change by hand", async () => {
    await board(); stubConfirm();
    const root = $("#modal-body");
    $(".dc-start", root).click(); await wait(40);
    $(".dc-mouth-make", root).click(); await wait(40);
    $('.dc-mpv[data-k="mouth-d"]', root).click(); await wait(20);
    const layer = $(".dc-layers", root).value, picked = !!$('g[data-layer="mouth-d"] .dc-on', root);
    window.confirm = confirmWas; await done();
    return layer === "mouth-d" && picked || JSON.stringify([layer, picked]);
  });
  window.confirm = confirmWas;
}
