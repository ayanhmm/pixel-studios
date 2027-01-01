// Page checks (2026-12-31): every Connections tab is drawn by the one shared page (connections/connection-page.js): one ＋ Create
// at the top, no ＋ of its own beside a section, and cards in the shared grid. Providers' ＋ Create opens a provider's pop-up,
// Semantic index's the models on this computer, with no tabs as there is only the one way; both tabs are the studio's own, in this order.
import { wait } from "./helpers.js";

export default async function (check) {
  const settle = async (ok) => { for (let i = 0; i < 40 && !ok(); i++) await wait(50); };
  await check("Every Connections tab has the same page: one Create at the top and no other ＋ button", async () => {
    const wrong = [];
    for (const pg of Object.keys(CONN_PAGE)) {
      go(pg); await settle(() => view.page === pg && document.querySelector("#main .cr-btn"));
      const made = [...document.querySelectorAll("#main button")].filter((b) => b.classList.contains("cr-btn") || b.textContent.trim() === "＋");
      if (made.length !== 1 || made[0].id !== "add-site" || !document.querySelector("#main .conn-title")) wrong.push(`${pg}: ${made.map((b) => b.id || b.textContent.trim()).join(", ") || "none"}`);
    }
    go("home"); await wait(100);
    return !wrong.length || wrong.join("; ");
  });
  await check("AI agents has Providers, then Semantic index, and each Create opens its own pop-up", async () => {
    const tabs = CONN_GROUPS.find(([g]) => g === "agents")[3].map(([pg]) => pg).join(",");
    go("semantic-index"); await settle(() => document.querySelector("#main .cr-btn"));
    document.querySelector("#add-site").click(); await wait(100);
    const ways = document.querySelectorAll("#modal-body [data-cnadd]").length === 0 && !!document.querySelector('#modal-body [data-cn="local"]:not([hidden]):not(:disabled)');
    MODAL.dirty = false; document.querySelector("#modal").close();
    let provider = true;
    if (agentsOn()) {
      go("ai-agents"); await settle(() => document.querySelector(".ap-preset"));
      document.querySelector("#add-site").click(); await wait(100);
      const which = document.querySelector("#pv-which"), last = which?.options[1];
      if (last) { which.value = last.value; which.dispatchEvent(new Event("change", { bubbles: true })); await wait(50); }
      provider = !!last && document.querySelector('#modal-body [name="name"]').value === last.textContent && document.querySelector("#pv-which").value === last.value;
      MODAL.dirty = false; document.querySelector("#modal").close();
    }
    go("home"); await wait(100);
    const known = PAGES.filter((p) => p === "ai-agents").length === 1;   // its own address opens it, before the add-on has loaded
    return known && tabs === "ai-agents,semantic-index" && ways && provider || JSON.stringify({ known, tabs, ways, provider });
  });
  await check("A model shows its logo, and the line icon of what it does when it has none", async () => {
    const box = document.createElement("div");
    box.innerHTML = modelPic({ name: "A", icon: "/addons/x/logos/a.png" }, "mic") + modelPic({ name: "B", icon: "" }, "mic", 36);
    return !!box.querySelector("img.site-icon[src='/addons/x/logos/a.png']") && !!box.querySelector(".lm-q-ic svg") && box.children.length === 2 || box.innerHTML;
  });
}
