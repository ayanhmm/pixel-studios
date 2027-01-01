package pixelstudios.voices;

import pixelstudios.catalog.VoiceSamples;
import pixelstudios.config.Config;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.Bin;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * (2026-12-29) What a voice model can do itself: the "acting" block of its folder's pixel-host.json —
 * {"emotions": [...], "emotions_by_language": {"en": [...]}, "directions": true, "voice_description": true, "voice_sample": true,
 * "emotion_sample": true, "seed": true, "takes_speed": false}. emotions_by_language, when it names the line's language, takes the place of emotions.
 * A model that declares none of these gets exactly the request and the sound it always got (of() is null for it).
 * A model that acts an emotion gets that emotion (and its intensity) and the studio adds no sound of its own for it:
 * no emotion speed, pitch, volume or reverb (its pauses, the owner's own speeds and the voice card's effects still apply).
 */
public final class VoiceActing {
    /** The longest direction or voice description, in characters. */
    public static final int MAX_TEXT = 300;
    /** The longest voice sample sent, in seconds, and its biggest file. */
    public static final int SAMPLE_SECONDS = 30;
    public static final long SAMPLE_BYTES = 10L * 1024 * 1024;

    final Set<String> emotions;
    final boolean directions, description, sample, seed, takesSpeed, feeling;   // feeling: it borrows a line's from a recording (VoiceEmotions)

    private VoiceActing(Set<String> emotions, boolean directions, boolean description, boolean sample, boolean seed, boolean takesSpeed, boolean feeling) {
        this.emotions = emotions; this.directions = directions; this.description = description; this.sample = sample; this.seed = seed; this.takesSpeed = takesSpeed; this.feeling = feeling;
    }

    /** A voice model's abilities, or null when it declares none (the studio speaks with it as it always did). */
    public static VoiceActing of(Map<String, Object> model) { return of(model, ""); }

    /** The same, for lines in this language ("hi", "en"…): a model may act other emotions in other languages. */
    public static VoiceActing of(Map<String, Object> model, String language) {
        if (model == null || !(model.get(Keys.ACTING) instanceof Map<?, ?> raw)) return null;
        Map<String, Object> a = Util.map(raw);
        Object list = a.get(Keys.EMOTIONS);
        if (a.get(Keys.EMOTIONS_BY_LANGUAGE) instanceof Map<?, ?> by && language != null && by.containsKey(language.toLowerCase(Locale.ROOT).strip()))
            list = by.get(language.toLowerCase(Locale.ROOT).strip());
        Set<String> emos = new LinkedHashSet<>();
        for (Object o : Util.list(list)) if (o instanceof String s && !s.isBlank() && s.length() <= 30) emos.add(s.toLowerCase(Locale.ROOT).strip());
        VoiceActing v = new VoiceActing(emos, a.get(Keys.DIRECTIONS) == Boolean.TRUE, a.get(Keys.VOICE_DESCRIPTION) == Boolean.TRUE,
                a.get(Keys.VOICE_SAMPLE) == Boolean.TRUE, a.get(Keys.SEED) == Boolean.TRUE, a.get(Keys.TAKES_SPEED) != Boolean.FALSE, a.get(Keys.EMOTION_SAMPLE) == Boolean.TRUE);
        return v.emotions.isEmpty() && !(a.get(Keys.EMOTIONS_BY_LANGUAGE) instanceof Map<?, ?> m && !m.isEmpty()) && !v.directions && !v.description && !v.sample && !v.feeling && !v.seed && v.takesSpeed ? null : v;
    }

    /** What a host said when it wouldn't speak: its {"error": …} text, cut short, or "" when it gave none. */
    public static String hostSays(byte[] body) {
        try {
            Object o = Json.parse(new String(body, java.nio.charset.StandardCharsets.UTF_8));
            if (o instanceof Map<?, ?> m && m.get("error") instanceof String s && !s.isBlank()) return VoiceLines.cut(s.strip(), 300);
        } catch (RuntimeException ignored) { /* not JSON: nothing to add */ }
        return "";
    }

    public boolean usesDescription() { return description; }
    public boolean usesSample() { return sample; }
    public boolean takesDirections() { return directions; }
    public boolean borrowsFeeling() { return feeling; }

