package pixelstudios.config;

import pixelstudios.util.Keys;
import pixelstudios.util.U;
import pixelstudios.util.Json;
import java.util.List;
import java.util.ArrayList;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.DirectoryStream;
import java.io.IOException;

/** Where the installed add-ons are. */
public final class AddOnFolders {
    private AddOnFolders() {}

    /** Where they live (tests point it elsewhere: PIXEL_STUDIOS_ADDONS). */
    public static Path dir() {
        String env = System.getenv("PIXEL_STUDIOS_ADDONS");
        return env != null && !env.isBlank() ? Path.of(env) : Config.app().resolve("user-additional-features");
    }
    /** The folders that are add-ons, only in their proper places: directly in user-additional-features/ with an
     *  addon.json; or, where such an add-on names a folder of its own in "holds" (user-accessible-…), directly in that
     *  one (and so on down). A folder put anywhere else is ignored (run.sh builds by the same rule). */
    public static List<Path> folders() {
        List<Path> out = new ArrayList<>();
        for (Path f : inside(dir())) collect(f, 0, out);
        out.sort(null);   // an outer folder before the ones inside it
        return out;
    }
    private static void collect(Path f, int depth, List<Path> out) {
        if (depth > 4 || !Files.isRegularFile(f.resolve("addon.json"))) return;
        out.add(f);
        String holds;
        try { holds = U.str(U.map(Json.parse(Files.readString(f.resolve("addon.json")))), Keys.HOLDS); }
        catch (IOException | RuntimeException e) { return; }   // (load() says its addon.json can't be read)
        if (holds.matches("user-accessible-[a-z-]{1,40}")) for (Path g : inside(f.resolve(holds))) collect(g, depth + 1, out);
    }
    private static List<Path> inside(Path d) {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(d)) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(d)) { for (Path f : ds) if (Files.isDirectory(f)) out.add(f); }
        catch (IOException e) { System.err.println("Add-ons: " + e.getMessage()); }
        return out;
    }
}
