package pixelstudios.videos.validation;

import pixelstudios.util.Util;
import pixelstudios.videos.api.ProgressReport;

import static testsupport.helpers.Check.eq;

/** Unit tests: what the page reports while it gets a video ready. */
public final class ProgressReportValidatorTest {
    private ProgressReportValidatorTest() {}

    public static void run() {
        eq(ProgressReportValidator.error(ProgressReport.of(Util.obj("state", "beat"))), null);
        eq(ProgressReportValidator.error(ProgressReport.of(Util.obj("state", "done"))), "state must be preparing, beat, cancelled or failed");
        eq(ProgressReport.of(Util.obj("state", "failed")).error(), "Stopped");
        eq(ProgressReport.of(Util.obj("state", "failed", "error", "no voice")).error(), "no voice");
    }
}
