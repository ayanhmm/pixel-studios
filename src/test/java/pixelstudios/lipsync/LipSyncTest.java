package pixelstudios.lipsync;

import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: a spoken word's sounds and its mouth shapes, and the shapes kept beside a voice's audio. */
public final class LipSyncTest {
    private LipSyncTest() {}

    public static void run() throws IOException {
        sounds();
        shapes();
        cache();
        neverSaved();
        soundEnd();
    }

    /** (owner's review) voice pieces sent back with their words' shapes are kept without them. */
    static void neverSaved() {
        Map<String, Object> w = Util.obj(Keys.WORD, "hi", Keys.START, 0.0, Keys.END, 0.4, Keys.MOUTH, List.of(Util.obj(Keys.AT, 0.0, "shape", "C")));
        List<Object> kept = pixelstudios.voices.VoiceMore.withoutMouths(List.of(Util.obj(Keys.AUDIO, "a-1", Keys.WORDS, List.of(w))));
        Map<String, Object> k = Util.map(Util.list(Util.map(kept.get(0)).get(Keys.WORDS)).get(0));
        check(!k.containsKey(Keys.MOUTH) && Util.str(k, Keys.WORD).equals("hi") && w.containsKey(Keys.MOUTH), kept);
    }

    private static List<String> s(String spaced) { return List.of(spaced.split(" ")); }

    static void sounds() throws IOException {
        Map<String, String[]> dict = Phonemes.read(Path.of(Phonemes.DICTIONARY));   // the bundled dictionary (the tests run from the app folder)
        check(dict.size() > 120_000, dict.size());
        eq(Phonemes.of("Hello,", "en", dict), s("HH AH L OW"));
        eq(Phonemes.of("conch", "hinglish", dict), s("K AA N CH"));
        // Hindi in Devanagari: the vowel each consonant carries, a halant's none, the last one's dropped; the nasal dot
        eq(Phonemes.of("कमल", "hi", dict), s("K AH M AH L"));
        eq(Phonemes.of("नमस्ते", "hi", dict), s("N AH M AH S T EY"));
        eq(Phonemes.of("हिंदी", "hi", dict), s("HH IH N D IY"));
        eq(Phonemes.of("कंबल", "hi", dict), s("K AH M B AH L"));
        eq(Phonemes.of("क़िला", "hi", dict), s("K IH L AA"));
        eq(Phonemes.of("आप", "hinglish", dict), s("AA P"));
        eq(Phonemes.of("धड़कता", "hi", dict), s("D AH R AH K T AA"));   // an "a" between syllables isn't said
        eq(Phonemes.of("समझना", "hi", dict), s("S AH M AH JH N AA"));
        // Hindi in Latin letters: by letter rules first when the video is in Hindi, after the dictionary otherwise
        eq(Phonemes.of("kya", "hi", dict), s("K Y AA"));
        eq(Phonemes.of("nahi", "hi", dict), s("N AH HH IY"));
        eq(Phonemes.of("mujhe", "hi", dict), s("M UH JH EY"));
        eq(Phonemes.of("bhai", "hinglish", Map.of()), s("B AE"));
        eq(Phonemes.of("zorp", "en", Map.of()), s("Z OW R P"));
        eq(Phonemes.of("123", "en", dict), List.of());
    }

