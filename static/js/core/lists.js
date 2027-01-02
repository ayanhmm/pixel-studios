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
