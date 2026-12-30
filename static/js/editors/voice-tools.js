// ---- What can be done to a voice a scene has (2026-12-30, owner: people must see that the voice studio's tools are for any voice, not only a
// recorded one). The tools are named buttons under the voice, however it was made; each opens the studio at that tool with the voice in it.
// Getting a voice (Generate, Upload, Record) is apart from this. For the scene's own voice and for its voice pieces.
const VOICE_TOOLS = [["rec", "Trim", "Cut its start and end, split it, or add more takes"], ["clean", "Clean", "Take out noise, rumble and silence, and level its loudness"],
  ["voice", "Change the voice", "Pitch, speed, bass, echo, autotune, or ready ones such as Radio and Robot"], ["sfx", "Add sounds", "Sound effects at moments of the voice"], ["finish", "Finish", "Fade it in and out, make it louder, and its equaliser"]];
const VO_AT = {};   // clip id (or clip:piece) → the tool to open the studio at, once (not saved)
// has: there is a voice to work on; open: its studio is shown under the buttons; card: there is a voice card whose effects go on every scene
function voiceToolsRow({ has, open, card }) {
  if (!ADDONS["voice-studio"]) return "";
  return `<div class="vo-tools"><span class="muted vo-tools-h">Edit this voice</span><div class="row vo-tool-row" role="group" aria-label="Edit this voice">
      ${VOICE_TOOLS.map(([k, l, tip]) => `<button type="button" class="ghost small vo-tool" data-tool="${k}" aria-pressed="false" ${has ? `data-tip="${esc(tip)}"` : "disabled"}>${l}</button>`).join("")}
      ${help("These work on any voice: made by a voice model, uploaded or recorded. Each opens the voice studio here with this voice in it. Saving there makes the result this voice; the one before goes to Recently deleted. Making the voice again starts from a fresh one, without your edits.")}
      ${open ? `<button type="button" class="ghost small vo-tools-shut">Close</button>` : ""}</div>
    ${has ? card ? `<button type="button" class="ghost small vo-every" data-tip="Opens Setup → Voice: the Effects of a voice card go on every voice made with it">The same effects on every scene…</button>` : "" : `<div class="muted" style="font-size:var(--size-small)">Make, upload or record a voice first.</div>`}</div>`;
}
// opening the studio on something else drops takes that aren't saved: ask first
const leaveStudio = (key) => !ADDONS["voice-studio"]?.unsaved?.(key) || confirm("Your changes in the voice studio aren't saved yet. Leave them?");
// the buttons of one voice; id = its place in VO_AT, key = what the studio is opened on, set(open) = shows or hides the studio
function wireVoiceTools(box, id, key, set) {
  $$(".vo-tool", box).forEach((b) => b.onclick = () => { if (!leaveStudio(key)) return; VO_AT[id] = b.dataset.tool; set(true); });
  $(".vo-tools-shut", box)?.addEventListener("click", () => set(false));
}
// the studio says which of its parts is shown: its button is the pressed one
const markTool = (box, tool) => $$(".vo-tool", box).forEach((b) => b.setAttribute("aria-pressed", b.dataset.tool === tool));
