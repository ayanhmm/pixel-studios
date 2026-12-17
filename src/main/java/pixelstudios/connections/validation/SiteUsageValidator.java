package pixelstudios.connections.validation;

import pixelstudios.connections.api.ConnectionKeys;
import pixelstudios.util.Keys;
import pixelstudios.connections.Sites;
import pixelstudios.util.Util;
import java.util.Map;

/** Whether a site's limit and used count can be kept. Each gives the problem, or null. */
public final class SiteUsageValidator {
    private SiteUsageValidator() {}

    /** {count, per} */
    public static String limitError(Map<String, Object> body) {
        if (!(body.get(Keys.COUNT) instanceof Number) || Util.num(body, Keys.COUNT) < 0 || Util.num(body, Keys.COUNT) > 10000 || Util.num(body, Keys.COUNT) != Math.floor(Util.num(body, Keys.COUNT)))
            return "count must be a whole number from 0 (no limit) to 10000.";
        if (!Sites.PERIODS.contains(Util.str(body, ConnectionKeys.PER))) return "per must be one of " + Sites.PERIODS + ".";
        return null;
    }

    /** {set: n} */
    public static String setError(Map<String, Object> body) {
        if (!(body.get(Keys.SET) instanceof Number) || Util.num(body, Keys.SET) < 0 || Util.num(body, Keys.SET) > 10000 || Util.num(body, Keys.SET) != Math.floor(Util.num(body, Keys.SET)))
            return "set must be a whole number from 0 to 10000.";
        return null;
    }
}
