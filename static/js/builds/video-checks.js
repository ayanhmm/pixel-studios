// ---- Checks of the finished video that need no model (2026-12-14, the owner: "we can have the issues raised in the
// 'warnings about this video' tab only on the clips editor"). Shown only in the video editor's ⚠ Warnings about this video
// (overlaps.js reelWarnings), when the video's Setup → Checks → Check the video is on (off by default), and always for
// Auto-pilot's review. Two parts:
// - here, in each scene drawn off screen at its hold (the drawing the overlap check makes): words running off the frame,
//   words too small to read on a phone, and a caption over a character's face;
// - from the studio (GET /api/reels/<id>/final-checks, FinishedChecks.java): the compiled video measured with ffmpeg after
//   each Compile: how loud it is, the voice against the music, dead air, black or still picture. Each finding names its scene.
const VCHK = { fin: {}, wait: {} };
const VC_SMALL = 0.025;   // words under 2.5% of the frame's height are hard to read on a phone
const videoChecksOn = (r) => (r?.setup?.video_checks || "off") === "on";

// Words in one drawn scene: [kind, text] for each problem.
function sceneTextChecks(r, c, parts, stage, S0) {
  const W = S0.width, H = S0.height, out = [], said = new Set(), LY = c.images?.layers || {};
  const snip = (s) => s.length > 40 ? `${s.slice(0, 38)}…` : s;
  const faces = [...stage.querySelectorAll(".c")].map((el) => {
    const i = Number([...el.classList].find((k) => /^c\d+$/.test(k))?.slice(1));
    if (!Number.isInteger(i) || LY[`characters.${i}`]?.hide) return null;
    const b = charBox(r, c, parts, el, i, S0);   // the top quarter of the picture's footprint: where a standing figure's face is
    return { ...b, y1: b.y0 + (b.y1 - b.y0) * 0.25 };
  }).filter(Boolean);
  stage.querySelectorAll(".t, .cap .g").forEach((el) => {
    const text = (el.textContent || "").replace(/\s+/g, " ").trim(), big = el.classList.contains("t");
    if (!text) return;
    const rg = document.createRange();
    rg.selectNodeContents(el);
    const R = rg.getBoundingClientRect();
    if (!R.width || !R.height) return;
    const x0 = R.left - S0.left, y0 = R.top - S0.top, x1 = R.right - S0.left, y1 = R.bottom - S0.top, what = big ? "The title text" : "A caption";
    const sides = [x0 < -2 && "left", x1 > W + 2 && "right", y0 < -2 && "top", y1 > H + 2 && "bottom"].filter(Boolean);
    if (sides.length) out.push(["Words cut off", `${what} “${snip(text)}” runs off the ${sides.join(" and ")} of the frame. Make it shorter or smaller, or move it (✎ its template).`]);
    const fs = parseFloat(getComputedStyle(el).fontSize) || 0, pct = Math.round(fs / H * 1000) / 10;
    if (fs && fs < VC_SMALL * H && !said.has(`small${big}`)) {
      said.add(`small${big}`);
      out.push(["Words too small", `${big ? `The title text “${snip(text)}” is` : "Its captions are"} about ${pct}% of the frame's height, hard to read on a phone (keep words at ${VC_SMALL * 100}% or more). Make ${big ? "it" : "them"} bigger (✎ its template).`]);
    }
    if (big) return;
    faces.forEach((f) => {
      const ox = Math.min(x1, f.x1) - Math.max(x0, f.x0), oy = Math.min(y1, f.y1) - Math.max(y0, f.y0), area = (f.x1 - f.x0) * (f.y1 - f.y0);
      if (ox <= 0 || oy <= 0 || !area || ox * oy < 0.25 * area || said.has(f.key)) return;
      said.add(f.key);
      out.push(["Caption over a face", `A caption covers about ${Math.min(100, Math.round(ox * oy / area * 100))}% of ${f.key} (${f.name})'s face (estimated from the top of its picture). Move the captions (top, middle or bottom) or the character.`]);
    });
  });
  return out;
}

// What the studio measured in the compiled video, as warnings ({scene, kind, text}); [] when there's nothing yet.
async function finishedWarnings(r, { force = false } = {}) {
  if (!r?.final) return [];
  let d = VCHK.fin[r.id];
  if (!d || d.built !== r.final_built || force) {
    d = await fetch(`/api/reels/${encodeURIComponent(r.id)}/final-checks`).then((x) => x.json()).catch(() => null);
    if (!d) return [];
    if (d.state === "running") {   // look again shortly: the button counts them once they're in
      if (!VCHK.wait[r.id]) VCHK.wait[r.id] = setTimeout(() => { delete VCHK.wait[r.id]; const now = reelOf(r.id); if (now) refreshWarnBtn(now); }, 3000);
      return [];
    }
    VCHK.fin[r.id] = d;
  }
  const whole = "The whole video", before = d.stale ? "Measured before your latest changes (compile again to check them): " : "";
  if (d.state === "failed") return [{ scene: whole, kind: "Checking the compiled video", text: d.error || "It couldn't be measured." }];
  if (d.state !== "done") return [];
  return (d.findings || []).map((f) => {
    const i = (r.clips || []).findIndex((c) => c.id === f.clip);
    return { scene: i >= 0 ? clipLabel(r.clips[i], i) : whole, kind: f.kind, text: before + f.text, clip: f.clip || "", from: f.from, to: f.to };
  });
}

// The Warnings box's Check the compiled video: measures it now, whatever the video's setting, and lists it again.
async function checkFinishedNow(r, btn) {
  btn.disabled = true; btn.textContent = "Checking…";
  const d = await call("POST", `reels/${encodeURIComponent(r.id)}/final-checks?wait=1`).catch(() => null);
  delete VCHK.fin[r.id];
  if (!d) { btn.disabled = false; btn.textContent = "Check the compiled video"; return; }
  await closeModal();
  toast(d.state === "done" ? `Checked: ${(d.findings || []).length || "nothing"} found in the compiled video` : "The compiled video couldn't be checked");
  const now = reelOf(r.id) || r;
  await refreshWarnBtn(now);
  const b = $("#re-warn");
  if (b && !b.hidden) b.click();
}
