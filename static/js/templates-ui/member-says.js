// ------------------------------------------------------------ What each line of Element-wise's Motion and Moves says (2026-12-27)
// (owner: "improve ui of following sections": Element-wise → Motion, Moves) Each part of how somebody moves is a line that folds
// (setSection, block-settings.js); beside its name stands what is set now, so nothing has to be opened to know it.
/** {says, on}: line k of the member who ("c0", "t1") in the draft st; on: something of its own is set. */
function castSays(st, who, k) {
  const i = Number(who.slice(1)), char = who[0] === "c", o = (char ? st.cast?.characters?.[i] : st.cast?.things?.items?.[i]) || {};
  const nameIn = (list, v) => list.find(([x]) => x === v)?.[1] || v, moves = (ids) => ids.map((m) => movementOf(m)?.name || m).join(", "), say = (says, on = true) => ({ says, on }), none = (says) => say(says, false);
  if (k === "when") { const parts = [o.delay != null ? `After ${o.delay} s` : "", o.faces ? `Faces ${o.faces}` : "", o.talks ? "Talks" : ""].filter(Boolean); return parts.length ? say(parts.join(" · ")) : none("By itself"); }
  if (k === "inout") { const e = o.enter?.style, on = (e && e !== "block") || o.exit?.style || o.enter?.when; return say(`${nameIn(ENTER_NAMES, e || "block")} · ${nameIn(EXIT_NAMES, o.exit?.style || "")}`, !!on); }
  if (k === "path") return (o.path?.points || []).length >= 2 ? say({ once: "Once along its path", loop: "Over and over", pingpong: "There and back" }[o.path.mode || "once"] || "Along its path") : none("Stays where it stands");
  if (k === "move") { const b = blockOf(o.block || st.slots.character); return say(b?.name || "?", !!o.block); }
  if (k === "look") return o.move ? say(o.move[0].toUpperCase() + o.move.slice(1)) : say("As its block", Object.keys(o.settings || {}).length > 0);
  if (k === "mvs") { const all = [moves(o.moves || []), o.pose ? `Pose: ${poseOf(o.pose)?.name || o.pose}` : ""].filter(Boolean); return all.length ? say(all.join(" · ")) : none("None"); }
  if (k === "during") { const ids = ["enter", "exit", "path"].flatMap((p) => o[p]?.moves || []); return ids.length ? say(moves(ids)) : none("None"); }
  if (k === "acts") return (o.actions || []).length ? say(moves(o.actions.map((a) => a.move))) : none("None");
  if (k === "parts") return (o.part_times || []).length ? say(o.part_times.map((x) => `${x.part} ${x.show ? "appears" : "goes"}`).join(", ")) : none("None");
  return none("");
}
/** The lines said again after a change that doesn't draw the panel anew. */
const castSaysNow = (box, st, who) => $$(".set-sec[data-sec]", box).forEach((d) => { const { says, on } = castSays(st, who, d.dataset.sec); $(".set-say", d).textContent = says; d.classList.toggle("in-use", on); });
