package pixelstudios.addons.voicestudio.service;

import pixelstudios.addons.voicestudio.api.VoiceLimits;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.addons.voicestudio.render.VoiceRenderChain;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.http.Resp;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.util.U;
import pixelstudios.voices.OwnVoice;
import pixelstudios.voices.VoiceMore;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A voice kept: in Catalog → Audios, or as a scene's voice, with the plan it was made from. */
final class VoiceSaving {
    private VoiceSaving() {}

    /** A voice made here says so (Source: where it came from). Under the lock. */
    static void from(Map<String, Object> a) {
        if (a == null) return;
        a.put(Keys.SOURCE, "voice studio");
        MediaStore.saveAudio(a);
    }

    /** The plan rendered and kept: in Catalog → Audios as a voiceover, and as a scene's voice when one is named. */
    static Resp save(Map<String, Object> body) throws IOException, InterruptedException {
        String name = U.str(body, Keys.NAME).strip();
        if (name.isEmpty() || name.length() > 80) return Resp.err(400, "Give it a name of at most 80 characters.");
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
        if (!tags.contains("user recording")) { tags = new ArrayList<>(tags); tags.add(0, "user recording"); }
        boolean scene = U.truthy(body, Keys.REEL) || U.truthy(body, Keys.CLIP);
        if (scene) {
            synchronized (Store.LOCK) { if (Store.sceneNow(U.str(body, Keys.REEL), U.str(body, Keys.CLIP)) == null) return Resp.err(404, "That scene isn't there any more."); }
        }
        Map<String, Object> plan = U.map(body.get(Keys.PLAN));
        // (2026-12-08, owner: lyrics on the studio on its own, "kept and timed") a voice not for a scene may carry the
        // words it says: kept on the audio (lyrics) with each word's time (words, seconds into it), timed like a voice
        // piece's (the word-timing model when there is one, else laid over where it speaks); the studio opens it with them
        String lyrics = scene ? "" : U.str(body, VoiceStudioKeys.LYRICS).strip();
        if (lyrics.length() > VoiceLimits.MAX_LYRICS) return Resp.err(400, "The words are at most " + VoiceLimits.MAX_LYRICS + " characters.");
        Path out = VoiceRenderChain.render(plan);
        Map<String, Object> studio = VoiceTakeKeeper.keep(plan);   // its takes and settings, to open it again as it was
        List<Object> words = null;
        if (!lyrics.isEmpty()) {
            studio.put(VoiceStudioKeys.LYRICS, lyrics);
            String lang = Scenes.LANGUAGES.contains(U.str(body, Keys.LANGUAGE)) ? U.str(body, Keys.LANGUAGE) : "hinglish";   // (as a scene's, when not said)
            words = VoiceMore.time(out, Probe.duration(out), lyrics, lang, "");
        }
        if (scene) {
            Resp r = OwnVoice.attachOwn(U.str(body, Keys.REEL), U.str(body, Keys.CLIP), out, "recording", name, tags);
            if (r.status() == 200) synchronized (Store.LOCK) { String id = U.str(U.map(U.map(r.body()).get(Keys.AUDIO)), Keys.ID); keepPlan(id, studio); from(Store.AUDIO.get(id)); }
            return r;
        }
        synchronized (Store.LOCK) {
            Map<String, Object> a = MediaStore.keepAudio(out, name, "voice", tags, "Recorded in the voice studio");
            if (!lyrics.isEmpty()) { a.put(VoiceStudioKeys.LYRICS, lyrics); a.put(Keys.WORDS, words); }
            keepPlan(U.str(a, Keys.ID), studio);
            from(a);
            return Resp.ok(U.obj(Keys.AUDIO, Library.audioOut(a)));
        }
    }

    /** The studio plan kept on the saved audio (Catalog → Audios), under the lock. */
    static void keepPlan(String audioId, Map<String, Object> studio) {
        Map<String, Object> a = Store.AUDIO.get(audioId);
        if (a == null) return;
        a.put(VoiceStudioKeys.STUDIO, studio);
        MediaStore.saveAudio(a);
    }
}
