package pixelstudios.util;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

/** Reads a picture's size and saves it again as JPEG or PNG, shrunk to fit (2026-12-11).
 *  On the Mac this is macOS's built-in sips, which also reads HEIC and WebP, exactly as before. Where sips is missing
 *  (Linux, where the tests also run), Java's ImageIO does it, with ffmpeg first turning a file ImageIO can't read
 *  (WebP, HEIC) into a PNG. */
public final class ImageTool {
    private ImageTool() {}

    /** Whether macOS's sips is on this computer (looked up once). */
    static final boolean SIPS = onPath("sips");

    /** The picture's longest side in pixels; 0 when it can't be told. */
    public static int longestSide(Path p) {
        if (SIPS) {
            int best = 0;
            for (String line : Util.run("sips", "-g", "pixelWidth", "-g", "pixelHeight", p.toString()).outText().split("\n")) {
                String t = line.strip();
                if (t.startsWith("pixelWidth:") || t.startsWith("pixelHeight:")) {
                    try { best = Math.max(best, Integer.parseInt(t.substring(t.indexOf(':') + 1).strip())); } catch (NumberFormatException ignored) { /* skip */ }
                }
            }
            return best;
        }
        int[] wh = size(p);
        return Math.max(wh[0], wh[1]);
    }

    /** The picture's width and height in pixels; {0, 0} when it can't be told. Without sips only. */
    static int[] size(Path p) {
        headless();
        try (ImageInputStream in = ImageIO.createImageInputStream(p.toFile())) {
            Iterator<ImageReader> it = in == null ? null : ImageIO.getImageReaders(in);
            if (it != null && it.hasNext()) {
                ImageReader r = it.next();
                try {
                    r.setInput(in);
                    return new int[] {r.getWidth(0), r.getHeight(0)};
                } finally {
                    r.dispose();
                }
            }
        } catch (IOException | RuntimeException ignored) { /* ask ffprobe */ }
        String[] wh = Probe.probe(p, "stream=width,height", "v:0").split(",");
        try { return new int[] {Integer.parseInt(wh[0].strip()), Integer.parseInt(wh[1].strip())}; } catch (RuntimeException e) { return new int[] {0, 0}; }
    }

    /** Saves src as a PNG (png) or a JPEG at quality 85 into out, shrunk so its longest side is at most maxSide (0: as
     *  it is). Never enlarges. False when src couldn't be read as a picture or out couldn't be written. */
    public static boolean convert(Path src, Path out, boolean png, int maxSide) {
        if (SIPS) {
            List<String> cmd = new ArrayList<>(List.of("sips", "-s", "format", png ? "png" : "jpeg"));
            if (!png) cmd.addAll(List.of("-s", "formatOptions", "85"));
            if (maxSide > 0) cmd.addAll(List.of("-Z", String.valueOf(maxSide)));
            cmd.addAll(List.of(src.toString(), "--out", out.toString()));
            return Util.run(cmd, null).code() == 0;
        }
        try {
            BufferedImage img = read(src);
            if (img == null) return false;
            return write(shrink(img, png, maxSide), out, png);
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** The picture, read by ImageIO, or by ffmpeg into a PNG first; null when neither can. */
    static BufferedImage read(Path src) throws IOException {
        headless();
        BufferedImage img = null;
        try { img = ImageIO.read(src.toFile()); } catch (IOException | RuntimeException ignored) { /* try ffmpeg */ }
        if (img != null) return img;
        Path tmp = Files.createTempFile("ps-picture-", ".png");
        try {
            Util.Run r = Util.run("ffmpeg", "-v", "error", "-y", "-i", src.toString(), "-frames:v", "1", tmp.toString());
            return r.code() == 0 && Files.size(tmp) > 0 ? ImageIO.read(tmp.toFile()) : null;
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** A copy at most maxSide on its longest side (the same proportions), in the colours the format keeps. */
    static BufferedImage shrink(BufferedImage img, boolean png, int maxSide) {
        int w = img.getWidth(), h = img.getHeight(), longest = Math.max(w, h);
        if (maxSide > 0 && longest > maxSide) {
            w = Math.max(1, (int) Math.round((double) img.getWidth() * maxSide / longest));
            h = Math.max(1, (int) Math.round((double) img.getHeight() * maxSide / longest));
        }
        BufferedImage out = new BufferedImage(w, h, png ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            if (!png) { g.setColor(java.awt.Color.WHITE); g.fillRect(0, 0, w, h); }   // a JPEG has no see-through parts
            g.drawImage(img, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    static boolean write(BufferedImage img, Path out, boolean png) throws IOException {
        if (png) return ImageIO.write(img, "png", out.toFile());
        Iterator<ImageWriter> it = ImageIO.getImageWritersByFormatName("jpeg");
        if (!it.hasNext()) return false;
        ImageWriter w = it.next();
        try (ImageOutputStream os = ImageIO.createImageOutputStream(out.toFile())) {
            ImageWriteParam p = w.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(0.85f);
            w.setOutput(os);
            w.write(null, new IIOImage(img, null, null), p);
            return true;
        } finally {
            w.dispose();
        }
    }

    /** No window, menu bar or Dock icon for pictures drawn in memory. */
    private static void headless() {
        if (System.getProperty("java.awt.headless") == null) System.setProperty("java.awt.headless", "true");
    }

    static boolean onPath(String program) {
        String path = System.getenv("PATH");
        if (path == null) return false;
        for (String dir : path.split(File.pathSeparator)) {
            if (!dir.isEmpty() && Files.isExecutable(Path.of(dir, program))) return true;
        }
        return false;
    }
}
