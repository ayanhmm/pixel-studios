package pixelstudios.videos.service;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.videos.SceneRenderer;
import pixelstudios.videos.api.SceneRenderService;
import pixelstudios.voices.VoiceMaker;
import pixelstudios.voices.VoiceMore;
import pixelstudios.voices.VoiceRetime;
import java.io.IOException;
import java.util.Map;

/** A scene made on this Mac, and its voice. */
public final class SceneRenderServiceImpl implements SceneRenderService {
    @Override public Response render(String reelId, String clipId, Map<String, Object> body) {
        return SceneRenderer.renderClip(reelId, clipId, body);
    }

    @Override public Response makeVoice(String reelId, String clipId, Map<String, Object> body) {
        return VoiceMaker.make(reelId, clipId, body);   // the scene's voice, plain or expressive
    }

    @Override public Response uploadVoice(String reelId, String clipId, Request upload) {
        try { return VoiceRetime.upload(reelId, clipId, upload); }   // (2026-12-02) a voice from the Mac
        catch (IOException e) { return Response.err(502, "The voice couldn't be read: " + e.getMessage()); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); return Response.err(500, "Interrupted"); }
    }

    @Override public Response setVoiceMore(String reelId, String clipId, Map<String, Object> body) {
        try { return VoiceMore.set(reelId, clipId, body); }   // (2026-12-08) its voice pieces after the first
        catch (IOException e) { return Response.err(502, "Its words couldn't be timed: " + e.getMessage()); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); return Response.err(500, "Interrupted"); }
    }

    @Override public Response speakVoiceMore(String reelId, String clipId, Map<String, Object> body) {
        try { return VoiceMore.speak(reelId, clipId, body); }   // (2026-12-08) a voice piece's words, spoken
        catch (IOException e) { return Response.err(502, "Making the voice didn't work: " + e.getMessage()); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); return Response.err(500, "Interrupted"); }
    }

    @Override public Response useHeardWords(String reelId, String clipId, Map<String, Object> body) {
        return VoiceRetime.useHeard(reelId, clipId, body);   // (2026-12-02) the narration made what its voice says
    }

    @Override public Response retimeVoice(String reelId, String clipId) {
        try { return VoiceRetime.retime(reelId, clipId); }   // (2026-12-02) its words timed again
        catch (IOException e) { return Response.err(502, "Timing didn't work: " + e.getMessage()); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); return Response.err(500, "Interrupted"); }
    }
}
