// ---- Keyboard shortcuts you can change (2026-12-18, owner).
// Every site-wide shortcut is defined here with defineShortcut(); ONE listener runs them. The owner can give each one other keys, or several
// (Site Settings → Shortcuts); the choice is kept in prefs.keymap = { id: [combo, …] } (absent = the defaults).
//   defineShortcut({ id, area, label, keys: ["mod+s"], run(e), typing: true (also while typing in a box), inModal: true (also while a pop-up is open), notInBox: true (not while typing in a box), when() })
// A combo is written "mod+shift+k": mod = ⌘ on a Mac, Ctrl elsewhere; letters are the key's own letter. Add-ons can define theirs too.
// Fixed shortcuts that belong to one editor (voice studio, film editor…) are not here: they are listed read-only in Site Settings.
const KEYMAP = { defs: [] };
function defineShortcut(def) { KEYMAP.defs = KEYMAP.defs.filter((d) => d.id !== def.id); KEYMAP.defs.push(def); }
const keysOf = (def) => (Array.isArray(prefs.keymap?.[def.id]) ? prefs.keymap[def.id] : def.keys);
function comboOf(e) {
  if (["Meta", "Control", "Shift", "Alt", "AltGraph"].includes(e.key)) return "";
  let key = e.key.toLowerCase();
  if (/^Key[A-Z]$/.test(e.code || "")) key = e.code.slice(3).toLowerCase();   // a letter is the letter, whatever ⌥ or ⇧ do to it
  else if (/^Digit\d$/.test(e.code || "")) key = e.code.slice(5);
  const symbol = key.length === 1 && !/[a-z0-9]/.test(key);   // ? , . etc: ⇧ is part of the key itself
  return [(e.metaKey || e.ctrlKey) && "mod", e.altKey && "alt", e.shiftKey && !symbol && "shift", key === " " ? "space" : key].filter(Boolean).join("+");
}
const comboShow = (c) => c.split("+").map((p) => ({ mod: "⌘", alt: "⌥", shift: "⇧", space: "Space", escape: "Esc", enter: "↵", arrowup: "↑", arrowdown: "↓", arrowleft: "←", arrowright: "→" }[p] || (p.length === 1 ? p.toUpperCase() : p[0].toUpperCase() + p.slice(1)))).join("");
const keysShow = (def) => keysOf(def).map(comboShow).join("  ·  ") || "none";
const isTypingIn = (t) => !!t && (["INPUT", "TEXTAREA", "SELECT"].includes(t.tagName) && !["checkbox", "radio", "button"].includes(t.type) || t.isContentEditable);
function shortcutUsedBy(combo, exceptId) { return KEYMAP.defs.find((d) => d.id !== exceptId && keysOf(d).includes(combo)); }
function setShortcutKeys(id, combos) {
  const def = KEYMAP.defs.find((d) => d.id === id); if (!def) return;
  const same = combos.length === def.keys.length && combos.every((c) => def.keys.includes(c));
  prefs.keymap ||= {};
  if (same) delete prefs.keymap[id]; else prefs.keymap[id] = combos;
  savePrefs();
}
let KEYCAPTURE = null;   // while Site Settings waits for the next key press: (combo) => void
document.addEventListener("keydown", (e) => {
  if (KEYCAPTURE) {
    const combo = comboOf(e); if (!combo) return;
    e.preventDefault(); e.stopPropagation();
    const done = KEYCAPTURE; KEYCAPTURE = null; done(combo === "escape" ? "" : combo);
    return;
  }
  if (e.isComposing) return;
  const combo = comboOf(e); if (!combo) return;
  for (const def of KEYMAP.defs) {
    if (!keysOf(def).includes(combo)) continue;
    const plain = !combo.startsWith("mod") && !combo.includes("alt+");   // no ⌘ or ⌥: it is a typing key too, so not while typing
    if ((plain || def.notInBox) && isTypingIn(document.activeElement)) continue;
    if (!def.inModal && $("#modal")?.open) continue;
    if (def.when && !def.when(e)) continue;
    e.preventDefault();
    def.run(e);
    return;
  }
}, true);
