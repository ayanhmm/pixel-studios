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

    static final Set<String> EXT = Set.of(".jpg", ".jpeg", ".png", ".gif", ".webp", ".heic", ".heif", ".tif", ".tiff", ".bmp", ".svg");
    static final Set<String> SERVED = Set.of(".jpg", ".jpeg", ".png", ".svg");
    static final int SVG_MAX = 2_000_000;

    /** Resize src into user-data/media/images/&lt;folder&gt;/&lt;name&gt;-&lt;random&gt;.jpg|png and return its path inside user-data/. */
    static String save(Path src, String originalName, String folder, String name, int maxSide) throws IOException {
        return saveTo(Layout.dir("images").resolve(folder), src, originalName, name, maxSide);
    }

    /** The same, into any folder inside user-data/ (watermark pictures go to user-data/branding/watermarks/pictures/). */
    static String saveTo(Path dir, Path src, String originalName, String name, int maxSide) throws IOException {
        String ext = Main.ext(Path.of(originalName.isEmpty() ? "x" : originalName));
        if (!EXT.contains(ext)) throw new IllegalArgumentException("That isn't a picture (use JPEG, PNG, HEIC, WebP, GIF or SVG).");
        if (ext.equals(".svg")) {   // drawn in code: kept as it is (cleaned), never resized
            if (Files.size(src) > SVG_MAX) throw new IllegalArgumentException("That SVG is over 2 MB.");
            return saveSvg(dir, Files.readString(src), name);
        }
        // a PNG stays a PNG; a WebP or GIF with a see-through edge (a prop without a background) becomes a PNG, so it keeps
        // its transparency; the rest become JPEGs
        boolean png = ext.equals(".png") || ((ext.equals(".webp") || ext.equals(".gif")) && Files.size(src) < 40_000_000 && Boolean.TRUE.equals(Transparency.ofBytes(Files.readAllBytes(src))));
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

    /** SVG code (uploaded or pasted) saved as &lt;name&gt;-&lt;random&gt;.svg after {@link #cleanSvg}; its path inside user-data/. */
    static String saveSvg(Path dir, String code, String name) throws IOException {
        String clean = cleanSvg(code);
        Files.createDirectories(dir);
        Path out = dir.resolve(U.slug(name, "picture") + "-" + U.hex(3) + ".svg");
        Files.writeString(out, clean);
        return Store.udRel(out);
    }

    /** An SVG with nothing in it that could run or reach outside: no scripts, event handlers, javascript: or outside
     *  links, embedded pages or entity tricks. Throws when it isn't an SVG. Pictures inside it stay (data: addresses). */
    static String cleanSvg(String code) {
        if (code == null || code.length() > SVG_MAX) throw new IllegalArgumentException("SVG code is needed (at most 2 MB).");
        String s = code.replace("\u0000", "").strip();
        s = s.replaceAll("(?is)<!DOCTYPE[^>\\[]*(\\[.*?\\])?\\s*>", "").replaceAll("(?is)<!ENTITY.*?>", "");
        s = s.replaceAll("(?is)<\\?xml.*?\\?>", "").replaceAll("(?is)<!--.*?-->", "").strip();
        if (!s.matches("(?is)<svg[\\s>].*</svg>")) throw new IllegalArgumentException("That isn't SVG code: it should start with <svg and end with </svg>.");
        s = s.replaceAll("(?is)<(script|foreignObject|iframe|object|embed|audio|video|handler|listener)\\b.*?</\\1\\s*>", "")
             .replaceAll("(?is)<(script|foreignObject|iframe|object|embed|audio|video|handler|listener)\\b[^>]*/?>", "")
             .replaceAll("(?is)\\s+on[a-z]+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)", "")
             .replaceAll("(?is)\\s+(xlink:)?href\\s*=\\s*(\"(?!#|data:image/)[^\"]*\"|'(?!#|data:image/)[^']*')", "")
             .replaceAll("(?is)url\\(\\s*['\"]?(?!#|data:image/)[^)]*\\)", "none")
             .replaceAll("(?is)@import[^;]*;", "")
             .replaceAll("(?is)javascript:", "");
        return s;
    }

    /** The parts of a rigged SVG character (ids ps-head, ps-mouth-open, ps-arm-l…), or none. */
    static List<String> rigParts(String svg) {
        List<String> out = new java.util.ArrayList<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("id\\s*=\\s*[\"']ps-([a-z-]+)[\"']").matcher(svg);
        while (m.find()) if (!out.contains(m.group(1))) out.add(m.group(1));
        return out;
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
        Path p = owned(udPath);
        if (p == null) return;
        try { Files.deleteIfExists(p); } catch (IOException ignored) { /* already gone */ }
    }

    /** A picture this app saved, as a path (only inside the folders it saves pictures in), or null. */
    static Path owned(String udPath) {
        if (udPath == null || udPath.isEmpty()) return null;
        Path p = Config.UD.resolve(udPath).toAbsolutePath().normalize();
        return pictureRoots().stream().noneMatch(r -> p.startsWith(r.toAbsolutePath().normalize())) || !EXT.contains(Main.ext(p)) ? null : p;
    }

    /** Where the app keeps pictures: images/, watermark pictures, site icons, and story pictures inside a video's folder. */
    static List<Path> pictureRoots() {
        return List.of(Layout.dir("images"), Brand.picturesDir(), Sites.iconsDir(), Layout.dir("reels"), Videos.filesDir());   // a catalog video's still too
    }

    static boolean served(Path p) { return SERVED.contains(Main.ext(p).toLowerCase(Locale.ROOT)); }
}
