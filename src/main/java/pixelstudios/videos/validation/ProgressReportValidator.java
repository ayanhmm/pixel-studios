package pixelstudios.videos.validation;

import pixelstudios.videos.api.ProgressReport;
import java.util.List;

/** Whether a progress report makes sense. */
public final class ProgressReportValidator {
    private ProgressReportValidator() {}

    private static final List<String> STATES = List.of("preparing", "beat", "cancelled", "failed");

    /** The problem, or null. */
    public static String error(ProgressReport r) {
        return STATES.contains(r.state()) ? null : "state must be preparing, beat, cancelled or failed";
    }
}
