// ------------------------------------------------------------ Line icons (2026-12-17)
// One style for the left rail, the Save and Settings buttons and the Settings menu: thin rounded lines in the text's own colour
// (currentColor), so an open page turns accent-coloured and the rest stay calm. A picture is a few SVG shapes on a 24 × 24 grid.
const LINE = {
  home: `<path d="M3 11l9-8 9 8"/><path d="M5 10v10h5v-6h4v6h5V10"/>`,
  videos: `<path d="M7 4.5v15a1 1 0 0 0 1.5.9l12-7.5a1 1 0 0 0 0-1.8l-12-7.5A1 1 0 0 0 7 4.5z"/>`,
  robot: `<path d="M10 6.8 Q12.2 11.8 17.2 14 Q12.2 16.2 10 21.2 Q7.8 16.2 2.8 14 Q7.8 11.8 10 6.8z"/><path d="M18.2 2.1999999999999997 Q19.3 4.7 21.8 5.8 Q19.3 6.9 18.2 9.4 Q17.1 6.9 14.6 5.8 Q17.1 4.7 18.2 2.1999999999999997z"/>`,
  all: `<rect x="3" y="9" width="18" height="11" rx="2"/><path d="M3 9l2-4 3 1.2 3-1.2 3 1.2 3-1.2 2 4"/>`,
  compiling: `<path d="M12 3l9 5-9 5-9-5z"/><path d="M3 13l9 5 9-5"/>`,
  autopilot: `<path d="M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z"/><path d="M19 16l.8 2.2L22 19l-2.2.8L19 22l-.8-2.2L16 19l2.2-.8z"/>`,
  concepts: `<path d="M9 18h6M10 21h4"/><path d="M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2.1h5c0-.9.4-1.6 1-2.1A6 6 0 0 0 12 3z"/>`,
  connections: `<path d="M9 7V3M15 7V3"/><path d="M7 7h10v4a5 5 0 0 1-10 0z"/><path d="M12 16v5"/>`,
  branding: `<path d="M3 12V4h8l10 10-8 8z"/><circle cx="7.5" cy="8.5" r="1.2"/>`,
  catalog: `<rect x="4" y="4" width="7" height="7" rx="1.5"/><rect x="13" y="4" width="7" height="7" rx="1.5"/><rect x="4" y="13" width="7" height="7" rx="1.5"/><rect x="13" y="13" width="7" height="7" rx="1.5"/>`,
  projects: `<path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>`,
  dashboards: `<path d="M4 20V10M10 20V4M16 20v-7M3 20h18"/>`,
  save: `<path d="M5 3h11l3 3v15H5z"/><path d="M8 3v6h8V3M8 21v-7h8v7"/>`,
  saved: `<path d="M7 18a4 4 0 0 1-.5-8A6 6 0 0 1 18 9a4.5 4.5 0 0 1-.5 9z"/><path d="M9 13l2 2 4-4"/>`,
  settings: `<path d="M4 6h9M17 6h3M4 12h3M11 12h9M4 18h11M19 18h1"/><circle cx="15" cy="6" r="2"/><circle cx="9" cy="12" r="2"/><circle cx="17" cy="18" r="2"/>`,
  back: `<path d="M19 12H5M11 6l-6 6 6 6"/>`,
  builds: `<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>`,
  keyboard: `<rect x="2" y="6" width="20" height="12" rx="2"/><path d="M6 10h.01M10 10h.01M14 10h.01M18 10h.01M7 14h10"/>`,
  trash: `<path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"/>`,
  export: `<path d="M12 4v11M7 11l5 5 5-5M5 20h14"/>`,
  help: `<circle cx="12" cy="12" r="9"/><path d="M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.7.4-1 .9-1 1.7M12 17h.01"/>`,
};
const lineIcon = (name, size = 26) => LINE[name]
  ? `<svg class="line-ic" viewBox="0 0 24 24" width="${size}" height="${size}" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${LINE[name]}</svg>` : "";
// Places in the page's fixed markup (index.html) that name their picture: <span data-ic="settings" data-size="22"></span>
function fillLineIcons(root = document) {
  root.querySelectorAll("[data-ic]").forEach((el) => { el.innerHTML = lineIcon(el.dataset.ic, Number(el.dataset.size) || 26); });
}
fillLineIcons();