    static void shapes() {
        // lips together for M, wide open for AA; a vowel twice a consonant's time
        eq(MouthShapes.word(s("M AA"), 0.3), List.of(Util.obj(Keys.AT, 0.0, Keys.SHAPE, "A"), Util.obj(Keys.AT, 0.1, Keys.SHAPE, "D")));
        // a gliding vowel is two shapes; an H takes the shape after it
        eq(MouthShapes.word(s("HH AY"), 0.3).stream().map(c -> c.get(Keys.SHAPE)).toList(), List.of("D", "B"));
        eq(MouthShapes.word(s("Y UW"), 0.3).stream().map(c -> c.get(Keys.SHAPE)).toList(), List.of("B", "F"));
        eq(MouthShapes.word(s("F AY V"), 0.4).stream().map(c -> c.get(Keys.SHAPE)).toList(), List.of("G", "D", "B", "G"));
        // the same shape twice in a row is one; a shape too short to see is left out
        eq(MouthShapes.word(s("S T IY"), 0.4).size(), 1);
        List<Map<String, Object>> quick = MouthShapes.word(s("B AA T"), 0.06);
        check(quick.size() <= 2 && quick.get(0).get(Keys.AT).equals(0.0), quick);
        // (review 2026-12-15) a word too quick for every shape: its vowels' shapes carry it, not the first consonant's alone
        eq(MouthShapes.word(s("P AH CH CH IY S"), 0.12).stream().map(c -> c.get(Keys.SHAPE)).toList(), List.of("C", "B"));
        eq(MouthShapes.word(s("P AH CH CH IY S"), 0.6).stream().map(c -> c.get(Keys.SHAPE)).toList(), List.of("A", "C", "B"));
        // no sounds (a number, a sign): open and close
        eq(MouthShapes.word(List.of(), 0.4).stream().map(c -> c.get(Keys.SHAPE)).toList(), List.of("C", "B"));
        // every shape is one of the nine, in time order inside the word
        for (String w : List.of("the", "quick", "brown", "fox", "jumps", "over", "lazy", "dog", "नमस्ते", "accha")) {
            List<Map<String, Object>> cues = MouthShapes.word(Phonemes.of(w, "hinglish"), 0.45);
            double t = -1;
            for (Map<String, Object> c : cues) {
                check(MouthShapes.SHAPES.contains(Util.str(c, Keys.SHAPE)) && Util.num(c, Keys.AT) > t && Util.num(c, Keys.AT) < 0.45, w, cues);
                t = Util.num(c, Keys.AT);
            }
        }
        // words: the shapes added to a copy, the words given left as they were
        List<Map<String, Object>> words = List.of(Util.obj(Keys.WORD, "mama", Keys.START, 0.2, Keys.END, 0.6));
        List<Map<String, Object>> out = MouthShapes.words(words, "en", Map.of());
        check(!words.get(0).containsKey(Keys.MOUTH) && Util.list(out.get(0).get(Keys.MOUTH)).size() == 4, out);
    }

    static void cache() throws IOException {
        Path audio = Files.createDirectories(Config.ud().resolve("lipsync-test")).resolve("voice.wav");
        Files.write(audio, new byte[]{0});
        List<Map<String, Object>> words = new ArrayList<>(List.of(Util.obj(Keys.WORD, "hello", Keys.START, 0.1, Keys.END, 0.5), Util.obj(Keys.WORD, "there", Keys.START, 0.6, Keys.END, 0.9)));
        List<Map<String, Object>> a = MouthCache.words(audio, words, "en");
        Path kept = MouthCache.fileFor(audio);
        check(Files.isRegularFile(kept) && kept.getFileName().toString().equals("voice.wav.mouth.json"), kept);
        Map<String, Object> file = Json.parseObject(Files.readString(kept));
        eq(Util.list(file.get(Keys.WORDS)).size(), 2, file);
        check(a.size() == 2 && !Util.list(a.get(0).get(Keys.MOUTH)).isEmpty() && !words.get(0).containsKey(Keys.MOUTH), a);
        // the same words again: the same shapes; words timed again: worked out afresh, and the file follows
        eq(MouthCache.words(audio, words, "en"), a);
        words.set(1, Util.obj(Keys.WORD, "there", Keys.START, 0.6, Keys.END, 1.4));
        List<Map<String, Object>> b = MouthCache.words(audio, words, "en");
        check(!Json.parseObject(Files.readString(kept)).get(Keys.SIG).equals(file.get(Keys.SIG)) && !b.get(1).equals(a.get(1)), b);
        // a broken file is only worked out again
        Files.writeString(kept, "{not json");
        eq(MouthCache.words(audio, words, "en"), b);
        eq(MouthCache.words(audio, List.of(), "en"), List.of());
        // (review 2026-12-15) a voice that isn't there (gone to Recently deleted, or missing) gets no stray file where it was,
        // and nor does one outside user-data; its shapes are still worked out
        Path gone = audio.resolveSibling("gone.wav");
        check(!MouthCache.words(gone, words, "en").isEmpty() && !Files.exists(MouthCache.fileFor(gone)), MouthCache.fileFor(gone));
        Path elsewhere = Files.createTempDirectory("lipsync-outside").resolve("voice.wav");
        Files.write(elsewhere, new byte[]{0});
        check(!MouthCache.words(elsewhere, words, "en").isEmpty() && !Files.exists(MouthCache.fileFor(elsewhere)), elsewhere);
        eq(MouthCache.fileFor(null), null);
    }