    /** The direction sent for a piece: its own, else its delivery's description as it applies to the scene (2026-12-30), with a
     *  low intensity said in words, else the emotion in plain words ("" when no delivery was picked). */
    String directionFor(VoiceLines.Piece pc) {
        if (!directions) return "";
        if (!pc.direction().isBlank()) return pc.direction();
        return pc.described().isBlank() ? plain(pc.emotion(), pc.intensity()) : withIntensity(pc.described(), pc.intensity());
    }

    /** A description is written for full strength: below it, how much to hold back is added (left out where it wouldn't fit). */
    static String withIntensity(String described, double intensity) {
        String less = intensity < 0.4 ? "Only a slight touch of it." : intensity <= 0.8 ? "Hold it back a little." : "";
        String d = described.strip();
        if (less.isEmpty() || d.length() + less.length() + 2 > MAX_TEXT) return d;
        return d + (d.matches("(?s).*[.!?]$") ? " " : ". ") + less;
    }

    /** It says this piece the way it should itself: the studio adds no emotion sound. */
    boolean acts(VoiceLines.Piece pc) {
        return !directionFor(pc).isBlank() || (!pc.emotion().isBlank() && emotions.contains(pc.emotion()));
    }

    /** The piece as the studio shapes it for this model: an acted one keeps its pause and own speed, and loses the emotion's sound. */
    VoiceLines.Piece shaped(VoiceLines.Piece pc) {
        return acts(pc) ? bare(pc) : pc;
    }

    /** A piece with no sound of its emotion put on by the studio: only its pause and its own speed. */
    static VoiceLines.Piece bare(VoiceLines.Piece pc) {
        return new VoiceLines.Piece(pc.text(), pc.ownSpeed(), 0, 0, 0, pc.pauseAfter(), pc.emotion(), pc.intensity(), pc.direction(), pc.ownSpeed(), pc.described(), pc.emotionSample());
    }

    /** The extra fields this model gets for one piece, added to the old request (which stays as it was). */
    void addTo(Map<String, Object> req, VoiceLines.Piece pc, Map<String, Object> card, String sampleB64) {
        if (!pc.emotion().isBlank() && emotions.contains(pc.emotion())) { req.put(Keys.EMOTION, pc.emotion()); req.put(Keys.INTENSITY, Util.round3(pc.intensity())); }
        String d = directionFor(pc);
        if (!d.isBlank()) req.put(Keys.DIRECTION, d);
        if (description && !VoiceSamples.described(card).isBlank()) req.put(Keys.VOICE_DESCRIPTION, VoiceSamples.described(card));   // its own, else its voice sample's
        if (sample && sampleB64 != null) req.put(Keys.VOICE_SAMPLE, sampleB64);
        if (seed) req.put(Keys.SEED, seedOf(card));
    }

    /** The same seed for every line of a voice: the card's own, else one made from its id (0 with no card). */
    static long seedOf(Map<String, Object> card) {
        if (card == null) return 0;
        if (card.get(Keys.SEED) instanceof Number n) return n.longValue();
        return Integer.toUnsignedLong(Util.str(card, Keys.ID).hashCode()) % 2_147_483_647L;
    }

    // ------------------------------------------------------------ emotion and intensity in plain words
    private static Map<String, Object> table;

    /** "Say it happily." from voice-directions.json: per emotion three phrases, for a low, middle and high intensity. */
    static synchronized String plain(String emotion, double intensity) {
        if (table == null) {
            Path dir = Config.options();
            table = dir == null ? Map.of() : StoreFiles.readJson(dir.resolve("voice-directions.json"), new LinkedHashMap<>());
        }
        List<Object> ph = Util.list(table.get(emotion == null ? "" : emotion.toLowerCase(Locale.ROOT).strip()));
        if (ph.size() < 3) return "";
        return String.valueOf(ph.get(intensity < 0.4 ? 0 : intensity > 0.8 ? 2 : 1));
    }

    // ------------------------------------------------------------ the voice sample
    /** A voice card's sample, as base64 WAV (mono, 24 kHz, at most 30 s), for a model that copies a voice; null when this
     *  model doesn't use one. Read outside the lock. Sent only to the model on this computer, never anywhere else. */
    String sampleFor(Map<String, Object> card, String delivery) throws IOException, InterruptedException {
        return sample ? wav(recordingOf(card, delivery)) : null;
    }

