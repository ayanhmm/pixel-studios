package pixelstudios.catalog.service;

import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaFindText;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.catalog.api.MediaFind;
import pixelstudios.catalog.api.MediaFindService;
import pixelstudios.store.dao.MediaListDao;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.util.WordSearch;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * (2026-12-28) The paged search of pictures and sounds. It looks through the stored entries (MediaListDao) and makes the
 * page form ({@link Library#imageOut}, {@link Library#audioOut}) only of the items on the page asked for, so a page of
 * 40 out of thousands costs little more than reading their words.
 */
public final class MediaFindServiceImpl implements MediaFindService {
    @Override
    public Map<String, Object> find(MediaFind q) {
        WordSearch words = WordSearch.of(q.words());
        Set<String> only = q.ids() == null ? null : new HashSet<>(q.ids());
        List<String> kinds = q.kind().isEmpty() ? List.of() : List.of(q.kind().split(","));
        List<Map<String, Object>> hits = new ArrayList<>();
        for (Map<String, Object> x : MediaListDao.all(q.list())) {
            if (!q.hidden() && Util.truthy(x, Keys.HIDDEN)) continue;
            if (only != null && !only.contains(Util.str(x, Keys.ID))) continue;
            if (!kinds.isEmpty() && !kinds.contains(kindOf(q.list(), x)) && !(q.list().equals("images") && kinds.contains(MediaFindText.shelf(x)))) continue;
            if (!q.tags().isEmpty() && !tagsOf(x).containsAll(q.tags())) continue;
            if (!words.want().isEmpty() || !words.not().isEmpty()) if (!words.matches(MediaFindText.of(q.list(), x))) continue;
            hits.add(x);
        }
        sort(hits, q);
        int total = hits.size(), pages = Math.max(1, (total + q.per() - 1) / q.per()), from = Math.min(total, (q.page() - 1) * q.per());
        List<Object> items = new ArrayList<>();
        for (Map<String, Object> x : hits.subList(from, Math.min(total, from + q.per())))
            items.add(q.idsOnly() ? Util.str(x, Keys.ID) : q.list().equals("audio") ? Library.audioOut(x) : Library.imageOut(x));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(Keys.ITEMS, items);
        out.put(CatalogKeys.TOTAL, total);
        out.put(CatalogKeys.PAGE, q.page());
        out.put(CatalogKeys.PER, q.per());
        out.put(CatalogKeys.PAGES, pages);
        return out;
    }

    private static String kindOf(String list, Map<String, Object> x) { return list.equals("audio") ? MediaFindText.audioKind(x) : MediaFindText.imageKind(x); }

    private static List<String> tagsOf(Map<String, Object> x) {
        List<String> out = new ArrayList<>();
        for (Object t : Util.list(x.get(Keys.TAGS))) out.add(String.valueOf(t).toLowerCase(Locale.ROOT));
        return out;
    }

    /** The order asked for (stable: ties keep the list's order, newest first), then a tag's items first. */
    private static void sort(List<Map<String, Object>> xs, MediaFind q) {
        Comparator<Map<String, Object>> by = switch (q.sort()) {
            case "name" -> Comparator.comparing((Map<String, Object> x) -> Util.str(x, Keys.NAME).toLowerCase(Locale.ROOT));
            case "oldest" -> Comparator.comparing((Map<String, Object> x) -> Util.str(x, Keys.CREATED));
            case "short" -> Comparator.comparingDouble((Map<String, Object> x) -> Util.num(x, Keys.DURATION));
            case "long" -> Comparator.comparingDouble((Map<String, Object> x) -> -Util.num(x, Keys.DURATION));
            default -> null;   // blank and newest: as the list is kept
        };
        if (by != null) xs.sort(by);
        if (!q.first().isEmpty()) xs.sort(Comparator.comparingInt((Map<String, Object> x) -> tagsOf(x).contains(q.first()) ? 0 : 1));
    }
}
