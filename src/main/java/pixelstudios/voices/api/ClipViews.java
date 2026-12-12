package pixelstudios.voices.api;

import java.util.Map;

/** A scene as the page is told about it, for the voice routes, which answer with one. Owned by voices and answered by
 *  videos (videos.ClipViewsImpl), so voices never depends on videos. */
public interface ClipViews {
    Map<String, Object> clipOut(Map<String, Object> reel, Map<String, Object> clip);
}
