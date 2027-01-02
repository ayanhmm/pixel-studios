package pixelstudios.catalog;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * (2026-12-11, owner) Sound effects matched to the script: each sound effect has trigger words in English and Hindi, and a
 * scene's spoken words suggest the effects whose triggers they say, at the word (its moment {@code word:<n>}).
 * An effect's own {@code triggers} (✎ Edit) win; else it takes the words of the sound cues ({@link SoundCues}: since
 * 2027-01-02 cards, configs/catalog/sound-cues/ and the person's own) that its name, aliases or tags name. Nothing is written: a
 * suggestion is only offered, and the page adds it to a scene when the owner clicks it.
 */
public final class SoundTriggers {
    /** At most this many trigger words of an effect, each at most MAX_LEN characters; ERROR says so. */
    public static final int MAX = 40, MAX_LEN = 40;
    public static final String ERROR = "At most " + MAX + " trigger words, each at most " + MAX_LEN + " characters.";
    /** At most this many suggestions for a scene, this many at one word, and this many of one effect. */
    static final int MAX_SUGGESTIONS = 24, PER_WORD = 3, PER_EFFECT = 2;
    /** The level (%) offered for an effect whose own trigger words name no concept: a hit on a word. */
    static final int HIT_VOLUME = 12;
    /** Endings a spoken word may have after a trigger of 4+ letters (Roman) or 2+ letters (Devanagari): bells, blowing, शंखों. */
    static final List<String> ENDINGS = List.of("s", "es", "ed", "d", "ing", "n", "en", "on", "e", "o");
    static final List<String> HINDI_ENDINGS = List.of("ों", "ें", "े", "ो", "ा", "ी", "ियां", "ियों", "ाएं");

    record Concept(String id, List<String> match, List<String> words, int volume) {}
    /** An effect's trigger words (as written), the level offered with them, and whether they are its own. */
    public record Triggers(List<String> words, int volume, boolean own) {}

    private final List<Concept> concepts;

    private SoundTriggers(List<Concept> concepts) { this.concepts = List.copyOf(concepts); }

    /** From a dictionary {concepts: [cue…]} (each {id, match, en, hi, volume}). */
    public static SoundTriggers of(Map<String, Object> dictionary) {
        List<Concept> out = new ArrayList<>();
        for (Object o : Util.list(dictionary.get(CatalogKeys.CONCEPTS))) {
            Map<String, Object> c = Util.map(o);
            List<String> words = new ArrayList<>();
            for (Object w : Util.list(c.get(CatalogKeys.EN))) words.add(String.valueOf(w));
            for (Object w : Util.list(c.get(CatalogKeys.HI))) words.add(String.valueOf(w));
            List<String> match = Util.list(c.get(CatalogKeys.MATCH)).stream().map(m -> norm(String.valueOf(m))).filter(m -> !m.isEmpty()).toList();
            out.add(new Concept(Util.str(c, Keys.ID), match, words, (int) Math.round(Util.num(c, Keys.VOLUME))));
        }
        return new SoundTriggers(out);
    }

    private static SoundTriggers dictionary;
    private static List<Map<String, Object>> madeFromCards;
    private static int madeAt = -1;

    /** The dictionary of the sound cues in use now ({@link SoundCues}: the studio's, and the person's own over them), made
     *  again when they change, so a change works without a restart. */
    public static synchronized SoundTriggers dictionary() {
        List<Map<String, Object>> cards = SoundCues.builtins();
        int at = SoundCues.changes();
        if (dictionary == null || cards != madeFromCards || at != madeAt) {
            dictionary = of(SoundCues.dictionary());
            madeFromCards = cards;
            madeAt = at;
        }
        return dictionary;
    }

