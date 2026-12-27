// Site Settings → Developer tools → Dev test studio (2026-12-27, owner: "the only way to access the test studio page is via site settings"):
// one line about it, how the cases stand, and Open. It isn't in the left menu, the Workshop or the command palette.
const DTS_ROW = { sum: null };
function dtsSumText(s) {
  if (!s) return "";
  if (!s.cases) return "No test cases yet";
  const bits = [s.fail && `${s.fail} failing`, s.blocked && `${s.blocked} blocked`, s.stale && `${s.stale} not run lately`].filter(Boolean);
  return `${s.cases} case${s.cases === 1 ? "" : "s"}, ${bits.join(", ") || "all passed"}`;
}
SITE_SETTINGS.push({ id: DTS_ID, group: "devtools", sub: "Dev test studio", say: "Checks for the studio itself.", panel: {
  load: async () => { DTS_ROW.sum = await dtsAsk("GET", "summary").catch(() => null); },
  render: () => `<div class="ss-row"><div><b>Dev test studio</b><div class="muted dts-ss">Test cases an AI agent, or you, can follow to check that every part of the studio still works.</div>
    <div class="muted dts-ss" data-dts-sum>${esc(dtsSumText(DTS_ROW.sum))}</div></div><button type="button" class="ghost" data-dts-open>Open</button></div>`,
  // whatever Site Settings was opened over closes too: the test studio is a page
  wire: (box) => { $("[data-dts-open]", box).onclick = async () => { await closeModal(); if ($("#modal").open) await closeModal(); if (!$("#modal").open) dtsGo(); }; },
} });
