// ---- Voice & style: how a video is made by the studio (and the defaults for its scenes). Set on the project (every
// video's default), on a video (its own, else the project's) and partly on a scene (maker and camera). Any text is
// allowed for voice, template, music mood and camera; the lists are only suggestions (src/main/resources/configs/options/render-options.json).
// voice_volume and loudness (2026-12-02): how loud the voices are mixed (50–300 %), and the finished sound levelled or not
// video_checks (2026-12-14): the compiled video checked after each Compile (sound, picture, words), shown in ⚠ Warnings
// equaliser (2026-12-18): the finished sound through one of the voice studio add-on's equalisers (off, or its id). The
// equaliser itself is the add-on's; without it the row stays and opens the contact-admin box (needAddOn)
// auto_ducking (2026-12-18): the music drops under the voice by itself in the sound mix (off or on), through the same add-on
const SS_KEYS = ["language", "voice", "subtitles", "template", "music_mood", "maker", "camera", "voice_style", "voice_model", "voice_volume", "loudness", "video_checks", "equaliser", "auto_ducking"];
const SS_DEFAULTS = { language: "", voice: "", subtitles: null, template: "", music_mood: "", maker: "site", camera: "", voice_style: "plain", voice_model: "", voice_volume: 100, loudness: "off", video_checks: "off", equaliser: "off", auto_ducking: "off" };
const RO = () => S.render_options || {};
const langName = (v) => (RO().languages || []).find(([k]) => k === v)?.[1] || v || "";
const makerName = (v) => v === "site" ? "on the project's site" : v === "render" ? "from a template" : v === "custom" ? "custom (Claude)" : String(v || "").startsWith("site:") ? `on ${siteOf(v.slice(5))?.name || v.slice(5)}` : v || "";
const eqShow = (v) => !v || v === "off" ? "off" : ADDONS["voice-studio"]?.eqName?.(v) || v;
const ssShow = (k, v) => k === "auto_ducking" ? (v === "on" ? "on" : "off") : k === "equaliser" ? eqShow(v) : k === "video_checks" ? (v === "on" ? "checked after each Compile" : "not checked") : k === "voice_volume" ? `${v ?? 100} %` : k === "loudness" ? (v === "normal" ? "levelled" : "as mixed") : k === "voice_style" ? (v === "expressive" ? "expressive" : "plain") : k === "voice_model" ? (S.local_models || []).find((x) => x.id === v)?.name || "the first voice model" : k === "template" ? tplOf(v)?.name || "none" : k === "language" ? langName(v) || "none" : k === "subtitles" ? (v === false ? "off" : v === true ? "on" : "none") : k === "maker" ? makerName(v) : v || "none";
const projectSS = (p) => ({ ...Object.fromEntries(SS_KEYS.map((k) => [k, p?.[k] ?? SS_DEFAULTS[k]])), ...Object.fromEntries(VIDEO_STYLE_KEYS.map((k) => [k, p?.[k] ?? null])) });
// (2026-12-27) video_style: the look of the scenes (a style of the video styles add-on: its id; "none" = no style) and
// video_style_settings (its settings, as an object). A project, a video and a scene each have them; empty = the level
// above's. They're not in SS_KEYS, so only the Setup sections that show the Style row read and save them.
const VIDEO_STYLE_KEYS = ["video_style", "video_style_settings"];
// The Style row (project and video Setup, a scene's fields). attr: "ss" or "sc". The style itself is the add-on's;
// without it the row stays, keeps what was saved, and opens the contact-admin box (needAddOn).
const videoStyleName = (id) => !id ? "" : id === "none" ? "None" : (ADDONS["video-styles"]?.styles?.() || []).find((x) => x.id === id)?.name || id;
function videoStyleRow(attr, own = {}, aboveText = "None (default)") {
  const vsx = ADDONS["video-styles"];
  if (vsx?.styleField) return vsx.styleField(attr, own, aboveText);
  const id = typeof own.video_style === "string" ? own.video_style : "";
  return `<label>Video style ${help("A whole look for the scenes, such as a silent film or paper cutout puppets. Styles come with the video styles add-on.")}</label><span class="row" style="gap:6px"><input type="hidden" data-${attr}="video_style" value="${esc(id)}"><input type="hidden" data-${attr}="video_style_settings" value="${esc(JSON.stringify(own.video_style_settings || {}))}"><button type="button" class="ghost small ss-video-style-need">${id && id !== "none" ? esc(id) : "Choose a style"}</button><span class="muted" style="font-size:var(--size-small)">${id && id !== "none" ? "kept, not applied: " : ""}the video styles add-on</span></span>`;
}
// A saved video_style_settings field as an object (empty: null, the level above's)
const videoStyleSettingsOf = (v) => { try { const o = JSON.parse(v || "{}"); return o && typeof o === "object" && !Array.isArray(o) && Object.keys(o).length ? o : null; } catch { return null; } };
// A template picker: the given ones first (a project's), then the rest, built in and yours. attr = its data attribute.
// onlyPreferred: just the given ones (a scene: its project's and video's templates), plus the one it has if that's another.
function tplSelect(attr, cur, first, preferred = [], onlyPreferred = false, curPrefix = "") {
  const all = TPL().templates, pref = all.filter((t) => preferred.includes(t.id)), rest = all.filter((t) => !preferred.includes(t.id));
  const opt = (t) => `<option value="${esc(t.id)}" ${t.id === cur ? "selected" : ""}>${t.id === cur ? esc(curPrefix) : ""}${esc(t.name)}${t.builtin ? "" : " (yours)"}</option>`;
  if (onlyPreferred) return `<select ${attr}><option value="">${esc(first)}</option>${pref.map(opt).join("")}${cur && !preferred.includes(cur) && tplOf(cur) ? opt(tplOf(cur)) : ""}</select>`;
  return `<select ${attr}><option value="">${esc(first)}</option>${pref.length ? `<optgroup label="This project's">${pref.map(opt).join("")}</optgroup><optgroup label="Others">${rest.map(opt).join("")}</optgroup>` : rest.map(opt).join("")}</select>`;
}
// Components → Background music: one track that plays through the whole video, quietly under the voices
// (reel.background_music = {id, volume, fade_in, fade_out}; mixed in at Compile, looped).
function bgmSection(r) {
  const b = r.background_music || {}, music = (S.audio || []).filter((a) => (a.kind || "music") === "music");
  return `<details class="pd-sec" id="cmp-bgm"><summary>Background music</summary>
    <div class="bgm" data-nodirty>
      <div class="muted" style="font-size:var(--size-small);margin-top:8px">One track that plays through the whole video, quietly in the background (looped if it's shorter), mixed in when you compile the video.</div>
      <div class="ss-grid" style="margin-top:8px">
        <label>Track</label><span class="row" style="gap:6px"><select class="bgm-id" style="flex:1"><option value="">None</option>${music.map((a) => `<option value="${esc(a.id)}" ${a.id === b.id ? "selected" : ""}>${esc(a.name)} · ${secs(a.duration)} s</option>`).join("")}</select>
          <button type="button" class="ghost small icon-only bgm-play" data-tip="Listen" aria-label="Listen">▶</button></span>
        ${musicFields("bgm", b, { max: 40, step: 1, def: { volume: 12, fade_in: 1, fade_out: 2 } })}
      </div>
      ${music.length ? "" : `<div class="muted" style="font-size:var(--size-small)">No music yet: add some in <a href="/library/audios">Catalog → Audios</a> (or find free music with Openverse there).</div>`}
      <div class="row" style="margin-top:10px"><button type="button" class="bgm-save" disabled>Save</button></div>
    </div></details>`;
}
function wireBgm(r) {
  const box = $("#cmp-bgm .bgm");
  if (!box) return;
  const now = () => { const id = $(".bgm-id", box).value; return id ? { id, ...readMusic(box, "bgm") } : null; };
  const changed = savedCheck(now, $(".bgm-save", box), box.closest("details"));
  wireMusic(box, "bgm", changed);
  box.addEventListener("input", changed); box.addEventListener("change", changed);
  $(".bgm-play", box).onclick = (e) => {   // listen at the chosen volume (one at a time; let go when stopped)
    const b = e.currentTarget, a = audioOf($(".bgm-id", box).value);
    if (!a && !(LISTEN.id === "bgm" && !LISTEN.audio?.paused)) return toast("Pick a track first.");
    playToggle("bgm", a ? audUrl(a) : "", { btn: b, icon: "⏹", drop: true, volume: Number($(".bgm-vol", box).value) });
  };
  $(".bgm-save", box).onclick = () => { box.closest("details").classList.remove("dirty");
    editStep(`Changed the background music of “${short(r.title)}”`, `reels/${r.id}`, { background_music: now() }, { background_music: r.background_music ?? null }, pagePath(), false)
      .then(() => { changed.start(); toast(now() ? "Saved: it plays under the whole video when you compile it" : "No background music"); }).catch(() => changed()); };
  changed.start();
}
// A video's template (Setup → Scene Settings): its project's own templates, and under Others only ＋ Add custom
// template…, which opens a pop-up of every template (pickTemplate). A template chosen there is shown under Others.
function setupTemplate(r, p) {
  const ids = [...new Set([...(p.templates || []), ...(p.template ? [p.template] : [])])], mine = ids.map(tplOf).filter(Boolean);
  const cur = r.template || "", other = cur && !ids.includes(cur) ? tplOf(cur) : null;
  const opt = (t) => `<option value="${esc(t.id)}" ${t.id === cur ? "selected" : ""}>${esc(t.name)}${t.builtin ? "" : " (yours)"}</option>`;
  return `<label>Template</label><select data-ss="template" class="su-tpl-pick" data-prev="${esc(cur)}"><option value="">${esc(`Same as the project (${ssShow("template", projectSS(p).template)})`)}</option>
    ${mine.length ? `<optgroup label="This project's">${mine.map(opt).join("")}</optgroup>` : ""}
    <optgroup label="Others">${other ? opt(other) : ""}<option value="__pick">＋ Add custom template…</option></optgroup></select>`;
}
// The template pickers' cards: a button to choose it, or (tick) a ticked box for each; the search goes over what they say.
const tplPickMeta = (t) => `<span class="row" style="gap:4px"><span class="badge ${t.builtin ? "" : "ready"}">${t.builtin ? "built in" : "yours"}</span><span class="muted" style="font-size:var(--size-tiny)">Needs: ${esc(needsText(t.needs))}</span></span>`;
const tplPickCard = (t, ticked = null) => ticked === null
  ? `<button type="button" class="tp-pick" data-tid="${esc(t.id)}"><b>${esc(t.name)}</b><span class="muted">${esc(t.note || "")}</span>
      ${tplPickMeta(t)}</button>`
  : `<label class="tp-pick tp-tick"><span class="row" style="gap:8px"><input type="checkbox" value="${esc(t.id)}" ${ticked ? "checked" : ""}><b>${esc(t.name)}</b></span>
        <span class="muted">${esc(t.note || "")}</span>${tplPickMeta(t)}</label>`;
