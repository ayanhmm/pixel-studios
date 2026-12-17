package pixelstudios.lipsync;

import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-11, owner) A voice's mouth shapes, worked out once and kept in a small file beside its audio
 * (&lt;audio file&gt;.mouth.json: {sig, words: [[{at, shape}…] per word]}). sig names the words, their times, the language
 * and the rules' version, so a voice timed again, or new rules, work them out afresh. The last few are also kept in
 * memory, since a video's page asks for its scenes often.
 */
public final class MouthCache {
    private MouthCache() {}

    /** The file beside an audio file (null for no audio, so a scene whose voice is gone passes it on safely). */
    public static Path fileFor(Path audio) { return audio == null ? null : audio.resolveSibling(audio.getFileName() + ".mouth.json"); }

    /** Only an audio that is there, inside user-data, gets a file beside it: a voice that's gone (in Recently deleted, or
     *  missing) must not get a stray file left where it was, nor a scene's odd path one anywhere on the disk. */
    private static boolean keepBeside(Path audio) {
        try {
            Path root = Config.ud() == null ? null : Config.ud().toAbsolutePath().normalize();
            return Files.isRegularFile(audio) && (root == null || audio.toAbsolutePath().normalize().startsWith(root));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static final int KEEP = 400;
    private static final Map<String, List<Object>> recent = new LinkedHashMap<>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, List<Object>> e) { return size() > KEEP; }
    };

    /** The words with their shapes under "mouth" (a new list; the one given is left as it was). The saved file is
     *  used when it matches, else written afresh (a file that can't be written only means working them out again). */
    public static List<Map<String, Object>> words(Path audio, List<Map<String, Object>> words, String language) {
        if (words.isEmpty()) return List.of();
        String sig = sig(words, language, audio);
        List<Object> shapes;
        synchronized (recent) { shapes = recent.get(audio + "\n" + sig); }
        if (shapes == null) shapes = read(fileFor(audio), sig, words.size());
        if (shapes == null) {
            // (2026-12-15, owner) the shapes end where the voice's sound does, not at the word's end (whisper's runs on into the pause)
            SoundEnergy energy = SoundEnergy.read(audio);
            double[] sound = null;
            if (energy != null) {
                sound = new double[words.size()];
                for (int i = 0; i < sound.length; i++) sound[i] = energy.soundLength(Util.num(words.get(i), Keys.START), Util.num(words.get(i), Keys.END));
            }
            shapes = new ArrayList<>();
            for (Map<String, Object> w : MouthShapes.words(words, language, null, sound)) shapes.add(Util.obj(Keys.MOUTH, w.get(Keys.MOUTH), Keys.MOUTH_LEN, w.get(Keys.MOUTH_LEN)));
            if (keepBeside(audio)) write(fileFor(audio), sig, shapes);
        }
        synchronized (recent) { recent.put(audio + "\n" + sig, shapes); }
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < words.size(); i++) {
            Map<String, Object> w = new LinkedHashMap<>(words.get(i)), kept = Util.map(shapes.get(i));
            w.put(Keys.MOUTH, kept.get(Keys.MOUTH) == null ? List.of() : kept.get(Keys.MOUTH));
            if (kept.get(Keys.MOUTH_LEN) != null) w.put(Keys.MOUTH_LEN, kept.get(Keys.MOUTH_LEN));
            out.add(w);
        }
        return out;
    }

    /** What the words' shapes depend on. */
    static String sig(List<Map<String, Object>> words, String language, Path audio) {
        long size = 0;
        try { size = audio != null && Files.isRegularFile(audio) ? Files.size(audio) : 0; } catch (IOException e) { /* no size: the sig is the words' */ }
        StringBuilder sb = new StringBuilder("v").append(MouthShapes.VERSION).append('|').append(language).append('|').append(size);   // (the audio's size: a voice made again is read again)
        for (Map<String, Object> w : words)
            sb.append('|').append(Util.truthy(w, Keys.WORD) ? Util.str(w, Keys.WORD) : Util.str(w, Keys.TEXT)).append('@').append(Util.num(w, Keys.START)).append('-').append(Util.num(w, Keys.END));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8))).substring(0, 24);
        } catch (NoSuchAlgorithmException e) {
            return Integer.toHexString(sb.toString().hashCode());
        }
    }

    private static List<Object> read(Path f, String sig, int n) {
        try {
            if (!Files.isRegularFile(f) || Files.size(f) > 2_000_000) return null;
            Map<String, Object> m = Json.parseObject(Files.readString(f));
            List<Object> shapes = Util.list(m.get(Keys.WORDS));
            return sig.equals(Util.str(m, Keys.SIG)) && shapes.size() == n ? shapes : null;
        } catch (IOException | RuntimeException e) {
            return null;   // unreadable: worked out again
        }
    }

    private static void write(Path f, String sig, List<Object> shapes) {
        try {
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            Files.writeString(tmp, Json.write(Util.obj(Keys.SIG, sig, Keys.WORDS, shapes)));
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException | RuntimeException e) {
            // not kept: the next asking works them out again
        }
    }
}
