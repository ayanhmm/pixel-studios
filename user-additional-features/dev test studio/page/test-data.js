// Dev test studio (2026-12-27, owner): test cases for the studio itself, as plain steps an AI agent or a person can follow. This file: what
// the page knows (DTS), how a folder or case stands, its addresses, and the words handed to an agent. Its server: /api/dev-test-studio.
const DTS = { data: null, err: "", open: new Set(), q: "", show: "all", one: null, shots: {} };   // open: what is unfolded; shots: screenshots already fetched (the page is drawn again whenever something in the studio changes)
const DTS_ID = "dev-test-studio";
const DTS_WORDS = { pass: "Passed", fail: "Failed", blocked: "Blocked", stale: "Not run lately" };

/** One request to the add-on's own routes: nothing else in the studio changes, so the page isn't drawn again by itself. */
const dtsAsk = (method, path, body) => sendToStudio(method, `${DTS_ID}/${path}`, body);
async function dtsLoad() {
  try { DTS.data = await dtsAsk("GET", "cases"); DTS.err = ""; } catch (e) { DTS.err = e.message || "The test cases couldn't be read."; }
}

/** How a case stands: fail until it is run again; pass or blocked for 30 days, or until the case changes; else stale. */
const dtsState = (c) => c.last?.result === "fail" ? "fail" : c.lately ? c.last.result : "stale";
const dtsUnder = (folder, path) => folder === path || folder.startsWith(path + "/");
const dtsIn = (path) => (DTS.data?.cases || []).filter((c) => !path || c.folders.some((f) => dtsUnder(f, path)));
const dtsLeaf = (path) => path.split("/").at(-1);
/** The folders directly inside this one ("" = the top), by name. */
const dtsKids = (path) => (DTS.data?.folders || []).filter((f) => (path ? f.startsWith(path + "/") : true) && f.split("/").length === (path ? path.split("/").length : 0) + 1).sort((a, b) => a.localeCompare(b));
const dtsCounts = (cases) => { const n = { pass: 0, fail: 0, blocked: 0, stale: 0 }; cases.forEach((c) => n[dtsState(c)]++); return n; };
/** "12 passed, 1 failed, 3 not run lately": only what there is. */
function dtsCountText(cases) {
  if (!cases.length) return "no test cases yet";
  const n = dtsCounts(cases);
  return ["fail", "blocked", "pass", "stale"].filter((k) => n[k]).map((k) => `${n[k]} ${DTS_WORDS[k].toLowerCase()}`).join(", ");
}

// ---- addresses: /addon/dev-test-studio, …?folder=Workshop/Drawing desk, …/<case id> (with the folder it was opened from)
const dtsFolderNow = () => new URLSearchParams(location.search).get("folder") || "";
const dtsCaseNow = () => decodeURIComponent(location.pathname.split("/")[3] || "");
const dtsAddr = (folder = "", id = "") => `/addon/${DTS_ID}${id ? "/" + encodeURIComponent(id) : ""}${folder ? "?folder=" + encodeURIComponent(folder) : ""}`;
function dtsGo(folder = "", id = "") {
  const to = dtsAddr(folder, id);
  if (location.pathname + location.search !== to) history.pushState(null, "", to);
  view = parseHash(); window.scrollTo(0, 0); render();
}

/** What to paste to an agent (Claude Code with the studio's MCP server) so it runs one case, or a folder of them. */
function dtsPrompt(folder, c = null) {
  const what = c ? `the test case “${c.name}” (${c.id})` : folder ? `every test case in the folder “${folder}”` : "every test case";
  return `Run ${what} from Pixel Studios' Dev test studio.
Use the studio's MCP tools: ${c ? `open_test_case with id ${c.id}` : `list_test_cases${folder ? ` with folder “${folder}”` : ""}, then open_test_case for each`}.
Work on a private copy of the studio with its own data, never on the live one, and use no paid model. Follow the steps as they are written.
After each case call save_test_result: pass only when you saw what “What you should see” says; fail with one line on what you saw instead; blocked when a step couldn't be done, with what stopped it. Do its clean up. Don't fix anything while testing.
At the end tell me how many passed, failed and were blocked, with each failure in one line.`;
}
