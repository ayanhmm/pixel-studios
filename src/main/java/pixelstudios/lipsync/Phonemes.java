package pixelstudios.lipsync;

import pixelstudios.config.Config;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * (2026-12-11, owner) The sounds of a spoken word, for the talking mouth: ARPAbet sounds without stress (AA, B, CH…).
 * English words come from the CMU pronouncing dictionary (src/main/resources/lipsync/cmudict.txt.gz: its first
 * pronunciation of each word, stress marks taken off; its licence is the LICENSE beside it). Hindi in Devanagari is
 * read by its spelling rules (the vowel every consonant carries unless a halant or a vowel sign says otherwise, dropped
 * at the end of a word); Hindi in Latin letters, and an English word the dictionary doesn't have, by simple letter rules.
 */
public final class Phonemes {
    private Phonemes() {}

    /** The bundled dictionary, inside the app folder. */
    public static final String DICTIONARY = "src/main/resources/lipsync/cmudict.txt.gz";
    private static volatile Map<String, String[]> cmu;

    /** The CMU dictionary (word → sounds), read once; empty if its file is missing. */
    public static Map<String, String[]> dictionary() {
        Map<String, String[]> d = cmu;
        if (d != null) return d;
        synchronized (Phonemes.class) {
            if (cmu == null) {
                Path f = Config.app() == null ? Path.of(DICTIONARY) : Config.app().resolve(DICTIONARY);
                try { cmu = read(f); } catch (IOException e) { cmu = Map.of(); }
            }
            return cmu;
        }
    }

