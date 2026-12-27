// ---- Usage notes (2026-12-27, owner): what a connection is good for and how to use it, in your own words; for a voice
// model, a line for each voice. The same box in every connection's pop-up: a site or open API, a model on this Mac, an AI
// provider. The app comes with notes for its own connections; yours take their place and can be given back. Auto-pilot
// and assistants over MCP read them when they choose (connection_notes, studio_resources).
// x: { name, usage_notes, usage_notes_default, usage_notes_own, voices? }. The box is wired by usageNotesWire.
const USAGE_NOTES_HELP = "What this is good for, what to watch out for, and how you like to use it. Auto-pilot and assistants connected over MCP read these notes when they choose which connection, or which voice, to use. For a voice model, write one line for each voice: its name, a colon, then what it sounds like and what to use it for.";
function usageNotesBox(x) {
  if (x.usage_notes === undefined) return `<div class="muted">Restart the studio to get usage notes here.</div>`;   // a page newer than the running studio
  const own = !!x.usage_notes_own, builtIn = x.usage_notes_default || "", text = x.usage_notes || "";
  const left = usageNotesVoicesLeft(x, text);
  return `<div class="un-box" data-nodirty>
    <div class="row" style="gap:6px"><b>Usage notes</b>${help(USAGE_NOTES_HELP)}<span class="grow"></span><span class="badge un-whose" ${text ? "" : "hidden"}>${own ? "yours" : "built in"}</span></div>
    <textarea class="un-text" rows="${Math.min(14, Math.max(4, text.split("\n").length + 1 + Math.floor(text.length / 130)))}" maxlength="6000" aria-label="Usage notes for ${esc(x.name)}"
      placeholder="${(x.voices || []).length ? "One line for each voice, e.g. " + esc(x.voices[0]) + ": warm, calm, good for stories" : "What it's good for, and what to watch out for"}">${esc(text)}</textarea>
    <div class="un-left muted" ${left.length ? "" : "hidden"}>No line yet for: ${esc(left.join(", "))}</div>
    <div class="row un-buttons"><button type="button" class="small un-save" disabled>Save notes</button>
      <button type="button" class="ghost small un-reset" ${own && builtIn ? "" : "hidden"} data-tip="Put back the notes that come with the app, in place of yours">Use the built-in notes</button></div></div>`;
}
// A voice model's voices with no line of their own ("name: …") in the notes.
function usageNotesVoicesLeft(x, text) {
  const said = new Set(text.split("\n").map((l) => l.replace(/^[\s•*-]+/, "").split(":")[0].trim().toLowerCase()));
  return (x.voices || []).filter((v) => !said.has(String(v).toLowerCase()));
}
// save(text | null) asks the studio and answers { usage_notes, usage_notes_default, usage_notes_own }; null = the built-in ones back.
function usageNotesWire(root, x, save) {
  const box = $(".un-box", root), area = box && $(".un-text", box);
  if (!box) return;
  area.addEventListener("input", () => {
    const changed = area.value.trim() !== (x.usage_notes || "").trim(), left = usageNotesVoicesLeft(x, area.value);
    box.classList.toggle("dirty", changed);   // closing the pop-up asks first
    $(".un-save", box).disabled = !changed;
    $(".un-left", box).hidden = !left.length;
    $(".un-left", box).textContent = `No line yet for: ${left.join(", ")}`;
  });
  const keep = async (text, said) => {
    $$("button", box).forEach((b) => { b.disabled = true; });
    const d = await Promise.resolve(save(text)).catch(() => null);
    if (!d) { $$("button", box).forEach((b) => { b.disabled = false; }); return; }   // the error was said; what was typed stays
    for (const k of ["usage_notes", "usage_notes_default", "usage_notes_own"]) x[k] = d[k];
    toast(said);
    const holder = box.parentNode;
    box.outerHTML = usageNotesBox(x);
    usageNotesWire(holder, x, save);
  };
  $(".un-save", box).onclick = () => keep(area.value, `Notes saved for ${x.name}`);
  $(".un-reset", box).onclick = () => { if (confirm(`Put back the built-in notes for “${x.name}”? Yours are replaced.`)) keep(null, `Built-in notes are back for ${x.name}`); };
}
// Something typed and not saved yet: a pop-up that draws itself again waits.
const usageNotesTyping = (root) => !!(root && $(".un-box.dirty", root));
