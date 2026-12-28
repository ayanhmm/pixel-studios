package pixelstudios.web.builds;

import testsupport.helpers.Group;

import java.util.Map;

/** The builds groups. */
public final class BuildsGroups {
    private BuildsGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("failed_builds", BuildsTests::failedBuilds);
        groups.put("queue", BuildsTests::queue);
        groups.put("compile_stall", CompileTests::compileStall);
        groups.put("compile_stuck", CompileTests::compileStuck);
        groups.put("overlaps_crop", OverlapsCropTests::overlapsCrop);
        groups.put("cancel_requeued_build", RequeuedBuildTests::cancelRequeuedBuild);
        groups.put("rotated_video_crop", RotatedVideoTests::rotatedVideoCrop);
        groups.put("card_music", CardMusicTests::cardMusic);
        groups.put("finished_checks", FinishedChecksTests::finishedChecks);
    }
}
