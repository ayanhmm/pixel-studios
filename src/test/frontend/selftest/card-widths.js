// Page checks: what is in a card stays in the card (2026-12-30, owner: "these card's contents are slipping out").
export default async function (check) {
  await check("image and video cards: a card with a variant menu and every button keeps them inside, however narrow", () => {
    const bad = [], was = S.images, host = document.createElement("div");
    try {
      S.images = [{ id: "zz-pic", name: "A small girl in a long white frock", kind: "image", tags: [], variants: [{ id: "v1", name: "Seen from the back, in the rain" }] }];
      host.innerHTML = cardsPanel("images", [{ id: "zz1", name: "A small girl in a long white frock", kind: "character", library: "zz-pic", notes: "x" }], { reelId: "r-zz" })
        + cardsPanel("videos", [{ id: "zz2", name: "Clouds over a very wide sea", notes: "x" }], { reelId: "r-zz" });
      document.querySelector("#main").append(host);
      if (!host.querySelector(".sc-var")) bad.push("no variant menu to try");
      for (const w of [190, 260, 700]) {
        host.style.width = `${w}px`;
        for (const c of host.querySelectorAll(".story-card")) {
          const edge = c.getBoundingClientRect().right;
          for (const x of c.querySelectorAll("*")) if (x.getBoundingClientRect().right > edge + 1) { bad.push(`${w}px: ${x.className || x.tagName} hangs over`); break; }
        }
      }
    } finally { S.images = was; host.remove(); }
    return !bad.length || bad.join("; ");
  });
}
