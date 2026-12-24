package pixelstudios.util;

import java.nio.file.Files;
import java.nio.file.Path;

import static testsupport.helpers.Check.check;

/**
 * Unit tests: {@link Util#inside} (review 2026-12-23). A path counts as inside a folder only when it really is, links
 * followed. The lexical check alone said a link inside the folder was inside it, whatever it pointed at — which is how
 * a sign-in file could have been served as a picture, or written into a video frame as data.
 */
public final class InsideTest {
    private InsideTest() {}

    public static void run() throws Exception {
        Path tmp = Files.createTempDirectory("inside-test-").toRealPath();
        Path root = Files.createDirectories(tmp.resolve("root"));
        Path outside = tmp.resolve("outside.json");
        Files.writeString(outside, "{\"token\":\"secret\"}");

        Path plain = Files.writeString(root.resolve("picture.png"), "x");
        check(Util.inside(plain, root), "a real file in the folder is inside it");

        check(!Util.inside(outside, root), "a file beside the folder is not inside it");
        check(!Util.inside(root.resolve("../outside.json"), root), "a path climbing out is not inside it");

        // the one the lexical check got wrong: the name is inside, what it points at is not
        Path link = root.resolve("looks-like-a-picture.png");
        Files.createSymbolicLink(link, outside);
        check(!Util.inside(link, root), "a link out of the folder is not inside it");

        // a link that stays inside is still inside
        Path within = root.resolve("also-fine.png");
        Files.createSymbolicLink(within, plain);
        check(Util.inside(within, root), "a link to a file in the same folder is inside it");

        // the folder itself may be reached through a link: that is not an escape
        Path viaLink = tmp.resolve("root-link");
        Files.createSymbolicLink(viaLink, root);
        check(Util.inside(viaLink.resolve("picture.png"), root), "the folder reached through a link still counts");

        check(!Util.inside(root.resolve("not-there.png"), root), "a file that isn't there is not inside it");
        check(!Util.inside(null, root) && !Util.inside(plain, null), "nothing is inside nothing");

        Files.deleteIfExists(link);
        Files.deleteIfExists(within);
        Files.deleteIfExists(viaLink);
        Files.deleteIfExists(plain);
        Files.deleteIfExists(outside);
        Files.deleteIfExists(root);
        Files.deleteIfExists(tmp);
    }
}
