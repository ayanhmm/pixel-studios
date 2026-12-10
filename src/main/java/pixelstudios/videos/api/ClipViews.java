package pixelstudios.videos.api;

import java.util.Map;

/** A scene as the page is told about it, for routes outside the videos package that answer with one. */
public interface ClipViews {
    Map<String, Object> clipOut(Map<String, Object> reel, Map<String, Object> clip);
}
