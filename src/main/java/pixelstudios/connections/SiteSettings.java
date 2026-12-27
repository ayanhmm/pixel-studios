package pixelstudios.connections;

import pixelstudios.connections.api.ConnectionKeys;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.Map;

/** The owner's own settings of a site (user-data/…/site-settings/&lt;id&gt;.json), typed; empty where nothing was chosen. */
public final class SiteSettings {
    private SiteSettings() {}

    private static Map<String, Object> of(String id) { return Util.map(Store.SITE_SETTINGS.get(id)); }

    /** The owner's own limit {count, per, note?}, or empty: then the default applies. */
    public static Map<String, Object> limit(String id) { return Util.map(of(id).get(ConnectionKeys.LIMIT)); }

    /** The owner's own icon as a path in user-data, or "". */
    public static String icon(String id) { return Util.str(of(id), Keys.ICON); }

    /** The owner's own usage notes, or null when there are none. */
    public static Object usageNotes(String id) { return of(id).get(ConnectionKeys.USAGE_NOTES); }

    /** What the last Test said, or null when it was never tested. */
    public static Object lastTest(String id) { return of(id).get(Keys.LAST_TEST); }

    /** A copy of them all, to change and save with {@link Sites#saveSettings}. */
    public static Map<String, Object> copy(String id) { return new LinkedHashMap<>(of(id)); }
}
