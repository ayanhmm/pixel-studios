package pixelstudios.store.dao;

import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-28) The Catalog's pictures and sounds as they are kept now, for a search to look through: the stored entries
 * themselves, newest first (as {@code catalog.Library.list} and the page's lists order them). Read them, don't change
 * them; whoever asks holds {@link Store#LOCK} (the studio's routes do).
 */
public final class MediaListDao {
    private MediaListDao() {}

    /** list: images or audio. */
    public static List<Map<String, Object>> all(String list) {
        Map<String, Map<String, Object>> m = list.equals("audio") ? Store.AUDIO : Store.IMAGES;
        List<Map<String, Object>> out = new ArrayList<>(m.values());
        out.sort((a, b) -> Util.str(b, Keys.CREATED).compareTo(Util.str(a, Keys.CREATED)));
        return out;
    }
}
