package pixelstudios.addons.voicestudio.voices;

import pixelstudios.util.Probe;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.voicestudio.VoiceRenderChain;
import pixelstudios.addons.voicestudio.VoiceStudio;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Bin;
import pixelstudios.store.Layout;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.voices.OwnVoice;
import pixelstudios.voices.VoiceEffects;
import pixelstudios.voices.VoiceMore;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The owner's own named voices, and a voice card's effects. */
public final class MyVoices {
    // ---- (2026-12-08, Ayan: "allow user to add/rename custom voices with his own sliding settings") the owner's own
    // voices: named settings of the Voice and Clean tabs, listed with the ready-made ones in the Voice tab's dropdown.
    // Picking one copies its settings onto the take (or a voice card's effects): changing or deleting it later changes
    // nothing already set. Kept in user-data/settings/voice-studio-voices.json (on its own: this folder's user-data/).
    static final int MAX_VOICES = 60, MAX_NAME = 40;
    static Path voicesFile() { return Layout.dir("settings.json").getParent().resolve("voice-studio-voices.json"); }
    static List<Map<String, Object>> voiceList() { return U.maps(StoreFiles.readJson(voicesFile(), U.obj("voices", List.of())).get("voices")); }

    /** GET voice-studio/voices; POST voice-studio/voices {id?, name, clean?, voice?} (a new one, or one renamed or
     *  changed: what isn't sent stays); DELETE voice-studio/voices/&lt;id&gt;. Each answers {voices}. */
    public static Resp voices(Req q, List<String> p) {
        synchronized (Store.LOCK) {
            List<Map<String, Object>> all = new ArrayList<>(voiceList());
            String m = q.method();
            if (m.equals("GET") && p.size() == 2) return Resp.ok(U.obj("voices", all));
            if (m.equals("DELETE") && p.size() == 3) {
                Map<String, Object> gone = all.stream().filter(v -> U.str(v, "id").equals(p.get(2))).findFirst().orElse(null);
                if (gone == null) return Resp.err(404, "There's no voice " + p.get(2) + ".");
                all.remove(gone);
                StoreFiles.writeJson(voicesFile(), U.obj("voices", all));
                Bin.put("voice-preset", U.str(gone, "name"), List.of(), U.obj("voice", gone));   // (code review 2026-12-08 #7) to Recently deleted
                return Resp.ok(U.obj("voices", all));
            }
            if (!m.equals("POST") || p.size() != 2) return null;
            Map<String, Object> b = q.body();
            for (String k : b.keySet()) if (!List.of("id", "name", "clean", "voice").contains(k)) return Resp.err(400, "A voice has id, name, clean and voice, not " + k);
            String id = U.str(b, "id");
            Map<String, Object> was = id.isEmpty() ? null : all.stream().filter(v -> U.str(v, "id").equals(id)).findFirst().orElse(null);
            if (!id.isEmpty() && was == null) return Resp.err(404, "There's no voice " + id + ".");
            String name = b.containsKey("name") ? U.str(b, "name").strip() : U.str(was, "name");
            if (name.isEmpty() || name.length() > MAX_NAME) return Resp.err(400, "Give the voice a name of 1 to " + MAX_NAME + " characters.");
            if (all.stream().anyMatch(v -> v != was && U.str(v, "name").equalsIgnoreCase(name))) return Resp.err(409, "You already have a voice called “" + name + "”.");
            Map<String, Object> clean = b.containsKey("clean") ? U.map(b.get("clean")) : U.map(was == null ? null : was.get("clean")),
                    voice = b.containsKey("voice") ? U.map(b.get("voice")) : U.map(was == null ? null : was.get("voice"));
            String bad = VoiceEffects.error(U.obj("clean", clean, "voice", voice));
            if (bad != null) return Resp.err(400, bad.replace("effects", "the voice's settings"));
            if (was == null && all.size() >= MAX_VOICES) return Resp.err(400, "You can keep at most " + MAX_VOICES + " voices: delete one first.");
            Map<String, Object> v = new java.util.LinkedHashMap<>();
            v.put("id", was == null ? "vv-" + U.hex(3) : id);
            v.put("name", name);
            v.put("clean", new java.util.LinkedHashMap<>(clean));
            v.put("voice", new java.util.LinkedHashMap<>(voice));
            if (was == null) all.add(v); else all.set(all.indexOf(was), v);
            StoreFiles.writeJson(voicesFile(), U.obj("voices", all));
            return Resp.ok(U.obj("voice", v, "voices", all));
        }
    }

