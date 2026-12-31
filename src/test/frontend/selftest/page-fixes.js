// Page checks: small page bugs, the writing desk.
import { wait, stand, desk } from "./helpers.js";

export default async function (check) {
  // (code review 2026-12-08 #46) small page bugs
  await check("Compile's Details stay open when its box is drawn again (code review 2026-12-08 #46)", async () => {
    const keep = { p: COMPILE.p, open: COMPILE.open }, host = document.createElement("div");
    const p = { state: "preparing", percent: 10, now: "Making scene 1", steps: [{ label: "Scene 1: scene", state: "now", detail: "not made yet" }] };
    document.body.appendChild(host);
    try {
      COMPILE.open = false;
      host.innerHTML = compileBox(p);
      $("#compile-box").outerHTML = compileBox(p);   // a step draws it again
      $("#compile-box .cp-details").open = true;
      await wait(60);
      $("#compile-box").outerHTML = compileBox(p);   // and the next step
      return $("#compile-box .cp-details").open === true || "it snapped shut";
    } finally { host.remove(); Object.assign(COMPILE, keep); }
  });
  await check("the writing desk keeps no stale draft after ⌘S (code review 2026-12-08 #46)", () => desk("one", async (root) => {
    const doc = $(".wd-doc", root);
    doc.textContent = "one two"; doc.dispatchEvent(new Event("input", { bubbles: true }));
    doc.dispatchEvent(new KeyboardEvent("keydown", { key: "s", metaKey: true, bubbles: true }));
    await wait(400);
    const left = localStorage.getItem("desk:selftest-desk");
    return left === null || `a draft was left: ${left}`;
  }));
  await check("Replace all puts “$” in as typed (code review 2026-12-08 #46)", () => desk("a b a", async (root) => {
    $(".wd-q", root).value = "a"; $(".wd-r", root).value = "$&!";
    $(".wd-all", root).click();
    const got = $('textarea[name="script"]', root).value;
    return got === "$&! b $&!" || got;
  }));
  await check("“Same as …” choices are escaped once (code review 2026-12-08 #46)", () => {
    const h = styleFields({}, { ...SS_DEFAULTS, camera: "push & pull", voice_style: "plain" }, "the project");
    return !h.includes("&amp;amp;") && h.includes("push &amp; pull") || (h.match(/[^"]*&amp;amp;[^"]*/) || [h.slice(0, 200)])[0];
  });
  await check("a refused left-menu move goes back (code review 2026-12-08 #46)", async () => {
    const keep = { projects: S.projects, folders: S.folders };
    const a = { id: "selftest-a", name: "A" }, b = { id: "selftest-b", name: "B" };
    S.projects = [a, b]; S.folders = [];
    const back = stand(["call", "errorBox"], [async () => { throw new Error("refused (stand-in)"); }, () => {}]);
    try {
      await applyLayout({ folders: ["X"], items: [{ id: "selftest-b", folder: "" }, { id: "selftest-a", folder: "X" }] }).catch(() => null);
      const now = S.projects.map((p) => p.id + ":" + (p.folder || "")).join() + "|" + S.folders.join();
      return now === "selftest-a:,selftest-b:|" || now;
    } finally { back(); S.projects = keep.projects; S.folders = keep.folders; renderSidebar(); }
  });
  await check("Escape closes an open ⋮ menu (code review 2026-12-08 #46)", async () => {
    const d = document.createElement("div");
    d.innerHTML = kebab([["copy", "Copy"]]);
    document.body.appendChild(d);
    try {
      $(".kb-btn", d).click();
      const opened = !$(".kb-menu", d).hidden;
      document.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", bubbles: true }));
      return opened && $(".kb-menu", d).hidden || `opened ${opened}, still open ${!$(".kb-menu", d).hidden}`;
    } finally { d.remove(); }
  });
  await check("a site's tab opens without a hold on the studio (code review 2026-12-08 #46)", () => {
    const opened = [], back = stand(["open"], [(url, name) => { const w = { opener: window, closed: false, location: { href: url } }; opened.push([w, url, name]); return w; }]);
    try {
      openSite({ id: "x", url: "https://example.com/" });
      const w = opened.at(-1)?.[0];
      return !!w && w.opener === null && w.location.href === "https://example.com/" || JSON.stringify(opened.map(([w, u, n]) => [u, n, w.opener === null]));
    } finally { back(); }
  });

  await check("an address with nothing at it says so, once; a page and a project that are there say nothing (2026-12-30)", async () => {
    const was = location.pathname + location.search, said = () => $("#toast").textContent, bad = [];
    const open = (path) => { $("#toast").textContent = ""; history.pushState(null, "", path); view = parseHash(); render(); return said(); };
    try {
      if (!/Nothing at \/zz-a-name\/zz-video, so this is Home/.test(open("/zz-a-name/zz-video"))) bad.push("a name: " + said());
      if (open("/zz-a-name/zz-video")) bad.push("said twice");
      if (open("/library/images")) bad.push("a page: " + said());
      const p = S.projects[0];
      if (p && open(`/${p.id}`)) bad.push("a project: " + said());
      if (p && !/this is its project/.test(open(`/${p.id}/r-zz`))) bad.push("a missing video: " + said());
    } finally { history.pushState(null, "", was); view = parseHash(); render(); }
    return !bad.length || bad.join("; ");
  });
}
