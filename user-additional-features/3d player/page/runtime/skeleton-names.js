// 3D runtime: which of a model's bones is which part.
(function () {
  "use strict";
  const PS3D = window.PS3D;
  // ---- the studio's jointed part names, found in a skeleton's bone names ------------------------------------------------
  const sideOf = (n) => /(^|[^a-z])(l|left)([^a-z]|$)/.test(n) || /left/.test(n) ? "l" : /(^|[^a-z])(r|right)([^a-z]|$)/.test(n) || /right/.test(n) ? "r" : "";
  const ROLES = [   // first match wins; the last digit of a MakeHuman bone (upperarm01…) picks its first piece only
    ["head", /(^|[^a-z])head($|[^a-z])|^head\d*$|headtop|^head_|^head$/],
    ["neck", /neck/],
    ["forearm", /lowerarm0?1?(?!\d)|forearm|fore_arm|lower_arm|lowerarm_|arm_lower|^arm2|elbow/],
    ["arm", /upperarm0?1?(?!\d)|upper_arm|arm_upper|^uparm|(^|left|right|[._-])arm($|[._-]|0?1?(?!\d)[._-])/],
    ["shoulder", /shoulder|clavicle/],   // only an upper arm in a skeleton that has nothing better (see below)
    ["shin", /lowerleg0?1?(?!\d)|shin|calf|lower_leg|^leg_lower|^leg2|knee|(left|right)leg$/],
    ["leg", /upperleg0?1?(?!\d)|upleg|thigh|upper_leg|^leg(?!_lower)|^leg[._]|upperleg/],
    ["hand", /hand|wrist/],
    ["foot", /foot|ankle/],
    ["spine", /spine|chest|torso|upperchest/],
    ["hips", /hips|pelvis|root$/],
  ];
  /** {head, neck, arm-l, arm-r, forearm-l, …, spine, hips} → THREE.Bone (the first bone of each; fingers and twist bones are left alone). */
  PS3D.mapSkeleton = (bones) => {
    const out = {}, seen = [];
    for (const b of bones) {
      // the name as the file has it: the loader drops dots ("wrist.L" → "wristL"), and then the side can't be read
      const raw = String(b.userData?.name || b.name || "").toLowerCase().replace(/^mixamorig:?/, "").replace(/^(def|deform|ctrl)[-_.:]?/, "");
      if (/finger|thumb|index|middle|ring|pinky|little|toe|twist|roll|metacarpal|ik|pole|eye|jaw|tongue|teeth|breast|nipple|genital/.test(raw) && !/^head/.test(raw)) continue;
      const role = ROLES.find(([, re]) => re.test(raw));
      if (!role) continue;
      const r = role[0], paired = ["arm", "forearm", "shoulder", "leg", "shin", "hand", "foot"].includes(r);
      let key = r;
      // as in the studio's drawn characters, "-l" is the one on the LEFT OF THE SCREEN (facing us): the body's own right
      if (paired) { const s = sideOf(raw); if (!s) continue; key = `${r}-${s === "l" ? "r" : "l"}`; }
      if (!out[key]) { out[key] = b; seen.push(key); }
    }
    for (const s of ["l", "r"]) { if (!out[`arm-${s}`] && out[`shoulder-${s}`] && !/clavicle/i.test(out[`shoulder-${s}`].userData?.name || out[`shoulder-${s}`].name)) out[`arm-${s}`] = out[`shoulder-${s}`]; delete out[`shoulder-${s}`]; }
    return out;
  };

  // ---- fingers and toes: each a chain of bones that curls together (MakeHuman finger2-1.L…, Mixamo LeftHandIndex1…) -----------
  const DIGITS = ["thumb", "index", "middle", "ring", "pinky"];
  /** {"index-l": [bones, root first], …, "toe1-r": [...]} by the screen's side, as the joints are. */
  PS3D.mapChains = (bones) => {
    const found = {};
    const put = (key, order, b) => (found[key] ||= []).push([order, b]);
    for (const b of bones) {
      const n = String(b.userData?.name || b.name || "");
      let m = /^finger([1-5])-([1-4])\.?([LR])$/.exec(n);
      if (m) { put(`${DIGITS[m[1] - 1]}-${m[3] === "L" ? "r" : "l"}`, +m[2], b); continue; }
      m = /^toe([1-5])-([1-4])\.?([LR])$/.exec(n);
      if (m) { put(`toe${m[1]}-${m[3] === "L" ? "r" : "l"}`, +m[2], b); continue; }
      m = /(Left|Right)Hand(Thumb|Index|Middle|Ring|Pinky)([1-3])$/.exec(n);
      if (m) { put(`${m[2].toLowerCase()}-${m[1] === "Left" ? "r" : "l"}`, +m[3], b); continue; }
      m = /(Left|Right)ToeBase$/.exec(n);
      if (m) put(`toe1-${m[1] === "Left" ? "r" : "l"}`, 1, b);
    }
    return Object.fromEntries(Object.entries(found).map(([k, v]) => [k, v.sort((a, b) => a[0] - b[0]).map((x) => x[1])]));
  };
  /** The parts that move several chains at once: fingers-l (all five), toes-l (all toes). */
  PS3D.groups = (chains) => {
    const out = {};
    for (const s of ["l", "r"]) {
      const f = DIGITS.map((d) => `${d}-${s}`).filter((k) => chains[k]), t = [1, 2, 3, 4, 5].map((i) => `toe${i}-${s}`).filter((k) => chains[k]);
      if (f.length) out[`fingers-${s}`] = f;
      if (t.length) out[`toes-${s}`] = t;
    }
    return out;
  };
})();
