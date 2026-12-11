package pixelstudios.catalog;

import pixelstudios.videos.api.VideoFiles;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.store.SiteData;
import java.util.ArrayList;
import pixelstudios.util.FileTypes;
import pixelstudios.catalog.Transparency;
import pixelstudios.store.Bin;
import pixelstudios.catalog.Videos;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;

/** Pictures the user adds (project pictures, Idea Board pictures), kept in user-data/media/images/.
 *  Resized with macOS's built-in sips, which also reads HEIC and WebP; PNGs stay PNG (transparency), the rest become JPEG. */
public final class Images {
    private Images() {}

    public static final Set<String> EXT = Set.of(".jpg", ".jpeg", ".png", ".gif", ".webp", ".heic", ".heif", ".tif", ".tiff", ".bmp", ".svg");
    static final Set<String> SERVED = Set.of(".jpg", ".jpeg", ".png", ".svg");
    public static final int SVG_MAX = 2_000_000;

    /** Resize src into user-data/media/images/&lt;folder&gt;/&lt;name&gt;-&lt;random&gt;.jpg|png and return its path inside user-data/. */
    public static String save(Path src, String originalName, String folder, String name, int maxSide) throws IOException {
        return saveTo(CatalogDao.pictures(folder), src, originalName, name, maxSide);
    }

    /** The same, into any folder inside user-data/ (watermark pictures go to user-data/branding/watermarks/pictures/). */
    public static String saveTo(Path dir, Path src, String originalName, String name, int maxSide) throws IOException {
        String ext = FileTypes.ext(Path.of(originalName.isEmpty() ? "x" : originalName));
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
        return UserData.relative(out);
    }

    /** SVG code (uploaded or pasted) saved as &lt;name&gt;-&lt;random&gt;.svg after {@link #cleanSvg}; its path inside user-data/. */
    /** Crops a picture to the box {x, y, w, h} (parts of it), in place: the original is kept once in
     *  media/images/originals/ (the first crop's), and the picture remembers it ({cropped: {original, box}}). An SVG gets
     *  a new viewBox (its drawing isn't touched); a PNG is cut. Its measured fit is dropped (the page measures it again). */
    /** Its drawing replaced (2026-12-01, the drawing desk): the new one saved as a file of its own (so pages load it
     *  afresh), the one before kept in media/images/originals/ (edited {previous, at, times}: undo puts it back), its
     *  old file gone, its measurements and crop dropped (it's measured again). */
    public static void replaceSvg(Map<String, Object> e, String svg) throws IOException {
        Path lib = CatalogDao.libraryPictures(), old = Config.ud().resolve(U.str(e, Keys.FILE));
        String saved = saveSvg(lib, svg, U.str(e, Keys.NAME));   // checked and cleaned like any SVG code
        String stem = old.getFileName().toString().replaceFirst("(?i)\\.svg$", "");
        if (stem.length() > 40) stem = U.head(stem, 40).strip();   // (a file name is at most 60: the date must fit)
        Path keep = MediaStore.freeFile(CatalogDao.originals(), stem + " (before " + U.stamp().replaceAll("[^0-9]", "").substring(0, 12) + ")", ".svg");
        if (Files.exists(old)) Files.move(old, keep);
        Map<String, Object> was = U.map(e.get(Keys.EDITED));
        e.put(Keys.FILE, saved);
        e.put(Keys.EDITED, U.obj(CatalogKeys.PREVIOUS, UserData.relative(keep), Keys.AT, U.stamp(), Keys.TIMES, (long) U.num(was, Keys.TIMES) + 1));
        e.remove(Keys.FIT);
        e.remove(Keys.CROPPED);
    }

