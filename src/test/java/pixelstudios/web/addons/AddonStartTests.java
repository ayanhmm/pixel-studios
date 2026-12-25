package pixelstudios.web.addons;

import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import java.util.stream.Stream;
import java.util.Set;
import java.util.Map;
import java.util.List;
import java.util.EnumSet;
import java.util.ArrayList;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.StandardCopyOption;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.FileVisitResult;
import java.nio.file.FileVisitOption;
import java.io.IOException;
import testsupport.helpers.Text;
import testsupport.helpers.Programs;
import testsupport.helpers.Http;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** Every add-on's start.sh runs. Test group: addon_start_scripts. */
final class AddonStartTests {
    private AddonStartTests() {}

    /** Copy a folder and everything in it, leaving out files and folders with these names. */
    private static void copyTree(Path from, Path to, Set<String> leaveOut) {
        try {
            Files.walkFileTree(from, EnumSet.of(FileVisitOption.FOLLOW_LINKS), Integer.MAX_VALUE, new SimpleFileVisitor<>() {
                @Override public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) throws IOException {
                    if (!d.equals(from) && leaveOut.contains(d.getFileName().toString())) return FileVisitResult.SKIP_SUBTREE;
                    Files.createDirectories(to.resolve(from.relativize(d)));
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException {
                    if (!leaveOut.contains(f.getFileName().toString()) && Files.exists(f))   // not a link to nothing (an open Chrome profile has them)
                        Files.copy(f, to.resolve(from.relativize(f)), StandardCopyOption.COPY_ATTRIBUTES);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new AssertionError("could not copy " + from + " to " + to + ": " + e);
        }
    }
    private static List<Path> folders(Path dir) {
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(Files::isDirectory).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }
    private static List<String> names(Path dir) {
        try (Stream<Path> s = Files.list(dir)) {
            return s.map(x -> x.getFileName().toString()).sorted().toList();
        } catch (IOException e) {
            throw new AssertionError("cannot list " + dir + ": " + e);
        }
    }
    /** bash <folder>/start.sh <port> (start.bat on Windows), run from base with the copy's environment. */
    private static ProcessBuilder startSh(Path folder, int port, Path base, Map<String, String> env) {
        ProcessBuilder b = (TestEnvironment.WINDOWS ? Programs.builder("cmd.exe", "/d", "/c", "call", folder.resolve("start.bat"), port)
                : Programs.builder("bash", folder.resolve("start.sh"), port)).directory(base.toFile());
        b.environment().putAll(env);
        b.environment().remove("PIXEL_STUDIOS_CLASSES");   // (the copy's own build/classes; the data folder is the add-on's, as start.sh sets it)
        b.environment().remove("PIXEL_STUDIOS_DATA");
        return b;
    }
    /**
     * Code review 2026-12-08 #50: every add-on's start.sh, run as the owner runs it, on a copy of the studio (so nothing is
     * written into the real add-on folders): it builds, starts the studio as that one tool on the add-on's own
     * user-data/, which gets only its settings, and serves the tool's page; put one folder too deep and it says so.
     */
    static void addonStartScripts(TestContext ctx) throws IOException {
        Path base = ctx.tmp().resolve("start-sh");
        Path app = base.resolve("Pixel Studios"), addons = app.resolve("user-additional-features");
        Files.createDirectories(app);
        copyTree(TestEnvironment.ROOT.resolve("src"), app.resolve("src"), Set.of());
        Files.copy(TestEnvironment.ROOT.resolve("run.sh"), app.resolve("run.sh"), StandardCopyOption.COPY_ATTRIBUTES);
        Files.copy(TestEnvironment.ROOT.resolve("run.bat"), app.resolve("run.bat"), StandardCopyOption.COPY_ATTRIBUTES);
        copyTree(TestEnvironment.ROOT.resolve("user-additional-features"), addons, Set.of("user-data", "node_modules", "__pycache__"));
        List<Path> starts = new ArrayList<>(folders(addons).stream().filter(p -> Files.exists(p.resolve("start.sh"))).toList());
        for (Path addon : folders(addons))   // (2026-12-10) the 3D character maker sits inside the 3D player
            starts.addAll(folders(addon.resolve("user-accessible-features")).stream().filter(p -> Files.exists(p.resolve("start.sh"))).toList());
        check(starts.size() >= 5, starts);
        for (Path folder : starts) check(Files.exists(folder.resolve("start.bat")), "no start.bat for Windows beside " + folder + "/start.sh");
        Map<String, String> env = Map.of("NO_OPEN", "1", "PIXEL_STUDIOS_APP", TestEnvironment.ROOT.toString(), "PIXEL_STUDIOS_ADDONS", addons.toString(),
                "PIXEL_STUDIOS_CONFIGS", ctx.tmp().resolve("configs").toString());
        int port = Programs.freePort();   // (2026-12-09) not a fixed 8782: two test runs at once (two sessions) each get their own
        Path log = base.resolve("start.log");
        for (Path folder : starts) {
            String name = folder.getFileName().toString();
            String aid = Text.json(folder.resolve("addon.json")).str("id");
            eq(Api.callOn(port, "GET", "/api/state", null).status(), 0, "port " + port + " is busy");
            ProcessBuilder b = startSh(folder, port, base, env).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
            Process proc = b.start();
            try {
                Api.waitFor(() -> Api.callOn(port, "GET", "/api/state", null).status() == 200 || !proc.isAlive(), name + ": start.sh", 300);
                check(proc.isAlive(), name, tail(log));
                Http.Res res = Http.send("http://127.0.0.1:" + port + "/addon/" + aid + "?alone=1", "GET", null, Map.of(), 30);
                check(res.status() == 200 && res.text().toLowerCase().contains("<html"), name, res.status());
                eq(names(folder.resolve("user-data")), List.of("settings"), name, names(folder.resolve("user-data")));
            } finally {
                Programs.kill(proc);
            }
        }
        // a folder put one level too deep is refused with a message, and nothing starts
        Path deep = addons.resolve("kept").resolve(starts.get(0).getFileName().toString());
        copyTree(starts.get(0), deep, Set.of("user-data"));
        Programs.Out r = Programs.run(startSh(deep, port, base, env), 60);
        check(r.code() == 1 && r.all().replace('\\', '/').contains("Put this folder directly in Pixel Studios/user-additional-features/"), r.code(), r.stdout(), r.stderr());
        check(!Files.exists(deep.resolve("user-data")));
    }
    private static String tail(Path log) {
        String s = new String(Text.bytes(log), java.nio.charset.StandardCharsets.UTF_8);
        return s.substring(Math.max(0, s.length() - 2000));
    }
}