    // ------------------------------------------------------------ words
    /** As words are compared: the same Unicode form, lower case, no nukta (ज़ = ज), ँ as ं, anything but letters and
     *  digits a space, spaces squeezed. */
    public static String norm(String s) {
        String t = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFC).replace("़", "").replace('ँ', 'ं').toLowerCase(Locale.ROOT);
        return t.replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ").strip();
    }

    static List<String> tokens(String s) {
        String n = norm(s);
        return n.isEmpty() ? List.of() : List.of(n.split(" "));
    }

    /** Trigger words as given (a list, or text with commas or new lines): trimmed, no repeats (as compared), at most MAX of
     *  at most MAX_LEN characters; null if bad. */
    public static List<Object> triggers(Object v) {
        List<Object> out = new ArrayList<>();
        if (v == null) return out;
        if (!(v instanceof String) && !(v instanceof List)) return null;
        Set<String> seen = new LinkedHashSet<>();
        for (Object o : v instanceof String s ? List.of((Object[]) s.split("[,\\n]")) : Util.list(v)) {
            String t = String.valueOf(o).strip().replaceAll("\\s+", " ");
            if (norm(t).isEmpty() || !seen.add(norm(t))) continue;
            if (t.length() > MAX_LEN || out.size() >= MAX) return null;
            out.add(t);
        }
        return out;
    }

    /** A spoken word said as the trigger's word: the same, or with a short ending. */
    static boolean said(String spoken, String trigger) {
        if (spoken.equals(trigger)) return true;
        if (!spoken.startsWith(trigger)) return false;
        String end = spoken.substring(trigger.length());
        boolean hindi = trigger.chars().anyMatch(ch -> ch >= 0x0900 && ch <= 0x097F);
        return hindi ? trigger.codePointCount(0, trigger.length()) >= 2 && HINDI_ENDINGS.contains(end) : trigger.length() >= 4 && ENDINGS.contains(end);
    }

    // ------------------------------------------------------------ an effect's triggers
    /** The concepts an effect's name, aliases or tags name (a match word as a whole word, or with s/es after it). */
    List<Concept> conceptsOf(Map<String, Object> audio) {
        List<String> parts = new ArrayList<>(List.of(Util.str(audio, Keys.NAME)));
        for (Object o : Util.list(audio.get(Keys.ALIASES))) parts.add(String.valueOf(o));
        for (Object o : Util.list(audio.get(Keys.TAGS))) parts.add(String.valueOf(o));
        String hay = " " + String.join(" ", parts.stream().map(SoundTriggers::norm).toList()) + " ";
        return concepts.stream().filter(c -> c.match().stream().anyMatch(m -> hay.contains(" " + m + " ") || hay.contains(" " + m + "s ") || hay.contains(" " + m + "es "))).toList();
    }

    /** (2027-01-02) Whether a sound cue is one a sound effect takes its words from: its name, other names or tags name it,
     *  and it has no trigger words of its own (its own win). */
    public boolean fits(Map<String, Object> audio, String cue) {
        return Util.list(audio.get(CatalogKeys.TRIGGERS)).isEmpty() && conceptsOf(audio).stream().anyMatch(c -> c.id().equals(cue));
    }

    /** A Catalog sound's trigger words: its own when it has them, else its concepts' (none for music and voices). */
    public Triggers triggersOf(Map<String, Object> audio) {
        List<Concept> cs = conceptsOf(audio);
        int volume = cs.stream().mapToInt(Concept::volume).filter(x -> x > 0).min().orElse(HIT_VOLUME);
        List<Object> own = Util.list(audio.get(CatalogKeys.TRIGGERS));
        if (!own.isEmpty()) return new Triggers(own.stream().map(String::valueOf).toList(), volume, true);
        if (!"effect".equals(Util.str(audio, Keys.KIND))) return new Triggers(List.of(), volume, false);
        Set<String> words = new LinkedHashSet<>();
        for (Concept c : cs) words.addAll(c.words());
        return new Triggers(List.copyOf(words), volume, false);
    }

    // ------------------------------------------------------------ suggestions
    /**
     * The effects a scene's spoken words suggest, at most PER_WORD at a word, PER_EFFECT of one effect and MAX_SUGGESTIONS
     * in all, in the order the words are said (a trigger of several words: at the last of them): {n, word, at?, audio, name, volume, when, trigger}. words: each a word, or
     * {word, start?} (start: seconds into the scene, from the timing model). pinned: the scene's sounds now; one already at
     * that word isn't offered again. audios: the Catalog's sounds (only shown sound effects are offered).
     */
    public List<Map<String, Object>> suggest(List<Object> words, List<Object> pinned, Collection<Map<String, Object>> audios) {
        record Tok(String t, int n) {}
        record Hit(int n, Map<String, Object> audio, String trigger, int len, boolean own, int volume) {}
        List<Tok> toks = new ArrayList<>();
        List<String> said = new ArrayList<>();
        List<Object> starts = new ArrayList<>();
        for (Object o : words) {
            Map<String, Object> w = o instanceof Map ? Util.map(o) : Util.obj(Keys.WORD, String.valueOf(o));
            int n = said.size();
            said.add(Util.str(w, Keys.WORD));
            starts.add(w.get(Keys.START) instanceof Number s ? s : null);
            for (String t : tokens(Util.str(w, Keys.WORD))) toks.add(new Tok(t, n));
        }
        Set<String> taken = new LinkedHashSet<>();
        for (Object o : pinned) {
            Map<String, Object> p = Util.map(o);
            String when = Util.str(p, Keys.WHEN);
            if (when.equals("word:first")) when = "word:0";
            if (when.equals("word:last") && !said.isEmpty()) when = "word:" + (said.size() - 1);
            taken.add(Util.str(p, Keys.AUDIO) + "@" + when);
        }
        List<Hit> hits = new ArrayList<>();
        for (Map<String, Object> a : audios) {
            if (!"effect".equals(Util.str(a, Keys.KIND)) || Util.truthy(a, Keys.HIDDEN)) continue;
            Triggers tr = triggersOf(a);
            Map<Integer, Hit> best = new HashMap<>();
            for (String trig : tr.words()) {
                List<String> tt = tokens(trig);
                if (tt.isEmpty()) continue;
                for (int i = 0; i + tt.size() <= toks.size(); i++) {
                    boolean ok = true;
                    for (int k = 0; k < tt.size() && ok; k++) ok = said(toks.get(i + k).t(), tt.get(k));
                    int n = toks.get(i + tt.size() - 1).n();   // a phrase: at its last word ("blew the conch": on conch)
                    if (!ok || taken.contains(Util.str(a, Keys.ID) + "@word:" + n)) continue;
                    Hit h = new Hit(n, a, trig, tt.size(), tr.own(), tr.volume()), was = best.get(n);
                    if (was == null || h.len() > was.len()) best.put(n, h);
                }
            }
            hits.addAll(best.values());
        }
        hits.sort(Comparator.comparingInt(Hit::n).thenComparing(h -> !h.own()).thenComparing(h -> -h.len()).thenComparing(h -> Util.str(h.audio(), Keys.NAME).toLowerCase(Locale.ROOT)));
        List<Map<String, Object>> out = new ArrayList<>();
        Map<Integer, Integer> atWord = new HashMap<>();
        Map<String, Integer> ofEffect = new HashMap<>();
        for (Hit h : hits) {
            String id = Util.str(h.audio(), Keys.ID);
            if (out.size() >= MAX_SUGGESTIONS || atWord.getOrDefault(h.n(), 0) >= PER_WORD || ofEffect.getOrDefault(id, 0) >= PER_EFFECT) continue;
            atWord.merge(h.n(), 1, Integer::sum);
            ofEffect.merge(id, 1, Integer::sum);
            Map<String, Object> s = Util.obj(CatalogKeys.N, h.n(), Keys.WORD, said.get(h.n()), Keys.AUDIO, id, Keys.NAME, Util.str(h.audio(), Keys.NAME),
                    Keys.VOLUME, h.volume(), Keys.WHEN, "word:" + h.n(), CatalogKeys.TRIGGER, h.trigger());
            if (starts.get(h.n()) != null) s.put(Keys.AT, starts.get(h.n()));
            out.add(s);
        }
        return out;
    }
}
