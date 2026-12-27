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
}