    /** The samples of a voice's pieces, by delivery: each recording is read once. */
    Map<String, String> samplesFor(Map<String, Object> card, List<VoiceLines.Piece> pieces) throws IOException, InterruptedException {
        Map<String, String> out = new LinkedHashMap<>();
        Map<Path, String> read = new LinkedHashMap<>();
        if (sample) for (VoiceLines.Piece pc : pieces) if (!out.containsKey(pc.emotion())) {
            Path src = recordingOf(card, pc.emotion());
            if (!read.containsKey(src)) read.put(src, wav(src));
            out.put(pc.emotion(), read.get(src));
        }
        return out;
    }

    /** The file a voice card's sample is: a voice sample's (Catalog), in the line's delivery when it has that variant, or a Library sound. */
    private static Path recordingOf(Map<String, Object> card, String delivery) throws IOException {
        if (card == null || Util.str(card, Keys.SAMPLE).isBlank()) throw new IOException("This voice model speaks in a voice copied from a sample: give the voice card a voice sample from the Catalog, or a sound from the Library.");
        String id = Util.str(card, Keys.SAMPLE);
        if (!VoiceSamples.names(id) && !Util.truthy(card, Keys.SAMPLE_OK)) throw new IOException("Tick that the voice sample is your own voice, or used with permission, before it is used.");
        return file(id, delivery, "voice card's ");
    }

    /** The file of a voice sample in the Catalog (said to be allowed when it was added, 2026-12-31) or of a sound in the Library. */
    static Path file(String id, String delivery, String whose) throws IOException {
        if (VoiceSamples.names(id)) {
            Path f;
            synchronized (Store.LOCK) { Map<String, Object> x = VoiceSamples.get(id); f = x == null ? null : VoiceSamples.recording(x, delivery); }
            if (f == null || !Files.isRegularFile(f)) throw new IOException("The " + whose + "voice sample isn't in the Catalog any more: choose another.");
            return f;
        }
        Map<String, Object> a;
        synchronized (Store.LOCK) { a = Store.AUDIO.get(id); }
        if (a == null) throw new IOException("The " + whose + "sample isn't in the Library any more.");
        Path src = Bin.ud(Util.str(a, Keys.FILE));
        if (src == null || !Files.isRegularFile(src)) throw new IOException("The " + whose + "sample file is missing.");
        return src;
    }

    static String wav(Path src) throws IOException, InterruptedException {
        Path tmp = Files.createTempFile("pixel-sample-", ".wav");
        try {
            VoiceTiming.ffmpeg(List.of("-i", src.toString(), "-t", String.valueOf(SAMPLE_SECONDS), "-ac", "1", "-ar", String.valueOf(Voice.SR), "-c:a", "pcm_s16le", tmp.toString()));
            if (Files.size(tmp) > SAMPLE_BYTES) throw new IOException("The voice sample is too big.");
            return Base64.getEncoder().encodeToString(Files.readAllBytes(tmp));
        } finally { Files.deleteIfExists(tmp); }
    }

    /** A voice card's description and sample: null when fine, else why not. */
    static String cardError(Map<String, Object> x) {
        if (x.get(Keys.DESCRIPTION) != null && !(x.get(Keys.DESCRIPTION) instanceof String s && s.length() <= MAX_TEXT)) return "a voice's description is text of at most " + MAX_TEXT + " characters";
        if (x.get(Keys.SAMPLE) != null && !(x.get(Keys.SAMPLE) instanceof String s && s.length() <= 80)) return "a voice's sample is the id of a voice sample in the Catalog, or of a sound in the Library";
        if (x.get(Keys.SAMPLE_OK) != null && !(x.get(Keys.SAMPLE_OK) instanceof Boolean)) return "a voice's sample_ok is true or false";
        if (x.get(Keys.SEED) != null && !(x.get(Keys.SEED) instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 2_147_483_647d && n.doubleValue() == Math.floor(n.doubleValue()))) return "a voice's seed is a whole number from 0 to 2147483647";
        return null;
    }
}
