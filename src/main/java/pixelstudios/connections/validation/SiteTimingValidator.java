package pixelstudios.connections.validation;

import pixelstudios.util.Keys;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** Whether the start and end marks and timed marks sent for a site can be kept. */
public final class SiteTimingValidator {
    private SiteTimingValidator() {}

    /** The problem with {trim_start?, trim_end?, times?}, or null. */
    public static String error(Map<String, Object> body) {
        for (String k : List.of("trim_start", "trim_end"))
            if (body.get(k) != null && (!(body.get(k) instanceof Number) || Util.num(body, k) < 0 || Util.num(body, k) > 15))
                return "Start and end marks are 0 to 15 seconds.";
        String badTimes = Config.timesError(body.get(Keys.TIMES));
        if (badTimes != null) return "Timed marks: " + badTimes;
        return null;
    }
}
