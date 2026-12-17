package pixelstudios.projects.validation;

import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;

import static testsupport.helpers.Check.eq;

/** Unit tests: project and video texts, and the left menu's folders. */
public final class ProjectValidatorsTest {
    private ProjectValidatorsTest() {}

    public static void run() {
        eq(ProjectValidator.projectError(Util.obj("name", "Space")), null);
        eq(ProjectValidator.projectError(Util.obj("name", "x".repeat(81))), "Names are at most 80 characters");
        eq(pixelstudios.videos.validation.VideoTextValidator.reelTextError(Util.obj("title", ""), true), null);
        eq(pixelstudios.videos.validation.VideoTextValidator.reelTextError(Util.obj("title", ""), false), "The title must be text of 1 to 200 characters");
        eq(pixelstudios.videos.validation.VideoTextValidator.reelTextError(Util.obj("script", 5L), true), "The script must be text");

        List<Object> names = new ArrayList<>();
        eq(ProjectLayoutValidator.cleanFolders(List.of("Space/Rockets"), names), null);
        eq(names, List.of("Space", "Space/Rockets"));
        eq(ProjectLayoutValidator.cleanFolders(List.of("a//b"), new ArrayList<>()), "Folder names must be 1 to 60 characters (a folder inside another is written Parent/Child).");
        eq(ProjectLayoutValidator.itemsError(List.of(Util.obj("id", "no-such-project"))), "Unknown project: no-such-project");
    }
}
