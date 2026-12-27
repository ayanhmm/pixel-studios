// Page checks (2026-12-27, owner): Back closes an open window, the one folder column, a connection's pop-up, and menus that stay in their box.
import { stand, wait } from "./helpers.js";

export default async function (check) {
  const text = (q, at = document) => $(q, at)?.textContent.replace(/\s+/g, " ").trim() || "";
  const shut = async () => { MODAL.dirty = false; if ($("#modal").open) $("#modal").close(); await wait(60); };
  const back = async () => { history.back(); await wait(350); };

  await check("Back with a window open closes the window and stays on the page; the next Back leaves the page", async () => {
    const bad = [];
    go("ideas"); await wait(120); go("instructions"); await wait(120);
    modal(`<h2>TEST window</h2><input name="x">`, () => {});
    await back(); if ($("#modal").open || location.pathname !== "/instructions") bad.push(`first Back: ${$("#modal").open ? "open" : "closed"} on ${location.pathname}`);
    await shut(); await back(); if (location.pathname !== "/ideas") bad.push("second Back: " + location.pathname);
    go("home");
    return !bad.length || bad.join("; ");
  });
  await check("Back with changes not saved asks first, and another Back keeps the window", async () => {
    const bad = [], q = $("#ask-save");
    go("ideas"); await wait(120); go("instructions"); await wait(120);
    try {
      modal(`<h2>TEST window</h2><input name="x">`, () => {}); MODAL.dirty = true;
      await back(); if (!q.open || !$("#modal").open) bad.push("it did not ask");
      await back(); if (q.open || !$("#modal").open || location.pathname !== "/instructions") bad.push(`the second Back: ${q.open}, ${$("#modal").open}, ${location.pathname}`);
    } finally { if (q.open) q.close(); await shut(); go("home"); }
    return !bad.length || bad.join("; ");
  });
  await check("a browser that refuses to change the address (Safari, when it happens too often) doesn't stop a pop-up from opening", async () => {
    const real = Object.getOwnPropertyDescriptor(history, "replaceState");
    history.replaceState = () => { throw new DOMException("too often", "SecurityError"); };
    try { modal(`<h2>TEST window</h2>`, () => {}); return $("#modal").open || "it stayed closed"; }
    catch (e) { return String(e); }
    finally { if (real) Object.defineProperty(history, "replaceState", real); else delete history.replaceState; await shut(); }
  });
  await check("the folder column's last button makes a new topic, header or folder, and the page's toolbar has none", async () => {
    const bad = [];
    for (const [page, id, words] of [["instructions", "", "New topic"], ["instructions", "guides", "New topic"], ["instructions", "styles", "New header"], ["watermarks", "", "New folder"]]) {
      go(page, id); await wait(150); const last = $("#main .sf-side")?.lastElementChild;
      if (!last?.matches(".sf-add") || last.textContent.trim() !== words) { bad.push(`${page} ${id}: ${last?.textContent}`); continue; }
      if ($$("#main button").some((b) => !b.closest(".sf-side") && /^New (topic|header|folder)$/.test(b.getAttribute("aria-label") || ""))) bad.push(`${page} ${id}: also in the toolbar`);
      last.click(); await wait(60); if (!$("#modal").open || !/^New /.test(text("#modal-body h2"))) bad.push(`${page} ${id}: opens ${text("#modal-body h2")}`);
      await shut();
    }
    go("home");
    return !bad.length || bad.join("; ");
  });
  await check("a connection's pop-up: −, + and a typed number change what is counted, and Save shows only when the limit changed", async () => {
    const asked = [], x = { ...S.sites.find((s) => siteKind(s) === "video"), used: 0, limit: { count: 3, per: "day" } }, bad = [];
    const undo = stand(["sendToStudio", "refresh"], [async (m, p, b) => { asked.push(JSON.stringify(b)); return { used: b.set ?? 1 }; }, async () => {}]);
    try {
      siteModal(x); await wait(60); const save = $(".sp-save"), box = $(".sp-set");
      if (text(".sp-used") !== "0 of 3 today" || save.offsetParent) bad.push(`at first: ${text(".sp-used")}, Save ${save.offsetParent ? "shown" : "hidden"}`);
      $(".sp-plus").click(); await wait(60); if (text(".sp-used") !== "1 of 3 today" || box.value !== "1") bad.push("+: " + text(".sp-used"));
      box.value = "3"; box.dispatchEvent(new Event("change", { bubbles: true })); await wait(60);
      if (asked.join() !== `{"add":1},{"set":3}` || !$(".sp-used").matches(".err")) bad.push(asked.join() + " " + $(".sp-used").className);
      if (MODAL.dirty) bad.push("the count is taken for a change to save");
      $(".sp-count").value = "9"; $(".sp-count").dispatchEvent(new Event("input", { bubbles: true })); if (!save.offsetParent) bad.push("no Save after a change");
      if ($$(".sp-more").some((d) => d.open)) bad.push("a section starts open");
    } finally { undo(); await shut(); }
    return !bad.length || bad.join("; ");
  });
  await check("a movement menu with long names stays inside its box, and the Catalog button is as big as the ?", async () => {
    const host = document.createElement("div"); host.style.width = "230px";
    host.innerHTML = `<div class="mo-two"><div class="ph-moves"><div class="row"><span>none</span><select class="ph-add" style="width:auto"><option>Reach out with both hands and look up at the sky, slowly</option></select></div></div></div>${help("x")}${fromCatalog("movements")}`;
    $("#main").append(host);
    try {
      const box = $(".ph-moves", host).getBoundingClientRect(), menu = $("select", host).getBoundingClientRect(), size = (q) => { const r = $(q, host).getBoundingClientRect(); return `${Math.round(r.width)}x${Math.round(r.height)}`; };
      return (menu.right <= box.right && size(".cat-i") === size(".help-i:not(.cat-i)")) || `menu ${menu.right} box ${box.right}; ${size(".cat-i")} and ${size(".help-i:not(.cat-i)")}`;
    } finally { host.remove(); }
  });
}
