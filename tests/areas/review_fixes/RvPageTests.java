package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.Env;
import helpers.Proc;
import helpers.TempDirs;
import helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static helpers.Check.check;
import static helpers.Check.eq;

/** Test groups: rv_intro (the welcome page in Chrome), rv_previews (old 3D previews at start-up). */
final class RvPageTests {
    private RvPageTests() {}

    /** The <video> tags of the welcome page as headless Chrome sees it. */
    private static List<String> videos(String... flags) {
        Path profile = TempDirs.make("pixelstudios-chrome-");
        try {
            List<Object> cmd = new ArrayList<>(List.of(Env.CHROME, "--headless=new", "--disable-gpu", "--no-first-run", "--no-default-browser-check"));
            cmd.addAll(List.of(flags));
            cmd.addAll(List.of("--user-data-dir=" + profile, "--virtual-time-budget=3000", "--dump-dom", Env.B + "/intro.html"));
            return Text.findAll("<video[^>]*>", Proc.run(Proc.builder(cmd.toArray()), 60).stdout());
        } finally {
            TempDirs.remove(profile);
        }
    }

    /**
     * Code review 2026-12-08 #43: the welcome page's clips have their controls, and with reduced motion asked for they
     * don't loop or load ahead (and aren't started: the page's script skips play() then).
     */
    static void rvIntro(Ctx ctx) {
        if (!Env.chromeThere()) {
            Env.skip("the welcome page check (Google Chrome isn't installed)");
            return;
        }
        List<String> still = videos("--force-prefers-reduced-motion"), moving = videos();
        check(still.size() == 3 && moving.size() == 3, still, moving);
        check(still.stream().allMatch(v -> v.contains(" controls") && !v.contains(" loop") && v.contains("preload=\"metadata\"") && !v.contains("autoplay")), still);
        check(moving.stream().allMatch(v -> v.contains(" controls") && v.contains(" loop")), moving);
    }

    /** Code review 2026-12-08 #48: 3D builder previews not asked for in a day go when the studio starts; newer ones stay. */
    static void rvPreviews(Ctx ctx) throws IOException {
        if (!Api.addonThere("3d-characters")) return;
        int port = Proc.freePort();
        eq(Api.callOn(port, "GET", "/api/state", null).status(), 0, "port " + port + " is busy");
        Path data = ctx.tmp().resolve("previews-data");
        Path pv = data.resolve("media").resolve("images").resolve("models").resolve("previews");
        Files.createDirectories(pv);
        Files.writeString(pv.resolve("old.glb"), "glTF old");
        Files.writeString(pv.resolve("new.glb"), "glTF new");
        Files.setLastModifiedTime(pv.resolve("old.glb"), FileTime.fromMillis(System.currentTimeMillis() - 2 * 86400_000L));
        Map<String, String> env = Map.of("PIXEL_STUDIOS_DATA", data.toString(), "PIXEL_STUDIOS_PORT", String.valueOf(port),
                "PIXEL_STUDIOS_SETTINGS", ctx.tmp().resolve("settings.txt").toString());
        Process proc = Proc.start(data.getParent().resolve("previews-server.log"), env, "./run.sh");
        try {
            Api.waitFor(() -> Api.callOn(port, "GET", "/api/state", null).status() == 200 || !proc.isAlive(), "previews server start", 120);
            check(!Files.exists(pv.resolve("old.glb")) && Files.exists(pv.resolve("new.glb")), names(pv));
        } finally {
            Proc.kill(proc);
        }
    }

    private static List<String> names(Path dir) throws IOException {
        try (Stream<Path> s = Files.list(dir)) {
            return s.map(x -> x.getFileName().toString()).sorted().toList();
        }
    }
}
