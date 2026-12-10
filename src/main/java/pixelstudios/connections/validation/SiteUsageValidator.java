package pixelstudios.connections.validation;

import pixelstudios.connections.Sites;
import pixelstudios.util.U;
import java.util.Map;

/** Whether a site's limit and used count can be kept. Each gives the problem, or null. */
public final class SiteUsageValidator {
    private SiteUsageValidator() {}

    /** {count, per} */
    public static String limitError(Map<String, Object> body) {
        if (!(body.get("count") instanceof Number) || U.num(body, "count") < 0 || U.num(body, "count") > 10000 || U.num(body, "count") != Math.floor(U.num(body, "count")))
            return "count must be a whole number from 0 (no limit) to 10000.";
        if (!Sites.PERIODS.contains(U.str(body, "per"))) return "per must be one of " + Sites.PERIODS + ".";
        return null;
    }

    /** {set: n} */
    public static String setError(Map<String, Object> body) {
        if (!(body.get("set") instanceof Number) || U.num(body, "set") < 0 || U.num(body, "set") > 10000 || U.num(body, "set") != Math.floor(U.num(body, "set")))
            return "set must be a whole number from 0 to 10000.";
        return null;
    }
}
