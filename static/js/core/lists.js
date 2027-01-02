// ---- The shared lists (2027-01-01, the owner: "the page and the server read the same wording and limits"). /lists.js sets
// window.LISTS once, when the page opens, from src/main/resources/configs/lists/ and the installed add-ons' lists
// (config/Lists.java). The warnings' words, limits and names are there (catalog/WarningList.java reads the same file): the page
// keeps only the checks that need the scenes drawn, and fills their words here by the warning's id.
const LISTS_NOW = () => window.LISTS || {};
/** One warning's entry, or null. */
const warnDef = (id) => (LISTS_NOW().warnings?.warnings || []).find((w) => w.id === id) || null;
/** A value as the wording shows it (as the server's WarningList.show: 2, 2.5). */
const warnShow = (v) => typeof v === "number" ? String(Number.isInteger(v) ? v : Number(v.toPrecision(12))) : String(v ?? "");
/** One of its limits (the fallback when the list hasn't got it). */
// (2027-01-02) the owner's own value (Site Settings → Alerts, S.config.alert_limits) wins when it is within the list's min and max
const warnLimit = (id, name, fallback) => {
  const l = warnDef(id)?.limits?.[name], own = (typeof S !== "undefined" ? S.config?.alert_limits : null)?.[id]?.[name];
  if (typeof own === "number" && typeof l?.min === "number" && typeof l?.max === "number" && own >= l.min && own <= l.max) return own;
  return typeof l?.value === "number" ? l.value : fallback;
};
/** Its name: the kind the alerts show and a turned-off alert saves. */
const warnName = (id) => warnDef(id)?.name || id;
/** On at first (one that starts off shows only once turned on). */
const warnOn = (id) => warnDef(id)?.on !== false;
/** Its words with the placeholders filled; form picks one of its wordings ("one", "many"…). */
function warnText(id, vars = {}, form = "") {
  const d = warnDef(id); if (!d) return "";
  const t = typeof d.text === "string" ? d.text : (d.text[form] ?? Object.values(d.text)[0]);
  return String(t).replace(/\{([a-z_]+)}/g, (m, k) => k in vars ? warnShow(vars[k]) : d.limits?.[k] ? warnShow(warnLimit(id, k, d.limits[k].value)) : m);
}
// ---- (2027-01-02, the owner: "write each sort order once and use it everywhere") The names of the orders a Sort menu offers,
// from page-menus.json "sorts". A page keeps how it compares two items, by the order's id: sortName("newest") → "Newest first".
// An id a page saved under another name ("name" for "az") is in the entry's "also". An id the list hasn't got shows as itself.
const SORT_LIST = () => (LISTS_NOW()["page-menus"]?.sorts || []).filter((s) => s && typeof s.id === "string" && typeof s.name === "string");
const sortName = (id) => (SORT_LIST().find((s) => s.id === id || (Array.isArray(s.also) && s.also.includes(id))) || { name: id }).name;
// ---- (2027-01-02, the owner: "the studio reads library names and tags from there, on the page and on the server") Where a Catalog
// item came from: sources.json, the studio's entries and each online library's (in its own folder), as catalog/SourceList.java reads it.
const SOURCE_LIST = () => (LISTS_NOW().sources?.sources || []).filter((s) => s && typeof s.id === "string" && s.id && typeof s.tag === "string" && s.tag);
/** An item's saved source as the studio shows it ("commons" → "Wikimedia Commons"); one with no name shows as saved. */
const SOURCE_NAMES = Object.fromEntries(SOURCE_LIST().filter((s) => typeof s.name === "string").map((s) => [s.id, s.name]));
/** Each saved source and other name → its source tag (the general name): the same map as the server's Sources.canonical. */
const SOURCE_GENERAL = Object.fromEntries(SOURCE_LIST().flatMap((s) => [s.id, ...(s.also || [])].map((n) => [n, s.tag])));
/** The source tags the online libraries give in one Catalog part ("images", "audio", "videos"): not picked, so not a filter's tag. */
const libraryTags = (part) => SOURCE_LIST().filter((s) => (s.library_tag_in || []).includes(part)).map((s) => s.tag);

// (2027-01-02, the owner: "messages that name a model… take the names from the models really offered for that job")
// " (whisper.cpp)": the models that come with the app for a role (ListsScript), for a message; "" when none are.
// (2027-01-02, the owner: "limits written twice… put each once in configs/lists/limits.json; both sides read it") A limit the
// page and the server both check, by its id, with the number the server uses (config/Limits.java via /lists.js). The server
// always checks; the page only says it sooner.
const studioLimit = (id) => (window.LIMITS || {})[id];
const offeredModels = (role) => { const n = (window.OFFERED_MODELS || {})[role] || []; return n.length ? ` (${n.map(esc).join(", ")})` : ""; };
