package pixelstudios.catalog;

import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests (2026-12-11): sound effects' trigger words in English and Hindi, and the effects a scene's words suggest. */
public final class SoundTriggersTest {
    private SoundTriggersTest() {}

    private static Map<String, Object> effect(String id, String name, Object... more) {
        Map<String, Object> a = Util.obj("id", id, "name", name, "kind", "effect", "tags", List.of("sfx", "synth", "claude generated"));
        for (int i = 0; i + 1 < more.length; i += 2) a.put(String.valueOf(more[i]), more[i + 1]);
        return a;
    }

    private static Map<String, Object> without(Map<String, Object> m, String key) { Map<String, Object> o = new LinkedHashMap<>(m); o.remove(key); return o; }

    private static List<Object> said(String text) { return List.of((Object[]) text.split(" ")); }

    public static void run() {
        // (2027-01-02) the studio's sound cues are cards now (configs/catalog/sound-cues/), the same 38 as sound-triggers.json was
        SoundCues.load();
        SoundTriggers d = SoundTriggers.of(SoundCues.dictionary());
        eq(SoundCues.builtins().size(), 38);
        eq(SoundTriggers.dictionary().triggersOf(effect("aud-0", "Conch (synth)")).volume(), 15);   // the studio's dictionary is made from them
        Map<String, Object> raw = SoundCues.dictionary();
        // every concept has English and Hindi words (Devanagari and Roman) and a level between 1 and 20 %, a name and tags
        for (Object o : Util.list(raw.get("concepts"))) {
            Map<String, Object> c = Util.map(o);
            List<Object> hi = Util.list(c.get("hi"));
            check(!Util.list(c.get("en")).isEmpty() && !Util.list(c.get("match")).isEmpty(), "English words and match words", c.get("id"));
            check(hi.stream().anyMatch(w -> String.valueOf(w).chars().anyMatch(ch -> ch >= 0x0900 && ch <= 0x097F)) && hi.stream().anyMatch(w -> String.valueOf(w).matches("[a-z ]+")), "Hindi in both scripts", c.get("id"));
            check(Util.num(c, "volume") >= 1 && Util.num(c, "volume") <= 20, "a level for a word", c.get("id"));
            check(!Util.str(c, "name").isEmpty() && !Util.str(c, "description").isEmpty() && !Util.list(c.get("tags")).isEmpty() && SoundCues.error(without(c, "builtin")) == null, "a name, description and tags", c.get("id"));
        }

        // words compared: case, punctuation, nukta and chandrabindu don't matter
        eq(SoundTriggers.norm("  Conch!! "), "conch");
        eq(SoundTriggers.norm("तूफ़ान।"), SoundTriggers.norm("तूफान"));
        eq(SoundTriggers.norm("आँसू"), SoundTriggers.norm("आंसू"));
        check(SoundTriggers.said("bells", "bell") && SoundTriggers.said("blowing", "blow") && SoundTriggers.said("शंखों", "शंख"), "short endings");
        check(!SoundTriggers.said("warn", "war") && !SoundTriggers.said("bellow", "bell") && !SoundTriggers.said("horny", "horn"), "not other words");

        // an effect takes the words of the concepts its name, aliases or tags name; music and voices none
        Map<String, Object> conch = effect("aud-1", "Conch, deep medium (synth)", "aliases", List.of("shankh"));
        SoundTriggers.Triggers t = d.triggersOf(conch);
        check(!t.own() && t.words().contains("conch") && t.words().contains("शंख") && t.words().contains("shankh") && t.volume() == 15, t);
        check(d.triggersOf(effect("aud-2", "Temple bells (synth)")).words().contains("घंटी"), "bells named in the plural");
        check(d.triggersOf(effect("aud-x", "Singing bowl (synth)")).words().stream().noneMatch(w -> w.equals("arrow")), "bowl is not bow");
        eq(d.triggersOf(Util.obj("id", "aud-m", "name", "Conch song", "kind", "music")).words(), List.of());
        // its own words win
        SoundTriggers.Triggers own = d.triggersOf(effect("aud-3", "Gong (synth)", "triggers", List.of("victory bell")));
        check(own.own() && own.words().equals(List.of("victory bell")) && own.volume() == 13, own);

        // trigger words as given: a list or text, trimmed, no repeats as compared, at most 40 of at most 40 characters
        eq(SoundTriggers.triggers("conch, Conch\n शंख "), List.of("conch", "शंख"));
        eq(SoundTriggers.triggers(null), List.of());
        check(SoundTriggers.triggers("x".repeat(41)) == null && SoundTriggers.triggers(java.util.stream.IntStream.range(0, 41).mapToObj(i -> (Object) ("w" + i)).toList()) == null && SoundTriggers.triggers(5) == null, "too many, too long, not words");

        // suggestions: at the word said, in order, with the word's time when known; hidden effects and music left out
        Map<String, Object> bell = effect("aud-2", "Temple bells (synth)"), drum = effect("aud-4", "War drum (synth)"), hidden = effect("aud-5", "Gong (synth)", "hidden", true);
        Map<String, Object> music = Util.obj("id", "aud-6", "name", "Bell song", "kind", "music");
        List<Object> words = List.of(Util.obj("word", "Then", "start", 0.2), Util.obj("word", "Krishna", "start", 0.5), Util.obj("word", "blew", "start", 0.9),
                Util.obj("word", "the", "start", 1.1), Util.obj("word", "conch,", "start", 1.3), Util.obj("word", "and", "start", 1.8), Util.obj("word", "the", "start", 1.9),
                Util.obj("word", "bells", "start", 2.0), Util.obj("word", "rang", "start", 2.4), Util.obj("word", "ghadiyal", "start", 2.8));
        List<Map<String, Object>> s = d.suggest(words, List.of(), List.of(bell, conch, drum, hidden, music));
        eq(s.stream().map(x -> x.get("n") + ":" + x.get("audio")).toList(), List.of("4:aud-1", "7:aud-2"));
        Map<String, Object> first = s.get(0);
        check(first.get("word").equals("conch,") && first.get("when").equals("word:4") && first.get("at").equals(1.3) && first.get("volume").equals(15) && first.get("name").equals("Conch, deep medium (synth)"), first);
        // a phrase is matched across the words said one after another ("blew the conch"), offered once, at its last word
        List<Map<String, Object>> blew = d.suggest(words, List.of(), List.of(conch));
        check(blew.size() == 1 && blew.get(0).get("n").equals(4) && blew.get(0).get("trigger").equals("blew the conch"), blew);
        // Hindi, in Devanagari or Roman letters, with endings
        eq(d.suggest(said("अर्जुन ने शंख बजाया"), List.of(), List.of(conch)).stream().map(x -> x.get("n")).toList(), List.of(2));
        eq(d.suggest(said("mandir mein ghantiyan baji"), List.of(), List.of(bell)).stream().map(x -> x.get("when")).toList(), List.of("word:2"));
        eq(d.suggest(said("रथों की आवाज़"), List.of(), List.of(effect("aud-7", "Chariot wheels (synth)"))).size(), 1);
        // a sound already at that word isn't offered again (word:first and word:last count)
        eq(d.suggest(said("conch at the start"), List.of(Util.obj("audio", "aud-1", "when", "word:first")), List.of(conch)), List.of());
        eq(d.suggest(said("a war drum"), List.of(Util.obj("audio", "aud-4", "when", "word:last")), List.of(drum)).stream().map(x -> x.get("n")).toList(), List.of(1));
        // no time: none given; at most 3 at a word, 2 of one effect, 24 in all
        check(!d.suggest(said("conch"), List.of(), List.of(conch)).get(0).containsKey("at"), "no time when none was given");
        List<Map<String, Object>> many = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) many.add(effect("aud-c" + i, "Conch " + i + " (synth)"));
        List<Map<String, Object>> lots = d.suggest(said("conch conch conch"), List.of(), many);
        eq(lots.stream().filter(x -> x.get("n").equals(0)).count(), 3L);
        check(lots.stream().collect(java.util.stream.Collectors.groupingBy(x -> x.get("audio"), java.util.stream.Collectors.counting())).values().stream().allMatch(c -> c <= 2), lots);
        List<Object> long1 = new java.util.ArrayList<>();
        for (int i = 0; i < 40; i++) long1.add("conch");
        List<Map<String, Object>> cap = new java.util.ArrayList<>();
        for (int i = 0; i < 30; i++) cap.add(effect("aud-k" + i, "Conch " + i + " (synth)"));
        eq(d.suggest(long1, List.of(), cap).size(), 24);
    }
}
