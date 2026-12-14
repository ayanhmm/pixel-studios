// Page checks: Make an SVG movement (2026-12-11, owner): the three ways in the drawing desk's Make an SVG menu. They build
// steps only; nothing is saved here, the studio's movements route checks the steps when they are saved.
import { wait } from "./helpers.js";

export default async function (check) {
  await check("Make an SVG has a movement group with its three ways", () => {
    const g = NSV.movement;
    const keys = (g?.[3] || []).map((x) => x[0]).join(",");
    return keys === "mv-skeleton,mv-poses,mv-import" || `got ${keys}`;
  });
  await check("a skeleton movement loops: its end is its start", () => {
    const steps = svgSkeletonSteps([{ part: "arm-r", field: "deg", start: 10, middle: -60, end: 30 }], 1.2, true);
    const k = steps[0].keys;
    return (steps.length === 1 && k.length === 3 && k[0].at === 0 && k[2].at === 1 && k[2].deg === 10 && k[1].deg === -60) || JSON.stringify(steps);
  });
  await check("a skeleton movement that doesn't loop ends at its end position", () => {
    const k = svgSkeletonSteps([{ part: "whole", field: "x", start: 0, middle: 5, end: -5 }], 2, false)[0];
    return (k.part === "whole" && k.keys[2].x === -5 && k.duration === 2) || JSON.stringify(k);
  });
  await check("a pose movement takes each part's joints from the poses in order", () => {
    const steps = svgPoseSteps([
      { at: 0, joints: [{ part: "arm-r", deg: 10 }, { part: "whole", y: 2 }] },
      { at: 0.5, joints: [{ part: "arm-r", deg: -40 }] },
      { at: 1, joints: [{ part: "leg-l", deg: 20 }] }], 1.5);
    const arm = steps.find((s) => s.part === "arm-r"), leg = steps.find((s) => s.part === "leg-l"), whole = steps.find((s) => s.part === "whole");
    return (arm.keys.map((k) => k.deg).join(",") === "10,-40,0" && leg.keys.map((k) => k.deg).join(",") === "0,0,20"
      && whole.keys.map((k) => k.y).join(",") === "2,0,0" && steps.every((s) => s.duration === 1.5 && s.kind === "keys")) || JSON.stringify(steps);
  });
  await check("poses spread evenly from 0 to 1", () => JSON.stringify([svgPoseTimes(1), svgPoseTimes(2), svgPoseTimes(3)]) === "[[0],[0,1],[0,0.5,1]]" || JSON.stringify([svgPoseTimes(3)]));
  await check("the skeleton pop-up opens, and its loop follows the start", async () => {
    svgSkeletonMoveDialog();
    await wait(60);
    const root = document.querySelector("#modal-body");
    const row = root.querySelector('.svgm-row[data-part="arm-r"]'), start = row.querySelector(".svgm-start"), end = row.querySelector(".svgm-end");
    start.value = "15"; start.dispatchEvent(new Event("input"));
    const ok = end.disabled && end.value === "15" && root.querySelectorAll(".svgm-row").length === SVG_MOVE_JOINTS.length;
    document.querySelector("#modal")?.close?.();
    await wait(30);
    return ok || `end ${end.value} disabled ${end.disabled}`;
  });
  await check("the pose pop-up opens with a two-pose minimum", async () => {
    svgPoseMoveDialog();
    await wait(120);
    const root = document.querySelector("#modal-body");
    const count = root.querySelector(".svgm-count")?.textContent || "";
    document.querySelector("#modal")?.close?.();
    await wait(30);
    return count.includes("at least two") || count;
  });
}
