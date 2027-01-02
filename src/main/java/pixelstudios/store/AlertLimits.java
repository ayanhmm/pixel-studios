package pixelstudios.store;

import pixelstudios.util.Util;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * (2027-01-02, the owner: "Site Settings can change it, the value is saved in user-data, and it wins over the config")
 * The owner's own limits for alerts, kept in user-data/settings/settings.json as alert_limits {alert id: {limit name: number}}.
 * Only the numbers are kept here; which limits may change, and between what, is the alerts list's (catalog WarningList).
 * Read again only when the file has changed, since a scene's warnings ask for a limit many times.
 */
public final class AlertLimits {
    private AlertLimits() {}

    /** The key in settings.json. */
    public static final String KEY = "alert_limits";

    private static volatile long readAt = Long.MIN_VALUE;
    private static volatile Map<String, Object> now = Map.of();

    /** The owner's value of one limit, or null when the owner hasn't set it. */
    public static Double get(String alert, String limit) {
        Object v = Util.map(all().get(alert)).get(limit);
        return v instanceof Number n ? n.doubleValue() : null;
    }

    /** All of them, as saved. */
    public static Map<String, Object> all() {
        long at;
        try { at = Files.isRegularFile(Store.settingsPath()) ? Files.getLastModifiedTime(Store.settingsPath()).toMillis() : 0; } catch (java.io.IOException e) { at = 0; }
        if (at != readAt) {
            now = Map.copyOf(new LinkedHashMap<>(Util.map(StoreLoader.loadSettings().get(KEY))));
            readAt = at;
        }
        return now;
    }

    /** After settings.json is written (the same second can hide a change from the file's time). */
    public static void reset() { readAt = Long.MIN_VALUE; }
}