    /** (2026-12-15, owner) A word's mouth ends at the voice's last sound, not at whisper's word end; a silent word has none. */
    static void soundEnd() throws IOException {
        int rate = 16000;
        byte[] pcm = new byte[rate * 2 * 2];   // 2 s: a tone from 0.2 to 0.6 s, then quiet hiss (a pause)
        java.util.Random rnd = new java.util.Random(7);
        for (int i = 0; i < rate * 2; i++) {
            double t = i / (double) rate, v = t >= 0.2 && t < 0.6 ? 0.4 * Math.sin(2 * Math.PI * 220 * t) : (rnd.nextDouble() - 0.5) * 0.002;
            short x = (short) Math.round(v * 32767);
            pcm[i * 2] = (byte) (x & 0xff);
            pcm[i * 2 + 1] = (byte) (x >> 8);
        }
        Path wav = Files.createDirectories(Config.ud().resolve("lipsync-test")).resolve("tone.wav");
        try (javax.sound.sampled.AudioInputStream in = new javax.sound.sampled.AudioInputStream(new java.io.ByteArrayInputStream(pcm), new javax.sound.sampled.AudioFormat(rate, 16, 1, true, false), rate * 2L)) {
            javax.sound.sampled.AudioSystem.write(in, javax.sound.sampled.AudioFileFormat.Type.WAVE, wav.toFile());
        }
        SoundEnergy e = SoundEnergy.read(wav);
        check(e != null, "wav read");
        double len = e.soundLength(0.1, 1.0);
        check(Math.abs(len - 0.5) < 0.05, "the sound ends at 0.6 s, not at the word's end 1.0: ", len);
        eq(e.soundLength(1.0, 1.8), 0.0);
        List<Map<String, Object>> words = List.of(Util.obj(Keys.WORD, "hello", Keys.START, 0.1, Keys.END, 1.0), Util.obj(Keys.WORD, "there", Keys.START, 1.1, Keys.END, 1.6));
        List<Map<String, Object>> out = MouthCache.words(wav, words, "en");
        double mouthLen = Util.num(out.get(0), Keys.MOUTH_LEN);
        check(Math.abs(mouthLen - len) < 1e-9, out.get(0));
        for (Object c : Util.list(out.get(0).get(Keys.MOUTH))) check(Util.num(Util.map(c), Keys.AT) < mouthLen, "a shape after the last sound", c);
        check(Util.list(out.get(0).get(Keys.MOUTH)).size() >= 2, out.get(0));   // the shapes are spread over the sound, none lost
        eq(Util.num(out.get(1), Keys.MOUTH_LEN), 0.0);
        check(Util.list(out.get(1).get(Keys.MOUTH)).isEmpty(), "a word said over silence keeps its mouth shut", out.get(1));
        // the saved file keeps the length, and a second asking gives the same
        eq(MouthCache.words(wav, words, "en"), out);
        // no readable audio (not a WAV): the word's own end, no length
        Path junk = wav.resolveSibling("junk.wav");
        Files.write(junk, new byte[]{0, 1, 2});
        check(!MouthCache.words(junk, words, "en").get(0).containsKey(Keys.MOUTH_LEN), "no length without sound to read");
    }
}
