// Pixel Studios page checks (code review 2026-12-02 #37). Loaded only when the page is opened with ?selftest=1: the
// test suite (src/test/run.sh, group page_checks) opens it in headless Chrome against its own test server and reads
// the result from <pre id="selftest-out">. It uses the page's own functions (static/js/), and changes no data.
import page_basics from "./page-basics.js";
import scene_drawing from "./scene-drawing.js";
import film_editor from "./film-editor.js";
import page_fixes from "./page-fixes.js";
import review_fixes from "./review-fixes.js";
import autopilot from "./autopilot.js";
import connections from "./connections.js";
import threeD from "./three-d.js";
import rigNames from "./rig-names.js";
import svgMovements from "./svg-movements.js";
import smooth from "./smooth.js";
import batchFixes from "./batch-fixes.js";
import lipSync from "./lip-sync.js";
import drawingMouths from "./drawing-mouths.js";
import catalogCards from "./catalog-cards.js";
import warnings from "./warnings.js";
import platformFixes from "./platform-fixes.js";
import platformFixes2 from "./platform-fixes-2.js";
import platformFixes3 from "./platform-fixes-3.js";
import platformFixes4 from "./platform-fixes-4.js";
import platformFixes5 from "./platform-fixes-5.js";
import platformFixes6 from "./platform-fixes-6.js";
import platformFixes7 from "./platform-fixes-7.js";
import memberMoments from "./member-moments.js";
import movementSuits from "./movement-suits.js";
import studioPacks from "./studio-packs.js";
import helpAndStaging from "./help-and-staging.js";
import developerTools from "./developer-tools.js";
import editorsInDepth from "./editors-in-depth.js";
import tabSymbols from "./tab-symbols.js";
import workshop from "./workshop.js";
import blockyMakers from "./blocky-makers.js";
import detailsAndWorlds from "./details-and-worlds.js";
import catalogButtons from "./catalog-buttons.js";
import settingsSections from "./settings-sections.js";
import makerLooks from "./maker-looks.js";
import editAndSettings from "./edit-and-settings.js";
import scenes3d from "./scenes-3d.js";
import scenes3dThings from "./scenes-3d-things.js";
import scenes3dMore from "./scenes-3d-more.js";
import picturesOn from "./pictures-on.js";
import words3d from "./words-3d.js";
import previews3d from "./previews-3d.js";
import lookingOver from "./looking-over.js";
import settledPage from "./settled-page.js";
import backAndFolders from "./back-and-folders.js";
import toyCharacters from "./toy-characters.js";
import windowsAbove from "./windows-above.js";
import usageNotes from "./usage-notes.js";
import catalogColumn from "./catalog-column.js";
import sceneTextCameraLayers from "./scene-text-camera-layers.js";
import overlayLook from "./overlay-look.js";
import cardMusic from "./card-music.js";
import devTestStudio from "./dev-test-studio.js";
import motion3d from "./motion-3d.js";
import surface3d from "./surface-3d.js";
import nature3d from "./nature-3d.js";
import styles3d from "./styles-3d.js";
import scenes3dSounds from "./scenes-3d-sounds.js";
import mediaFindChecks from "./media-find.js";
import fastPickers from "./fast-pickers.js";
import captionsAndSheet from "./captions-and-sheet.js";
import queuesAndCutOuts from "./queues-and-cut-outs.js";
import semanticIndex from "./semantic-index.js";
import colourThemes from "./colour-themes.js";
import cardWidths from "./card-widths.js";
import helpTexts from "./help-texts.js";
import { addressRoom, wait } from "./helpers.js";
const PART_AT = location.search;   // read now: a check moves to another page

export async function run() {
  const results = [];
  const check = async (name, fn) => {
    await addressRoom();
    window.selftestNow = `${results.length + 1}. ${name}`;   // which one is running, for finding one that hangs
    try { const v = await fn(); results.push({ name, ok: v === true, ...(v === true ? {} : { got: String(v) }) }); }
    catch (e) { results.push({ name, ok: false, got: String(e && e.stack || e) }); }
  };
  for (let i = 0; i < 100 && !(S.templates && document.querySelector("[data-nav]")); i++) await wait(100);   // the studio's state is in
  // (2027-01-01) and every add-on's scripts have loaded: a check that stands in for an add-on's function while its script is still
  // loading would put back "nothing" over the real one (the film editor's fePause, seen on GitHub's Linux run)
  for (let i = 0; i < 300 && !ADDON_LOAD.ready; i++) await wait(100);
  for (const area of [page_basics, scene_drawing, film_editor, page_fixes, review_fixes, autopilot, connections, threeD, rigNames, svgMovements, smooth, catalogCards, warnings, lipSync, drawingMouths, batchFixes, platformFixes, platformFixes2, platformFixes3, platformFixes4, platformFixes5, platformFixes6, platformFixes7, memberMoments, movementSuits, studioPacks, helpAndStaging, developerTools, editorsInDepth, tabSymbols, workshop, blockyMakers, detailsAndWorlds, catalogButtons, settingsSections, makerLooks, editAndSettings, scenes3d, scenes3dThings, scenes3dMore, picturesOn, words3d, previews3d, lookingOver, settledPage, toyCharacters, windowsAbove, usageNotes, catalogColumn, sceneTextCameraLayers, devTestStudio, motion3d, surface3d, nature3d, styles3d, backAndFolders, overlayLook, cardMusic, scenes3dSounds, mediaFindChecks, fastPickers, captionsAndSheet, queuesAndCutOuts, semanticIndex, cardWidths, colourThemes, helpTexts]) await area(check);

  const out = document.createElement("pre");
  out.id = "selftest-out";
  out.textContent = JSON.stringify(results);
  document.body.appendChild(out);
}
