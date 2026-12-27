// ---- Motion effects → Letter by letter (2026-12-12): the big text or the captions come in one letter at a time,
// each letter with its own little movement (fade, rise, drop, pop, blur, spin, wave), one after another. Letters are
// whole graphemes, so a Hindi conjunct like क्ष or a letter with its vowel sign stays in one piece. Every letter plays
// the same baked keyframes with its own delay, so a frame depends only on its time.

// The letters of a text as a reader sees them: grapheme clusters, with a cluster ending in a virama (्, ্, ੍, ્, ୍, ், ్,
// ್, ്) joined to the next one (older segmenters split conjuncts there).
const MFX_VIRAMA = /[्্੍્୍்్್്]$/;
function mfxGraphemes(text) {
  const raw = typeof Intl !== "undefined" && Intl.Segmenter ? [...new Intl.Segmenter(undefined, { granularity: "grapheme" }).segment(String(text))].map((x) => x.segment)
    : String(text).match(/\P{M}\p{M}*|\p{M}+/gu) || [];
  const out = [];
  for (const g of raw) { if (out.length && MFX_VIRAMA.test(out[out.length - 1]) && !/\s/.test(g)) out[out.length - 1] += g; else out.push(g); }
  return out;
}

// Each style: the CSS of a letter at progress p (0–1) with e its eased progress (a spring can go past 1 and back).
const MFX_LETTER_STYLES = {
  "Fade in": (p, e) => `opacity:${mfxNum(mfxClamp(e))}`,
  "Rise": (p, e) => `opacity:${mfxNum(mfxClamp(p * 2.5))};translate:0 ${mfxNum((1 - e) * 0.6)}em`,
  "Drop": (p, e) => `opacity:${mfxNum(mfxClamp(p * 2.5))};translate:0 ${mfxNum((e - 1) * 0.8)}em`,
  "Pop": (p, e) => `opacity:${mfxNum(mfxClamp(p * 4))};scale:${mfxNum(Math.max(0, e))}`,
  "Blur in": (p, e) => `opacity:${mfxNum(mfxClamp(e))};filter:blur(${mfxNum(Math.max(0, 1 - e) * 0.25)}em)`,
  "Spin": (p, e) => `opacity:${mfxNum(mfxClamp(p * 3))};rotate:${mfxNum((1 - e) * -200, 1)}deg;scale:${mfxNum(0.3 + 0.7 * Math.max(0, e))}`,
  "Wave": (p) => `translate:0 ${mfxNum(-Math.sin(Math.PI * p) * 0.35)}em`,   // (shown all along; the wave runs through it)
};
const MFX_LETTER_TIME = 0.55;   // seconds one letter takes
// Scripts whose letters join (Arabic, Syriac, Thaana, N'Ko, Mongolian…) or read right to left (Hebrew): one letter at a
// time would break the joins or the order. Scripts written without spaces between words: their "words" are whole lines.
const MFX_JOINED = /[\p{Script=Arabic}\p{Script=Hebrew}\p{Script=Syriac}\p{Script=Thaana}\p{Script=Nko}\p{Script=Mongolian}\p{Script=Mandaic}\p{Script=Adlam}]/u;
const MFX_NO_SPACES = /[\p{Script=Thai}\p{Script=Lao}\p{Script=Khmer}\p{Script=Myanmar}\p{Script=Han}\p{Script=Hiragana}\p{Script=Katakana}\p{Script=Tibetan}]/u;
const MFX_KEEP_WHOLE = 14;   // a word of more letters than this may break across lines

(globalThis.mfxRegister || ((e) => (globalThis.MFX_WAITING ||= []).push(e)))({   // (see core/registry.js)
  id: "letter-by-letter", pic: "letter", name: "Letter by letter", order: 10, parts: ["big_text", "captions"],
  looks: [...Object.keys(MFX_LETTER_STYLES).map((n) => ({ name: n, settings: { fx_letters: n } })), { name: "Rise (Hindi)", settings: { fx_letters: "Rise" }, sample: "नमस्ते दुनिया" }],
  text(ctx, part, info) {
    const style = mfxVal(ctx, part, "fx_letters", "None"), frame = mfxPick(MFX_LETTER_STYLES, style);
    if (!frame || (part === "captions" && info.mode === "karaoke")) return null;   // (karaoke fills its words with colour already)
    const easeName = mfxVal(ctx, part, "fx_letter_ease", "Spring"), ease = mfxEase(easeName);
    const name = mfxKeyframes(ctx, `ll-${part}-${style.replace(/\W/g, "").toLowerCase()}-${String(easeName).replace(/\W/g, "").toLowerCase()}`, mfxBake((p) => frame(p, ease(p)), 24));
    const text = part === "captions" ? info.words.map((w) => w.word).join(" ") : String(info.text ?? "");
    if (MFX_JOINED.test(text)) {   // letters that join (Arabic, Urdu…) or read right to left (Hebrew…) stay together: the text comes in as one piece
      if (part === "captions") return null;   // (words of their own would lose their order)
      return { inner: `<span dir="auto" style="display:inline-block;animation:${mfxAnim(name, MFX_LETTER_TIME, info.start)}">${esc(text)}</span>`, ends: info.start + MFX_LETTER_TIME, blockMotion: info.lower ? undefined : false };
    }
    const letter = (g, at) => /\s/.test(g) ? esc(g) : `<span style="display:inline-block;animation:${mfxAnim(name, MFX_LETTER_TIME, at)}">${esc(g)}</span>`;
    // a word's letters from t0, step apart; kept on one line unless it's long or in a script written without spaces
    // (Thai, Chinese, Japanese…), which can break between its letters as it did before
    const word = (ls, t0, step) => {
      const html = ls.map((g, i) => letter(g, t0 + i * step)).join("");
      return { html: ls.length <= MFX_KEEP_WHOLE && !MFX_NO_SPACES.test(ls.join("")) ? `<span style="white-space:nowrap">${html}</span>` : html, ends: t0 + Math.max(0, ls.length - 1) * step + MFX_LETTER_TIME };
    };
    const gap = mfxNumOf(ctx, part, "fx_letter_gap", 0.04);
    if (part === "captions") {   // each word's letters as the word is said, all in before the word's end
      let ends = info.start;
      const words = info.words.map((w) => {
        const ls = mfxGraphemes(w.word), end = Number.isFinite(w.end) ? w.end : Infinity;
        const r = word(ls, w.start, Math.min(gap, Math.max(0, end - w.start) / Math.max(1, ls.length)));
        ends = Math.max(ends, r.ends); return r.html;
      });
      return { words, ends };
    }
    // big text: all its letters start before the scene ends (a long text in a short scene comes in faster)
    const parts = text.split(/(\s+)/).filter(Boolean), count = parts.reduce((n, s) => n + (/^\s+$/.test(s) ? 0 : mfxGraphemes(s).length), 0);
    const room = Number.isFinite(ctx.D) ? ctx.D - info.start - MFX_LETTER_TIME : Infinity, step = Math.max(0, Math.min(gap, room / Math.max(1, count)));
    let t = info.start, ends = t;
    const inner = parts.map((s) => {
      if (/^\s+$/.test(s)) return esc(s);
      const r = word(mfxGraphemes(s), t, step);
      t = r.ends - MFX_LETTER_TIME + step; ends = r.ends;
      return r.html;
    }).join("");
    return { inner, ends, blockMotion: info.lower ? undefined : false };   // (the letters move instead of the whole text; a lower third keeps its bar)
  },
});
