// Page checks (2026-12-29): the waiting lines of work on the Compiling page (a box per connection, grouped by where it
// works, Pause and Resume, a job's menu and time left, the Failed tab's Try again), a picture card's state in its line,
// and the Videos icon's mark while a line works.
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
  } finally {
    QUEUES = keep.q; BUILDS.jobs = keep.jobs; BUILDS.failed = keep.failed; COMPILING_TAB = keep.tab; queueMark();
  }
}
