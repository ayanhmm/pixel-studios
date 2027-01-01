// ---- Cut off by the frame (2026-12-24): nothing said when a person's head, hand or the thing they hold left the picture
// (Indra's thunderbolt, a boy who fell out of the frame). A scene is drawn off screen and looked at several times over its
// length, camera and all. Someone coming in, going out or on a path that leaves the frame is meant, so it isn't looked at then.
const FRAMING = { looks: 9, head: 0.35, hand: 0.5 };   // how many times it looks; the share of a head, or of a hand or held thing, outside the frame that counts
const FRAMING_PARTS = [["head", "head"], ["forearm-l", "hand"], ["forearm-r", "hand"], ["held", "held thing"], ["held-l", "held thing"]];

const shareOutside = (R, S) => { const area = R.width * R.height; if (!area) return 0;
  const w = Math.max(0, Math.min(R.right, S.right) - Math.max(R.left, S.left)), h = Math.max(0, Math.min(R.bottom, S.bottom) - Math.max(R.top, S.top)); return 1 - w * h / area; };

// When a member is meant to be fully in the picture: [from, to] in seconds, or null (its path leaves the frame).
function framingWindow(o, key, events, D) {
  if ((o?.path?.points || []).some((p) => p.x < 0 || p.x > 100)) return null;
  const from = events[`in:${key}`] ?? 0, to = events[`exit:${key}`] ?? D;
  return to - from > 0.2 ? [from, to] : null;
}

// [{key, what, share, at}]: for each character, each kind of part cut off, at its worst moment.
async function sceneFraming(r, c, parts) {
  const chars = await svgChars(parts.content.chars || []), things = await svgChars(parts.content.things || []);
  const doc = sceneDoc(parts.slots, parts.settings, { ...parts.content, chars, things }, { duration: parts.duration }), D = doc.duration;
  const stage = Object.assign(document.createElement("div"), { className: "tp-stage" });
  stage.style.cssText = "position:fixed;left:-9999px;top:0;width:360px;height:640px;visibility:hidden;pointer-events:none;overflow:hidden";
  stage.innerHTML = doc.html;
  document.body.appendChild(stage);
  try {
    const cast = parts.settings.cast?.characters || [], LY = c.images?.layers || {}, worst = {};
    const anims = stage.getAnimations({ subtree: true }), S0 = stage.getBoundingClientRect();
    anims.forEach((a) => a.pause());
    const who = [...stage.querySelectorAll(".c")].map((el) => { const i = Number([...el.classList].find((k) => /^c\d+$/.test(k))?.slice(1)), key = `characters.${i}`;
      return Number.isInteger(i) && !LY[key]?.hide ? { el, key, name: picOf(r, (c.images?.characters || [])[i])?.name || `character ${i + 1}`, win: framingWindow(cast[i], key, doc.events, D) } : null; }).filter((x) => x?.win);
    for (let k = 0; who.length && k < FRAMING.looks; k++) {
      const t = D * (k + 0.5) / FRAMING.looks;
      anims.forEach((a) => { a.currentTime = t * 1000; });
      who.filter((x) => t >= x.win[0] && t <= x.win[1]).forEach((x) => FRAMING_PARTS.forEach(([part, what]) => {
        const el = x.el.querySelector(`.p-${part}`);
        if (!el || getComputedStyle(el).display === "none") return;
        const share = shareOutside(el.getBoundingClientRect(), S0), id = `${x.key} ${what}`;
        if (share >= (what === "head" ? warnLimit("cut-off-by-frame", "head", FRAMING.head) : warnLimit("cut-off-by-frame", "hand", FRAMING.hand)) && share > (worst[id]?.share || 0)) worst[id] = { key: x.key, name: x.name, what, share, at: Math.round(t * 10) / 10 };
      }));
    }
    return Object.values(worst);
  } finally { stage.remove(); }
}
const framingText = (x) => warnText("cut-off-by-frame", { name: x.name, what: x.what, key: x.key, share: Math.round(x.share * 100), at: x.at });   // (2027-01-01) words and limits: configs/lists/warnings.json
