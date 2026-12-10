package pixelstudios.addons.watermarks;

import pixelstudios.util.Keys;
import pixelstudios.store.Store;
import pixelstudios.videos.Media;
import pixelstudios.config.Config;
import pixelstudios.util.Fonts;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Stamping watermarks onto a clip at Build, after the crop, in the order listed (the watermarks add-on).
 *
 * <p>A saved watermark has its own <b>place</b>: {x, y, size, opacity} where it sits by default (x, y = its centre in % of
 * the finished picture; size = a picture's width, or text's height, in %), and may have a different one per video shape in
 * <b>places</b> ({vertical: {…}, landscape: {…}, square: {…}, …}). Text ones also have a font, colour and style. What a
 * project's, video's or clip's setting leaves out comes from the watermark's own place for the video's shape.
 */
final class Stamp {
    private Stamp() {}

    static final List<String> STYLES = List.of("shadow", "outline", "box", "plain");
    /** Video shapes a watermark can have its own place for, with their width / height. */
    static final Map<String, Double> SHAPES = new LinkedHashMap<>(Map.of(
            "vertical", 9 / 16.0, "pin", 2 / 3.0, "portrait", 4 / 5.0, "square", 1.0, "classic", 4 / 3.0, "landscape", 16 / 9.0));

    /** The shape name closest to a picture's width and height. */
    static String shapeOf(int w, int h) {
        double r = w / (double) Math.max(1, h), best = Double.MAX_VALUE;
        String out = "vertical";
        for (Map.Entry<String, Double> e : SHAPES.entrySet()) {
            double d = Math.abs(Math.log(r / e.getValue()));
            if (d < best) { best = d; out = e.getKey(); }
        }
        return out;
    }

    /** Where one watermark sits on a picture of this size: the setting's own values, else the watermark's place for the
     *  shape, else its general place, else the defaults (bottom right, 18 %, 80 % opaque). */
    static double[] placeFor(Map<String, Object> item, Map<String, Object> mark, int[] wh) {
        Map<String, Object> shaped = U.map(U.map(mark.get(Keys.PLACES)).get(shapeOf(wh[0], wh[1]))), general = U.map(mark.get(Keys.PLACE));
        double[] def = {85, 90, 18, 80};
        String[] keys = {"x", "y", "size", "opacity"};
        double[] out = new double[4];
        for (int i = 0; i < 4; i++) {
            String k = keys[i];
            out[i] = item.get(k) instanceof Number ? U.num(item, k) : shaped.get(k) instanceof Number ? U.num(shaped, k)
                    : general.get(k) instanceof Number ? U.num(general, k) : def[i];
        }
        return out;
    }

    // ------------------------------------------------------------ ffmpeg
    /**
     * What to add to one clip's picture in the build: every watermark in turn. Pictures need their own input, so `inputs`
     * collects {"-loop", "1", "-i", file} for each and `next` is the first one's input number; returns the filter text
     * that turns [in] into [out].
     */
    static String filter(List<Map<String, Object>> items, int[] wh, String in, String out, List<String> inputs, int next, List<Path> temp) throws IOException {
        StringBuilder f = new StringBuilder();
        String cur = in;
        int n = 0, pics = 0;
        for (Map<String, Object> item : items) {
            Map<String, Object> mark = Store.WATERMARKS.get(U.str(item, Keys.MARK));
            if (mark == null) continue;
            String to = ++n == items.size() ? out : in.replace("]", "_" + n + "]");
            double[] pl = placeFor(item, mark, wh);
            double x = pl[0], y = pl[1], size = pl[2], op = pl[3] / 100.0;
            if (f.length() > 0) f.append(';');
            if (U.str(mark, Keys.KIND).equals("text")) {
                Path t = Files.createTempFile("pixelstudios-mark", ".txt");
                Files.writeString(t, U.str(mark, Keys.TEXT));
                temp.add(t);
                String color = U.str(mark, Keys.COLOR).matches("#[0-9a-fA-F]{6}") ? "0x" + U.str(mark, Keys.COLOR).substring(1) : "white";
                int fs = (int) Math.max(8, Math.round(wh[1] * size / 100.0));
                String style = switch (U.str(mark, Keys.STYLE)) {
                    case "outline" -> String.format(Locale.ROOT, ":borderw=%d:bordercolor=black@%.2f", Math.max(1, fs / 16), op);
                    case "box" -> String.format(Locale.ROOT, ":box=1:boxcolor=black@%.2f:boxborderw=%d", op * 0.5, Math.max(2, fs / 4));
                    case "plain" -> "";
                    default -> String.format(Locale.ROOT, ":shadowcolor=black@%.2f:shadowx=2:shadowy=2", op * 0.6);
                };
                f.append(String.format(Locale.ROOT, "%sdrawtext=fontfile=%s:textfile=%s:expansion=none:fontsize=%d:fontcolor=%s@%.2f%s"
                        + ":x='max(0,min(w-text_w,w*%.4f-text_w/2))':y='max(0,min(h-text_h,h*%.4f-text_h/2))'%s",
                        cur, Media.q(Fonts.file(U.str(mark, WatermarkKeys.FONT))), Media.q(t.toString()), fs, color, op, style, x / 100, y / 100, to));
            } else {
                Path img = Config.UD.resolve(U.str(mark, Keys.IMAGE));
                if (!Files.isRegularFile(img)) { f.append(cur).append("null").append(to); cur = to; continue; }
                inputs.addAll(List.of("-loop", "1", "-i", img.toString()));
                int input = next + pics++;
                int lw = (int) Math.max(2, Math.round(wh[0] * size / 100.0 / 2) * 2);
                String l = "[wm" + input + "]";
                f.append(String.format(Locale.ROOT, "[%d:v]format=rgba,scale=%d:-2,colorchannelmixer=aa=%.2f%s;%s%soverlay=x='max(0,min(W-w,W*%.4f-w/2))':y='max(0,min(H-h,H*%.4f-h/2))':shortest=1%s",
                        input, lw, op, l, cur, l, x / 100, y / 100, to));
            }
            cur = to;
        }
        if (f.length() == 0) return in + "null" + out;
        if (!cur.equals(out)) f.append(';').append(cur).append("null").append(out);
        return f.toString();
    }
}
