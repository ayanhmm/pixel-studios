package pixelstudios.addons.filmeditor.export;

import pixelstudios.addons.filmeditor.api.FilmEditorKeys;
import pixelstudios.util.Keys;
import pixelstudios.addons.filmeditor.validation.FilmDocCheck;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Where a placed piece sits on the frame, and each track's sound. */
public final class FilmPlacement {
    // ------------------------------------------------------------ (2026-12-08, Ayan) a piece placed on the frame
    /* A piece on a video track may be moved and sized on the frame (box {x, y, w, h}: its place, fractions of the frame;
     * none = the whole frame), have its edges cut off (crop {l, t, r, b}: fractions of its own picture) and be cut into
     * a shape (shape: rounded (round: the corners, a fraction of its shorter side), circle (an oval in its box), heart,
     * star or diamond). Fit: all of what's left of it shows in the box (smaller, centred); fill: it covers the box (its
     * edges cut). The page draws it the same way (film-editor.js feGeo, feShapePath). */
    static final List<String> SHAPES = List.of("rect", "rounded", "circle", "heart", "star", "diamond");

    static boolean placed(Map<String, Object> it) {
        return it.get(Keys.BOX) instanceof Map || it.get(Keys.CROP) instanceof Map || (U.truthy(it, Keys.SHAPE) && !"rect".equals(U.str(it, Keys.SHAPE)));
    }

    /** Where it's drawn: its size (rw × rh, even) and place (rx, ry) on the frame, and the filters that make it that size. */
    record Geo(int rw, int rh, int rx, int ry, String chain) {}

    static int even(double v) { return Math.max(2, (int) Math.round(v / 2) * 2); }

    static Geo geo(Map<String, Object> it, int w, int h, int[] dims) {
        Map<String, Object> bx = U.map(it.get(Keys.BOX)), cr = U.map(it.get(Keys.CROP));
        double x = bx.isEmpty() ? 0 : U.num(bx, Keys.X), y = bx.isEmpty() ? 0 : U.num(bx, Keys.Y), bw = bx.isEmpty() ? 1 : U.num(bx, Keys.W), bh = bx.isEmpty() ? 1 : U.num(bx, Keys.H);
        int sw = dims[0] > 0 ? dims[0] : w, sh = dims[1] > 0 ? dims[1] : h;
        int cx = (int) Math.floor(sw * U.num(cr, FilmEditorKeys.L)), cy = (int) Math.floor(sh * U.num(cr, FilmEditorKeys.T));
        int cw = Math.max(2, (int) Math.floor(sw * (1 - U.num(cr, FilmEditorKeys.L) - U.num(cr, FilmEditorKeys.R)))), ch = Math.max(2, (int) Math.floor(sh * (1 - U.num(cr, FilmEditorKeys.T) - U.num(cr, Keys.B))));
        cw = Math.min(cw, sw - cx); ch = Math.min(ch, sh - cy);
        double pw = bw * w, ph = bh * h;
        String crop = String.format(Locale.ROOT, "crop=%d:%d:%d:%d", cw, ch, cx, cy);
        if ("fill".equals(U.str(it, Keys.FIT))) {   // it covers the box: scaled up to cover, the middle kept
            double k = Math.max(pw / cw, ph / ch);
            int rw = even(pw), rh = even(ph), sx = Math.max(rw, even(cw * k + 1)), sy = Math.max(rh, even(ch * k + 1));
            return new Geo(rw, rh, (int) Math.round(x * w), (int) Math.round(y * h), String.format(Locale.ROOT, "%s,scale=%d:%d,crop=%d:%d:(iw-ow)/2:(ih-oh)/2,setsar=1", crop, sx, sy, rw, rh));
        }
        double k = Math.min(pw / cw, ph / ch);
        int rw = even(cw * k), rh = even(ch * k);
        return new Geo(rw, rh, (int) Math.round(x * w + (pw - rw) / 2), (int) Math.round(y * h + (ph - rh) / 2), String.format(Locale.ROOT, "%s,scale=%d:%d,setsar=1", crop, rw, rh));
    }

