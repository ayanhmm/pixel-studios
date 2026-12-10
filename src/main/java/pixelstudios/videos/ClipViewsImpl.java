package pixelstudios.videos;

import pixelstudios.videos.api.ClipViews;
import java.util.Map;

/** Scenes as the page is told about them. */
public final class ClipViewsImpl implements ClipViews {
    @Override public Map<String, Object> clipOut(Map<String, Object> reel, Map<String, Object> clip) { return Model.clipOut(reel, clip); }
}
