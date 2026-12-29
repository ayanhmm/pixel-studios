package pixelstudios.ai;

import java.util.Arrays;

/** Steps 4 and 5 of {@link CutoutClean}: the edge's mixed pixels, and loose specks. Works on the cut-out in place. */
final class CutoutEdges {
    private CutoutEdges() {}

    /** How far each pixel is from a removed one (steps side by side, at most 255); 0 for a removed pixel. */
    static byte[] distanceToGone(int[] a, int w, int h) {
        int[] d = new int[w * h];
        for (int i = 0; i < d.length; i++) d[i] = CutoutClean.alpha(a[i]) < CutoutClean.GONE ? 0 : 255;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * w + x;
            if (x > 0) d[i] = Math.min(d[i], d[i - 1] + 1);
            if (y > 0) d[i] = Math.min(d[i], d[i - w] + 1);
        }
        byte[] out = new byte[w * h];
        for (int y = h - 1; y >= 0; y--) for (int x = w - 1; x >= 0; x--) {
            int i = y * w + x;
            if (x < w - 1) d[i] = Math.min(d[i], d[i + 1] + 1);
            if (y < h - 1) d[i] = Math.min(d[i], d[i + w] + 1);
            out[i] = (byte) Math.min(255, d[i]);
        }
        return out;
    }

    /** Step 4: a pixel near the outline is taken as a mix of the subject's colour near it and the background's: how much
     *  of the subject it holds becomes its alpha, and the background's share of its colour is taken out. */
    static void soften(int[] orig, int[] a, byte[] near, CutoutBackground bg, int w, int h, double s) {
        int band = 1 + (int) Math.round(2 * s), r = band + 3;
        double keep = 0.4 + 0.6 * s;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * w + x, cur = CutoutClean.alpha(a[i]);
            if (cur == 0 || (cur == 255 && (near[i] & 0xff) > band)) continue;
            int back = bg.at(x, y), fore = subjectNear(orig, a, near, x, y, w, h, r, band, back);
            if (fore < 0) continue;
            int c = orig[i];
            double dr = red(fore) - red(back), dg = green(fore) - green(back), db = blue(fore) - blue(back), den = dr * dr + dg * dg + db * db;
            if (den < 900) continue;   // the subject here is the background's colour: nothing to go by
            double t = ((red(c) - red(back)) * dr + (green(c) - green(back)) * dg + (blue(c) - blue(back)) * db) / den;
            t = Math.max(0, Math.min(1, t));
            int est = (int) Math.round(255 * t), alpha = est >= 250 ? cur : (int) Math.round(cur - (cur - Math.min(cur, est)) * keep);
            if (alpha < 4) { a[i] = 0; continue; }
            // the colour without the background's share, by how much of it the original really mixed in (t); a pixel
            // that is nearly all background takes the subject's colour beside it
            int rgb = t < 0.08 ? fore : (pure(red(c), red(back), t) << 16) | (pure(green(c), green(back), t) << 8) | pure(blue(c), blue(back), t);
            a[i] = (alpha << 24) | rgb;
        }
    }

    /** The subject's own colour near a pixel: the average of whole, inner pixels that aren't the background's colour; -1 if none. */
    private static int subjectNear(int[] orig, int[] a, byte[] near, int x, int y, int w, int h, int r, int band, int back) {
        long sr = 0, sg = 0, sb = 0, n = 0;
        for (int yy = Math.max(0, y - r); yy <= Math.min(h - 1, y + r); yy++) for (int xx = Math.max(0, x - r); xx <= Math.min(w - 1, x + r); xx++) {
            int j = yy * w + xx;
            if (CutoutClean.alpha(a[j]) != 255 || (near[j] & 0xff) <= band || CutoutClean.dist(orig[j], back) <= 30) continue;
            sr += red(orig[j]); sg += green(orig[j]); sb += blue(orig[j]); n++;
        }
        if (n < 3) return -1;
        return (int) (sr / n) << 16 | (int) (sg / n) << 8 | (int) (sb / n);
    }

    private static int pure(int c, int back, double f) { return (int) Math.max(0, Math.min(255, Math.round((c - (1 - f) * back) / f))); }
    private static int red(int p) { return (p >> 16) & 0xff; }
    private static int green(int p) { return (p >> 8) & 0xff; }
    private static int blue(int p) { return p & 0xff; }

    /** Step 5: pieces (pixels touching, corners too) much smaller than the largest are removed; returns how many. */
    static int dropSpecks(int[] a, int w, int h, double s) {
        int[] label = new int[w * h], queue = new int[w * h], size = new int[1024];
        int pieces = 0, largest = 0;
        for (int start = 0; start < a.length; start++) {
            if (label[start] != 0 || CutoutClean.alpha(a[start]) < 32) continue;
            int id = ++pieces, head = 0, tail = 0;
            if (id >= size.length) size = Arrays.copyOf(size, size.length * 2);
            queue[tail++] = start; label[start] = id;
            while (head < tail) {
                int i = queue[head++], x = i % w, y = i / w;
                for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
                    int nx = x + dx, ny = y + dy;
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                    int j = ny * w + nx;
                    if (label[j] == 0 && CutoutClean.alpha(a[j]) >= 32) { label[j] = id; queue[tail++] = j; }
                }
            }
            size[id] = tail;
            largest = Math.max(largest, tail);
        }
        double least = Math.max(12, largest * (0.0005 + 0.004 * s));
        int dropped = 0;
        boolean[] gone = new boolean[pieces + 1];
        for (int id = 1; id <= pieces; id++) if (size[id] < least) { gone[id] = true; dropped++; }
        if (dropped == 0) return 0;
        for (int i = 0; i < a.length; i++) {
            if (label[i] != 0 && gone[label[i]]) a[i] = 0;
            else if (label[i] == 0 && CutoutClean.alpha(a[i]) > 0 && touchesGone(label, gone, i, w, h)) a[i] = 0;   // a speck's faint rim
        }
        return dropped;
    }

    private static boolean touchesGone(int[] label, boolean[] gone, int i, int w, int h) {
        int x = i % w, y = i / w;
        for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
            int nx = x + dx, ny = y + dy;
            if (nx >= 0 && ny >= 0 && nx < w && ny < h && label[ny * w + nx] != 0 && gone[label[ny * w + nx]]) return true;
        }
        return false;
    }
}
