package pixelstudios.catalog.api;

import java.util.Map;

/**
 * (2026-12-28) One paged search of the pictures and sounds, for the pickers and the Library's Images and Audio pages:
 * {@code GET or POST /api/images/find} and {@code /api/audio/find}. Words match as the page's search matches them.
 */
public interface MediaFindService {
    /** One page: {items, total, page, per, pages}. Changes nothing. */
    Map<String, Object> find(MediaFind q);
}
