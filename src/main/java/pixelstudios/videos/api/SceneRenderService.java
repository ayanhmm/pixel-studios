package pixelstudios.videos.api;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import java.util.Map;

/** Making a scene and its voice on this Mac. Called outside the lock. */
public interface SceneRenderService {
    /** Makes the scene's video with its local renderer: {html, duration, fps?, quality?}. */
    Resp render(String reelId, String clipId, Map<String, Object> body);

    /** The scene's voice, plain or expressive. */
    Resp makeVoice(String reelId, String clipId, Map<String, Object> body);

    /** A voice from the Mac; the request carries the file. */
    Resp uploadVoice(String reelId, String clipId, Req upload);

    /** Its voice pieces after the first. */
    Resp setVoiceMore(String reelId, String clipId, Map<String, Object> body);

    /** A voice piece's words, spoken. */
    Resp speakVoiceMore(String reelId, String clipId, Map<String, Object> body);

    /** The narration made what its voice says. */
    Resp useHeardWords(String reelId, String clipId, Map<String, Object> body);

    /** Its words timed again. */
    Resp retimeVoice(String reelId, String clipId);
}
