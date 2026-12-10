// ------------------------------------------------------------ Folding cards
// Every card on a page whose header is an h3 becomes a dropdown: click its header to fold it.
// Page-heading cards (h2) stay open, except a project's own card. Open/closed lasts only while you're on the page.
const FOLDS_START_CLOSED = true;   // every dropdown starts closed; what you open stays open only while you're on the page
function foldKind() {
  if (view.reelId && S.reels.some((r) => r.id === view.reelId)) return "reel";
  if (projectOf(view.page)) return "project";
  return view.page;
}
function foldCards() {
  const kind = foldKind();
  const store = FOLD_STATE;
  $$("#main .clip").forEach((clip) => {   // a video's clips: the heading row stays, the rest folds
    if (clip.classList.contains("fold")) return;
    const head = $(".clip-head", clip), h3 = head && $("h3", head);
    if (!h3) return;
    const key = kind + ":clip:" + clip.dataset.clip;
    const closed = key in store ? store[key] : FOLDS_START_CLOSED;
    clip.classList.add("fold");
    clip.classList.toggle("folded", closed);
    head.classList.add("fold-head");
    head.tabIndex = 0;
    head.setAttribute("role", "button");
    head.setAttribute("aria-expanded", String(!closed));
    h3.insertAdjacentHTML("afterbegin", `<span class="chev" aria-hidden="true">▸</span>`);
    const flip = () => {
      const now = !clip.classList.toggle("folded");
      head.setAttribute("aria-expanded", String(now));
      FOLD_STATE[key] = !now;
    };
    head.addEventListener("click", (e) => { if (!e.target.closest("button, a, input, select, textarea, label")) flip(); });
    head.addEventListener("keydown", (e) => { if (e.target === head && (e.key === "Enter" || e.key === " ")) { e.preventDefault(); flip(); } });
  });
  $$("#main .card").forEach((card) => {
    if (card.closest(".home-grid") || card.classList.contains("fold") || card.classList.contains("nofold")) return;
    const head = card.firstElementChild;
    // a project's own card folds too (its name and buttons stay in view); other page-heading cards don't
    const h3 = head?.matches("h3") ? head : head?.matches(".row") ? $("h3", head) || (kind === "project" ? $("h2", head) : null) : null;
    if (!h3 || card.children.length < 2) return;
    const key = card.dataset.idea ? "idea:" + card.dataset.idea : kind + ":" + h3.textContent.replace(/\s+/g, " ").trim().slice(0, 60);
    const closed = key in store ? store[key] : FOLDS_START_CLOSED;
    card.classList.add("fold");
    card.classList.toggle("folded", closed);
    head.classList.add("fold-head");
    head.tabIndex = 0;
    head.setAttribute("role", "button");
    head.setAttribute("aria-expanded", String(!closed));
    h3.insertAdjacentHTML("afterbegin", `<span class="chev" aria-hidden="true">▸</span>`);
    const flip = () => {
      const now = !card.classList.toggle("folded");
      head.setAttribute("aria-expanded", String(now));
      FOLD_STATE[key] = !now;
    };
    const tryFlip = async () => {
      const saveBtn = $("[data-save]:not(:disabled)", card);
      if (!card.classList.contains("folded") && (card.classList.contains("dirty") || $(".dirty", card) || saveBtn)) {
        const a = await askSave(!!saveBtn, "This section");
        if (a === "cancel") return;
        if (a === "save") saveBtn.click();
        flip();
        if (a === "discard") render();   // back to what's saved
        return;
      }
      flip();
    };
    head.addEventListener("click", (e) => {
      if (e.target.closest("button, a, input, select, textarea, label, [contenteditable], #proj-avatar")) return;
      tryFlip();
    });
    head.addEventListener("keydown", (e) => {
      if (e.target !== head || (e.key !== "Enter" && e.key !== " ")) return;
      e.preventDefault();
      tryFlip();
    });
  });
}

