// Page checks: the film editor add-on.
import { wait, stand } from "./helpers.js";

export default async function (check) {
  // (code review 2026-12-08 #14, #16) the film editor (an add-on: checked when it's installed). Its server calls and
  // the page's redraw are stood in for, so nothing is sent or changed.
  const fakeEditor = () => { const r = document.createElement("div"); r.innerHTML = `<button class="fe-play"></button><span class="fe-saved"></span>`; document.body.appendChild(r);
    Object.assign(FE, { root: r, ctx: { project: "selftest" }, doc: { tracks: [], items: [], media: [] }, els: new Map(), dirty: false, saving: false, playing: false, menu: null }); return r; };
  await check("closing the film editor during a save sends the changes made meanwhile, and asks when they couldn't be saved (code review 2026-12-08 #14)", async () => {
    if (typeof feClose !== "function") return true;
    const sent = [];
    let fail = false, asked = 0;
    const back = stand(["feSend", "refresh", "fePause", "confirm"], [async (m, path, body) => { sent.push(JSON.stringify(body)); if (fail) throw new Error("refused"); return {}; }, () => {}, () => {}, () => { asked++; return false; }]);
    try {
      fakeEditor();
      FE.saving = true; FE.dirty = true; FE.doc.name = "changed meanwhile";
      const closing = feClose();
      await wait(250);
      FE.saving = false;   // the save that was sending ends
      await closing;
      const first = { sent: sent.length, last: sent.at(-1)?.includes("changed meanwhile"), closed: FE.root === null };
      const r = fakeEditor(); fail = true; FE.dirty = true;
      await feClose();
      const second = { asked, open: FE.root === r };
      r.remove(); FE.root = null; FE.dirty = false; clearTimeout(FE.saveT);
      const got = { first, second };
      return JSON.stringify(got) === JSON.stringify({ first: { sent: 1, last: true, closed: true }, second: { asked: 1, open: true } }) || JSON.stringify(got);
    } finally { back(); }
  });
  await check("a piece copied in one film editor isn't pasted into another's files (code review 2026-12-08 #16)", async () => {
    if (typeof filmEditor !== "function") return true;
    const back = stand(["feGet", "refresh", "fePause"], [async () => { throw new Error("stand-in"); }, () => {}, () => {}]);
    try {
      FE.root = null; FE.ctx = { project: "selftest-a" };
      FE.clip = [{ id: "it-x", track: "v1", src: { media: "m-1" }, at: 0, len: 1 }]; FE.clipFrom = "project:selftest-a";
      await filmEditor({ project: "selftest-b" });
      const other = FE.clip;
      FE.clip = [{ id: "it-y" }]; FE.clipFrom = "project:selftest-b";
      await filmEditor({ project: "selftest-b" });
      const same = FE.clip;
      FE.clip = null; FE.clipFrom = undefined;
      return other === null && Array.isArray(same) && same.length === 1 || JSON.stringify({ other, same });
    } finally { back(); FE.root?.remove(); FE.root = null; document.documentElement.classList.remove("fe-open"); }
  });

  await check("pressing record again during the voice studio's 3-2-1 opens no second microphone (code review 2026-12-08 #23)", async () => {
    if (typeof vsRecord !== "function") return true;   // the voice studio isn't installed
    const md = navigator.mediaDevices, had = Object.getOwnPropertyDescriptor(Navigator.prototype, "mediaDevices");
    let opened = 0, stopped = 0;
    const fake = { getUserMedia: async () => { opened++; return { getTracks: () => [{ stop: () => { stopped++; } }] }; }, enumerateDevices: async () => [] };
    Object.defineProperty(navigator, "mediaDevices", { value: fake, configurable: true });
    const root = document.createElement("div");
    root.innerHTML = `<select class="vs-mic"><option value=""></option></select><input type="checkbox" class="vs-bns"><input type="checkbox" class="vs-countin" checked><div class="vs-count" hidden></div><div class="vs-rec-state"></div>`;
    document.body.appendChild(root);
    try {
      const first = vsRecord(root);
      await wait(50);
      await vsRecord(root);   // a second press during the count-in
      await first;   // (the count-in ends: no pop-up is open here, so it stops and lets the microphone go)
      return opened === 1 && stopped === 1 || JSON.stringify({ opened, stopped });
    } finally {
      root.remove(); delete navigator.mediaDevices; if (!had && md) Object.defineProperty(navigator, "mediaDevices", { value: md, configurable: true });
    }
  });
}