    public static void crop(Map<String, Object> e, double x, double y, double w, double h) throws IOException {
        Path file = Config.ud().resolve(U.str(e, Keys.FILE)), keep = CatalogDao.originals().resolve(file.getFileName());
        Files.createDirectories(keep.getParent());
        if (!Files.exists(keep)) Files.copy(file, keep);
        if (U.str(e, Keys.FILE).toLowerCase(Locale.ROOT).endsWith(".png")) {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(file.toFile());
            if (img == null) throw new IllegalArgumentException("it isn't a PNG that can be read");
            int W = img.getWidth(), H = img.getHeight(), px = (int) Math.floor(x * W), py = (int) Math.floor(y * H);
            int pw = Math.max(1, Math.min(W - px, (int) Math.ceil(w * W))), ph = Math.max(1, Math.min(H - py, (int) Math.ceil(h * H)));
            java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(pw, ph, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g = out.createGraphics();
            g.drawImage(img.getSubimage(px, py, pw, ph), 0, 0, null);
            g.dispose();
            Path tmp = file.resolveSibling(file.getFileName() + ".part");
            if (!javax.imageio.ImageIO.write(out, "png", tmp.toFile())) throw new IllegalArgumentException("it couldn't be written");
            Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } else {
            String svg = Files.readString(file);
            java.util.regex.Matcher root = java.util.regex.Pattern.compile("<svg\\b[^>]*>", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(svg);
            if (!root.find()) throw new IllegalArgumentException("it isn't an SVG");
            String tag = root.group();
            double[] vb = viewBox(tag);
            if (vb == null) throw new IllegalArgumentException("it has no viewBox or size to crop by");
            double nx = vb[0] + x * vb[2], ny = vb[1] + y * vb[3], nw = w * vb[2], nh = h * vb[3];
            String t2 = tag.replaceAll("\\s(viewBox|width|height|preserveAspectRatio)\\s*=\\s*(\"[^\"]*\"|'[^']*')", "");
            String add = String.format(Locale.ROOT, " viewBox=\"%s %s %s %s\" width=\"%s\" height=\"%s\"", n4(nx), n4(ny), n4(nw), n4(nh), n4(nw), n4(nh));
            t2 = t2.replaceFirst("(?i)^<svg", "<svg" + java.util.regex.Matcher.quoteReplacement(add));
            Files.writeString(file, svg.substring(0, root.start()) + t2 + svg.substring(root.end()));
        }
        Map<String, Object> was = U.map(e.get(Keys.CROPPED));
        e.put(Keys.CROPPED, U.obj(Keys.ORIGINAL, UserData.relative(keep), Keys.BOX, U.obj(Keys.X, Library.r4(x), Keys.Y, Library.r4(y), Keys.W, Library.r4(w), Keys.H, Library.r4(h)), Keys.AT, U.stamp(), Keys.TIMES, (long) U.num(was, Keys.TIMES) + 1));
        e.remove(Keys.FIT);
    }
    private static String n4(double v) { String s = String.format(Locale.ROOT, "%.4f", v).replaceAll("0+$", "").replaceAll("\\.$", ""); return s.equals("-0") ? "0" : s; }
    /** An SVG's viewBox [x, y, w, h], from its viewBox or its width and height (plain numbers or px); null when neither. */
    static double[] viewBox(String tag) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("viewBox\\s*=\\s*[\"']([^\"']+)[\"']", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(tag);
        if (m.find()) {
            String[] p = m.group(1).trim().split("[\\s,]+");
            if (p.length == 4) try { double[] v = {Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3])}; if (v[2] > 0 && v[3] > 0) return v; } catch (NumberFormatException ignored) {}
        }
        java.util.regex.Matcher w = java.util.regex.Pattern.compile("\\swidth\\s*=\\s*[\"']([\\d.]+)(px)?[\"']").matcher(tag), h = java.util.regex.Pattern.compile("\\sheight\\s*=\\s*[\"']([\\d.]+)(px)?[\"']").matcher(tag);
        if (w.find() && h.find()) try { double a = Double.parseDouble(w.group(1)), b = Double.parseDouble(h.group(1)); if (a > 0 && b > 0) return new double[]{0, 0, a, b}; } catch (NumberFormatException ignored) {}
        return null;
    }

    public static String saveSvg(Path dir, String code, String name) throws IOException {
        String clean = cleanSvg(code);
        Files.createDirectories(dir);
        Path out = dir.resolve(U.slug(name, "picture") + "-" + U.hex(3) + ".svg");
        Files.writeString(out, clean);
        return UserData.relative(out);
    }

