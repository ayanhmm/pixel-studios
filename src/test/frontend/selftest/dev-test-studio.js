// Page checks: the Dev test studio (2026-12-27): its row in Site Settings, its folders and cases, and that nothing else leads to it.
import { stand, wait } from "./helpers.js";

const CASE = (id, name, folders, more = {}) => ({ id, name, description: "Why " + name, folders, start: "Home", steps: ["Open it", "Press it"], expect: "It opens", clean_up: "", covers: [], from: "studio", last: null, lately: false, ...more });
const run = (result, reason = "") => ({ last: { id: "run-0000000000000000", at: "2026-12-27T10:00:00+05:30", result, reason, by: "Test" }, lately: true });
const DATA = () => ({ folders: ["Workshop", "Workshop/Desk", "Pushing"], deleted: [], cases: [CASE("t-one", "First", ["Workshop/Desk", "Pushing"], run("pass")),
  CASE("t-two", "Second", ["Workshop/Desk"], run("fail", "It was blank")), CASE("t-three", "Third", [], { from: "yours" })] });

export default async function (check) {
  await check("lists: a page with a Filters button left alone writes nothing", async () => {   // (found by the first trial run of the test cases)
    const path = location.pathname + location.search, bad = [];
    try {
      for (const h of ["/library/images", "/hashtags", "/instructions"]) {
        history.pushState(null, "", h); view = parseHash(); render(); await wait(700);
        let n = 0; const o = new MutationObserver(() => n++);
        o.observe($("#main"), { childList: true, subtree: true }); await wait(500); o.disconnect();
        if (n > 2) bad.push(`${h}: ${n} times in half a second`);
      }
    } finally { history.replaceState(null, "", path); view = parseHash(); render(); }
    return !bad.length || bad.join(", ");
  });
  if (typeof DTS === "undefined") return;   // (the add-on isn't here)
  const was = { ...DTS, open: new Set(DTS.open) }, path = location.pathname + location.search;
  const show = async (to, answer = {}) => {
    const back = stand(["sendToStudio"], [async (m, p) => p.endsWith("/cases") ? DATA() : answer]);
    Object.assign(DTS, { data: DATA(), one: null, q: "", show: "all", open: new Set() });
    history.pushState(null, "", to); view = parseHash(); render(); await wait(120);
    return back;
  };
  const text = (q) => $(q)?.textContent.replace(/\s+/g, " ").trim() || "";
  try {
    await check("dev test studio: folders start closed, their names only; how the cases stand is on hover", async () => {
      const back = await show("/addon/dev-test-studio");
      try {
        const boxes = $$("#dts-list .dts-box"), sums = boxes.map((b) => `${$("summary", b).textContent.trim()}: ${$("summary", b).dataset.tip || b.querySelector("summary").getAttribute("data-tip")}`).join("|");
        if (boxes.length !== 2 || boxes.some((b) => b.open)) return `${boxes.length} folders, ${boxes.filter((b) => b.open).length} open`;
        if (!/Workshop: 1 failed, 1 passed/.test(sums)) return sums;
        $('[data-dts-fold="Workshop"]').click();
        const shown = $$("#main .sf-side [data-dts-folder]").map((x) => x.dataset.dtsFolder).join();
        return shown === ",Pushing,Workshop,Workshop/Desk" || "the column: " + shown;
      } finally { back(); }
    });
    await check("dev test studio: a folder has its own address, and its cases keep it", async () => {
      const back = await show("/addon/dev-test-studio?folder=Workshop%2FDesk");
      try {
        const rows = $$("#dts-list .dts-row").map((r) => r.getAttribute("href")).join();
        return rows === "/addon/dev-test-studio/t-one?folder=Workshop%2FDesk,/addon/dev-test-studio/t-two?folder=Workshop%2FDesk" || rows;
      } finally { back(); }
    });
    await check("dev test studio: a case shows its steps, what to see and its runs, closed", async () => {
      const back = await show("/addon/dev-test-studio/t-two?folder=Workshop%2FDesk", { ...DATA().cases[1], results: [{ ...run("fail", "It was blank").last }] });
      try { return $$(".dts-steps li").length === 2 && text(".dts-stop[data-kind=expect]").includes("It opens") && $(".dts-runs")?.open === false && !$('[data-kb="del"]') && text(".dts-one h3") === "Second" && text(".dts-run").includes("It was blank") || text("#main").slice(0, 300); } finally { back(); }
    });
    await check("dev test studio: the top bar says Dev test studio on a case too, and its name is on the page", async () => {
      const back = await show("/addon/dev-test-studio/t-two", { ...DATA().cases[1], results: [] });
      try { renderTopbar(); const bar = text("#topbar"); return bar.includes("Dev test studio") && !bar.includes("Second") && !!$(".dts-one h3")?.offsetParent || bar; } finally { back(); }
    });
    await check("dev test studio: one Create, and a problem you saw is a slider in it", async () => {
      const back = await show("/addon/dev-test-studio");
      try {
        dtsForm({ folders: ["Workshop"] }); const saw = $("#dts-saw"), folders = () => $('#modal-body [name="folders"]').value;
        if ($("#dts-report") || !$("#dts-saw-more").hidden) return "the old button, or the question is open at first";
        saw.click(); const on = [!$("#dts-saw-more").hidden, $('#modal-body [name="wrong"]').required, folders()].join();
        saw.click(); return on === "true,true,Workshop\nBugs you reported" && folders() === "Workshop" && $("#dts-saw-more").hidden || on + " / " + folders();
      } finally { MODAL.dirty = false; $('#modal-body [value="cancel"]')?.click(); back(); }
    });
    await check("dev test studio: it is in Site Settings and in no menu", () => {
      const row = SITE_SETTINGS.find((x) => x.id === "dev-test-studio"), links = $$("#sidebar a:not(#top-back)").filter((a) => (a.getAttribute("href") || "").includes("dev-test-studio")).length;
      const found = cmdkItems().filter((x) => /dev.test.studio/i.test(`${x.label} ${x.href || ""}`)).length, tool = workshopTools().filter((t) => t.id === "dev-test-studio").length;
      return row?.group === "devtools" && !links && !found && !tool || `row ${!!row}, menu ${links}, palette ${found}, Workshop ${tool}`;
    });
    await check("dev test studio: the words for an agent name the case, a private copy and the result", () => {
      const t = dtsPrompt("Workshop/Desk", DATA().cases[0]);
      return ["t-one", "open_test_case", "private copy", "save_test_result"].every((w) => t.includes(w)) || t;
    });
  } finally { Object.assign(DTS, was); history.replaceState(null, "", path); view = parseHash(); render(); }
}
