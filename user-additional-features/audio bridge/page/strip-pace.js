// ---- Audio bridge: how often the scenes change. Each choice asks the server for the lengths it would
// give (nothing is saved), shows them in the picture, and says in words what would change; Apply saves them as one step.
const ABS_PACES = [["near", "Close to now", 3, "Each scene moves to its nearest beat"], ["strong", "Strong beats", 4, "Only the first beat of each bar"], [1, "Fastest", 1], [2, "Fast", 2], [4, "Steady", 4], [8, "Slow", 8]];
// A little picture of a pace: nine beats, with a tall line where a scene would change.
const absPaceArt = (n, k) => `<svg viewBox="0 0 96 22" aria-hidden="true">${Array.from({ length: 9 }, (_, i) => { const cut = k === "near" ? [0, 3, 5, 8].includes(i) : i % n === 0; return `<line x1="${6 + i * 10.5}" x2="${6 + i * 10.5}" y1="${cut ? 3 : 13}" y2="20" stroke="${cut ? "var(--accent)" : "var(--muted)"}" stroke-width="${cut ? 3 : 1.5}" stroke-linecap="round"/>`; }).join("")}</svg>`;
function absPaces(P) {
  const b = P.beats, gap = b.length > 1 ? (b.at(-1) - b[0]) / (b.length - 1) : 0;
  return ABS_PACES.map(([k, name, n, what]) => `<button type="button" class="abs-pace ${String(P.D.pace) === String(k) ? "on" : ""}" aria-pressed="${String(P.D.pace) === String(k)}" data-abs-pace="${k}">${absPaceArt(n, k)}
    <b>${name}</b><span class="muted">${what || `Every ${n === 1 ? "beat" : `${n} beats`}${gap ? `, about ${absSecs(gap * n)}` : ""}`}</span></button>`).join("");
}
// The lengths a pace would give, from the server; null when it couldn't say.
async function absSuggested(P) {
  const { D } = P, o = await sendToStudio("POST", absUrl(P.rid, "suggest"), { ...absSetting(D), every: typeof D.pace === "number" ? D.pace : 0, shortest: D.shortest, keep: [...D.keep] }).catch((e) => { toast(String(e?.message || e)); return null; });
  return o && P.scenes.map((x, i) => o.lengths[x.id] ?? P.lengths[i]);
}
function absPartHtml(P) {
  const { D } = P;
  return `<div class="abs-part"><div class="abs-line"><label>No scene shorter than <input type="number" min="0.5" max="60" step="0.5" value="${D.shortest}" data-abs-shortest aria-label="The shortest a scene may be, in seconds"> s</label>${help("Used by Fastest, Fast, Steady and Slow: with a quick song, a scene every beat could be too short to see. Scenes stay at least this long.")}</div>
    <div class="abs-line"><label>When I drag a scene's end, it lands on <select data-abs-snap>${[["all", "any beat"], ["strong", "strong beats only"], ["off", "exactly where I let go"]].map(([k, l]) => `<option value="${k}" ${k === D.snap ? "selected" : ""}>${l}</option>`).join("")}</select></label>${help("Any beat is the usual choice. Strong beats only makes every cut land on the first beat of a bar. Exactly where I let go ignores the beat, for a cut that must fall on something in the picture.")}</div></div>`;
}
// A choice made: look at it (the section is drawn again only when the song's part changed).
async function absLook(P, pace) {
  absStop();
  P.D.pace = pace; P.D.before = false;
  const got = await absSuggested(P);
  if (!got || !P.cv.isConnected) return;
  P.preview = got;
  P.host.querySelectorAll("[data-abs-pace]").forEach((b) => { const on = b.dataset.absPace === String(pace); b.classList.toggle("on", on); b.setAttribute("aria-pressed", on); });
  P.say();
}
function absWirePace(P) {
  const { host, D } = P;
  host.querySelectorAll("[data-abs-pace]").forEach((b) => { b.onclick = () => absLook(P, Number(b.dataset.absPace) || b.dataset.absPace); });
  host.querySelector("[data-abs-shortest]").onchange = (e) => { D.shortest = Math.max(0.5, Math.min(60, Number(e.target.value) || 1.5)); e.target.value = D.shortest; if (typeof D.pace === "number") absLook(P, D.pace); };
  host.querySelector("[data-abs-snap]").onchange = (e) => { D.snap = e.target.value; };
  Object.assign(P.press, {
    apply: (b) => { absStop(); b.disabled = true; absApply(P, P.preview, P.saved ? "Moved the scenes to the song's beats" : `Made the scenes follow “${short(P.song.name, 30)}”`).finally(() => { b.disabled = false; }); },
    cancel: () => { absStop(); Object.assign(D, { pace: "", before: false, quiet: true }); absShow(host, P.rid); },
    before: () => { D.before = !D.before; P.say(); },
  });
}
// What the choice would change, in words, and Apply.
function absApplyRow(P) {
  const box = P.host.querySelector(".abs-apply"), next = P.preview;
  box.hidden = !next;
  if (!next) { box.innerHTML = ""; return; }
  const diff = next.map((l, i) => l - P.lengths[i]), longer = diff.filter((d) => d > 1 / 45).length, shorter = diff.filter((d) => d < -1 / 45).length, was = absTotal(P.lengths), now = absTotal(next);
  const cut = P.scenes.filter((x, i) => x.least > next[i] + 1 / 30).length;
  const same = P.saved && !longer && !shorter && !P.moved && !P.st.changed;
  box.innerHTML = same ? `<span>The scenes already end where this would put them.</span><span class="grow"></span><button type="button" class="ghost small" data-abs="cancel">Close</button>`
    : `<div class="abs-would"><b>Not saved yet.</b> ${longer || shorter ? [longer && `${absMany(longer, "scene")} get${longer === 1 ? "s" : ""} longer`, shorter && `${absMany(shorter, "scene")} get${shorter === 1 ? "s" : ""} shorter`].filter(Boolean).join(", ") : "The scenes keep their lengths"}. ${absSecs(was) === absSecs(now) ? `The video stays ${absSecs(now)} long.` : `The video goes from ${absSecs(was)} to ${absSecs(now)}.`}
        ${cut ? `<span class="warn">${absMany(cut, "voice")} would be cut short.</span>` : P.scenes.some((x) => x.voice) ? "Every voice fits." : ""}</div>
      <span class="grow"></span><button type="button" class="ghost small" data-abs="before" aria-pressed="${!!P.D.before}">${P.D.before ? "Show the new cuts" : "Show the cuts as they are now"}</button>${help("Switches the picture and Play between the cuts you have now and the new ones, to compare them. It saves nothing.")}
      <button type="button" class="ghost small" data-abs="cancel">Cancel</button><button type="button" data-abs="apply">Apply</button>`;
}
