// ------------------------------------------------------------ Page headings live in the top bar (2026-12-17)
// Each page used to start with its own heading ("Movements", "All generations"…). The top bar names the page now (renderTopbar,
// js/ui/tooltips.js), and that function hides the page's own heading. This keeps the bar current when a page draws or redraws.
(() => {
  const main = document.getElementById("main");
  if (!main) return;
  let pending = null;
  new MutationObserver(() => { clearTimeout(pending); pending = setTimeout(() => { try { renderTopbar(); } catch (e) { console.error("top bar:", e); } }, 60); }).observe(main, { childList: true, subtree: true });
})();