    /** A voice made here says so (Source: where it came from). Under the lock. */
    public static void from(Map<String, Object> a) {
        if (a == null) return;
        a.put("source", "voice studio");
        MediaStore.saveAudio(a);
    }

    /** The plan rendered and kept: in Catalog → Audios as a voiceover, and as a scene's voice when one is named. */
    public static Resp save(Map<String, Object> body) throws IOException, InterruptedException {
        String name = U.str(body, "name").strip();
        if (name.isEmpty() || name.length() > 80) return Resp.err(400, "Give it a name of at most 80 characters.");
        List<Object> tags = MediaDetails.tags(body.get("tags"));
        if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
        if (!tags.contains("user recording")) { tags = new ArrayList<>(tags); tags.add(0, "user recording"); }
        boolean scene = U.truthy(body, "reel") || U.truthy(body, "clip");
        if (scene) {
            synchronized (Store.LOCK) { if (Store.sceneNow(U.str(body, "reel"), U.str(body, "clip")) == null) return Resp.err(404, "That scene isn't there any more."); }
        }
        Map<String, Object> plan = U.map(body.get("plan"));
        // (2026-12-08, Ayan: lyrics on the studio on its own, "kept and timed") a voice not for a scene may carry the
        // words it says: kept on the audio (lyrics) with each word's time (words, seconds into it), timed like a voice
        // piece's (the word-timing model when there is one, else laid over where it speaks); the studio opens it with them
        String lyrics = scene ? "" : U.str(body, "lyrics").strip();
        if (lyrics.length() > VoiceStudio.MAX_LYRICS) return Resp.err(400, "The words are at most " + VoiceStudio.MAX_LYRICS + " characters.");
        Path out = VoiceRenderChain.render(plan);
        Map<String, Object> studio = VoiceStudio.keep(plan);   // its takes and settings, to open it again as it was
        List<Object> words = null;
        if (!lyrics.isEmpty()) {
            studio.put("lyrics", lyrics);
            String lang = Scenes.LANGUAGES.contains(U.str(body, "language")) ? U.str(body, "language") : "hinglish";   // (as a scene's, when not said)
            words = VoiceMore.time(out, Probe.duration(out), lyrics, lang, "");
        }
        if (scene) {
            Resp r = OwnVoice.attachOwn(U.str(body, "reel"), U.str(body, "clip"), out, "recording", name, tags);
            if (r.status() == 200) synchronized (Store.LOCK) { String id = U.str(U.map(U.map(r.body()).get("audio")), "id"); keepPlan(id, studio); from(Store.AUDIO.get(id)); }
            return r;
        }
        synchronized (Store.LOCK) {
            Map<String, Object> a = MediaStore.keepAudio(out, name, "voice", tags, "Recorded in the voice studio");
            if (!lyrics.isEmpty()) { a.put("lyrics", lyrics); a.put("words", words); }
            keepPlan(U.str(a, "id"), studio);
            from(a);
            return Resp.ok(U.obj("audio", Library.audioOut(a)));
        }
    }

    /** (2026-12-02) A voice card's effects: checked in the core (VoiceEffects), kept even when the studio isn't installed. */
    static String effectsError(Object v) { return VoiceEffects.error(v); }
    static boolean hasEffects(Map<String, Object> fx) { return VoiceEffects.any(fx); }
    /** A made voice with a voice card's effects on it (cleaned, pitched, tuned…), as the studio would: a new WAV. */
    public static Path applyEffects(Path wav, Map<String, Object> fx) throws IOException, InterruptedException {
        Files.createDirectories(VoiceStudio.dir());
        Path piece = VoiceStudio.dir().resolve("piece-" + U.hex(6) + ".wav");
        VoiceStudio.toWav(wav, piece);
        try {
            return VoiceRenderChain.render(U.obj("pieces", List.of(U.obj("piece", piece.getFileName().toString().replaceFirst("\\.wav$", ""), "clean", U.map(fx.get("clean")), "voice", U.map(fx.get("voice"))))));
        } finally { Files.deleteIfExists(piece); }
    }

    /** The studio plan kept on the saved audio (Catalog → Audios), under the lock. */
    static void keepPlan(String audioId, Map<String, Object> studio) {
        Map<String, Object> a = Store.AUDIO.get(audioId);
        if (a == null) return;
        a.put("studio", studio);
        MediaStore.saveAudio(a);
    }
}
