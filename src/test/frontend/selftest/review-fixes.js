// Page checks: fixes from the code review of 2026-12-08.
import { wait, base, stand, desk } from "./helpers.js";

export default async function (check) {
  // (code review 2026-12-08) fixes first checked only by reading
  await check("an animation card left before it loaded plays again on the next hover (code review 2026-12-08 #46)", async () => {
    const was = document.getElementById("img-lib"); if (was) was.id = "img-lib-was";
    const host = document.createElement("div"); host.id = "img-lib";
    host.innerHTML = `<figure class="img-item" data-anim="selftest.json"></figure>`;
    document.body.appendChild(host);
    let calls = 0, stops = 0;
    const back = stand(["playLotties", "measureLibrary"], [async () => { calls++; await wait(80); return () => { stops++; }; }, async () => {}]);
    try {
      try { wireImageLibrary(); } catch { /* the rest of the Images page isn't here: the hover is wired first */ }
      const fig = $(".img-item", host);
      fig.dispatchEvent(new MouseEvent("mouseenter")); fig.dispatchEvent(new MouseEvent("mouseleave"));
      await wait(150);
      const early = stops;
      fig.dispatchEvent(new MouseEvent("mouseenter")); await wait(150);
      return early === 1 && calls === 2 && !!$(".lt-hover", fig) || JSON.stringify({ early, calls, stops, spot: !!$(".lt-hover", fig) });
    } finally { back(); host.remove(); if (was) was.id = "img-lib"; }
  });
  await check("a crop size picker lets go of its page listener once it's gone (code review 2026-12-08 #46)", async () => {
    const host = document.createElement("div");
    host.innerHTML = cropEditor({}, "vertical", "", { id: "v-selftest", name: "x", shape: "square" });
    document.body.appendChild(host);
    const added = [], removed = [], add = document.addEventListener, rem = document.removeEventListener;
    document.addEventListener = function (t, f, o) { if (t === "click") added.push(f); return add.call(this, t, f, o); };
    document.removeEventListener = function (t, f, o) { if (t === "click") removed.push(f); return rem.call(this, t, f, o); };
    try {
      wireCrop($(".crop-ed", host));
      host.remove();
      document.body.click();
      return added.length >= 1 && added.every((f) => removed.includes(f)) || JSON.stringify({ added: added.length, removed: removed.length, picker: !!$(".size-pick", host) });
    } finally { document.addEventListener = add; document.removeEventListener = rem; added.forEach((f) => rem.call(document, "click", f)); }
  });
  await check("an idea opens from its full copy only (code review 2026-12-08 #46)", async () => {
    const id = "i-selftest", host = document.createElement("div");
    host.innerHTML = `<div data-idea="${id}" tabindex="0">T <button type="button" class="i-pin">📌</button></div>`;
    document.body.appendChild(host);
    const opened = [], errs = [], realFetch = window.fetch;
    let answer = null;
    window.fetch = async (u, o) => String(u).includes(`/api/ideas/${id}`)
      ? (answer ? new Response(JSON.stringify(answer), { status: 200, headers: { "Content-Type": "application/json" } }) : new Response("{}", { status: 404 })) : realFetch(u, o);
    const back = stand(["editIdea", "errorBox", "render"], [(x) => opened.push(x), (m) => errs.push(m), () => {}]);
    try {
      IDEAS_FULL.delete(id); FULL_FAILED.delete("ideas" + id);
      wireIdeaList([{ id, title: "T", text: "the start…" }]);
      $("[data-idea]", host).click(); await wait(100);
      const refused = opened.length === 0 && errs.length === 1;
      answer = { id, title: "T", text: "the whole of it" }; FULL_FAILED.delete("ideas" + id);
      $("[data-idea]", host).click(); await wait(100);
      return refused && opened.length === 1 && opened[0].text === "the whole of it" || JSON.stringify({ opened, errs });
    } finally { back(); window.fetch = realFetch; host.remove(); IDEAS_FULL.delete(id); FULL_FAILED.delete("ideas" + id); }
  });
  await check("Save as template takes its new template away when a later step fails (code review 2026-12-08 #46)", async () => {
    const t = TPL().templates[0], r = { id: "r-selftest", title: "V", templates: ["x"] }, c = { id: "c-selftest", template_effective: t.id, images: {} };
    const calls = [], base = "reels/r-selftest/clips/c-selftest";
    const back = stand(["call", "refresh", "errorBox", "toast"], [async (m, p, b) => { calls.push([m, p, b]); if (m === "POST" && p === "templates") return { id: "tpl-selftest" };
      if (p === base) throw new Error("refused (stand-in)"); return {}; }, async () => {}, () => {}, () => {}]);
    try {
      saveSceneTemplate(r, c, 0, base);
      $("#modal-body").requestSubmit($('#modal-body button[value="save"]'));
      await wait(200);
      const s = calls.map(([m, p, b]) => m + " " + p + (b?.templates ? " " + b.templates.join("+") : ""));
      return s.includes("POST reels/r-selftest x+tpl-selftest") && s.includes("POST reels/r-selftest x") && s.includes("DELETE templates/tpl-selftest") || s.join(" | ");
    } finally { back(); if ($("#modal").open) $("#modal").close(); }
  });
  await check("Shift+Tab leaves the writing desk, Tab indents (code review 2026-12-08 #43)", () => desk("one", async (root) => {
    const doc = $(".wd-doc", root);
    const sh = new KeyboardEvent("keydown", { key: "Tab", shiftKey: true, bubbles: true, cancelable: true }); doc.dispatchEvent(sh);
    const t = new KeyboardEvent("keydown", { key: "Tab", bubbles: true, cancelable: true }); doc.dispatchEvent(t);
    return !sh.defaultPrevented && t.defaultPrevented || JSON.stringify([sh.defaultPrevented, t.defaultPrevented]);
  }));
  await check("menu items, rich notes and tag boxes show where the keyboard is (code review 2026-12-08 #43)", async () => {
    if (!document.hasFocus()) return true;   // (a window behind others shows no keyboard place in Safari)
    const d = document.createElement("div");
    d.innerHTML = `<div class="menu"><button type="button">A</button></div><div class="rich-text" contenteditable="true" tabindex="0">x</div><div class="tag-ed"><input class="tag-in"></div>`;
    document.body.appendChild(d);
    try {
      const out = [];
      for (const [sel, box] of [[".menu button", ".menu button"], [".rich-text", ".rich-text"], [".tag-in", ".tag-ed"]]) { $(sel, d).focus(); await wait(20); out.push(getComputedStyle($(box, d)).outlineStyle); }
      return out.every((x) => x === "solid") || out.join(",");
    } finally { d.remove(); }
  });
  await check("the import pop-up refuses a file too big for a video before reading it (code review 2026-12-08 #48)", async () => {
    let said = null;
    const toasts = [], back = stand(["toast"], [(m) => { toasts.push(m); said?.(); }]), keep = { ...IMP };
    try {
      IMP.tab = "file";
      importVideo({ id: "r-selftest", title: "Selftest", clips: [] });
      const send = (f) => new Promise((ok) => { said = ok; const inp = $("#modal-body .imp-file"), dt = new DataTransfer(); dt.items.add(f); inp.files = dt.files; inp.dispatchEvent(new Event("change")); setTimeout(ok, 5000); });   // (reading the file takes real time)
      await send(new File([new Uint8Array(8_000_100)], "big.json"));
      await send(new File(["a".repeat(2_000_100)], "long.json"));
      return toasts.length === 2 && /over/.test(toasts[0]) && /too long/.test(toasts[1]) || JSON.stringify(toasts);
    } finally { back(); Object.assign(IMP, keep); if ($("#modal").open) $("#modal").close(); }
  });
  await check("Captions → Export & open opens the site's tab at the click and closes it when the export fails (code review 2026-12-08 #46)", async () => {
    const site = S.sites.find((x) => /^https?:\/\//.test(x.url || "")), host = document.createElement("div");
    host.innerHTML = `<details id="cap-ed"></details><select id="cap-site"><option value="${esc(site.id)}" selected>x</option></select><button type="button" id="cap-go">Go</button>`;
    document.body.appendChild(host);
    const log = []; let fail = true;
    const back = stand(["tabNow", "call", "toast"], [() => { log.push("tab"); return { go: (u) => log.push("go " + u), close: () => log.push("close") }; },
      async (m, p) => { log.push(m + " " + p.replace(/^reels\/[^/]+\//, "")); if (p.endsWith("/export") && fail) throw new Error("x"); return { name: "v.mp4" }; }, () => {}]);
    try {
      wireCaptions({ id: "r-selftest", title: "V" });
      $("#cap-go", host).click(); await wait(80);
      const first = log.join(", "); log.length = 0; fail = false;
      $("#cap-go", host).click(); await wait(80);
      const second = log.join(", ");
      return first === "tab, POST export, close" && second.startsWith(`tab, POST export, go ${site.url}`) || first + " | " + second;
    } finally { back(); host.remove(); }
  });
  await check("a new idea's picture previews are let go (code review 2026-12-08 #46)", async () => {
    go("ideas"); for (let i = 0; i < 50 && !$("#ni-tpl"); i++) await wait(100);
    const revoked = [], rv = URL.revokeObjectURL, keep = { ...ideaDraft, files: [...ideaDraft.files] };
    URL.revokeObjectURL = (u) => { revoked.push(u); return rv.call(URL, u); };
    const back = stand(["call", "uploadIdeaPictures", "toast"], [async (m, p) => m === "POST" && p === "ideas" ? { id: "i-selftest" } : {}, async () => {}, () => {}]);
    try {
      newIdeaDialog();
      const inp = $("#ni-file"), dt = new DataTransfer();
      for (const n of ["a", "b"]) dt.items.add(new File([new Uint8Array(8)], `${n}.png`, { type: "image/png" }));
      inp.files = dt.files; inp.dispatchEvent(new Event("change")); await wait(80);
      const urls = ideaDraft.files.map((x) => x.url);
      $("#modal-body [data-unpick]")?.click(); await wait(50);
      ideaDraft.title = "selftest";
      $("#ni-save").click(); await wait(150);
      return urls.length === 2 && urls.every((u) => revoked.includes(u)) || JSON.stringify({ urls, revoked });
    } finally { URL.revokeObjectURL = rv; back(); Object.assign(ideaDraft, keep); if ($("#modal").open) $("#modal").close(); go("home"); await wait(300); }
  });
}
