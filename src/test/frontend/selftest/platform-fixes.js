// Page checks: the platform-wide bug fixes (2026-12-17, the owner). Accuracy scores and source tags on the Catalog's
// pages, the search box's cursor, pop-ups that stop their sound, Home's + New video, the background blur, the play area
// of Catalog → Templates (also on the Motion effects and Explainer blocks pages) and the top bar's "?" on every page.
import { wait, stand } from "./helpers.js";

export default async function (check) {
  await check("the page's own window.open is the browser's (the cover maker's open() no longer takes its name)", () => /\[native code\]/.test(Function.prototype.toString.call(window.open)) || String(window.open).slice(0, 80));

  // ---- accuracy scores (catalog/accuracy.js; the studio's catalog/Accuracy.java does the same sums)
  await check("a score is put on 0 to 100: by its own scale, else by its size", () => {
    const got = [accPercent({ score: 0.8 }), accPercent({ score: 7 }), accPercent({ score: 64 }), accPercent({ score: 3, scale: "1-5" }), accPercent({ score: 4, scale: "5" }), accPercent({ score: 9, invalid: true }), accPercent({ score: 500 })];
    return JSON.stringify(got) === JSON.stringify([80, 70, 64, 50, 80, null, null]) || JSON.stringify(got);
  });
  await check("the accuracy is the average by default; a formula can take the user's own scores, the lowest, or either", () => {
    const x = { accuracy: [{ score: 0.9, by: "user" }, { score: 6, by: "vision" }, { score: 0.3, by: "clip", invalid: true }] };
    const got = [accValue(x, ""), accValue(x, "min"), accValue(x, "user"), accValue(x, "scorers"), accValue(x, 'either(by("none"), 42)'), accValue({ accuracy: [] }, "")];
    return JSON.stringify(got) === JSON.stringify([75, 60, 90, 60, 42, null]) || JSON.stringify(got);
  });
  await check("a formula that isn't understood says so in plain words, before it is saved", () => /Formula/.test(accCheck("avg +")) && accCheck("(avg + user) / 2") === null || accCheck("avg +"));
  await check("source tags are general names, several per item, and an old single source still counts as one", () => {
    const got = [srcTagsOf({ sources: ["Commons: File:Cat.jpg", "lottie", "commons"] }), srcTagsOf({ source: "upload" }), srcTagsOf({})];
    return JSON.stringify(got) === JSON.stringify([["wikimedia commons", "lottiefiles"], ["uploaded"], []]) || JSON.stringify(got);
  });

  // ---- the search box keeps its cursor while the list is drawn again (a space made it jump to the end)
  await check("typing a space in a search box leaves the cursor where it was", async () => {
    const holder = document.createElement("div"); document.body.appendChild(holder);
    const draw = () => { holder.innerHTML = `<input class="f-q" data-q="selftest-q" value="${esc(SEARCH["selftest-q"] || "")}">`; };
    try {
      SEARCH["selftest-q"] = "red car"; draw(); wireSearch("selftest-q", () => { draw(); wireSearch("selftest-q", draw); });
      const box = $(".f-q", holder); box.focus(); box.value = "red  car"; box.setSelectionRange(4, 4);
      box.dispatchEvent(new Event("input", { bubbles: true }));
      box.dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", bubbles: true }));   // (2026-12-18) a search runs on Enter
      await wait(320);
      const now = $(".f-q", holder);
      return now !== box && document.activeElement === now && now.selectionStart === 4 && now.value === "red  car" || JSON.stringify([now === box, document.activeElement === now, now.selectionStart, now.value]);
    } finally { holder.remove(); delete SEARCH["selftest-q"]; }
  });

  // ---- a pop-up that closes stops what it plays (Catalog → Audios kept playing)
  await check("closing a pop-up pauses its audio", async () => {
    let paused = false;
    modal(`<h2>Sound</h2><audio src="data:audio/wav;base64,"></audio><button value="cancel">Close</button>`, () => true, { nodirty: true });
    const a = $("#modal-body audio"); a.pause = () => { paused = true; };
    // (review 2026-12-23) Closed the way the × button and Esc close it, through the studio's own closeModal, rather than
    // calling the dialog's close() straight. Measured: Chrome does not always deliver the dialog's "close" event here
    // (instrumented over six runs: eventFired false on every failing one, with the dialog shut and still in the page), so
    // a check that waits for that event failed about half the time, on master as well. The studio no longer waits for it
    // either: closeModal and modal() stop the media themselves, and the event stays as a backstop.
    await closeModal();
    for (let i = 0; i < 60 && !paused; i++) await wait(25);
    return paused || JSON.stringify({ open: $("#modal").open, audio: !!a.isConnected });
  });

  // ---- (review 2026-12-23) a pop-up closed just before the next one opens still stops its sound
  await check("a pop-up that closes as another opens still pauses its audio", async () => {
    let paused = false;
    modal(`<h2>Sound</h2><audio src="data:audio/wav;base64,"></audio><button value="cancel">Close</button>`, () => true, { nodirty: true });
    const a = $("#modal-body audio"); a.pause = () => { paused = true; };
    // close it and draw the next one straight away: the first one's "close" event arrives with the second already open,
    // and the handler leaves the media alone then, so the sound used to carry on under the new pop-up
    $("#modal").close();
    modal(`<h2>Another</h2><button value="cancel">Close</button>`, () => true, { nodirty: true });
    for (let i = 0; i < 60 && !paused; i++) await wait(25);
    const was = paused;
    await closeModal();
    return was || "the first pop-up's audio kept playing under the second";
  });

  // ---- Home's + New video asks which project when there are several (it opened the first one, which looked random)
  await check("+ New video with two projects asks which one; with one it goes straight to it", async () => {
    const asked = [];
    const back = stand(["newVideoDialog"], [(p) => { asked.push(p.id); }]), was = S.projects;
    try {
      S.projects = [{ id: "p-selftest-1", name: "One" }, { id: "p-selftest-2", name: "Two" }];
      homeNewVideo(); await wait(20);
      const options = $$("#modal-body .hn-project option").length;
      if ($("#modal").open) $("#modal").close();
      S.projects = [{ id: "p-selftest-1", name: "One" }];
      homeNewVideo(); await wait(20);
      return options === 2 && asked.join() === "p-selftest-1" || JSON.stringify({ options, asked });
    } finally { back(); S.projects = was; if ($("#modal").open) $("#modal").close(); }
  });

  // ---- the background blur is measured against the picture's width, so it looks the same on every shape
  await check("the background blur at its default is 8 out of 100, a soft blur (it was about 6 times stronger on vertical videos)", () => {
    const f = bgBlurFilter((part, key, d) => d);
    return f === "blur(0.741cqw) brightness(0.75)" || f;
  });

  // ---- the play area that Templates, Template blocks, Motion effects and Explainer blocks share
  await check("a card plays in the play area, and pressing it again stops it", async () => {
    const holder = document.createElement("div"); holder.innerHTML = playAreaHtml() + `<div class="tp-card" tabindex="0">${PLAY_BTN} Card</div>`;
    document.body.appendChild(holder);
    try {
      const pa = wirePlayArea(holder), card = $(".tp-card", holder);
      pa.wire(card, "selftest:card", "Card", (stage) => { stage.innerHTML = "<i class='selftest-played'></i>"; });
      card.click();
      const on = card.classList.contains("playing") && !!$(".selftest-played", holder) && TP_PLAYING === "selftest:card" && !$(".tp-play-stop", holder).hidden;
      card.click();
      const off = !card.classList.contains("playing") && !$(".selftest-played", holder) && TP_PLAYING === "";
      return on && off || JSON.stringify({ on, off });
    } finally { holder.remove(); TP_PLAYING = ""; }
  });
  await check("Catalog → Templates → Motion effects and Explainer blocks show cards and the play area, like Template blocks", async () => {
    const bad = [];
    for (const [tab, card, what] of [["motion-effects", "[data-mfx]", "Motion effects"], ["explainers", "[data-xb]", "Explainer blocks"]]) {
      if (!(tab === "explainers" ? ADDONS["explainer-blocks"] : TPL_ADDON_TABS[tab])) continue;   // the add-on isn't in this install
      go("templates", tab); await wait(400);
      const main = $("#main");
      if (!($(".tp-play", main) && $$(`.tp-card${card}`, main).length > 0)) bad.push(what + ": " + main.innerHTML.slice(0, 200));
    }
    return !bad.length || bad.join(" | ");
  });

  // ---- every page's "?" in the top bar says something
  await check("the top bar's ? has words on every page", async () => {
    const pages = [["home"], ["projects"], ["dashboards"], ["all"], ["templates"], ["templates", "videos"], ["autopilot"]];
    CATALOG_TABS.slice(0, 6).forEach(([k]) => pages.push([k]));
    const empty = [];
    for (const [a, b] of pages) {
      go(a, b || ""); await wait(250);
      const q = $("#topbar .help-i");
      if (!q || !String(q.dataset.help || "").trim()) empty.push(a + (b ? "/" + b : ""));
    }
    go("home"); await wait(200);
    return !empty.length || "no words on: " + empty.join(", ");
  });
}
