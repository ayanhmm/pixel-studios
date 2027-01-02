package pixelstudios.videos;

import java.nio.file.Files;
import java.nio.file.Path;
import pixelstudios.config.Fonts;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: a file's path inside an ffmpeg filter ({@link Media#filterPath}): a drive's colon, spaces and a '. */
public final class FilterPathTest {
    private FilterPathTest() {}

    public static void run() throws Exception {
        eq(Media.filterPath("C:\\Windows\\Fonts\\arialbd.ttf", true), "'C\\:/Windows/Fonts/arialbd.ttf'");
        eq(Media.filterPath("/My Fonts/a.ttf", false), "'/My Fonts/a.ttf'");
        // ffmpeg itself reads it back, from a folder whose name has everything in it that this computer allows
        Path dir = Files.createDirectories(Files.createTempDirectory("filter-path-").resolve(TestEnvironment.WINDOWS ? "it's a, folder;[x]" : "C: it's a, folder;[x]"));
        // Autotune's timed commands (its path was put in raw until 2026-12-24: no autotune on Windows, or under a folder with a ')
        Path cmds = Files.writeString(dir.resolve("c.txt"), "0.000 volume volume 0.5;\n");
        Util.Run sent = Util.run("ffmpeg", "-v", "error", "-f", "lavfi", "-i", "sine=d=0.1", "-af", "asendcmd=f=" + Media.filterPath(cmds.toString()) + ",volume=1", "-f", "null", "-");
        check(sent.code() == 0, sent.err());
        Files.delete(cmds);
        Path text = Files.writeString(dir.resolve("t.txt"), "Hi");
        if (Fonts.fallback().isEmpty()) { TestEnvironment.skip("ffmpeg writing text (no font here)"); return; }
        Util.Run r = Util.run("ffmpeg", "-v", "error", "-f", "lavfi", "-i", "color=s=200x100:d=0.1", "-vf", "drawtext=fontfile=" + Media.filterPath(Fonts.fallback())
                + ":textfile=" + Media.filterPath(text.toString()) + ":expansion=none:fontsize=40", "-frames:v", "1", "-f", "null", "-");
        check(r.code() == 0, r.err());
        Files.delete(text);
        Files.delete(dir);
        Files.delete(dir.getParent());
    }
}