    /** Reads a dictionary file: gzip, one word per line, "word SOUND SOUND…". */
    public static Map<String, String[]> read(Path gz) throws IOException {
        Map<String, String[]> out = new HashMap<>(180_000);
        if (!Files.isRegularFile(gz)) return out;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(gz)), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                int sp = line.indexOf(' ');
                if (sp > 0) out.putIfAbsent(line.substring(0, sp), line.substring(sp + 1).split(" "));
            }
        }
        return out;
    }

    /** The sounds of one word as spoken in this language (en, hi or hinglish), with the bundled dictionary. */
    public static List<String> of(String word, String language) { return of(word, language, null); }

    /** The same with a dictionary of one's own (null: the bundled one; the tests give a small one). */
    public static List<String> of(String word, String language, Map<String, String[]> dict) {
        String w = Normalizer.normalize(word == null ? "" : word, Normalizer.Form.NFC).strip();
        if (w.chars().anyMatch(Phonemes::devanagari)) return hindi(w);
        String latin = w.toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("[^a-z']", "").replaceAll("^'+|'+$", "");
        if (latin.isEmpty()) return List.of();
        boolean hindiFirst = "hi".equals(language);
        if (!hindiFirst) {
            String[] got = (dict == null ? dictionary() : dict).get(latin);
            if (got == null && latin.endsWith("'s")) got = (dict == null ? dictionary() : dict).get(latin.substring(0, latin.length() - 2));
            if (got != null) return List.of(got);
        }
        return roman(latin.replace("'", ""), "en".equals(language));
    }

    private static boolean devanagari(int c) { return c >= 0x0900 && c <= 0x097F; }

    // ---- Devanagari --------------------------------------------------------------------------------------------------
    private static final Map<Character, String> CONSONANTS = new HashMap<>(), NUKTA = new HashMap<>(), VOWELS = new HashMap<>(), SIGNS = new HashMap<>();
    static {
        String[] c = {"क K", "ख K", "ग G", "घ G", "ङ NG", "च CH", "छ CH", "ज JH", "झ JH", "ञ N", "ट T", "ठ T", "ड D", "ढ D", "ण N", "त T",
            "थ T", "द D", "ध D", "न N", "ऩ N", "प P", "फ F", "ब B", "भ B", "म M", "य Y", "र R", "ऱ R", "ल L", "ळ L", "ऴ L", "व V", "श SH",
            "ष SH", "स S", "ह HH"};   // (a letter with a nukta is the letter and the dot after it, once NFC is applied: NUKTA)
        for (String s : c) CONSONANTS.put(s.charAt(0), s.substring(2));
        String[] n = {"क K", "ख HH", "ग G", "ज Z", "ड R", "ढ R", "फ F", "य Y"};   // a consonant with a nukta dot after it
        for (String s : n) NUKTA.put(s.charAt(0), s.substring(2));
        String[] v = {"अ AH", "आ AA", "इ IH", "ई IY", "उ UH", "ऊ UW", "ऋ R IH", "ॠ R IY", "ऌ L IH", "ए EY", "ऐ AE", "ओ OW", "औ AO", "ऑ AO", "ऍ EH",
            "ॲ EH", "ऎ EH", "ऒ OW"};
        for (String s : v) VOWELS.put(s.charAt(0), s.substring(2));
        String[] m = {"ा AA", "ि IH", "ी IY", "ु UH", "ू UW", "ृ R IH", "ॄ R IY", "े EY", "ै AE", "ो OW", "ौ AO", "ॉ AO", "ॅ EH", "ॆ EH", "ॊ OW"};
        for (String s : m) SIGNS.put(s.charAt(0), s.substring(2));
    }
    private static final char HALANT = '्', NUKTA_DOT = '़', ANUSVARA = 'ं', CANDRABINDU = 'ँ', VISARGA = 'ः';

    /** A Hindi word in Devanagari. Each consonant says "a" (AH) unless a vowel sign or a halant follows; the last one's "a"
     *  is dropped when the word has more than one letter (कमल: K AH M AH L; आप: AA P), and one between two syllables (धड़कता: D AH R AH K T AA). The nasal dot is N, or M before P, B or M. */
    static List<String> hindi(String w) {
        List<String> out = new ArrayList<>();
        int consonants = 0, letters = 0;
        for (int i = 0; i < w.length(); i++) { if (CONSONANTS.containsKey(w.charAt(i))) consonants++; if (CONSONANTS.containsKey(w.charAt(i)) || VOWELS.containsKey(w.charAt(i))) letters++; }
        int seen = 0;
        List<Integer> inherent = new ArrayList<>();   // where the "a" each consonant carries went
        for (int i = 0; i < w.length(); i++) {
            char ch = w.charAt(i);
            if (CONSONANTS.containsKey(ch)) {
                seen++;
                String s = CONSONANTS.get(ch);
                if (i + 1 < w.length() && w.charAt(i + 1) == NUKTA_DOT) { s = NUKTA.getOrDefault(ch, s); i++; }
                add(out, s);
                char next = i + 1 < w.length() ? w.charAt(i + 1) : 0;
                if (next == HALANT) { i++; continue; }
                if (SIGNS.containsKey(next)) { add(out, SIGNS.get(next)); i++; continue; }
                boolean last = seen == consonants && !(next == ANUSVARA || next == CANDRABINDU || next == VISARGA);
                if (!(last && letters > 1)) { inherent.add(out.size()); out.add("AH"); }
            } else if (VOWELS.containsKey(ch)) add(out, VOWELS.get(ch));
            else if (ch == ANUSVARA || ch == CANDRABINDU) {
                String after = i + 1 < w.length() ? CONSONANTS.getOrDefault(w.charAt(i + 1), "") : "";
                out.add(after.equals("P") || after.equals("B") || after.equals("M") ? "M" : "N");
            } else if (ch == VISARGA) out.add("HH");
        }
        // an "a" between a vowel and consonant before it and a consonant and vowel after it isn't said (धड़कता: dhadakta,
        // समझना: samajhna), looked at from the end of the word back
        for (int k = inherent.size() - 1; k >= 0; k--) {
            int i = inherent.get(k);
            if (i >= 2 && i + 2 < out.size() && vowel(out.get(i - 2)) && !vowel(out.get(i - 1)) && !vowel(out.get(i + 1)) && vowel(out.get(i + 2))) out.remove(i);
        }
        return out;
    }

    private static boolean vowel(String sound) { return VOWEL_SOUNDS.contains(sound); }
    private static final java.util.Set<String> VOWEL_SOUNDS = java.util.Set.of("AA", "AE", "AH", "AO", "AW", "AY", "EH", "ER", "EY", "IH", "IY", "OW", "OY", "UH", "UW");

    private static void add(List<String> out, String sounds) { for (String s : sounds.split(" ")) out.add(s); }

    // ---- Latin letters ------------------------------------------------------------------------------------------------
    /** Letter groups, longest first, and their sounds (Hindi as it's usually typed in Latin letters: aa, ee, kh, bh…). */
    private static final String[][] GROUPS = {
        {"chh", "CH"}, {"tch", "CH"}, {"aa", "AA"}, {"ee", "IY"}, {"ii", "IY"}, {"oo", "UW"}, {"uu", "UW"}, {"ai", "AE"}, {"ay", "EY"}, {"au", "AO"},
        {"ou", "AW"}, {"oi", "OY"}, {"ea", "IY"}, {"kh", "K"}, {"gh", "G"}, {"ch", "CH"}, {"jh", "JH"}, {"th", "T"}, {"dh", "D"}, {"ph", "F"},
        {"bh", "B"}, {"sh", "SH"}, {"ng", "NG"}, {"ck", "K"}, {"qu", "K W"}, {"wh", "W"}};
    private static final Map<Character, String> LETTERS = new HashMap<>();
    static {
        String[] l = {"a AH", "b B", "c K", "d D", "e EY", "f F", "g G", "h HH", "i IH", "j JH", "k K", "l L", "m M", "n N", "o OW", "p P", "q K",
            "r R", "s S", "t T", "u UH", "v V", "w W", "x K S", "y Y", "z Z"};
        for (String s : l) LETTERS.put(s.charAt(0), s.substring(2));
    }

    /** A word in Latin letters by simple letter rules: kya K Y AA, nahi N AH HH IY. An English word (one the dictionary
     *  doesn't have) keeps its last e silent; a Hindi one says it (mujhe). */
    static List<String> roman(String w, boolean english) {
        List<String> out = new ArrayList<>();
        int i = 0;
        while (i < w.length()) {
            String got = null;
            int len = 1;
            for (String[] g : GROUPS) if (w.startsWith(g[0], i)) { got = g[1]; len = g[0].length(); break; }
            if (got == null) {
                char ch = w.charAt(i);
                boolean end = i == w.length() - 1;
                if (ch == 'h' && end && i > 0) { i++; continue; }   // a last h after a vowel is barely said (wah, yeh)
                if (ch == w.charAt(Math.max(0, i - 1)) && i > 0 && !"aeiou".contains(String.valueOf(ch))) { i++; continue; }   // a doubled consonant once
                got = end && ch == 'a' && i > 0 ? "AA" : end && ch == 'i' ? "IY" : english && end && ch == 'e' && w.length() > 2 ? null
                    : ch == 'y' && i > 0 && !"aeiou".contains(String.valueOf(w.charAt(i - 1))) && (end || !"aeiou".contains(String.valueOf(w.charAt(i + 1)))) ? "IY"
                    : ch == 'c' && !end && "eiy".contains(String.valueOf(w.charAt(i + 1))) ? "S" : LETTERS.get(ch);
            }
            if (got != null) add(out, got);
            i += len;
        }
        return out;
    }
}
