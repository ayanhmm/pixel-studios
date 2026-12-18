// ------------------------------------------------------------ Line icons (2026-12-17)
// One style for the left rail, the Save and Settings buttons and the Settings menu: thin rounded lines in the text's own colour
// (currentColor), so an open page turns accent-coloured and the rest stay calm. A picture is a few SVG shapes on a 24 × 24 grid.
const LINE = {
  home: `<path d="M3 11l9-8 9 8"/><path d="M5 10v10h5v-6h4v6h5V10"/>`,
  templates: `<rect x="3.5" y="4" width="17" height="16" rx="2.5"/><path d="M3.5 9h17M10 9v11"/>`,
  blocks: `<path d="M10 4.5a2 2 0 0 1 4 0V6h4a1 1 0 0 1 1 1v4h-1.5a2 2 0 0 0 0 4H19v4a1 1 0 0 1-1 1h-4v-1.5a2 2 0 0 0-4 0V20H6a1 1 0 0 1-1-1v-4h1.5a2 2 0 0 0 0-4H5V7a1 1 0 0 1 1-1h4z"/>`,
  effects: `<path d="M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9z"/><path d="M19 15v4M17 17h4M5 16v3M3.5 17.5h3"/>`,
  explainer: `<path d="M4 20V4M4 20h16"/><rect x="7.5" y="12" width="3" height="5" rx=".8"/><rect x="12.5" y="8" width="3" height="9" rx=".8"/><rect x="17.5" y="5" width="2.5" height="12" rx=".8"/>`,
  movement: `<circle cx="13" cy="4.5" r="1.8"/><path d="M13 7.5l-2.5 4 3 2.5-1 5.5M10.5 11.5L7 12.5M13.5 14l3 1.5 1.5-3M10 8.5L8 10"/>`,
  pose: `<circle cx="12" cy="4.5" r="1.8"/><path d="M12 7v7M7 9.5l5-1.5 5 1.5M12 14l-3.5 6M12 14l3.5 6"/>`,
  aspects: `<path d="M4 7h9M17 7h3M4 17h3M11 17h9"/><circle cx="15" cy="7" r="2"/><circle cx="9" cy="17" r="2"/><path d="M4 12h5M13 12h7"/><circle cx="11" cy="12" r="2"/>`,
  script: `<path d="M7 3.5h8l4 4V19a1.5 1.5 0 0 1-1.5 1.5h-10A1.5 1.5 0 0 1 6 19V5a1.5 1.5 0 0 1 1-1.5z"/><path d="M14.5 3.5v4.5H19M9 12h6M9 15.5h6"/>`,
  bulb: `<path d="M9 18h6M10 21h4"/><path d="M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2V16h5v-.1c0-.8.4-1.5 1-2A6 6 0 0 0 12 3z"/>`,
  compass: `<circle cx="12" cy="12" r="8.5"/><path d="M15.5 8.5l-2 5-5 2 2-5z"/>`,
  clip: `<rect x="3" y="5" width="18" height="14" rx="2.5"/><path d="M10.5 9.2v5.6l4.5-2.8z"/>`,
  photo: `<rect x="3.5" y="4.5" width="17" height="15" rx="2.5"/><circle cx="9" cy="10" r="1.6"/><path d="M4 17l4.5-4.2 3.5 3 3-2.6L20 16.5"/>`,
  music: `<path d="M9 18V6l10-2v12"/><circle cx="6.5" cy="18" r="2.5"/><circle cx="16.5" cy="16" r="2.5"/>`,
  chip: `<rect x="6.5" y="6.5" width="11" height="11" rx="2"/><rect x="9.5" y="9.5" width="5" height="5" rx="1"/><path d="M9.5 3.5v3M14.5 3.5v3M9.5 17.5v3M14.5 17.5v3M3.5 9.5h3M3.5 14.5h3M17.5 9.5h3M17.5 14.5h3"/>`,
  eye: `<path d="M2.5 12s3.5-6.5 9.5-6.5S21.5 12 21.5 12s-3.5 6.5-9.5 6.5S2.5 12 2.5 12z"/><circle cx="12" cy="12" r="2.8"/>`,
  target: `<circle cx="12" cy="12" r="8.5"/><circle cx="12" cy="12" r="4.5"/><circle cx="12" cy="12" r=".9"/>`,
  listshow: `<path d="M8.5 6.5h12M8.5 12h12M8.5 17.5h12"/><circle cx="4.5" cy="6.5" r=".9"/><circle cx="4.5" cy="12" r=".9"/><circle cx="4.5" cy="17.5" r=".9"/>`,
  funnel: `<path d="M3.5 5h17l-6.6 7.7v5.6l-3.8 1.7v-7.3z"/>`,
  tagfilter: `<path d="M3.5 12.2V4.8a1.3 1.3 0 0 1 1.3-1.3h7.4a1.3 1.3 0 0 1 .92.38l7.5 7.5a1.3 1.3 0 0 1 0 1.84l-6.6 6.6a1.3 1.3 0 0 1-1.84 0l-7.5-7.5a1.3 1.3 0 0 1-.38-.92z"/><circle cx="8.3" cy="8.3" r="1.4"/>`,
  hashtag: `<path d="M9 4L7.5 20M16.5 4L15 20M4.5 9h15.5M4 15h15.5"/>`,
  captions: `<rect x="3" y="5" width="18" height="14" rx="2.5"/><path d="M7 11h4M13 11h4M7 15h2M11 15h6"/>`,
  watermark: `<path d="M12 3.5s6 6.2 6 10.5a6 6 0 0 1-12 0c0-4.3 6-10.5 6-10.5z"/><path d="M9.5 14.5a2.6 2.6 0 0 0 2.5 2.5"/>`,
  thumbnail: `<rect x="3" y="6" width="18" height="12" rx="2"/><path d="M3 15l4.5-4 3.5 3.2 2.5-2.2L21 16"/><circle cx="16.5" cy="9.8" r="1.2"/>`,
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
  sort: `<path d="M7 5v14M7 19l-3-3M7 19l3-3M17 19V5M17 5l-3 3M17 5l3 3"/>`,
  plus: `<path d="M12 5v14M5 12h14"/>`,
  cross: `<path d="M6 6l12 12M18 6L6 18"/>`,
  contents: `<rect x="4" y="4" width="16" height="16" rx="2"/><path d="M8 9h8M8 13h8M8 17h5"/>`,
  warn: `<path d="M12 4l9 16H3z"/><path d="M12 10v4M12 17v.5"/>`,
  unsaved: `<path d="M7 18a4 4 0 0 1-.5-8A6 6 0 0 1 18 9a4.5 4.5 0 0 1-.5 9z"/><path d="M10 11l4 4M14 11l-4 4"/>`,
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
