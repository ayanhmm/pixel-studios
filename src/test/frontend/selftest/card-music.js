// Page checks: an Audio card's track, its suggestions and whether it will be heard (2026-12-28).
export default async function (check) {
  await check("an Audio card's track: suggestions fit its mood and are never picked by themselves; a video's own music keeps it silent", () => {
    const bad = [], was = S.audio, calm = blockOf("calm"), host = document.createElement("div");
    const say = (v, r) => trackHeard({ mode: "scene", scene: () => [r, {}], st: { slots: {}, settings: {} }, base: { slots: {}, settings: {} } }, calm, v);
    try {
      S.audio = [{ id: "zz1", name: "Slow piano", kind: "music", tags: ["calm"] }, { id: "zz2", name: "War drums", kind: "music", tags: ["epic"] }, { id: "zz3", name: "Calm voice", kind: "voice" }];
      document.body.append(host);
      host.innerHTML = trackField(calm, "", "data-bs=track", false);
      const pick = host.querySelector("select"), fit = host.querySelector(".trk-fit");
      if (pick.value || !/Slow piano/.test(fit.textContent) || /War drums|Calm voice/.test(fit.textContent)) bad.push("the suggestions: " + fit.textContent);
      host.querySelector(".trk-use").click();
      if (pick.value !== "zz1" || !fit.hidden) bad.push("Use didn't pick it");
      if (!/Pick a track/.test(say({}, { music_from: "" })) || !/Heard under this scene/.test(say({ track: "zz1" }, { music_from: "" })) || !/Silent here/.test(say({ track: "zz1" }, { music_from: "background" }))) bad.push("whether it is heard");
      if (cardTrack(calm, { track: "gone" }) || cardTrack(blockOf("no-music"), { track: "zz1" })) bad.push("a track that can't play");
    } finally { S.audio = was; host.remove(); }
    return !bad.length || bad.join("; ");
  });
}
