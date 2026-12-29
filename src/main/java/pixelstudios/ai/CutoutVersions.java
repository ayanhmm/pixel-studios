package pixelstudios.ai;

import pixelstudios.ai.api.AiKeys;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Variants;
import pixelstudios.config.Config;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * A cut-out's clean-up kept beside it (2026-12-29). A cleaned cut-out variant keeps the uncleaned file in {@code
 * uncleaned}, the picture it was cut from in {@code cut_from}, and {@code cleaned: {strength, at, opened, specks,
 * skipped?, edited?}}; its {@code file} is the cleaned one. Cleaning again always starts from the uncleaned file, into the
 * same variant; "Back to the uncleaned version" puts it back. A cut-out never cleaned has none of these.
 */
public final class CutoutVersions {
    private CutoutVersions() {}

    /** The cleaned pixels as a PNG, with what was done. */
    public record Cleaned(byte[] png, CutoutClean.Result result) {}

    /** The picture a cut-out variant was cut from, or null when it is gone or isn't that picture any more (the main
     *  picture's own file, for a cut-out made before 2026-12-29; it must be the same shape as the cut-out). */
    public static Path originalOf(Map<String, Object> parent, Map<String, Object> v) {
        String from = Util.truthy(v, Keys.CUT_FROM) ? Util.str(v, Keys.CUT_FROM) : Util.str(parent, Keys.FILE);
        Path p = Images.picture(from);
        return p != null && Files.isRegularFile(p) && !from.toLowerCase(java.util.Locale.ROOT).endsWith(".svg") ? p : null;
    }

    /** The file to clean: the uncleaned one when there is one. */
    public static Path uncleanedOf(Map<String, Object> v) {
        return Config.ud().resolve(Util.truthy(v, Keys.UNCLEANED) ? Util.str(v, Keys.UNCLEANED) : Util.str(v, Keys.FILE));
    }

    /** Cleans a cut-out against its original; maxSide above 0 makes a smaller copy (the preview). Outside the lock. */
    public static Cleaned run(Path original, Path cutout, int strength, int maxSide) throws IOException {
        BufferedImage cut = read(cutout), orig = read(original);
        if (cut == null || orig == null) throw new IllegalArgumentException("The picture couldn't be read.");
        double a = (double) cut.getWidth() / cut.getHeight(), b = (double) orig.getWidth() / orig.getHeight();
        if (Math.abs(a - b) / a > 0.02) throw new IllegalArgumentException("The original isn't the picture this was cut from any more, so it can't be compared.");
        int w = cut.getWidth(), h = cut.getHeight();
        if (maxSide > 0 && Math.max(w, h) > maxSide) { double k = (double) maxSide / Math.max(w, h); w = Math.max(1, (int) Math.round(w * k)); h = Math.max(1, (int) Math.round(h * k)); }
        if ((long) w * h > CutoutClean.MAX_PIXELS) throw new IllegalArgumentException("The picture is too big to clean up here (at most 3072 × 3072).");
        int[] c = pixels(cut, w, h), o = pixels(orig, w, h);
        CutoutClean.Result r = CutoutClean.clean(o, c, w, h, strength);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        out.setRGB(0, 0, w, h, r.argb(), 0, w);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(out, "png", bytes);
        return new Cleaned(bytes.toByteArray(), r);
    }

    private static BufferedImage read(Path p) throws IOException {
        try { return ImageIO.read(p.toFile()); } catch (IOException e) { return null; }
    }

    /** The picture's pixels at w × h (scaled smoothly when it is another size). */
    private static int[] pixels(BufferedImage src, int w, int h) {
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return im.getRGB(0, 0, w, h, null, 0, w);
    }

    /** Keeps a cleaned PNG (bytes or a file) as the variant's file. The uncleaned one is kept the first time; a cleaned
     *  file from before is deleted (it was this clean-up's own). Under the lock. */
    public static void keep(Map<String, Object> parent, Map<String, Object> v, Path cleanedPng, Path original, int strength, CutoutClean.Result r, boolean edited) throws IOException {
        String saved = Images.save(cleanedPng, "cleaned.png", "library", Util.str(parent, Keys.NAME) + " (no background)", 4096);
        if (Util.truthy(v, Keys.UNCLEANED)) Images.delete(Util.str(v, Keys.FILE));
        else v.put(Keys.UNCLEANED, Util.str(v, Keys.FILE));
        v.put(Keys.FILE, saved);
        if (original != null) v.put(Keys.CUT_FROM, pixelstudios.store.dao.UserData.relative(original));
        Map<String, Object> note = Util.obj(AiKeys.STRENGTH, strength, Keys.AT, Util.now());
        if (r != null) { note.put(AiKeys.OPENED, r.opened()); note.put(AiKeys.SPECKS, r.specks()); if (!r.skipped().isEmpty()) note.put(Keys.SKIPPED, r.skipped()); }
        if (edited) note.put(Keys.EDITED, true);
        v.put(Keys.CLEANED, note);
        v.put(Keys.TRANSPARENT, true);
        Variants.save(parent);
    }

    /** Back to the uncleaned version: the cleaned file is deleted. Under the lock. */
    public static void undo(Map<String, Object> parent, Map<String, Object> v) {
        if (!Util.truthy(v, Keys.UNCLEANED)) return;
        Images.delete(Util.str(v, Keys.FILE));
        v.put(Keys.FILE, Util.str(v, Keys.UNCLEANED));
        v.remove(Keys.UNCLEANED);
        v.remove(Keys.CLEANED);
        Variants.save(parent);
    }

    /** The PNG bytes written to a temporary file, for {@link #keep}. */
    public static Path temp(byte[] png) throws IOException {
        Path t = Files.createTempFile("pixel-clean-", ".png");
        Files.write(t, png);
        return t;
    }
}
