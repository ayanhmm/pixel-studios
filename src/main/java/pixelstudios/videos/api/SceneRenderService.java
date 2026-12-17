package pixelstudios.videos.api;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.util.Map;

/** Making a scene and its voice on this Mac. Called outside the lock. */
public interface SceneRenderService {
    /** Makes the scene's video with its local renderer: {html, duration, fps?, quality?}. */
    Response render(String reelId, String clipId, Map<String, Object> body);

    /** The scene's voice, plain or expressive. */
    Response makeVoice(String reelId, String clipId, Map<String, Object> body);

    /** A voice from the Mac; the request carries the file. */
    Response uploadVoice(String reelId, String clipId, Request upload);

    /** Its voice pieces after the first. */
    Response setVoiceMore(String reelId, String clipId, Map<String, Object> body);

    /** A voice piece's words, spoken. */
    Response speakVoiceMore(String reelId, String clipId, Map<String, Object> body);

    /** The narration made what its voice says. */
    Response useHeardWords(String reelId, String clipId, Map<String, Object> body);

    /** Its words timed again. */
    Response retimeVoice(String reelId, String clipId);
}
