// Page checks (2026-12-29): the waiting lines of work on the Compiling page (a box per connection, grouped by where it
// works, Pause and Resume, a job's menu and time left, the Failed tab's Try again), a picture card's state in its line,
// and the Videos icon's mark while a line works. Cut-outs: Clean after removal (off at first, remembered), Clean up on each
// cut-out (Before and After, Show on, Strength, Save, Back to the uncleaned version), the switch in a card's settings.
export default async function (check) {
  const keep = { q: QUEUES, jobs: BUILDS.jobs, failed: BUILDS.failed, tab: COMPILING_TAB };
  const job = (id, name, state, extra = {}) => ({ id, name, state, kind: "card-picture", of: "r-none", title: "A video", link: "/p/r-none", ...extra });
  try {
    await check("the Ongoing tab has a box for each connection, grouped by where it works, a paused one kept with its jobs", () => {
      BUILDS.jobs = [];
      QUEUES = { busy: true, failed: [], queues: [
        { id: "m-paint", name: "My painter", where: "mac", paused: true, runs: 2, took_ms: 240000, jobs: [job("pic-r-x-a", "Ann", "queued"), job("pic-r-x-b", "Bo", "queued")] },
        { id: "wikimedia-commons", name: "Wikimedia Commons", where: "online", runs: 0, took_ms: 0, jobs: [job("pic-r-x-c", "Moon", "running", { started_ms: Date.now() })] },
        { id: "m-other", name: "Other painter", where: "mac", runs: 0, took_ms: 0, jobs: [job("pic-r-x-d", "Dee", "waiting", { reason: "Waiting for voices" })] }] };
      const box = document.createElement("div"); box.innerHTML = ongoingList();
      const groups = [...box.querySelectorAll(".q-group")], heads = groups.map((g) => g.querySelector("h3").textContent);
      const paint = box.querySelector('section[aria-label="My painter"]'), other = box.querySelector('section[aria-label="Other painter"]');
      return (heads.join("|") === "On this Mac, one at a time|Online, can run at the same time" && groups[0].querySelectorAll("section").length === 2
        && paint.querySelector(".q-pause").textContent === "Resume" && paint.querySelectorAll(".q-job").length === 2 && /about 2 min left/.test(paint.textContent) && /about 4 min left/.test(paint.textContent)
        && other.querySelector(".q-pause").textContent === "Pause" && /Waiting for voices/.test(other.querySelector(".q-head").textContent)
        && !/\d/.test(heads.join("")) && box.querySelector(".q-menu summary").getAttribute("aria-label") === "More for Ann") || box.innerHTML.slice(0, 600);
    });

    await check("a job's menu has Move to front, Skip and Open the video, and one being made has no Move to front", () => {
      const box = document.createElement("div"); box.innerHTML = ongoingList();
      const acts = (n) => [...box.querySelectorAll(`details[data-job="${n}"] .q-menu-list > *`)].map((b) => b.textContent.trim()).join("|");
      return (acts("pic-r-x-a") === "Move to front|Skip|Open the video" && acts("pic-r-x-c") === "Skip|Open the video") || [acts("pic-r-x-a"), acts("pic-r-x-c")].join(" / ");
    });

    await check("the Failed tab shows a failed picture's reason and Try again, also when no compile failed", () => {
      QUEUES = { ...QUEUES, failed: [job("pic-r-x-e", "Eve", "failed", { reason: "the painter ran out of memory" })] };
      BUILDS.failed = []; COMPILING_TAB = "failed";
      const box = document.createElement("div"); box.innerHTML = compilingPart();
      return (/the painter ran out of memory/.test(box.textContent) && box.querySelector('.q-act[data-act="retry"]')?.textContent === "Try again" && !/Nothing has failed/.test(box.textContent)) || box.innerHTML.slice(0, 400);
    });

    await check("a picture card says where its picture stands: waiting, being made, ready for your OK, failed", () => {
      const x = (id, gen) => ({ id, name: id, kind: "character", gen: { prompt: "p", via: "m-paint", ...gen } }), o = { reelId: "x" };
      const say = (c) => { const d = document.createElement("div"); d.innerHTML = cardQueueBadge(c, o); return d.textContent; };
      QUEUES.queues[0].jobs[0].state = "running";
      return (say(x("a")) === "being made" && say(x("b")) === "waiting" && say(x("e")) === "failed" && say(x("z", { pending: { file: "m.png" } })) === "ready for your OK" && say(x("y")) === "" && cardQueueBadge({ id: "a" }, o) === "")
        || [say(x("a")), say(x("b")), say(x("e")), say(x("z", { pending: {} }))].join("|");
    });

    await check("the Videos icon has a small mark, and says so to a screen reader, only while a line works", () => {
      const a = document.querySelector('#rail-nav [data-nav="all"]');
      if (!a) return true;   // no left menu in this page
      QUEUES.busy = true; queueMark();
      const on = a.classList.contains("q-working") && /being got/.test(a.getAttribute("aria-label"));
      QUEUES.busy = false; queueMark();
      return (on && !a.classList.contains("q-working") && a.getAttribute("aria-label") === "Videos" && !/\d/.test(a.textContent)) || a.outerHTML.slice(0, 300);
    });

    const pic = { id: "i-cc", name: "Fox", kind: "picture", url: "user-data/media/images/library/fox.png", variants: [
      { id: "v-raw", name: "No background", cutout_by: "lm-x", url: "user-data/media/images/library/fox-nb.png", created: "2026-12-29T09:00:00Z" },
      { id: "v-done", name: "No background 2", cutout_by: "lm-x", url: "user-data/media/images/library/fox-nb2-c.png", uncleaned: "media/images/library/fox-nb2.png", cleaned: { strength: 70 }, created: "2026-12-29T09:10:00Z" },
      { id: "v-red", name: "Red", url: "user-data/media/images/library/fox-red.png" }] };
    const keepCall = window.call, keepStore = store.get("pixelstudios-cut-clean"), asked = [];
    window.call = (m, path, body) => { asked.push([m, path, body]); return Promise.resolve(body?.preview ? { url: "data:image/png;base64,AAAA", opened: 2, specks: 1, edges: true } : { image: { ...pic, variants: pic.variants.map((v) => v.id === body?.variant ? { ...v, cleaned: { strength: body.strength } } : v) } }); };
    try {
      await check("the Background tab has Clean after removal, off at first, and Clean up on each cut-out only", () => {
        store.drop("pixelstudios-cut-clean");
        const box = document.createElement("div"); box.innerHTML = cutoutPanel(pic);
        const sw = box.querySelector(".cut-clean-sw"), ups = [...box.querySelectorAll(".cut-clean")].map((b) => b.dataset.variant).join(",");
        return (!S.sites?.length || !sw || (!sw.checked && sw.getAttribute("role") === "switch" && /Clean after removal/.test(sw.parentElement.textContent)))
          && ups === "v-raw,v-done" && box.querySelector('.cut-clean[data-variant="v-raw"]').getAttribute("aria-label") === "Clean up No background" || box.innerHTML.slice(0, 500);
      });
      await check("Clean up shows Before and After, Show on, Strength, and a look is asked for, not saved", async () => {
        const box = document.createElement("div"); box.innerHTML = `<div class="cut-have-box">${cutHave(pic.variants.filter((y) => y.cutout_by))}</div>`; document.body.append(box);
        asked.length = 0;
        cleanCutoutView(box, pic, "v-done", () => {});
        await new Promise((r) => setTimeout(r, 0));
        const root = box.querySelector(".cut-cleaning"), shows = [...root.querySelectorAll('input[name="cc-show"]')].map((i) => i.value).join(",");
        const ok = root.querySelector(".cc-before").getAttribute("src") === "/user-data/media/images/library/fox-nb2.png" && root.querySelector(".cc-after").getAttribute("src").startsWith("data:")
          && shows.startsWith("dark,light") && root.querySelector(".cc-strength").value === "70" && root.querySelector(".cc-undo") && /opened 2 gaps, took away a speck, softened the edge/.test(root.querySelector(".cc-note").textContent)
          && asked.length === 1 && asked[0][1] === "images/i-cc/cutout/clean" && asked[0][2].preview === true && asked[0][2].variant === "v-done";
        root.querySelector('input[value="light"]').checked = true; root.querySelector('input[value="light"]').dispatchEvent(new Event("change", { bubbles: true }));
        const light = [...root.querySelectorAll(".cc-view")].every((v) => v.classList.contains("cc-light"));
        box.remove();
        return (ok && light) || [shows, asked.length, root.querySelector(".cc-note").textContent, root.innerHTML.slice(0, 300)].join(" / ");
      });
      await check("Save keeps it as the same variant at the chosen strength; an uncleaned one has no Back button", async () => {
        const box = document.createElement("div"); box.innerHTML = `<div class="cut-have-box">${cutHave(pic.variants.filter((y) => y.cutout_by))}</div>`; document.body.append(box);
        let saved = null;
        cleanCutoutView(box, pic, "v-raw", (im) => { saved = im; });
        const root = box.querySelector(".cut-cleaning"), noUndo = !root.querySelector(".cc-undo");
        root.querySelector(".cc-strength").value = "80"; asked.length = 0;
        root.querySelector(".cc-save").click();
        await new Promise((r) => setTimeout(r, 0));
        box.remove();
        return (noUndo && asked.length === 1 && !asked[0][2].preview && asked[0][2].strength === 80 && asked[0][2].variant === "v-raw" && saved?.variants.find((v) => v.id === "v-raw").cleaned.strength === 80 && !box.querySelector(".cut-cleaning")) || JSON.stringify(asked);
      });
      await check("Erase and Bring back: a brush, its size, zoom and Undo; drawing keeps the strength, and Save sends the drawn picture", async () => {
        const box = document.createElement("div"); box.innerHTML = `<div class="cut-have-box">${cutHave(pic.variants.filter((y) => y.cutout_by))}</div>`; document.body.append(box);
        cleanCutoutView(box, pic, "v-raw", () => {});
        const root = box.querySelector(".cut-cleaning");
        const controls = [...root.querySelectorAll('input[name="cc-brush"]')].map((i) => i.value).join(",") === ",erase,back" && root.querySelector(".cc-size") && root.querySelector(".cc-zoom") && root.querySelector(".cc-brush-undo").disabled;
        const g = document.createElement("canvas").getContext?.("2d");
        const loads = g && await new Promise((ok) => { const i = new Image(); i.onload = () => ok(true); i.onerror = () => ok(false); setTimeout(() => ok(false), 800); i.src = document.createElement("canvas").toDataURL(); });
        if (!loads) { box.remove(); return controls || root.innerHTML.slice(0, 300); }   // pictures aren't drawn in this page: the controls only
        const keepFull = window.call, png = (() => { const c = document.createElement("canvas"); c.width = c.height = 20; const x = c.getContext("2d"); x.fillStyle = "#c00"; x.fillRect(0, 0, 20, 20); return c.toDataURL(); })();
        window.call = (m, path, body) => { asked.push([m, path, body]); return Promise.resolve(body instanceof Blob ? { image: pic } : { url: png, opened: 0, specks: 0, edges: false }); };
        try {
          const erase = root.querySelector('input[value="erase"]'); erase.checked = true; erase.dispatchEvent(new Event("change", { bubbles: true }));
          for (let i = 0; i < 40 && !root.querySelector(".cc-canvas"); i++) await new Promise((r) => setTimeout(r, 25));
          const cv = root.querySelector(".cc-canvas");
          if (!cv) return "no canvas after picking Erase";
          cv.getBoundingClientRect = () => ({ left: 0, top: 0, width: 20, height: 20 });
          const Ptr = window.PointerEvent || MouseEvent; cv.dispatchEvent(new Ptr("pointerdown", { pointerId: 1, clientX: 10, clientY: 10, bubbles: true })); cv.dispatchEvent(new Ptr("pointerup", { pointerId: 1, bubbles: true }));
          const kept = root.querySelector(".cc-strength").disabled && !root.querySelector(".cc-brush-undo").disabled && cv.getContext("2d").getImageData(10, 10, 1, 1).data[3] === 0;
          asked.length = 0; root.querySelector(".cc-save").click();
          for (let i = 0; i < 40 && !asked.length; i++) await new Promise((r) => setTimeout(r, 25));
          return (controls && kept && asked[0]?.[1].startsWith("images/i-cc/cutout/brushed?variant=v-raw&strength=") && asked[0][2] instanceof Blob) || JSON.stringify([controls, kept, asked.map((a) => a[1])]);
        } finally { window.call = keepFull; box.remove(); }
      });
      await check("a card's settings have Clean after removal under Remove its background with, off unless set", () => {
        const keepLm = S.local_models; S.local_models = [{ id: "lm-cut", name: "Remover", role: "cutout" }];
        try {
          const read = (set) => { const b = document.createElement("div"); b.innerHTML = genFields(set, "image", true); return [b.querySelector(".gen-cut-clean"), readGen(b)]; };
          const [offBox, off] = read({ prompt: "p", via: "", cutout: { via: "lm-cut" } }), [onBox, on] = read({ prompt: "p", via: "", cutout: { via: "lm-cut", clean: true } });
          return (!offBox.checked && JSON.stringify(off.cutout) === '{"via":"lm-cut"}' && onBox.checked && on.cutout.clean === true && /Clean after removal/.test(onBox.parentElement.textContent))
            || JSON.stringify([off.cutout, on.cutout]);
        } finally { S.local_models = keepLm; }
      });
    } finally {
      window.call = keepCall; if (keepStore == null) store.drop("pixelstudios-cut-clean"); else store.set("pixelstudios-cut-clean", keepStore);
    }
  } finally {
    QUEUES = keep.q; BUILDS.jobs = keep.jobs; BUILDS.failed = keep.failed; COMPILING_TAB = keep.tab; queueMark();
  }
}
