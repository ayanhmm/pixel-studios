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

  await check("locally hosted: the page lists only models in use; ＋ Create has Website, Open API and Agents (Quick setup and Your own model in it), and only the open part's boxes count (2026-12-30, 2027-01-01)", async () => {
    if (typeof LM_SETUPS === "undefined") return true;   // (the add-on may not be installed)
    const bad = [], was = LM_SETUPS, real = window.readSetups, q = (s) => $("#modal-body " + s); window.readSetups = async () => {};
    const m = (name, more) => ({ name, title: name, use: "For trying", role: "voice", show_in: "audio", version: "1", licence: "MIT", from: ["example.org"], disk_gb: 1, free_gb: 9, needs_gb: 1, folder: "x", there: false, missing: [], cannot: "", added: false, ...more });
    try {
      LM_SETUPS = { models: [m("t-new"), m("t-used", { added: true }), m("t-other", { role: "render", show_in: "render" })], job: null };
      const page = document.createElement("div"); page.innerHTML = localSection("audio"); if (/t-new|not in use/.test(page.textContent)) bad.push("the page lists what is not in use");
      addConnection("audio"); const rows = (at) => $$(at + " > .lm-q b", $("#modal-body")).map((b) => b.textContent).join(), tab = (k) => q(`[data-cnadd="${k}"]`).click(), seen = () => $$(".cn-pane:not([hidden]):not(:disabled)", $("#modal-body")).map((x) => x.dataset.cn).join();
      if ($$(".cn-tabs .re-tab").map((x) => x.dataset.cnadd).join() !== "website,api,local" || seen() !== "site") bad.push("tabs: " + seen());
      q('[data-cn="site"] [name=name]').value = "Kept"; tab("api"); if (q('[data-cn="site"] [name=name]').value !== "Kept" || q(".api-only").hidden || q("[name=type]").value !== "api") bad.push("Open API");
      tab("local"); if (seen() !== "local" || !q(".lm-own").hidden || !q(".lm-own").disabled || /user-data|nothing is downloaded/i.test(q(".lm-setup").textContent)) bad.push("Agents: " + seen());
      if (rows(".lm-setup > .lm-qs:not(.om-qs)") !== "t-new" || rows(".lm-others > .lm-qs") !== "t-other" || q(".lm-others").open) bad.push(`list: ${rows(".lm-setup > .lm-qs:not(.om-qs)")} / ${rows(".lm-others > .lm-qs")}`);
      q('[data-lm-setup="t-new"]').click(); if (!/example.org/.test(q(".lm-exact")?.textContent) || !q(".lm-setup-go")) bad.push("what it needs isn't shown");
      q(".lm-all").click(); if (!q(".lm-qs")) bad.push("no way back to the list");
      q(".lm-own-go").click(); if (q(".lm-own").hidden || q(".lm-own").disabled || !q(".lm-setup").hidden) bad.push("Your own model doesn't open");
      q(".lm-own [name=name]").value = "TEST"; q(".lm-own-back").click(); if (q(".lm-setup").hidden || !q(".lm-own").hidden) bad.push("no way back from your own"); q(".lm-own-go").click(); if (q(".lm-own [name=name]").value !== "TEST") bad.push("what was typed is gone"); q("[name=port]").value = "9999"; q("[name=idle_minutes]").value = "-1"; q(".lm-own button[value=save]").click(); await wait(40);
      if (!$("#modal").open || !q(".lm-own .cn-more").open) bad.push("a wrong box in the fold isn't shown");
      const keep = CONN_MEDIUM, on = (medium) => { CONN_MEDIUM = medium; return setupsLeft("scoring").map((x) => x.name).join(); };   // a scorer is offered where it works (DNSMOS was on pictures, not on sounds)
      LM_SETUPS = { models: [m("t-voices", { role: "score", show_in: "scoring", media: ["audio"] }), m("t-clip", { role: "score", show_in: "scoring", media: ["image", "video"] }), m("t-plain", { role: "score", show_in: "scoring" })], job: null };
      const where = ["image", "video", "audio"].map(on).join("|"); CONN_MEDIUM = keep;
      if (where !== "t-clip,t-plain|t-clip|t-voices") bad.push("scorers on the wrong page: " + where);
      return !bad.length || bad.join("; ");
    } finally { window.readSetups = real; LM_SETUPS = was; await shut(); }
  });

  await check("online models: a heading between Quick setup and Your own model; Connect asks for a key, never shows one, and a refusal stays in the pop-up (2027-01-01)", async () => {
    if (!ADDONS["online-models"]) return true;
    const bad = [], q = (sel) => $("#modal-body " + sel), real = window.fetch, sent = [];
    try {
      addConnection("audio"); q('[data-cnadd="local"]').click();
      const heads = $$(".cn-pane:not([hidden]) .lm-part", $("#modal-body")).map((h) => h.firstChild.textContent.trim()).join(); if (!/Online models,Your own model$/.test(heads)) bad.push("headings: " + heads);
      if (q(".om-qs b")?.textContent !== "Google Gemini voices") bad.push("not listed");
      q('[data-om="gemini-voices"]').click();
      if (q("#om-key")?.type !== "password" || q("#om-voice").options.length !== 30 || !q(".om-out").hidden || !/sent to Google/.test(q(".om-know").textContent)) bad.push("the form");
      window.fetch = async (url, o) => { if (!String(url).includes("online-models/try")) return real(url, o); sent.push(JSON.parse(o.body)); return new Response(JSON.stringify({ error: "No <b>good</b>" }), { status: 502 }); };
      q("#om-key").value = "TEST"; q("#om-text").value = "Hi"; q("#om-style").value = "sad"; q(".om-go").click(); await wait(40);
      if (sent[0]?.key !== "TEST" || sent[0].style !== "sad" || sent[0].from !== "gemini-voices" || q(".om-say").textContent !== "No <b>good</b>" || q(".om-go").disabled) bad.push("trying: " + JSON.stringify(sent));
      q(".om-back").click(); if (!q(".om-qs") || q("#om-key")) bad.push("no way back");
      const x = { ...omOffered().find((d) => d.id === "gemini-voices"), id: "online-t", from: "gemini-voices", online: true, has_key: true, usage_notes: "", usage_notes_default: "" }, was = S.local_models;
      try { S.local_models = [...(was || []), x]; if (localList("audio").some((m) => m.online)) bad.push("listed with this computer's"); if (!connOnlineSection("audio").includes("online-t") || connOnlineSection("images").includes("online-t")) bad.push("its card"); } finally { S.local_models = was; }
      return !bad.length || bad.join("; ");
    } finally { window.fetch = real; OM_LINE = { text: "", style: "", voice: "" }; await shut(); }
  });
}
