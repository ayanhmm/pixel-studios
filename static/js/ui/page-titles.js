// ------------------------------------------------------------ Page headings live in the top bar (2026-12-17)
// Each page used to start with its own heading ("Movements", "All generations"…). The top bar names the page now (renderTopbar,
// js/ui/tooltips.js), and that function hides the page's own heading. This keeps the bar current when a page draws or redraws.
// (2026-12-26, owner: "the page's text comes in form of the old layout for just a millisecond and then disappears") It used to do so 60 ms
// after a page drew itself, so the page's own heading and loose filters were painted for a few frames first, at every redraw. Now a drawing
// that brings a heading or a page's controls is put in order at once, before the screen is painted (a MutationObserver's callback runs before
// that), a few times per frame at most; the look 60 ms later stays for everything else.
(() => {
  const main = document.getElementById("main");
  if (!main) return;
  let pending = null, times = 0;
  const NEEDS = "h1, h2, .f-q, .list-bar, .tp-search, [data-mtabs]";   // what renderTopbar moves out of a page
  const tidy = () => { try { renderTopbar(); } catch (e) { console.error("top bar:", e); } };
  const brings = (list) => list.some((m) => !(m.target.closest?.("dialog")) && [...m.addedNodes].some((n) => n.nodeType === 1 && n.isConnected && (n.matches(NEEDS) || n.querySelector(NEEDS))));
  const watch = new MutationObserver((list) => {
    if (times < 5 && brings(list)) { if (!times++) requestAnimationFrame(() => { times = 0; }); tidy(); watch.takeRecords(); }   // (its own moves aren't news)
    clearTimeout(pending); pending = setTimeout(tidy, 60);
  });
  watch.observe(main, { childList: true, subtree: true });
})();
