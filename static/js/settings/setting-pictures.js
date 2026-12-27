// ---- ⚙ Site Settings: a small picture for each choice about how the studio looks (2026-12-26, owner), so it is picked by eye.
// SS_PICS[a setting's id][a choice's value] is a drawing on a 120 × 66 board. A setting with pictures here shows them as tiles.
const SS_PICS = (() => {
  const board = (inner) => `<svg viewBox="0 0 120 66" aria-hidden="true">${inner}</svg>`;
  const box = (x, y, w, h, fill, r = 2, more = "") => `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${r}" style="fill:${fill}" ${more}/>`;
  const app = (page, card, words) => box(0, 0, 120, 66, page, 0) + box(0, 0, 18, 66, card, 0) + [12, 26, 40].map((y) => `<circle cx="9" cy="${y}" r="3.500" style="fill:${words}"/>`).join("")
    + box(26, 9, 40, 5, words) + box(26, 21, 40, 36, card, 4) + box(72, 21, 40, 36, card, 4) + box(31, 46, 18, 5, "var(--accent)");
  const light = app("#eef1f6", "#ffffff", "#9aa5b5"), dark = app("#14171c", "#262b34", "#6c7787"), word = (x, y, w) => box(x, y, w, 4, "var(--muted)");
  const line = (x1, x2, y, more = "") => `<path d="M${x1} ${y}H${x2}" style="stroke:var(--muted);fill:none" ${more}/>`, edge = 'stroke="currentColor" stroke-opacity=".45"';
  const dot = (x, y, c, r = 7) => `<circle cx="${x}" cy="${y}" r="${r}" style="fill:${c}"/>`, C = ["var(--accent)", "#e06f9b", "#3fae7c"];
  // two rows, on then off, each with its words
  const pair = (on, off) => board(on + word(56, 18, 44) + off + word(56, 44, 36)), tick = (x, y, s = 1) => `<path d="M${x - 4 * s} ${y}l${3 * s} ${3 * s}l${5 * s} ${-6 * s}" style="fill:none;stroke:#fff" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>`;
  const cross = (x, y) => `<path d="M${x - 2.5} ${y - 2.5}l5 5M${x + 2.5} ${y - 2.5}l-5 5" style="fill:none;stroke:#fff" stroke-width="1.800" stroke-linecap="round"/>`, faint = "color-mix(in srgb, var(--muted) 62%, var(--panel))";
  const ring = (x, y, w, h, r, c) => `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${r}" style="fill:none;stroke:${c}" stroke-width="1.600"/>`;
  return {
    ticks: {
      plain: pair(box(30, 14, 11, 11, "var(--accent)", 2) + tick(35.5, 19.5, .7), box(30, 40, 11, 11, "var(--panel)", 2, edge)),
      soft: pair(box(27, 11, 18, 18, "#2f7fe6", 5) + tick(35.5, 20.5), ring(27, 37, 18, 18, 5, "var(--muted)")),
      round: pair(dot(36, 20, "#2a9d62", 9) + tick(35.5, 20.5), ring(27, 37, 18, 18, 9, "var(--muted)")),
    },
    sliders: {
      filled: pair(box(14, 11, 32, 18, "var(--ok)", 9) + dot(37, 20, "#fff", 6.5), box(14, 37, 32, 18, faint, 9) + dot(23, 46, "#fff", 6.5)),
      slim: pair(box(14, 16.5, 32, 7, "color-mix(in srgb, var(--accent) 50%, var(--panel))", 3.5) + dot(37, 20, C[0], 9), box(14, 42.5, 32, 7, faint, 3.5) + dot(23, 46, "#fff", 9) + ring(14, 37, 18, 18, 9, "var(--muted)")),
      marked: pair(ring(14, 11, 32, 18, 9, "var(--ok)") + dot(37, 20, "var(--ok)", 7) + tick(36.5, 20.5, .75), ring(14, 37, 32, 18, 9, faint) + dot(23, 46, faint, 7) + cross(23, 46)),
    },
    theme: { auto: board(light + `<clipPath id="ss-half"><path d="M72 0H120V66H42z"/></clipPath><g clip-path="url(#ss-half)">${dark}</g>`), light: board(light), dark: board(dark) },
    boxes: {
      quiet: board(box(14, 12, 92, 16, "color-mix(in srgb, var(--muted) 22%, transparent)", 4) + word(20, 18, 40) + word(20, 43, 52) + line(14, 106, 53, 'stroke-dasharray="1.500 3" stroke-width="1.500"')),
      classic: board([12, 38].map((y, i) => box(14, y, 92, 17, "var(--panel)", 4, edge) + word(20, y + 6.5, 40 + i * 12)).join("")),
      plain: board(word(14, 18, 40) + word(14, 43, 52)),
      bar: board(box(14, 12, 2.5, 16, "var(--muted)", 1) + word(22, 18, 40) + box(14, 37, 2.5, 16, "var(--accent)", 1) + word(22, 43, 52)),
    },
    toptabs: {
      open: board(box(10, 22, 50, 22, "color-mix(in srgb, var(--accent) 24%, transparent)", 11) + dot(21, 33, C[0]) + word(32, 31, 21) + dot(75, 33, C[1]) + dot(98, 33, C[2])),
      named: board([24, 60, 96].map((x, i) => dot(x, 25, C[i]) + word(x - 11, 40, 22)).join("")),
      names: board([14, 50, 86].map((x) => word(x, 29, 24)).join("") + box(14, 38, 24, 2.5, "var(--accent)", 1)),
    },
  };
})();
