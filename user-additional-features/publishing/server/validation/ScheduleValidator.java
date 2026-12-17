package pixelstudios.addons.publishing.validation;

import pixelstudios.connections.Posts;
import pixelstudios.util.Util;
import java.time.OffsetDateTime;

/** Whether a post can be scheduled for a time, in a mode. Each answer is why not, or null. */
public final class ScheduleValidator {
    private ScheduleValidator() {}

    /** at: the time asked for, null when it couldn't be read. */
    public static String timeError(OffsetDateTime at) {
        if (at == null) return "at must be a date and time like 2026-12-01T18:30:00+05:30.";
        if (at.toEpochSecond() < Util.now() + (Posts.FAST ? 2 : 60)) return "Pick a time at least a minute from now.";
        if (at.toEpochSecond() > Util.now() + 180L * 24 * 3600) return "Pick a time within the next 6 months.";
        return null;
    }

    /** own: the platform's own scheduling mode, or null when it has none. */
    public static String modeError(String mode, String own) {
        if (!mode.equals("studio") && !mode.equals(own))
            return "mode must be 'studio'" + (own != null ? " or '" + own + "'" : "") + ".";
        return null;
    }
}
