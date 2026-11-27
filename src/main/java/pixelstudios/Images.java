package pixelstudios;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Pictures the user adds (project pictures, Idea Board pictures), kept in user-data/media/images/.
 *  Resized with macOS's built-in sips, which also reads HEIC and WebP; PNGs stay PNG (transparency), the rest become JPEG. */
final class Images {
    private Images() {}

    static final Set<String> EXT = Set.of(".jpg", ".jpeg", ".png", ".gif", ".webp", ".heic", ".heif", ".tif", ".tiff", ".bmp");
    static final Set<String> SERVED = Set.of(".jpg", ".jpeg", ".png");

    /** Resize src into user-data/media/images/&lt;folder&gt;/&lt;name&gt;-&lt;random&gt;.jpg|png and return its path inside user-data/. */
    static String save(Path src, String originalName, String folder, String name, int maxSide) throws IOException {
        return saveTo(Layout.dir("images").resolve(folder), src, originalName, name, maxSide);
    }

    /** The same, into any folder inside user-data/ (watermark pictures go to user-data/branding/watermarks/pictures/). */
    static String saveTo(Path dir, Path src, String originalName, String name, int maxSide) throws IOException {
        String ext = Main.ext(Path.of(originalName.isEmpty() ? "x" : originalName));
        if (!EXT.contains(ext)) throw new IllegalArgumentException("That isn't a picture (use JPEG, PNG, HEIC, WebP or GIF).");
        boolean png = ext.equals(".png");
        Files.createDirectories(dir);
        Path out = dir.resolve(U.slug(name, "picture") + "-" + U.hex(3) + (png ? ".png" : ".jpg"));
        List<String> cmd = new java.util.ArrayList<>(List.of("sips", "-s", "format", png ? "png" : "jpeg"));
        if (!png) cmd.addAll(List.of("-s", "formatOptions", "85"));
        if (longestSide(src) > maxSide) cmd.addAll(List.of("-Z", String.valueOf(maxSide)));   // only ever shrink, never enlarge
        cmd.addAll(List.of(src.toString(), "--out", out.toString()));
        U.Run r = U.run(cmd, null);
        if (r.code() != 0 || !Files.isRegularFile(out) || Files.size(out) == 0) {
            Files.deleteIfExists(out);
            throw new IllegalArgumentException("That file couldn't be read as a picture.");
        }
        return Store.udRel(out);
    }

    /** The picture's longest side in pixels (0 if sips can't tell, so it will be resized to be safe). */
    static int longestSide(Path p) {
        int best = 0;
        for (String line : U.run("sips", "-g", "pixelWidth", "-g", "pixelHeight", p.toString()).outText().split("\n")) {
            String t = line.strip();
            if (t.startsWith("pixelWidth:") || t.startsWith("pixelHeight:")) {
                try { best = Math.max(best, Integer.parseInt(t.substring(t.indexOf(':') + 1).strip())); } catch (NumberFormatException ignored) { /* skip */ }
            }
        }
        return best == 0 ? Integer.MAX_VALUE : best;
    }

    /** Delete a picture this app saved (only ever inside the folders it saves pictures in). */
    static void delete(String udPath) {
        if (udPath == null || udPath.isEmpty()) return;
        Path p = Config.UD.resolve(udPath).toAbsolutePath().normalize();
        if (pictureRoots().stream().noneMatch(r -> p.startsWith(r.toAbsolutePath().normalize())) || !EXT.contains(Main.ext(p))) return;
        try { Files.deleteIfExists(p); } catch (IOException ignored) { /* already gone */ }
    }

    /** Where the app keeps pictures: images/, watermark pictures, site icons, and story pictures inside a video's folder. */
    static List<Path> pictureRoots() {
        return List.of(Layout.dir("images"), Brand.picturesDir(), Sites.iconsDir(), Layout.dir("reels"));
    }

    static boolean served(Path p) { return SERVED.contains(Main.ext(p).toLowerCase(Locale.ROOT)); }
}
