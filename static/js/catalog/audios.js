// ---- Catalog → Audios: your music and voiceovers (user-data/media/audio/). They play only when you press play.
const AUD_SORTS = { newest: ["Newest first", (a, b) => (b.created || "").localeCompare(a.created || "")], name: ["Name A–Z", (a, b) => a.name.localeCompare(b.name)],
  short: ["Shortest first", (a, b) => a.duration - b.duration], long: ["Longest first", (a, b) => b.duration - a.duration] };
const audKind = (a) => a.kind === "voice" ? ["🎙", "Voiceover"] : a.kind === "effect" ? ["🔊", "Sound effect"] : ["🎵", "Music"];
// Your audio as cards (the same files in Catalog → Audios): its kind, length, a play
// button (nothing loads until you press it), its licence and credit; ⋮ for the rest.
// A scene's voice made for a video (by the studio, or an agent: "<video> · scene n voice") is in the same list, tagged
// "scene voice"; searching a video's title finds its voices.
const isSceneVoice = (a) => a.kind === "voice" && (!!a.reel || / · scene \d+ voice$/.test(a.name || ""));
const sceneVoiceVideo = (a) => (a.reel && reelOf(a.reel)?.title) || String(a.name || "").replace(/ · scene \d+ voice$/, "") || "Other";
const AUD_AUTO = ["music", "sound effect", "voiceover", "scene voice", "openverse", "needs credit"];
const audTagsOf = (a) => [audKind(a)[1].toLowerCase(), ...(isSceneVoice(a) ? ["scene voice"] : []), ...srcTagsOf(a),
  ...(a.license && !["cc0", "pdm"].includes(a.license) ? ["needs credit"] : []), ...(a.tags || [])];
