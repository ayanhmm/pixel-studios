// ---- What can be done to a voice a scene has (2026-12-30, owner: people must see that the voice studio's tools are for any voice, not only a
// recorded one). One button under the voice, however it was made, opens the voice studio with that voice in it (2026-12-31, owner: one button
// "rather than having one button for all options"; the studio's own tabs are its tools). The "?" beside it says what is in there, and links to
// where the same effects are set for every scene. For the scene's own voice and for its voice pieces.
HELP_GO["voice-effects"] = () => { RE.btab = "style"; KEEP_OPEN.add("su-voice"); render(); $("#su-voice")?.scrollIntoView({ block: "start" }); };
// has: there is a voice to work on; open: its studio is shown under the button
function voiceToolsRow({ has, open }) {
  if (!ADDONS["voice-studio"]) return "";
  return `<div class="vo-tools"><div class="row vo-tool-row">
      <button type="button" class="${open ? "ghost " : ""}small vo-edit" aria-expanded="${!!open}" ${has ? "" : "disabled"}>${open ? "Close the voice studio" : "Edit this voice"}</button>
      ${help("Opens the voice studio here with this voice in it: trim or split it, clean it, change how it sounds, add sound effects, fade and level it. It works on any voice: made by a voice model, uploaded or recorded. Saving makes the result this voice; the one before goes to Recently deleted. Making the voice again starts from a fresh one, without your edits.\n\nWant the same effects on every scene? Set them once, on the voice card this video speaks with. ", { label: "About editing this voice", link: ["go:voice-effects", "Setup → Voice"] })}</div>
    ${has ? "" : `<div class="muted" style="font-size:var(--size-small)">Make, upload or record a voice first.</div>`}</div>`;
}
// opening the studio on something else drops takes that aren't saved: ask first
const leaveStudio = (key) => !ADDONS["voice-studio"]?.unsaved?.(key) || confirm("Your changes in the voice studio aren't saved yet. Leave them?");
// the button of one voice; key = what the studio is opened on, set(open) = shows or hides the studio
function wireVoiceTools(box, key, set) {
  $(".vo-edit", box)?.addEventListener("click", (e) => { const open = e.currentTarget.getAttribute("aria-expanded") === "true"; if (open || leaveStudio(key)) set(!open); });
}
