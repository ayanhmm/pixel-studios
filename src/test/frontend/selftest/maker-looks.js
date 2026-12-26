// Page checks: the makers' windows after 2026-12-26 (owner: Details must not look like part of the editing tools; the voice, music and
// drawing windows laid out anew). Nothing is saved here.
import { wait } from "./helpers.js";

const body = () => document.querySelector("#modal-body");
const shut = async () => { MODAL.dirty = false; document.querySelector("#modal")?.close?.(); await wait(30); };

export default async function (check) {
  const opened = async (open) => { await open(); await wait(150); return body(); };
  await check("each maker's tools are one card, and its Details one other card below", async () => {
    const bad = [];
    for (const [name, open] of [["Sound from text", () => sfxrMaker()], ["a music bed", () => musicBed()], ["movement with sliders", () => svgSkeletonMoveDialog()],
      ["movement from poses", () => svgPoseMoveDialog()], ["movement file", () => svgImportMoveDialog()], ["SVG code", () => svgCodeDialog()], ["Build from skeleton", () => characterBuilder()]]) {
      const root = await opened(open), det = root.querySelectorAll(".dt-board");
      if (root.querySelectorAll(".mk-tools").length !== 1 || det.length !== 1 || root.querySelector(".mk-tools .dt-board") || !det[0].querySelector(".dt-name")) bad.push(name);
      await shut();
    }
    return !bad.length || bad.join(", ");
  });
  await check("Sound from text: a slider writes its number into the text, the text moves the slider", async () => {
    const root = await opened(() => sfxrMaker({ start: { wave_type: 0, p_base_freq: 0.3 } })), text = root.querySelector(".sf-text");
    root.querySelector('.sf-wave[data-w="2"]').click();
    const wave = JSON.parse(text.value).wave_type;
    text.value = '{"wave_type": 3, "p_base_freq": 0.9}'; text.dispatchEvent(new Event("input", { bubbles: true }));
    const on = root.querySelector('.sf-wave[aria-pressed="true"]').dataset.w, at = root.querySelector(".sf-sls input[type=range]").value;
    await shut();
    return (wave === 2 && on === "3" && Number(at) > 0.8) || `${wave} ${on} ${at}`;
  });
  await check("a movement file fills Details with its own name and tags", async () => {
    const root = await opened(() => svgImportMoveDialog()), box = root.querySelector("[name=file]"), dt = new DataTransfer();
    dt.items.add(new File([SVG_MOVE_EXAMPLE], "wave.json", { type: "application/json" }));
    box.files = dt.files; box.dispatchEvent(new Event("change", { bubbles: true }));
    for (let i = 0; i < 40 && !detailsOf(root).name; i++) await wait(50);   // (the file is read a moment later, longer on a busy computer)
    const d = detailsOf(root), say = root.querySelector(".svgm-preview").textContent;
    await shut();
    return (d.name === "Wave hello" && d.tags.join() === "wave" && say.includes("1 step on arm-r")) || `${JSON.stringify(d)} ${say}`;
  });
}