// What a word search reads of a sound (the studio reads the same: catalog/MediaFindText.java).
const audSearchText = (a) => [mediaText(a), a.note, a.license, ...audTagsOf(a), isSceneVoice(a) ? sceneVoiceVideo(a) : ""].join(" ");
let SHOW_HIDDEN_AUD = false, SHOW_HIDDEN_VID = false;   // Catalog → Audios / Videos: also the hidden ones
function audioLibrary() {
  const atab = mTab("audio"), every = (S.audio || []).filter((x) => inMTab("audio", atab, x)), hiddenN = every.filter((a) => a.hidden).length, everything = SHOW_HIDDEN_AUD ? every : every.filter((a) => !a.hidden), tf = tagFilter("aud", everything, audTagsOf), af = accFilter("aud", tf.list);
  const sort = AUD_SORTS[prefs.audsort] ? prefs.audsort : "newest";
  const list = byMeaning("aud", af.list) || byWords("aud", af.list, audSearchText).sort(AUD_SORTS[sort][1]);   // by meaning: closest first
  const card = (a) => { const [ic, kn] = audKind(a); return `<div class="au-card" data-aud="${esc(a.id)}">
      <div class="au-top"><button type="button" class="au-play" data-tip="Play" aria-label="Play">▶</button>
        <div class="grow" style="min-width:0"><div class="au-title" data-tip="${esc(a.name)}">${esc(a.name)}${a.hidden ? ` <span class="badge im-hid">hidden</span>` : ""}${meaningBadge("aud", a.id)}</div><div class="muted au-sub"><span data-ct="kind">${ic} ${kn} · </span><span data-ct="length">${secs(a.duration)} s</span> <span class="ct-wrap" data-ct="accuracy">${accBadge(af.valOf(a))}</span> ${alertBadge(a)}</div></div></div>
      ${(a.tags || []).length ? `<div class="au-tags" data-ct="tags">${a.tags.map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join("")}</div>` : ""}
      <div class="au-bar"><i></i></div>${ctWhen(a)}
      ${a.license ? `<div class="au-lic" data-ct="licence"><a class="badge ${a.license_warning ? "waiting" : "ready"}" href="${safeHref(a.license_url || "#")}" target="_blank" rel="noopener" data-tip="${esc(a.license_warning || (a.license === "by" ? "Fine for monetised videos; credit the creator" : "Fine for monetised videos, no credit needed"))}">${esc(licenceCode(a))}</a>
        <span class="muted">${a.creator ? `by ${esc(a.creator)}` : ""} · Openverse</span></div>` : `<div class="au-lic muted" data-ct="licence">${esc(a.note || "your file")}</div>`}
      ${(a.warnings || []).some((w) => w.kind === "Licence") ? `<div class="au-warn">⚠ ${esc(a.license_warning)}</div>` : ""}
      <div class="au-acts"><button type="button" class="ghost small icon-only au-studio" data-tip="${a.studio ? "Voice studio: open it again, with its takes and settings, to change and save as a new voiceover" : "Voice studio: edit the sound itself (trim, clean, pitch, autotune, effects…): saved as a new voiceover, this one stays"}" aria-label="Edit ${esc(a.name)} in the voice studio">🎙</button>${a.sfxr ? `<button type="button" class="ghost small icon-only au-sfxr" data-tip="Text: change its sfxr text it and save as a new sound effect (this one stays)" aria-label="Change the sound effect ${esc(a.name)} as text">📝</button>` : ""}${a.recipe ? `<button type="button" class="ghost small icon-only au-recipe" data-tip="Recipe: change its layers and save as a new sound effect (this one stays)" aria-label="Change the sound effect ${esc(a.name)}">🔊</button>` : ""}${a.music ? `<button type="button" class="ghost small icon-only au-bed" data-tip="Music bed: change its mood, key, tempo and instruments and save as a new music bed (this one stays)" aria-label="Change the music bed ${esc(a.name)}">🎼</button>` : ""}<button type="button" class="ghost small icon-only au-eq" data-tip="Equaliser: shape its sound (rumble, mud, presence, air) and save as a new audio (this one stays)" aria-label="Equalise ${esc(a.name)}">🎚</button><button type="button" class="ghost small icon-only au-edit" data-tip="Edit: details, accuracy score" aria-label="Edit ${esc(a.name)}">✎</button></div></div>`; };
  const pg = pageOf("aud", list), bar = pageBar("aud", pg, list.length);
  return `<div class="card nofold" id="aud-lib">${mTabsBar("audio")}<div class="row between" style="margin-top:10px"><h3>${atab ? esc(atab.name) : "Your audio"}</h3>
      <span class="row" style="gap:8px"><span class="muted" style="font-size:var(--size-small)" data-tip="${everything.length} file${everything.length === 1 ? "" : "s"}">${resultsCount(list.length)}</span>
        <button type="button" class="small" id="au-add" data-tip="Upload audio files, or find free music and sounds in Online libraries">＋ Add audio</button></span></div>
    <div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap"><span class="grow"></span><label class="check" style="margin:0" data-tip="Also show the hidden sounds"><input type="checkbox" role="switch" id="au-hidden" ${SHOW_HIDDEN_AUD ? "checked" : ""}> Show hidden${hiddenN ? ` (${hiddenN})` : ""}</label>${searchBox("aud", "Search names, descriptions, aliases, tags…")}${meaningToggle("aud")}
      <select class="au-sort" aria-label="Sort" style="width:auto">${Object.entries(AUD_SORTS).map(([k, [l]]) => `<option value="${k}" ${k === sort ? "selected" : ""}>${l}</option>`).join("")}</select></div>
    <span class="muted" id="au-note" style="font-size:var(--size-small)"></span>${meaningNote("aud")}${wordsNote("aud")}
    ${tf.html}${af.html}
    ${everything.length ? `<div data-pg-anchor="aud"></div>${bar}<div class="card-grid au-grid" data-ct-page="audio">${pg.items.map(card).join("") || emptyBox()}</div>${bar}`
      : `<div class="empty">No audio yet. Press ＋ to add music you may use or a voiceover, or find free ones in Online libraries.</div>`}</div>`;
}
// A catalog sound's address (its url is relative, e.g. audios/x.mp3). A voice file under user-data uses imgUrl.
const audUrl = (a) => "/" + String(a.url).replace(/^\//, "").split("/").map(encodeURIComponent).join("/");
// The one sound being listened to anywhere (catalog, pickers, a video's sounds, a scene's voice, search previews): one
// at a time, loaded only when played and let go when it ends. playToggle(id, url, o) plays it, or pauses it when that
// id is already playing. o: btn (shows ⏸ or o.icon while playing, ▶ otherwise), group (buttons set back to ▶ first),
// volume (0–100), drop (stopping lets go instead of pausing), tag (for listenStop), fail (the toast), and hooks
// play(), stop(ended), time(audio).
const LISTEN = { audio: null, id: "", tag: "", off: null, inModal: false };   // inModal: played from a pop-up (closing it stops it)
function listenStop(tag) {
  if (tag && LISTEN.tag !== tag) return;
  const { audio, off } = LISTEN;
  Object.assign(LISTEN, { audio: null, id: "", tag: "", off: null, inModal: false });
  dropMedia(audio); off?.(false);   // let go, so only the one being played is ever loaded
}
function playToggle(id, url, o = {}) {
  if (LISTEN.audio && LISTEN.id === id && !LISTEN.audio.paused) { if (o.drop) listenStop(); else LISTEN.audio.pause(); return; }
  listenStop();
  const au = new Audio(url), b = o.btn;
  const off = (ended) => { if (b) b.textContent = "▶"; o.stop?.(ended); };
  Object.assign(LISTEN, { audio: au, id, tag: o.tag || "", off, inModal: !!b?.closest?.("#modal") });
  if (o.volume != null) au.volume = Math.min(1, o.volume / 100);
  if (o.time) au.ontimeupdate = () => o.time(au);
  au.onplay = () => { (o.group || []).forEach((x) => { x.textContent = "▶"; }); if (b) b.textContent = o.icon || "⏸"; o.play?.(); };
  au.onpause = () => { if (LISTEN.audio === au) off(false); };
  au.onended = () => { if (LISTEN.audio !== au) return; Object.assign(LISTEN, { audio: null, id: "", tag: "", off: null, inModal: false }); off(true); dropMedia(au); };
  au.play().catch(() => toast(o.fail || "Couldn't play it"));
  return au;
}
function wireAudioLibrary() {
  const again = () => { listenStop(); delete PG.aud; render(); };   // a new tag, search or order starts at page 1
  wireTagFilter("aud", again);
  wireAccFilter("aud", again);
  wireSearch("aud", again);
  wireMeaning("aud", again);
  wireWords("aud", again);
  $("#au-hidden")?.addEventListener("change", (e) => { SHOW_HIDDEN_AUD = e.target.checked; again(); });
  $(".au-sort")?.addEventListener("change", (e) => { prefs.audsort = e.target.value; savePrefs(); again(); });
  wirePageBars($("#aud-lib"), () => { listenStop(); render(); });
  $("#au-add").onclick = () => addDialog("audio");
  wireMTabs("audio", () => { listenStop(); render(); });
  $$(".au-card").forEach((card) => {
    const id = card.dataset.aud, a = audioOf(id);
    const bar = $(".au-bar i", card);
    $(".au-play", card).onclick = (e) => playToggle(id, audUrl(a), { btn: e.currentTarget, group: $$(".au-play"),   // one at a time; the file loads only now
      time: (au) => { bar.style.width = (au.currentTime / (au.duration || a.duration || 1) * 100) + "%"; },
      play: () => card.classList.add("playing"), stop: (ended) => { card.classList.remove("playing"); if (ended) bar.style.width = "0"; } });
    $(".au-edit", card).onclick = () => mediaEdit("audio", id);
    $(".au-sfxr", card)?.addEventListener("click", () => needAddOn("voice-studio")?.sfxr({ start: a.sfxr, name: `${short(a.name, 60)} (changed)`, title: `(a new sound; “${short(a.name, 40)}” stays)`, saved: () => refresh(true) }));   // (2026-12-09)
    $(".au-recipe", card)?.addEventListener("click", () => needAddOn("voice-studio")?.sfx({ start: a.recipe, name: `${short(a.name, 60)} (changed)`, title: `(a new sound; “${short(a.name, 40)}” stays)`, saved: () => refresh(true) }));   // (2026-12-09)
    $(".au-bed", card)?.addEventListener("click", () => needAddOn("voice-studio")?.music({ start: a.music, name: `${short(a.name, 60)} (changed)`, title: `(a new bed; “${short(a.name, 40)}” stays)`, saved: () => refresh(true) }));   // (2026-12-09)
    $(".au-eq", card)?.addEventListener("click", () => needAddOn("voice-studio")?.eq({ audio: a.id, start: a.equalised?.id, saved: () => refresh(true) }));   // (2026-12-18) the voice studio's equaliser
    $(".au-studio", card).onclick = () => needAddOn("voice-studio")?.open({ title: `“${short(a.name, 50)}” (a new voiceover; this one stays)`, script: "", target: null,
      name: `${short(a.name, 60)} (edited)`, start: [{ audio: a.id }], saved: () => refresh(true) });   // (2026-12-02)
  });
}
// A licence code and its version as shown (your audio carries them too, whichever open APIs are installed).
const licenceCode = (x) => `${String(x.license || "").toUpperCase()}${x.license_version && x.license !== "cc0" && x.license !== "pdm" ? " " + x.license_version : ""}`;
// An animation that shows next to nothing for a good part of its loop (it draws in, then vanishes): flagged, with the fix.
const blankNote = (x) => x.fit?.blank >= 0.25 ? ` <span class="badge waiting" data-tip="It shows next to nothing for about ${Math.round(x.fit.blank * 100)}% of its loop (it draws in, then vanishes). In a scene, set the Things block's “Animations play” to once or still.">⚠ blank ${Math.round(x.fit.blank * 100)}% of its loop</span>` : "";
// The Lottie player (lottie-web's light build, MIT, in static/vendor/lottie/: never runs code from a file), loaded once.
let LOTTIE_LIB = null;
const loadLottie = () => LOTTIE_LIB || (LOTTIE_LIB = new Promise((ok, no) => {
  const sc = Object.assign(document.createElement("script"), { src: "/vendor/lottie/lottie_light.min.js" });
  sc.onload = () => ok(window.lottie); sc.onerror = () => { LOTTIE_LIB = null; no(new Error("The Lottie player didn't load")); };
  document.head.appendChild(sc);
}));
const LOTTIE_DATA = {};   // animation files, fetched once
const lottieData = (url) => LOTTIE_DATA[url] || (LOTTIE_DATA[url] = fetch(url).then((r) => r.ok ? r.json() : null).catch(() => null));
// The animation file of a picture that's a saved animation (by its address), or "".
const lottieOf = (u) => { const k = String(typeof u === "object" ? u?.url || "" : u || "").replace(/^\//, ""); const x = k && (S.images || []).find((y) => y.lottie_url && y.url === k); return x ? "/" + x.lottie_url : ""; };
// An animation that grows in or shrinks away (its measured steady part, data-seg "from,to" as parts of its loop): looping,
// it plays only that part; once, it grows in and stops full instead of on an empty last frame. Still is unchanged (its
// fullest moment). Frames are then counted from the part's start, which the renderer follows too. Runs in renders.
function lottieSteady(a, el, how) {
  var seg = (el.getAttribute("data-seg") || "").split(",").map(Number), n = a.totalFrames;
  if (seg.length !== 2 || !(seg[1] > seg[0]) || !n || how === "still") return false;
  var to = Math.min(n, Math.ceil(seg[1] * n) + 1);
  a.setSegment(how === "loop" ? Math.floor(seg[0] * n) : 0, to);
  return true;
}
// Many animations paint their own background: a shape as big as the whole frame. A thing sits on the scene, so such a
// shape is hidden once the animation is drawn (the same code runs in previews and inside renders).
function lottieNoBackground(a) {
  var once = function () {   // false while it can't be measured yet (not laid out): then it tries again on the next frame
    var svg = a.renderer && a.renderer.svgElement; if (!svg) return false;
    var W = svg.clientWidth, H = svg.clientHeight; if (!W || !H) return false;   // its own size, whatever the scene's transforms are
    svg.querySelectorAll("path").forEach(function (p) {   // filled or only outlined: a background's border goes too
      var bb, m;
      try { bb = p.getBBox(); m = p.getCTM(); } catch (e) { return; }
      if (!m) return;
      var xs = [], ys = [];
      [[bb.x, bb.y], [bb.x + bb.width, bb.y], [bb.x, bb.y + bb.height], [bb.x + bb.width, bb.y + bb.height]].forEach(function (c) { xs.push(m.a * c[0] + m.c * c[1] + m.e); ys.push(m.b * c[0] + m.d * c[1] + m.f); });
      var w = Math.max.apply(null, xs) - Math.min.apply(null, xs), h = Math.max.apply(null, ys) - Math.min.apply(null, ys);
      if (w >= W * 0.97 && h >= H * 0.97) p.style.display = "none";
    });
    return true;
  };
  if (once()) return;
  var again = function () { if (once()) { a.removeEventListener("drawnFrame", again); a.removeEventListener("enterFrame", again); } };
  a.addEventListener("drawnFrame", again); a.addEventListener("enterFrame", again);
}
