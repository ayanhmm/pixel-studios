package pixelstudios.config;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** A site in Connections, built in (from its config file) or the user's own. The studio passes sites around as maps:
 *  this is where their fields are put together. {@code media} is null when the site doesn't say; {@code test} and
 *  {@code testBody} are "" when it has none. */
public record Site(String id, String name, String url, String note, String plan, List<?> domains, String kind, String type,
                   List<?> media, String test, String testBody) {

    /** A built-in site as the studio holds it. */
    Map<String, Object> builtIn() {
        Map<String, Object> m = Util.obj(Keys.ID, id, Keys.NAME, name, Keys.URL, url, Keys.NOTE, note, Keys.DOMAINS, domains, Keys.PLAN, plan,
                Keys.CUSTOM, false, Keys.KIND, kind, Keys.TYPE, type);
        optional(m);
        return m;
    }

    /** One of the user's own, as its file in user-data/connections/sites/ keeps it. */
    public Map<String, Object> saved() {
        Map<String, Object> m = Util.obj(Keys.ID, id, Keys.NAME, name, Keys.URL, url, Keys.NOTE, note, Keys.PLAN, plan, Keys.DOMAINS, domains,
                Keys.KIND, kind, Keys.TYPE, type);
        optional(m);
        return m;
    }

    private void optional(Map<String, Object> m) {
        if (media != null) m.put(Keys.MEDIA, media);   // which media a scorer or remover works on
        if (!test.isEmpty()) m.put(Keys.TEST, test);   // an open API's Test address
        if (!testBody.isEmpty()) m.put(Keys.TEST_BODY, testBody);   // and what it sends (JSON: then it's a POST)
    }
}
