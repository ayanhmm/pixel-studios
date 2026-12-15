// Page checks: the names table in the drawing desk's Paste SVG code pop-up (2026-12-11, owner). It must come from the
// studio's own catalog, so a part added or renamed there shows up without a second list to keep in step.
import { wait } from "./helpers.js";

export default async function (check) {
  await check("the Paste SVG names table lists every 2D part of the catalog", () => {
    const rows = rigNameRows();
    const twoD = S.aspects.filter((a) => (a.type || "rigged-2d") === "rigged-2d").map((a) => a.id);
    const missing = twoD.filter((id) => !rows.some((r) => r.id === id));
    return missing.length === 0 && rows.length === twoD.length || `missing: ${missing.join(", ")}`;
  });
  await check("the names table says what each built-in action needs", () => {
    const mouth = rigNameRows().find((r) => r.id === "mouth"), head = rigNameRows().find((r) => r.id === "head");
    const talk = mouth?.names.includes("ps-mouth-open") && mouth.needed.some((n) => n.startsWith("Talk:"));
    const nod = head?.names.includes("ps-head") && head.needed.some((n) => n.startsWith("Nod while talking:"));
    return (talk && nod) || `${JSON.stringify(mouth)} ${JSON.stringify(head)}`;
  });
  await check("the rig dropdown reads the catalog: more than the old fixed eight, the eight first in order", () => {
    const list = rigPartList().map((x) => x.part), first = ["head", "eyes", "mouth-closed", "mouth-open", "arm-l", "arm-r", "leg-l", "leg-r"];
    const twoD = S.aspects.filter((a) => (a.type || "rigged-2d") === "rigged-2d").length;
    const okOrder = JSON.stringify(list.slice(0, 8)) === JSON.stringify(first);
    return (list.length > 8 && okOrder && list.includes("tail") && list.length >= twoD) || `${list.length} parts: ${list.slice(0, 12).join(", ")}`;
  });
  await check("the rig dropdown falls back to the eight parts when the catalog can't be read", () => {
    const list = rigPartList([]).map((x) => x.part).join(",");
    return list === "head,eyes,mouth-closed,mouth-open,arm-l,arm-r,leg-l,leg-r" || list;
  });
  await check("the names table is in the Paste SVG pop-up, in its rig box", async () => {
    svgCodeDialog();
    await wait(60);
    const ok = !!document.querySelector("#modal-body .rig-box .rig-names-table tr");
    document.querySelector(".modal-close, [data-close]")?.click();
    document.querySelector("dialog[open]")?.close?.();
    await wait(30);
    return ok || "no names table in the pop-up";
  });
}
