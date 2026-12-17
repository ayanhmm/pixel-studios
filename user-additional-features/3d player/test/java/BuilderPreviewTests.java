package addontests.player3d;

import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import java.util.stream.Stream;
import java.util.Map;
import java.util.List;
import java.nio.file.attribute.FileTime;
import java.nio.file.Path;
import java.nio.file.Files;
import java.io.IOException;
import testsupport.helpers.Programs;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** Old 3D builder previews are cleared at start. Test group: builder_preview_cleanup. */
final class BuilderPreviewTests {
    private BuilderPreviewTests() {}

    /** Code review 2026-12-08 #48: 3D builder previews not asked for in a day go when the studio starts; newer ones stay. */
    static void builderPreviewCleanup(TestContext ctx) throws IOException {
        if (!Api.addonThere("3d-characters")) return;
        int port = Programs.freePort();
        eq(Api.callOn(port, "GET", "/api/state", null).status(), 0, "port " + port + " is busy");
        Path data = ctx.tmp().resolve("previews-data");
        Path pv = data.resolve("media").resolve("images").resolve("models").resolve("previews");
        Files.createDirectories(pv);
        Files.writeString(pv.resolve("old.glb"), "glTF old");
        Files.writeString(pv.resolve("new.glb"), "glTF new");
        Files.setLastModifiedTime(pv.resolve("old.glb"), FileTime.fromMillis(System.currentTimeMillis() - 2 * 86400_000L));
        Map<String, String> env = Map.of("PIXEL_STUDIOS_DATA", data.toString(), "PIXEL_STUDIOS_PORT", String.valueOf(port),
                "PIXEL_STUDIOS_CONFIGS", ctx.tmp().resolve("configs").toString());
        Process proc = Programs.start(data.getParent().resolve("previews-server.log"), env, "./run.sh");
        try {
            Api.waitFor(() -> Api.callOn(port, "GET", "/api/state", null).status() == 200 || !proc.isAlive(), "previews server start", 120);
            check(!Files.exists(pv.resolve("old.glb")) && Files.exists(pv.resolve("new.glb")), names(pv));
        } finally {
            Programs.kill(proc);
        }
    }
    private static List<String> names(Path dir) throws IOException {
        try (Stream<Path> s = Files.list(dir)) {
            return s.map(x -> x.getFileName().toString()).sorted().toList();
        }
    }
}
