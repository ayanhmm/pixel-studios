// ------------------------------------------------------------ The "Details" section at the bottom of a maker (2026-12-26, owner)
// "similar to how in templates editor, we have the template details at the bottom as a separate section, do that … rather than having
// as a tab": every maker (voice studio, drawing desk, cover and watermark makers, the 3D and blocky makers, the Ideas keeper) ends with
// the same section: its name, tags and description, whatever else says what it is (extra), then its buttons. One place draws it.
//   detailsBoard({ title, name, nameCls, nameLabel, namePlaceholder, nameMax, tags, own, tagsCls, about, aboutLabel, aboutHint, aboutMax, extra, note, buttons })
//     name, tags (text with commas), about (the description): leave one out (undefined) and its box isn't there.
//     own (2026-12-27, owner: "make sure the necessary tags are already applied"): the tags this maker always gives, from the general to the exact
//       ("3d", "blocky 3d", "blocky movement"). Shown from the start, first and locked; detailsOf has them with the rest. detailsOwn(root, tags) changes them as the thing changes.
//     extra: more boxes (HTML; a label and its box each); note: one quiet line; buttons: HTML, on the right at the very end.
//     say: the few words beside the heading (left out: the usual ones when it has a name; "" = none).
//   detailsApart(root): the tools above the section become a card of their own, so the section stands apart (modal() does it).
//   detailsOf(root): what is in it now: {name, tags: […], about}. (Its boxes are also form fields called name, tags and description.)
//   keepDetails(kind, item, d, { always, edit }): puts the tags and description typed there (d: what detailsOf gave) on a thing just saved
//     (kind: images, audio, videos). A new thing keeps the tags the studio gave it; edit: true = what is typed is all it has. always:
//     tags it must have, since a page finds its own things by them. Answers true, or false when they couldn't be set (it says so).
function detailsBoard({ title = "Details", say, name, nameCls = "", nameLabel = "Name", namePlaceholder = "", nameMax = 80, nameOff = false, tags, own = [], tagsCls = "", about, aboutLabel = "Description", aboutHint = "what it shows (optional)", aboutMax = 2000, extra = "", note = "", buttons = "" } = {}) {
  const box = (label, html, cls = "") => `<div class="dt-f ${cls}"><label>${label}</label>${html}</div>`;
  const nameBox = name === undefined ? "" : box(esc(nameLabel), `<input name="name" class="dt-name ${nameCls}" maxlength="${Number(nameMax)}" value="${esc(name)}" placeholder="${esc(namePlaceholder)}" aria-label="${esc(nameLabel)}" ${nameOff ? "disabled" : ""}>`);
  const tagBox = tags === undefined ? "" : box("Tags", `<div class="${tagsCls}">${tagEditor("tags", tags, { own })}</div>`);
  const aboutBox = about === undefined ? "" : box(`${esc(aboutLabel)} <span class="muted dt-hint">${esc(aboutHint)}</span>`, `<textarea name="description" class="dt-about" rows="3" maxlength="${Number(aboutMax)}" aria-label="${esc(aboutLabel)}">${esc(about)}</textarea>`);
  // name over description on the left (the extra boxes, when it has no description), tags beside them; without tags all sit side by side
  const two = tagBox && (aboutBox || extra), left = aboutBox || extra, more = aboutBox ? extra : "", line = say ?? (nameBox ? "What it is called, and how you find it again" : "");
  return `<section class="re-board dt-board" aria-label="${esc(title)}"><div class="dt-head"><span class="dt-ic">${lineIcon("branding", 18)}</span><h3>${esc(title)}</h3>${line ? `<span class="muted dt-say">${esc(line)}</span>` : ""}</div>
    <div class="dt-body">
      ${two ? `<div class="dt-grid dt-two"><div class="dt-col">${nameBox}${left}</div><div class="dt-col">${tagBox}</div></div>${more ? `<div class="dt-grid dt-extra">${more}</div>` : ""}`
        : `<div class="dt-grid">${nameBox}${tagBox}${aboutBox}${extra}</div>`}</div>
    ${note || buttons ? `<div class="dt-foot">${note ? `<div class="muted dt-note">${note}</div>` : ""}${buttons ? `<div class="row dt-acts">${buttons}</div>` : ""}</div>` : ""}</section>`;
}
// (2026-12-26, owner: the section looked "like it's part of the rest of the editing tools") Sets the Details section apart from the tools
// above it: everything before it in the window goes into one card of its own (.mk-tools), so the two stand on the page as two cards.
// modal() calls it for every window that has the section; the cover and watermark makers' pages are cards already.
function detailsApart(root) {
  const board = $(".dt-board", root), host = board?.parentElement;
  if (!host || board.previousElementSibling?.classList.contains("mk-tools")) return;
  const before = [];
  for (let el = board; el && el !== root; el = el.parentElement) before.unshift(...[...el.parentElement.children].slice(0, [...el.parentElement.children].indexOf(el)));
  if (!before.length) return;
  const tools = document.createElement("div");
  tools.className = "mk-tools"; host.prepend(tools); tools.append(...before);
  host.classList.add("mk");
}
const detailsOwn = (root, tags) => { const board = root && $(".dt-board", root); if (board) tagsOwn(board, tags); };
function detailsOf(root) {
  const v = (q) => ($(`.dt-board ${q}`, root)?.value || "").trim();
  return { name: v(".dt-name"), tags: v('input[type=hidden][name="tags"]').split(",").map((t) => t.trim()).filter(Boolean), about: v(".dt-about") };
}
async function keepDetails(kind, item, d, { always = [], edit = false } = {}) {
  const tags = [...new Set([...always, ...(edit ? [] : item.tags || []), ...d.tags])].slice(0, studioLimit("tags"));   // (always first: never the ones cut off)
  if (!edit && !d.tags.length && !always.length && !d.about) return true;
  try { await call("POST", `${kind}/${item.id}`, { tags: tags.join(", "), ...(d.about || edit ? { description: d.about } : {}) }); item.tags = tags; return true; }
  catch { showError(`“${item.name || "It"}” was saved, but its tags and description couldn't be set. Add them with ✎ Edit in the library.`); return false; }
}
