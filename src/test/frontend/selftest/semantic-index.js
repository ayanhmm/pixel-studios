// Page checks (2026-12-29): Site Settings → Semantic index. "How the index is kept" starts closed, with the two mosts
// (64/256/1024 files; 10/25/50/100 changes), the switch "Check everything by itself when needed" (a role=switch box) and
// "Check everything now" with the line that tells it from Rebuild; how many changes wait, and the calm note when a full
// check is due and the switch is off.
export default async function (check) {
  const entry = typeof SITE_SETTINGS !== "undefined" && SITE_SETTINGS.find((x) => x.id === "semantic-index");
  if (!entry) return;   // the add-on isn't in this studio
  await entry.panel.load();
  const draw = (patch) => {
    const st = ADDONS["semantic-search"].status();
    Object.assign(st, patch);
    const box = document.createElement("div"); box.innerHTML = entry.panel.render();
    return box;
  };
  await check("Semantic index: How the index is kept starts closed, with both mosts, the switch and Check everything now", () => {
    const box = draw({ max_files: 1024, todo_max: 25, auto_check: true, ready: true, checking: false });
    const more = box.querySelector("details.si-more"), sw = box.querySelector("#si-auto");
    const opts = (id) => [...box.querySelectorAll(`#${id} option`)].map((o) => o.value).join(",");
    return (more && !more.open && more.querySelector("summary").textContent === "How the index is kept"
      && opts("si-maxfiles") === "64,256,1024" && opts("si-todomax") === "10,25,50,100"
      && box.querySelector("#si-maxfiles").value === "1024" && box.querySelector("#si-todomax").value === "25"
      && sw?.type === "checkbox" && sw.getAttribute("role") === "switch" && sw.checked
      && box.querySelector("#si-check").textContent === "Check everything now" && !box.querySelector("#si-check").disabled
      && /Rebuild forgets everything/.test(more.textContent)
      && !box.querySelector("[hidden]")) || box.innerHTML.slice(0, 600);
  });
  await check("Semantic index: changes that wait are counted, and a due check with the switch off says searches still work", () => {
    const box = draw({ provider: "stand-in", ready: true, syncing: false, waiting: 3, auto_check: false, check_needed: "A backup was brought back." });
    const t = box.textContent;
    return (/3 changes wait for the next search/.test(t) && /A backup was brought back\. Searches still work/.test(t) && !box.querySelector("#si-auto").checked) || t.slice(0, 500);
  });
}
