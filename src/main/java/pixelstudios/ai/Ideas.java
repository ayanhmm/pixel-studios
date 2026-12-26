package pixelstudios.ai;

import pixelstudios.util.Keys;
import pixelstudios.store.dao.IdeaDao;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The Idea Board: notes with text and pictures for future videos. One file per idea in user-data/work/ideas/,
 *  pictures in user-data/media/images/ideas/. Routes under /api/ideas
 *  ({@code ai.service.IdeaServiceImpl}); called under Store.LOCK. */
public final class Ideas {
    private Ideas() {}

    /** Plain text from formatted notes: line breaks kept, tags dropped, common entities decoded. */
    public static String htmlToText(String html) {
        String t = html.replaceAll("(?is)<(script|style|template)\\b[^>]*>.*?</\\1\\s*>", "")   // never keep code as text
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)<li[^>]*>", "• ")
                .replaceAll("(?i)</(p|div|li|h[1-6]|ul|ol)>", "\n")
                .replaceAll("<[^>]*>", "")
                .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
                .replace("&amp;", "&")
                .replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n");
        return t.strip();
    }

    static Path path(String id) { return IdeaDao.file(id); }

    public static void save(Map<String, Object> idea) { StoreFiles.writeJson(path(Util.str(idea, Keys.ID)), idea); }

    /* Pinned first, then the most recently changed. */
    /** Ideas for the board's list: notes cut to a short plain preview (GET /api/ideas/<id> has them in full). */
    public static List<Object> light() {
        List<Object> out = new ArrayList<>();
        for (Object o : list()) {
            Map<String, Object> i = new LinkedHashMap<>(Util.map(o));
            String text = Util.str(i, Keys.TEXT);
            boolean formatted = !Util.str(i, Keys.HTML).isBlank();
            i.remove(Keys.HTML);
            i.put(Keys.TEXT, text.length() > PREVIEW ? Util.head(text, PREVIEW) : text);
            i.put(Keys.MORE, text.length() > PREVIEW || formatted);
            i.put(Keys.LIGHT, true);
            out.add(i);
        }
        return out;
    }
    static final int PREVIEW = 280;

    /** Ids of ideas whose title, notes, tags or picture captions contain q (any case). */
    public static List<Object> find(String q) {
        String needle = q.toLowerCase(java.util.Locale.ROOT).strip();
        List<Object> ids = new ArrayList<>();
        for (Object o : list()) {
            Map<String, Object> i = Util.map(o);
            StringBuilder hay = new StringBuilder(Util.str(i, Keys.TITLE)).append(' ').append(Util.str(i, Keys.TEXT));
            for (Object tag : Util.list(i.get(Keys.TAGS))) hay.append(' ').append(tag);
            for (Map<String, Object> img : Util.maps(i.get(Keys.IMAGES))) hay.append(' ').append(Util.str(img, Keys.CAPTION));
            if (needle.isEmpty() || hay.toString().toLowerCase(java.util.Locale.ROOT).contains(needle)) ids.add(i.get(Keys.ID));
        }
        return ids;
    }

    public static List<Object> list() {
        List<Map<String, Object>> all = new ArrayList<>(Store.IDEAS.values());
        all.sort(Comparator.comparing((Map<String, Object> i) -> !Util.truthy(i, Keys.PINNED))
                .thenComparing(Comparator.comparing((Map<String, Object> i) -> Util.str(i, Keys.UPDATED)).reversed()));
        return new ArrayList<>(all);
    }
}
