// Page checks: Add from catalog under a cards panel's Add (2026-12-15). The pickers and the server are stood in for.
import { wait, stand } from "./helpers.js";

export default async function (check) {
  const panel = (kind) => {
    const box = document.createElement("div");
    box.innerHTML = CARD_KINDS[kind].addCard;
    document.body.appendChild(box);
    return box;
  };
  const press = async (kind, setup, pick) => {   // wire a panel, press its Add from catalog, answer with `pick`; the calls made
    const box = panel(kind), calls = [], what = {};
    setup?.(box);
    const back = stand(["pickImage", "pickVideo", "call", "act", "toast"], [async (o) => { what.opts = o; return pick; }, async () => pick, async (m, p, b) => { calls.push([m, p, b]); return { id: "x-new" }; },
      async (label, run) => { what.label = label; await run(); }, () => {}]);
    try { wireCards(kind, box, "reels/r-test/" + (kind === "images" ? "images" : "videos"), [], "“Test”"); $(kind === "images" ? ".sa-cat" : ".va-cat", box).click(); await wait(60); }
    finally { back(); box.remove(); }
    return { calls, what };
  };
  const keep = { images: S.images, videos: S.videos };
  const img = (id, tags, extra = {}) => ({ id, name: id, url: "user-data/x.png", tags, ...extra });
  try {
    S.images = [img("img-p", ["place"]), img("img-c", ["character"], { rig: ["head"] }), img("img-u", [])];
    S.videos = [{ id: "vid-1", name: "Waves", duration: 3 }];
    await check("Add from catalog is one button under Add, on image cards and video cards", () => {
      const a = panel("images"), v = panel("videos"), ok = $(".sa-go + .sa-cat", a) && $(".va-go + .va-cat", v) && $(".sa-cat", a).textContent === "Add from catalog";
      a.remove(); v.remove();
      return ok || "the button is missing or not right under Add";
    });
    await check("a picture is asked for by from_image, with the kind chosen, nothing else when nothing was typed", async () => {
      const r = await press("images", (b) => { $(".sa-kind", b).value = "place"; }, "img-p");
      return r.what.opts.kind === "place" && JSON.stringify(r.calls) === JSON.stringify([["POST", "reels/r-test/images", { from_image: "img-p", kind: "place" }]]) || JSON.stringify(r);
    });
    await check("a typed name goes with it, and a variant of the picture is passed on", async () => {
      const r = await press("images", (b) => { $(".sa-name", b).value = "Temple square"; $(".sa-kind", b).value = "place"; }, "img-p~v-night");
      return JSON.stringify(r.calls[0][2]) === JSON.stringify({ from_image: "img-p", variant: "v-night", name: "Temple square", kind: "place" }) || JSON.stringify(r.calls);
    });
    await check("a picture tagged as another kind leaves its kind to the server; an untagged one takes the kind chosen", async () => {
      const a = await press("images", (b) => { $(".sa-kind", b).value = "thing"; }, "img-c"), u = await press("images", (b) => { $(".sa-kind", b).value = "thing"; }, "img-u");
      return !("kind" in a.calls[0][2]) && u.calls[0][2].kind === "thing" || JSON.stringify([a.calls, u.calls]);
    });
    await check("closing the picker adds nothing", async () => {
      const r = await press("images", null, null);
      return r.calls.length === 0 && !r.what.label || JSON.stringify(r);
    });
    await check("a video card is asked for by from_video", async () => {
      const r = await press("videos", (b) => { $(".va-name", b).value = "Sea"; }, "vid-1");
      return JSON.stringify(r.calls) === JSON.stringify([["POST", "reels/r-test/videos", { from_video: "vid-1", name: "Sea" }]]) || JSON.stringify(r.calls);
    });
    await check("it is one undo step: the added card is taken off again", async () => {
      const box = panel("images"), calls = [], steps = {};
      const back = stand(["pickImage", "call", "act", "toast"], [async () => "img-p", async (m, p, b) => { calls.push([m, p]); return { id: "s-9" }; },
        async (label, run, undo) => { steps.label = label; await run(); await undo(); }, () => {}]);
      try { wireCards("images", box, "projects/p-test/images", [], "the project"); $(".sa-cat", box).click(); await wait(60); } finally { back(); box.remove(); }
      return JSON.stringify(calls) === JSON.stringify([["POST", "projects/p-test/images"], ["DELETE", "projects/p-test/images/s-9"]]) && /from the catalog/.test(steps.label) || JSON.stringify([calls, steps]);
    });
  } finally { S.images = keep.images; S.videos = keep.videos; }
}
