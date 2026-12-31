// Page checks: the Usage notes box in the pop-ups of connections (2026-12-27).
import { wait } from "./helpers.js";

export default async function (check) {
  const shut = async () => { for (let i = 0; i < 4 && $("#modal").open; i++) { MODAL.dirty = false; $("#modal .dirty")?.classList.remove("dirty"); $("#modal").close(); await wait(60); } };
  const type = (box, text) => { const a = $(".un-text", box); a.value = text; a.dispatchEvent(new Event("input", { bubbles: true })); };

  await check("usage notes: every built-in site and open API shows its notes in its pop-up, marked built in", async () => {
    const x = S.sites.find((s) => s.id === "kling"), none = S.sites.filter((s) => !s.custom && !s.local && !s.usage_notes).map((s) => s.id);
    try { siteModal(x); await wait(60);
      return none.length ? "no notes: " + none : ($("#modal .un-text").value === x.usage_notes && $("#modal .un-whose").textContent === (x.usage_notes_own ? "yours" : "built in")) || "not shown"; } finally { await shut(); }
  });

  await check("usage notes: typing turns Save on and closing asks first; saved, they are yours; the built-in ones come back", async () => {
    const host = document.createElement("div"), sent = [], was = window.confirm;
    const x = { name: "Test", usage_notes: "a", usage_notes_default: "a", usage_notes_own: false };
    host.innerHTML = usageNotesBox(x); document.body.append(host); window.confirm = () => true;
    try {
      usageNotesWire(host, x, async (t) => { sent.push(t); return { usage_notes: t ?? "a", usage_notes_default: "a", usage_notes_own: t !== null }; });
      if (!$(".un-save", host).disabled) return "Save is on before a change";
      type(host, "mine"); if ($(".un-save", host).disabled || !usageNotesTyping(host)) return "typing isn't noticed";
      $(".un-save", host).click(); await wait(30);
      if ($(".un-whose", host).textContent !== "yours" || usageNotesTyping(host) || $(".un-reset", host).hidden) return "not yours after Save";
      $(".un-reset", host).click(); await wait(30);
      return (sent.join() === "mine," && $(".un-text", host).value === "a" && $(".un-reset", host).hidden) || JSON.stringify(sent);
    } finally { window.confirm = was; host.remove(); }
  });

  await check("usage notes: a voice model's box names the voices with no line yet, and a failed save keeps what was typed", async () => {
    const host = document.createElement("div"), x = { name: "V", voices: ["en_a", "en_b"], usage_notes: "en_a: soft", usage_notes_default: "" };
    host.innerHTML = usageNotesBox(x); document.body.append(host);
    try {
      usageNotesWire(host, x, async () => null);
      if (!/en_b$/.test($(".un-left", host).textContent) || /en_a/.test($(".un-left", host).textContent)) return $(".un-left", host).textContent;
      type(host, "en_a: soft\n- EN_B: deep"); if (!$(".un-left", host).hidden) return "still says one is left";
      $(".un-save", host).click(); await wait(30);
      return ($(".un-text", host).value.includes("deep") && !$(".un-save", host).disabled) || "lost what was typed";
    } finally { host.remove(); }
  });

  await check("locally hosted: the page lists only models in use; ＋ Create has Website, Open API, Quick setup and Your own model, and only the open tab's boxes count (2026-12-30)", async () => {
    if (typeof LM_SETUPS === "undefined") return true;   // (the add-on may not be installed)
    const bad = [], was = LM_SETUPS, real = window.readSetups, q = (s) => $("#modal-body " + s); window.readSetups = async () => {};
    const m = (name, more) => ({ name, title: name, use: "For trying", role: "voice", show_in: "audio", version: "1", licence: "MIT", from: ["example.org"], disk_gb: 1, free_gb: 9, needs_gb: 1, folder: "x", there: false, missing: [], cannot: "", added: false, ...more });
    try {
      LM_SETUPS = { models: [m("t-new"), m("t-used", { added: true }), m("t-other", { role: "render", show_in: "render" })], job: null };
      const page = document.createElement("div"); page.innerHTML = localSection("audio"); if (/t-new|not in use/.test(page.textContent)) bad.push("the page lists what is not in use");
      addConnection("audio"); const rows = (at) => $$(at + " > .lm-q b", $("#modal-body")).map((b) => b.textContent).join(), tab = (k) => q(`[data-cnadd="${k}"]`).click(), seen = () => $$(".cn-pane:not([hidden]):not(:disabled)", $("#modal-body")).map((x) => x.dataset.cn).join();
      if ($$(".cn-tabs .re-tab").map((x) => x.dataset.cnadd).join() !== "website,api,quick,own" || seen() !== "site") bad.push("tabs: " + seen());
      q('[data-cn="site"] [name=name]').value = "Kept"; tab("api"); if (q('[data-cn="site"] [name=name]').value !== "Kept" || q(".api-only").hidden || q("[name=type]").value !== "api") bad.push("Open API");
      tab("quick"); if (seen() !== "quick" || /user-data|nothing is downloaded/i.test(q('[data-cn="quick"]').textContent)) bad.push("Quick setup: " + seen());
      if (rows(".lm-setup > .lm-qs") !== "t-new" || rows(".lm-others > .lm-qs") !== "t-other" || q(".lm-others").open) bad.push(`list: ${rows(".lm-setup > .lm-qs")} / ${rows(".lm-others > .lm-qs")}`);
      q('[data-lm-setup="t-new"]').click(); if (!/example.org/.test(q(".lm-exact")?.textContent) || !q(".lm-setup-go")) bad.push("what it needs isn't shown");
      q(".lm-all").click(); if (!q(".lm-qs")) bad.push("no way back to the list");
      tab("own"); if (seen() !== "own") bad.push("Your own model: " + seen());
      q('[data-cn="own"] [name=name]').value = "TEST"; q("[name=port]").value = "9999"; q("[name=idle_minutes]").value = "-1"; q('[data-cn="own"] button[value=save]').click(); await wait(40);
      if (!$("#modal").open || !q('[data-cn="own"] .cn-more').open) bad.push("a wrong box in the fold isn't shown");
      return !bad.length || bad.join("; ");
    } finally { window.readSetups = real; LM_SETUPS = was; await shut(); }
  });
}