    /** An SVG with nothing in it that could run or reach outside: no scripts, event handlers, javascript: or outside
     *  links, embedded pages or entity tricks. Throws when it isn't an SVG. Pictures inside it stay (data: addresses). */
    public static String cleanSvg(String code) {
        if (code == null || code.length() > SVG_MAX) throw new IllegalArgumentException("SVG code is needed (at most 2 MB).");
        String s = code.replace("\u0000", "").strip();
        s = s.replaceAll("(?is)<!DOCTYPE[^>\\[]*(\\[.*?\\])?\\s*>", "").replaceAll("(?is)<!ENTITY.*?>", "");
        // (code review 2026-12-08 #2) every processing instruction (<?…?>), not only <?xml…?>: put back into a page as HTML
        // one can become a real tag. A CDATA block keeps its text, escaped (a <style>'s rules stay; no markup comes out of it).
        s = s.replaceAll("(?is)<\\?.*?\\?>", "").replaceAll("(?is)<!--.*?-->", "").strip();
        java.util.regex.Matcher cd = java.util.regex.Pattern.compile("(?is)<!\\[CDATA\\[(.*?)\\]\\]>").matcher(s);
        StringBuilder sb = new StringBuilder();
        while (cd.find()) cd.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(
                cd.group(1).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")));
        cd.appendTail(sb);
        s = sb.toString().replaceAll("(?is)<!\\[CDATA\\[", "");   // an unclosed one: its opening goes
        if (!s.matches("(?is)<svg[\\s>].*</svg>")) throw new IllegalArgumentException("That isn't SVG code: it should start with <svg and end with </svg>.");
        s = s.replaceAll("(?is)<(script|foreignObject|iframe|object|embed|audio|video|handler|listener)\\b.*?</\\1\\s*>", "")
             .replaceAll("(?is)<(script|foreignObject|iframe|object|embed|audio|video|handler|listener)\\b[^>]*/?>", "")
             .replaceAll("(?is)[\\s/]on[a-z]+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)", " ")   // (2026-12-08 #2) also after a "/"
             .replaceAll("(?is)\\s+(xlink:)?href\\s*=\\s*(\"(?!#|data:image/)[^\"]*\"|'(?!#|data:image/)[^']*')", "")
             .replaceAll("(?is)url\\(\\s*['\"]?(?!#|data:image/)[^)]*\\)", "none")
             .replaceAll("(?is)@import[^;]*;", "")
             .replaceAll("(?is)javascript:", "");
        return s;
    }

    /** Reads a saved SVG drawing's named parts into the record's rig (none: no rig). */
    public static void noteRig(Map<String, Object> e, Path svg) throws IOException {
        List<String> rig = rigParts(Files.readString(svg));
        if (rig.isEmpty()) e.remove(Keys.RIG); else e.put(Keys.RIG, rig);
    }

    /** The parts of a rigged SVG character (ids ps-head, ps-mouth-open, ps-arm-l…), or none. */
    public static List<String> rigParts(String svg) {
        List<String> out = new java.util.ArrayList<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("id\\s*=\\s*[\"']ps-([a-z][a-z0-9-]*)[\"']").matcher(svg);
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
    /** A picture this app saved, moved into Recently deleted (code review 2026-12-02 #8). */
    public static void toBin(String udPath, String label) {
        Path p = owned(udPath);
        if (p != null) Bin.put(Keys.FILE, label, List.of(p), U.obj());
    }

    public static void delete(String udPath) {
        Path p = owned(udPath);
        if (p == null) return;
        U.deleteQuietly(p);   // already gone: fine
    }

    /** A picture this app saved, as a path (only inside the folders it saves pictures in), or null. */
    public static Path owned(String udPath) {
        if (udPath == null || udPath.isEmpty()) return null;
        Path p = Config.ud().resolve(udPath).toAbsolutePath().normalize();
        return pictureRoots().stream().noneMatch(r -> p.startsWith(r.toAbsolutePath().normalize())) || !EXT.contains(FileTypes.ext(p)) ? null : p;
    }

    /** Where the app keeps pictures: images/, watermark pictures, site icons, and story pictures inside a video's folder. */
    public static List<Path> pictureRoots() {
        return List.of(CatalogDao.picturesDir(), Brand.picturesDir(), SiteData.iconsDir(), VideoFiles.get().root(), Videos.filesDir());   // a catalog video's still too
    }

    public static boolean served(Path p) { return SERVED.contains(FileTypes.ext(p).toLowerCase(Locale.ROOT)); }

    /** A picture path inside user-data, or null (only the folders the studio keeps pictures in). */
    public static Path picture(String udPath) { return Images.owned(udPath); }
}