    /** Its shape as a grey picture (white: shown), or null when it's a plain rectangle. */
    static Path mask(Geo g, String shape, double round, Path dir) throws java.io.UncheckedIOException {
        java.awt.Shape sh = shape(shape, round, g.rw(), g.rh());
        if (sh == null) return null;
        java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(g.rw(), g.rh(), java.awt.image.BufferedImage.TYPE_BYTE_GRAY);
        java.awt.Graphics2D gr = im.createGraphics();
        gr.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        gr.setColor(java.awt.Color.WHITE);
        gr.fill(sh);
        gr.dispose();
        try {
            Path f = dir.resolve(".mask-" + U.hex(4) + ".png");
            javax.imageio.ImageIO.write(im, "png", f.toFile());
            return f;
        } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    /** The shape in a box w × h (the page draws the same points: feShapePath). */
    static java.awt.Shape shape(String shape, double round, double w, double h) {
        switch (shape) {
            case "rounded" -> { double r = Math.max(0, Math.min(0.5, round)) * Math.min(w, h); return new java.awt.geom.RoundRectangle2D.Double(0, 0, w, h, 2 * r, 2 * r); }
            case "circle" -> { return new java.awt.geom.Ellipse2D.Double(0, 0, w, h); }
            case "diamond" -> { java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double(); p.moveTo(w / 2, 0); p.lineTo(w, h / 2); p.lineTo(w / 2, h); p.lineTo(0, h / 2); p.closePath(); return p; }
            case "star" -> {
                java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();
                for (int k = 0; k < 10; k++) { double a = Math.toRadians(-90 + 36 * k), r = k % 2 == 0 ? 0.5 : 0.2; double px = w * (0.5 + r * Math.cos(a)), py = h * (0.55 + r * Math.sin(a)); if (k == 0) p.moveTo(px, py); else p.lineTo(px, py); }
                p.closePath();
                return p;
            }
            case "heart" -> {
                java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();
                p.moveTo(.5 * w, .95 * h);
                p.curveTo(.2 * w, .72 * h, 0, .55 * h, 0, .32 * h); p.curveTo(0, .14 * h, .14 * w, .02 * h, .3 * w, .02 * h); p.curveTo(.4 * w, .02 * h, .47 * w, .08 * h, .5 * w, .17 * h);
                p.curveTo(.53 * w, .08 * h, .6 * w, .02 * h, .7 * w, .02 * h); p.curveTo(.86 * w, .02 * h, w, .14 * h, w, .32 * h); p.curveTo(w, .55 * h, .8 * w, .72 * h, .5 * w, .95 * h);
                p.closePath();
                return p;
            }
            default -> { return null; }
        }
    }

    /** What's wrong with a piece's place, crop and shape, or null. */
    public static String placeError(Map<String, Object> it, String kind) {
        boolean any = it.get(Keys.BOX) != null || it.get(Keys.CROP) != null || it.get(Keys.SHAPE) != null || it.get(FilmEditorKeys.ROUND) != null;
        if (any && !"video".equals(kind)) return "only a piece on a video track has a place, crop or shape";
        if (it.get(Keys.BOX) != null) {
            Map<String, Object> b = U.map(it.get(Keys.BOX));
            if (!(it.get(Keys.BOX) instanceof Map) || !FilmDocCheck.inRange(b.get(Keys.X), -1, 1.98) || !FilmDocCheck.inRange(b.get(Keys.Y), -1, 1.98) || !FilmDocCheck.inRange(b.get(Keys.W), 0.02, 3) || !FilmDocCheck.inRange(b.get(Keys.H), 0.02, 3))
                return "its place (box) is {x, y: -1 to 2, w, h: 0.02 to 3}, fractions of the frame";
        }
        if (it.get(Keys.CROP) != null) {
            Map<String, Object> c = U.map(it.get(Keys.CROP));
            if (!(it.get(Keys.CROP) instanceof Map)) return "its crop is {l, t, r, b}";
            for (String k : List.of("l", "t", "r", "b")) if (c.get(k) != null && !FilmDocCheck.inRange(c.get(k), 0, 0.9)) return "each edge of its crop is 0 to 0.9";
            if (U.num(c, FilmEditorKeys.L) + U.num(c, FilmEditorKeys.R) > 0.95 || U.num(c, FilmEditorKeys.T) + U.num(c, Keys.B) > 0.95) return "its crop leaves at least 5% of it";
        }
        if (it.get(Keys.SHAPE) != null && !SHAPES.contains(U.str(it, Keys.SHAPE))) return "its shape is " + String.join(", ", SHAPES);
        if (it.get(FilmEditorKeys.ROUND) != null && !FilmDocCheck.inRange(it.get(FilmEditorKeys.ROUND), 0, 0.5)) return "its corners (round) are 0 to 0.5";
        return null;
    }

    /** (2026-12-08) A track's volume as a factor (1 when it has none), and a video track's opacity as a filter ("" when it has none). */
    static double trackVol(Map<String, Object> t) { return t.get(Keys.VOLUME) instanceof Number n ? n.doubleValue() / 100 : 1; }
    static String see(Map<String, Object> t) {
        return t.get(Keys.OPACITY) instanceof Number n && n.doubleValue() < 100 - 1e-6 ? String.format(Locale.ROOT, ",lutyuv=a=val*%.4f", Math.max(0, n.doubleValue()) / 100) : "";
    }

    /** One piece's sound: cut, sped, its volume (times its track's) and fades, delayed to its place. Returns its label. */
    static String soundChain(StringBuilder f, int in, Map<String, Object> it, double len, double sp, double trackVol) {
        StringBuilder tempo = new StringBuilder();
        double s = sp;
        while (s > 2.0001) { tempo.append(",atempo=2"); s /= 2; }
        while (s < 0.4999) { tempo.append(",atempo=0.5"); s /= 0.5; }
        if (Math.abs(s - 1) > 1e-4) tempo.append(String.format(Locale.ROOT, ",atempo=%.4f", s));
        double vol = it.get(Keys.VOLUME) == null ? 100 : U.num(it, Keys.VOLUME);
        double fi = Math.min(U.num(it, Keys.FADE_IN), len / 2), fo = Math.min(U.num(it, Keys.FADE_OUT), len / 2);
        long ms = Math.round(U.num(it, Keys.AT) * 1000);
        f.append(String.format(Locale.ROOT, "[%d:a:0]atrim=start=%s:duration=%s,asetpts=PTS-STARTPTS%s,aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo,apad,atrim=duration=%s,volume=%.3f%s%s,adelay=%d|%d[q%d];",
                in, FilmExportJob.f3(U.num(it, FilmEditorKeys.IN)), FilmExportJob.f3(len * sp), tempo, FilmExportJob.f3(len), vol / 100 * trackVol,
                fi > 0 ? ",afade=t=in:st=0:d=" + FilmExportJob.f3(fi) : "", fo > 0 ? ",afade=t=out:st=" + FilmExportJob.f3(len - fo) + ":d=" + FilmExportJob.f3(fo) : "", ms, ms, in));
        return "[q" + in + "]";
    }
}