const tplPickText = (t) => `${t.name} ${t.note || ""} ${t.builtin ? "built in" : "yours"} Needs: ${needsText(t.needs)}`;
const tplPickBody = (list) => `<input type="search" class="tp-pick-q" data-pk-q placeholder="Search templates…" aria-label="Search templates">
      <div class="tp-pick-grid" data-pk-list>${list}</div>`;
// A pop-up of every template (built in and yours) to choose one, with a search; resolves to its id, or null.
function pickTemplate(title) {
  return pickDialog({ title, items: TPL().templates, text: tplPickText, key: "tid", body: tplPickBody,
    draw: (ok) => ok.map((t) => tplPickCard(t)).join(""),
    foot: `<div class="row between" style="margin-top:12px"><a href="/template/new" class="small">＋ Make a new template</a><button value="cancel" class="ghost" formnovalidate>Cancel</button></div>` });
}
// The templates a project uses, as a list of the chosen ones (✕ takes one off) and ＋ Add templates (a pop-up with a
// tick for each). Each chosen one carries a hidden ticked box [attr], so saving reads them as before.
function tplChosen(attr, ids = [], title = "Templates this project uses") {
  const item = (t) => `<span class="tpl-chip" data-tid="${esc(t.id)}"><input type="checkbox" ${attr} value="${esc(t.id)}" checked hidden>${esc(t.name)}${t.builtin ? "" : ` <span class="muted">(yours)</span>`}<button type="button" class="mini-btn tpl-x" data-tip="Take it off" aria-label="Take ${esc(t.name)} off">✕</button></span>`;
  return `<div class="tpl-chosen" data-attr="${attr}" data-title="${esc(title)}">${ids.map(tplOf).filter(Boolean).map(item).join("") || `<span class="muted tpl-none" style="font-size:var(--size-small)">None chosen yet.</span>`}
    <button type="button" class="ghost small tpl-add">＋ Add templates</button></div>`;
}
function wireTplChosen(root) {
  $$(".tpl-chosen", root).forEach((box) => {
    const attr = box.dataset.attr;
    const ids = () => $$(`[${attr}]`, box).map((x) => x.value);
    const draw = (list) => { const fresh = document.createElement("div"); fresh.innerHTML = tplChosen(attr, list, box.dataset.title); const nb = fresh.firstElementChild; box.replaceWith(nb); wireTplChosen(nb.parentElement); nb.dispatchEvent(new Event("change", { bubbles: true })); };
    box.addEventListener("click", async (e) => {
      const x = e.target.closest(".tpl-x");
      if (x) { draw(ids().filter((id) => id !== x.closest(".tpl-chip").dataset.tid)); return; }
      if (e.target.closest(".tpl-add")) { const got = await pickTemplates(box.dataset.title, ids()); if (got) draw(got); }
    });
  });
}
// A pop-up of every template with a tick each (and a search); resolves to the ticked ids, or null when cancelled.
function pickTemplates(title, ids = []) {
  return pickDialog({ title, items: TPL().templates, text: tplPickText, body: tplPickBody, multi: ids,
    draw: (ok, ctx) => ok.map((t) => tplPickCard(t, ctx.chosen.has(t.id))).join(""),
    foot: `<div class="row between" style="margin-top:12px"><span class="muted tp-n" style="font-size:var(--size-small)"></span><span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Done</button></span></div>`,
    onChange: (ctx) => { $("#modal-body .tp-n").textContent = `${ctx.chosen.size} chosen`; } });
}
// A scene's own parts of its template (one per slot; empty = the template's own).
function overrideFields(attr, overrides = {}, tplId = "") {
  const t = tplOf(tplId);
  return `<div class="ss-grid">${TPL_SLOTS.map((k) => `<label>${KIND_ICON[k]} ${esc(kindName(k))}</label><select ${attr}="${k}"><option value="">${esc(t ? `The template's: ${blockOf(t.slots[k])?.name || "?"}` : "The template's")}</option>${TPL().blocks.filter((b) => b.kind === k).map((b) => `<option value="${esc(b.id)}" ${overrides[k] === b.id ? "selected" : ""}>${esc(b.name)}${b.builtin ? "" : " (yours)"}</option>`).join("")}</select>`).join("")}</div>`;
}
let dlN = 0;
const suggest = (list) => { const id = "dl-" + (++dlN); return [id, `<datalist id="${id}">${(list || []).map((x) => `<option value="${esc(x)}">`).join("")}</datalist>`]; };
// Who makes the scenes: one dropdown, and "Another video site…" opens a second one with the sites.
// The value ("site", "render", "custom", "site:<id>" or empty) lives in a hidden field with the given attributes.
function makerPick(attrs, cur, firstLabel) {
  const sites = S.sites.filter((x) => ["video", "clipping", "render"].includes(siteKind(x)));
  const other = String(cur || "").startsWith("site:");
  const makers = RO().makers || [["site", "On the project's video site"], ["render", "Made by the studio from a template"], ["custom", "Custom scene written by Claude"]];
  return `<span class="maker-pick"><select class="mk-main"><option value="">${esc(firstLabel)}</option>${optionList(makers, cur)}
      <option value="other" ${other ? "selected" : ""}>Another video site or model…</option></select>
    <select class="mk-site" ${other ? "" : "hidden"}>${sites.length ? byPlace(sites, (x) => `<option value="site:${esc(x.id)}" ${cur === "site:" + x.id ? "selected" : ""}>${esc(x.name)}</option>`) : `<option value="" disabled selected>No video sites in Connections yet</option>`}</select>
    <input type="hidden" ${attrs} value="${esc(cur || "")}"></span>`;
}
document.addEventListener("change", (e) => {
  const box = e.target.closest?.(".maker-pick");
  if (!box || !e.target.matches(".mk-main, .mk-site")) return;
  const main = $(".mk-main", box), site = $(".mk-site", box), out = $("input[type=hidden]", box);
  site.hidden = main.value !== "other";
  out.value = main.value === "other" ? site.value : main.value;
  ["input", "change"].forEach((ev) => out.dispatchEvent(new Event(ev, { bubbles: true })));
});
// The fields for a project's or video's settings. own = its own values; above = what applies when one is left empty
// (the project's for a video, the studio's defaults for a project); aboveName = "the project" / "the studio's default".
// aboveName = null: a project's own settings, where empty means "none: decided when it's made" (maker: the site).
function styleFields(own = {}, above = SS_DEFAULTS, aboveName = "the project", preferred = [], grouped = false) {
  const same = (k) => aboveName === null ? (k === "maker" ? "On the project's video site (default)" : "None: decided when it's made") : `Same as ${aboveName} (${ssShow(k, above[k])})`;   // plain text: escaped where it's used (code review 2026-12-08 #46)
  const txt = (k, list, ph) => { const [id, dl] = suggest(list); return `<input data-ss="${k}" list="${id}" maxlength="80" value="${esc(own[k] ?? "")}" placeholder="${aboveName === null ? esc(same(k) + ", or pick or type one") : above[k] ? esc(same(k)) : esc(ph)}">${dl}`; };
  const rows = {
    language: `<label>Language</label><select data-ss="language"><option value="">${esc(same("language"))}</option>${optionList((RO().languages || []), own.language)}</select>`,
    voice: `<label>Voice</label>${txt("voice", [...(RO().voices || []), ...localVoices()], "Pick or type a voice")}`,
    subtitles: `<label>Subtitles</label><select data-ss="subtitles"><option value="">${esc(same("subtitles"))}</option><option value="on" ${own.subtitles === true ? "selected" : ""}>On: the narration is shown as it's spoken</option><option value="off" ${own.subtitles === false ? "selected" : ""}>Off</option></select>`,
    template: `<label>Template</label>${tplSelect('data-ss="template"', own.template, aboveName === null ? "None: decided when it's made" : `Same as ${aboveName} (${ssShow("template", above.template)})`, preferred)}`,
    music_mood: `<label>Music mood</label>${txt("music_mood", RO().music_moods, "Pick or type a mood")}`,
    maker: `<label>Scenes are made</label>${makerPick('data-ss="maker"', own.maker, same("maker"))}`,
    camera: `<label>Camera</label>${txt("camera", RO().cameras, "Pick or type a camera move")}`,
    voice_style: `<label>Voice made</label><select data-ss="voice_style"><option value="">${aboveName === null ? "Plain (default): the narration read in one go" : esc(same("voice_style"))}</option>
      <option value="plain" ${own.voice_style === "plain" ? "selected" : ""}>Plain: the narration read in one go</option>
      <option value="expressive" ${own.voice_style === "expressive" ? "selected" : ""}>Expressive: line by line, with emotions and pauses (new projects start with it)</option></select>`,
    voice_model: `<label>Voice model</label><select data-ss="voice_model"><option value="">${aboveName === null ? "The first voice model in Connections" : esc(same("voice_model"))}</option>${optionList((S.local_models || []).filter((x) => x.role === "voice"), own.voice_model)}</select>` };
  rows.voice_volume = `<label>Voice volume ${help("How loud the scenes' voices are in the finished video: 100 % as made, up to 300 %. Sound effects and music keep their own volumes. A limiter stops the loudest moments from clipping.")}</label><span class="row" style="gap:6px"><input type="number" data-ss="voice_volume" min="50" max="300" step="5" value="${esc(own.voice_volume ?? "")}" placeholder="${aboveName === null ? "100" : esc(String(above.voice_volume ?? 100))}" style="width:90px"> %</span>`;
  rows.loudness = `<label>Loudness</label><select data-ss="loudness"><option value="">${aboveName === null ? "As mixed (default)" : esc(same("loudness"))}</option><option value="off" ${own.loudness === "off" ? "selected" : ""}>As mixed</option><option value="normal" ${own.loudness === "normal" ? "selected" : ""}>Levelled (about -16 LUFS, like most reels)</option></select>`;
  rows.video_checks = `<label>Check the video ${help("After each Compile, the studio measures the finished video with no model: how loud it is, the voice against the music, silence, black or still picture, and words cut off, too small or over a face. What it finds is listed only in the video editor's ⚠ Warnings about this video. Off by default.")}</label><select data-ss="video_checks"><option value="">${aboveName === null ? "Off (default)" : esc(same("video_checks"))}</option><option value="off" ${own.video_checks === "off" ? "selected" : ""}>Off</option><option value="on" ${own.video_checks === "on" ? "selected" : ""}>On: check it after each Compile</option></select>`;
  const vsx = ADDONS["voice-studio"], eqHelp = help("The whole finished sound (voices, music, effects) through an equaliser before it's levelled: Voice clarity, Podcast, Remove mud, Under a voice for music, or one of your own. Make and try them in Voice studio → 🎚 Equaliser.");
  rows.equaliser = vsx?.eqOptions
    ? `<label>Equaliser ${eqHelp}</label><select data-ss="equaliser"><option value="" ${own.equaliser ? "" : "selected"}>${aboveName === null ? "Off (default)" : esc(same("equaliser"))}</option>${vsx.eqOptions(own.equaliser ?? null)}</select>${vsx.eqSuggest && own.id && (own.clips || []).length ? `<span></span><button type="button" class="ghost small ss-eq-suggest" data-video="${esc(own.id)}" data-tip="Compares the equalisers on this video's own voices, and lets you hear them before you choose">Suggest one for these voices</button>` : ""}`
    : `<label>Equaliser ${eqHelp}</label><span class="row" style="gap:6px"><input type="hidden" data-ss="equaliser" value="${esc(own.equaliser ?? "")}"><button type="button" class="ghost small ss-eq-need">🎚 ${own.equaliser && own.equaliser !== "off" ? esc(own.equaliser) : "Choose an equaliser"}</button><span class="muted" style="font-size:var(--size-small)">${own.equaliser && own.equaliser !== "off" ? "kept, not applied: " : ""}the voice studio add-on</span></span>`;
  const duckHelp = help("Auto-ducking: while a voice speaks, the music (music tracks and background music) drops under it by itself, and comes back up in the pauses. Sound effects and the clips' own sound stay as they are. Done in the sound mix of each Compile, by the voice studio add-on.");
  rows.auto_ducking = vsx
    ? `<label>Auto-ducking ${duckHelp}</label><select data-ss="auto_ducking"><option value="">${aboveName === null ? "Off (default)" : esc(same("auto_ducking"))}</option><option value="off" ${own.auto_ducking === "off" ? "selected" : ""}>Off: the music stays as mixed</option><option value="on" ${own.auto_ducking === "on" ? "selected" : ""}>On: the music drops under the voice</option></select>`
    : `<label>Auto-ducking ${duckHelp}</label><span class="row" style="gap:6px"><input type="hidden" data-ss="auto_ducking" value="${esc(own.auto_ducking ?? "")}"><button type="button" class="ghost small ss-eq-need">🔉 ${own.auto_ducking === "on" ? "On" : "Turn on auto-ducking"}</button><span class="muted" style="font-size:var(--size-small)">${own.auto_ducking === "on" ? "kept, not applied: " : ""}the voice studio add-on</span></span>`;
  rows.video_style = videoStyleRow("ss", own, aboveName === null ? "None (default)" : `Same as ${aboveName} (${videoStyleName(above.video_style) || "None"})`);
  if (grouped) return rows;   // the caller puts them in its own sections (a video's Setup tab)
  return `<div class="ss-grid">${SS_KEYS.map((k) => rows[k]).join("")}</div>`;
}
// What the fields say: {key: value}; an empty one is null (= the level above's).
function readStyle(root) {
  return Object.fromEntries($$("[data-ss]", root).map((f) => {
    const v = f.value.trim();
    if (f.dataset.ss === "video_style_settings") return [f.dataset.ss, videoStyleSettingsOf(v)];
    return [f.dataset.ss, f.dataset.ss === "subtitles" ? (v === "on" ? true : v === "off" ? false : null) : f.dataset.ss === "voice_volume" ? (v === "" ? null : Number(v)) : v || null];
  }));
}
// A scene's own fields: what's spoken, the words shown, its camera, length and maker. above = the video's settings.
function sceneFields(c = {}, above = SS_DEFAULTS, preferred = [], hosted = false) {
  const [id, dl] = suggest(RO().cameras);
  return `<div class="ss-grid">
    <label>Narration</label><textarea data-sc="narration" rows="3" maxlength="3000" placeholder="The words spoken in this scene (Hindi in Devanagari, English in English letters)">${esc(c.narration || "")}</textarea>
    <label>On-screen text</label><input data-sc="on_screen_text" maxlength="300" value="${esc(c.on_screen_text || "")}" placeholder="Big words or a caption to show, if any">
    <label>Camera</label><input data-sc="camera" list="${id}" maxlength="80" value="${esc(c.camera || "")}" placeholder="${above.camera ? esc(`Same as the video (${above.camera})`) : "e.g. slow push-in"}">${dl}
    <label>Length</label><span class="row" style="gap:6px"><input data-sc="length" type="number" min="0.5" max="600" step="0.5" value="${c.length ?? ""}" style="width:90px" placeholder="auto"><span class="muted" style="font-size:var(--size-small)">seconds (empty = as long as the narration)</span></span>
    <label>Made</label>${makerPick('data-sc="maker"', c.maker, `Same as the video (${makerName(above.maker)})`)}
    ${videoStyleRow("sc", c, `Same as the video (${videoStyleName(above.video_style) || "the project's"})`)}
    <label>Template ${help(sceneTweaked(c) ? "“Custom template” means this scene changed its template for itself (🧩 Template editor, under the video): the template stays as it is, and the menu still picks the template it starts from. ＋ saves this scene's version as a template of its own (a name, a description, tags) to use again. Only this video's and its project's templates are listed: add more in this video's Setup → Templates, or the project's page → Default settings → Templates." : "Only this video's and its project's templates are listed. For more here, add them first: this video's Setup → Templates, or the project's page → Default settings → Templates.")}${sceneTweaked(c) ? ` <button type="button" class="mini-btn sc-tpl-save" data-tip="Save this scene's version as a template of its own" aria-label="Save as a template">＋</button>` : ""}</label>${tplSelect('data-sc="template"', c.template, `${sceneTweaked(c) ? "Custom template: " : ""}Same as the video (${ssShow("template", above.template)})`, preferred, true, sceneTweaked(c) ? "Custom template: " : "")}
  </div>
  ${c.camera_note ? `<div class="tp-check">⚠ ${esc(c.camera_note)}</div>` : ""}
  ${(c.template_check || []).length ? `<div class="tp-check">⚠ ${esc(tplOf(c.template_effective)?.name || "The template")}: ${c.template_check.map(esc).join("; ")}</div>` : c.template_effective ? `<div class="tp-ok">✓ It has what “${esc(tplOf(c.template_effective)?.name || "")}” needs.</div>` : ""}
  <div class="row sc-tpl-row" style="gap:8px;margin-top:8px;flex-wrap:wrap"><button type="button" class="sc-tpl-ed" hidden tabindex="-1" aria-hidden="true">Template editor</button>
    ${Object.keys({ ...(c.overrides || {}), ...(c.template_settings || {}) }).length || c.cast || c.sfx || c.elements || c.images?.layers || sceneTweaked(c) ? `<span class="muted" style="font-size:var(--size-small)">Changed here: ${esc([...new Set([...Object.keys(c.overrides || {}), ...Object.keys(c.template_settings || {})])].map(kindName).concat(c.cast ? ["Cast"] : [], c.images?.layers ? ["Layers"] : [], c.sfx ? ["SFX"] : [], c.elements ? ["BG elements"] : [], c.bg?.motion != null && !c.bg?.video && !c.bg?.same ? ["Motion on top"] : []).join(", "))}</span>` : ""}</div>`;
}
// (2026-12-02) A scene's cast: its own (characters and things changed for it) or its template's; either way with the
// template's places for the big text and the captions (cast.layers), the scene's own winning. A scene with its own cast
// used to lose the template's moved captions.
function castWithLayers(own, base) {
  if (!own) return base || null;
  const L = { ...(base?.layers || {}) };
  Object.entries(own.layers || {}).forEach(([k, v]) => { L[k] = { ...(L[k] || {}), ...v }; });
  return Object.keys(L).length ? { ...own, layers: L } : own;
}
// (2026-12-02) a scene that changed its template for itself (its parts, settings, cast, layers, sounds or elements)
const sceneTweaked = (c) => !!(Object.keys({ ...(c.overrides || {}), ...(c.template_settings || {}) }).length || c.cast || c.sfx || c.elements || (c.images?.layers && Object.keys(c.images.layers).length) || (c.bg?.motion != null && !c.bg?.video && !c.bg?.same));
const SC_NUM = ["length", "intensity", "speed", "pause_after"];
const readScene = (root) => Object.fromEntries($$("[data-sc]", root).map((f) => [f.dataset.sc, f.dataset.sc === "video_style_settings" ? videoStyleSettingsOf(f.value) : SC_NUM.includes(f.dataset.sc) ? (f.value === "" ? null : Number(f.value)) : f.value.trim() || null]));
const sceneSummary = (c) => [c.template ? tplOf(c.template)?.name : "", (c.template_check || []).length ? "⚠" : "", c.narration ? "narration" : "", c.on_screen_text ? "text" : "", c.camera ? c.camera : "", c.length ? `${c.length} s` : "", c.maker ? makerName(c.maker) : ""].filter(Boolean).join(" · ");
// (2026-12-18) the video's equaliser without the voice studio add-on: the contact-admin box
document.addEventListener("click", (e) => { if (e.target.closest?.(".ss-video-style-need")) { e.preventDefault(); needAddOn("video-styles"); }
  if (e.target.closest?.(".ss-eq-need")) { e.preventDefault(); needAddOn("voice-studio"); }
  const ask = e.target.closest?.(".ss-eq-suggest"); if (!ask) return; e.preventDefault();   // (2026-12-26) the add-on compares them; choosing one fills the row, saved as every row is
  const sel = $("[data-ss=equaliser]", ask.closest(".ss-grid")), rid = ask.dataset.video;
  needAddOn("voice-studio")?.eqSuggest({ video: rid, use: (id) => editStep(`Set the equaliser of “${short(reelOf(rid)?.title || "the video")}”`, `reels/${rid}`, { equaliser: id }, { equaliser: sel?.value || null }, pagePath(), false).catch(() => {}) }); });
