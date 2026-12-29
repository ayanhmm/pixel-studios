package pixelstudios.ai;

/**
 * Clean-up after background removal (2026-12-29): plain image code that compares a cut-out with the picture it was cut
 * from. Pixels are ARGB ints, the original's alpha is ignored, both the same size.
 *
 * <ol>
 *   <li>The background colour, area by area, from the parts the remover took away ({@link CutoutBackground}).</li>
 *   <li>Small enclosed patches that match the background near them are opened (gaps in hair)...</li>
 *   <li>...but never one surrounded by skin (the whites of the eyes, on any skin tone, drawn or real).</li>
 *   <li>Mixed pixels on the edge become partly see-through, with the background's colour taken out of them, so there's no
 *       pale or dark outline ({@link CutoutEdges}).</li>
 *   <li>Small loose specks go; larger separate pieces (a held object) stay.</li>
 * </ol>
 * When the background is too close to the subject's own colours, steps 2 and 4 are left out and the reason given:
 * erasing real hair is worse than leaving an edge. Strength (0 to 100) sets how far steps 2, 4 and 5 go.
 */
public final class CutoutClean {
    private CutoutClean() {}

    /** The largest picture cleaned (3072 × 3072; the studio keeps pictures at 2048 on their longest side): it holds a few
     *  arrays of this many ints at once, about 200 MB at the most. */
    public static final int MAX_PIXELS = 3072 * 3072;
    public static final int STRENGTH = 50;
    static final int GONE = 16, HELD = 128;   // alpha under GONE: removed; at least HELD: part of the subject
    /** A median distance from the background under this, around the outline: too close to tell apart. */
    static final double CLOSE = 45;

    /** What came out: the pixels, how many gaps were opened and specks removed, whether edges were softened, and why a
     *  step was left out ("" when none was). */
    public record Result(int[] argb, int opened, int specks, boolean edges, String skipped) {}

    public static Result clean(int[] orig, int[] cut, int w, int h, int strength) {
        if (orig.length != w * h || cut.length != w * h) throw new IllegalArgumentException("The cut-out and its original aren't the same size.");
        if ((long) w * h > MAX_PIXELS) throw new IllegalArgumentException("The picture is too big to clean up here (at most 3072 × 3072).");
        double s = Math.max(0, Math.min(100, strength)) / 100.0;
        int[] out = cut.clone();
        CutoutBackground bg = CutoutBackground.of(orig, cut, w, h);
        if (bg == null) return new Result(out, 0, 0, false, "Nothing was removed from this picture, so there's no background to compare with.");
        byte[] near = CutoutEdges.distanceToGone(out, w, h);
        boolean close = tooClose(orig, out, near, bg, w, h);
        int opened = 0;
        if (!close) {
            opened = openGaps(orig, out, near, bg, w, h, s);
            if (opened > 0) near = CutoutEdges.distanceToGone(out, w, h);
            CutoutEdges.soften(orig, out, near, bg, w, h, s);
        }
        int specks = CutoutEdges.dropSpecks(out, w, h, s);
        return new Result(out, opened, specks, !close, close ? "The background is very close to the subject's own colours, so gaps and edges were left as they were." : "");
    }

    /** The middle distance from the background of the subject's pixels just inside its outline. */
    static boolean tooClose(int[] orig, int[] a, byte[] near, CutoutBackground bg, int w, int h) {
        int[] hist = new int[450];
        int n = 0;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * w + x, d = near[i] & 0xff;
            if (alpha(a[i]) < 240 || d < 1 || d > 3) continue;
            hist[(int) Math.min(449, dist(orig[i], bg.at(x, y)))]++;
            n++;
        }
        if (n < 20) return false;   // too little outline to judge by
        for (int v = 0, seen = 0; v < hist.length; v++) if ((seen += hist[v]) * 2 >= n) return v < CLOSE;
        return false;
    }

    /** Step 2 and 3: the gaps opened. A patch: pixels of the subject matching the background near them, joined side by side. */
    static int openGaps(int[] orig, int[] a, byte[] near, CutoutBackground bg, int w, int h, double s) {
        double match = 20 + 40 * s;
        int reach = (int) Math.round(4 + s * 0.08 * Math.max(w, h));   // how far inside the outline a gap may be
        long held = 0;
        for (int p : a) if (alpha(p) >= HELD) held++;
        long most = Math.max(64, (long) (held * (0.004 + 0.02 * s)));
        int[] mark = new int[w * h], queue = new int[w * h];   // 0 not seen, 1 not a candidate, else the patch's number
        int opened = 0, label = 1;
        for (int start = 0; start < a.length; start++) {
            if (mark[start] != 0) continue;
            if (!candidate(orig, a, bg, start, w, match)) { mark[start] = 1; continue; }
            label++;
            int head = 0, tail = 0, ring = 0, skin = 0;
            boolean enclosed = true, nearOutline = false;
            double patchD = 0, ringD = 0;
            queue[tail++] = start; mark[start] = label;
            while (head < tail) {
                int i = queue[head++], x = i % w, y = i / w;
                patchD += dist(orig[i], bg.at(x, y));
                if ((near[i] & 0xff) <= reach) nearOutline = true;
                if (x == 0 || y == 0 || x == w - 1 || y == h - 1) enclosed = false;
                for (int k = 0; k < 4; k++) {
                    int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), ny = y + (k == 2 ? 1 : k == 3 ? -1 : 0);
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                    int j = ny * w + nx;
                    if (mark[j] == label) continue;
                    if (mark[j] == 0 && candidate(orig, a, bg, j, w, match)) { mark[j] = label; queue[tail++] = j; continue; }
                    if (mark[j] == 0) mark[j] = 1;
                    if (alpha(a[j]) < HELD) { enclosed = false; continue; }
                    ring++;
                    if (skin(orig[j])) skin++;
                    ringD += dist(orig[j], bg.at(nx, ny));
                }
            }
            boolean open = enclosed && nearOutline && tail <= most && ring > 0
                && skin * 4 < ring   // step 3: not inside skin (an eye's white)
                && ringD / ring > patchD / tail + 40;   // clearly more background than what is around it
            if (!open) continue;
            for (int q = 0; q < tail; q++) a[queue[q]] = 0;
            opened++;
        }
        return opened;
    }

    private static boolean candidate(int[] orig, int[] a, CutoutBackground bg, int i, int w, double match) {
        return alpha(a[i]) >= HELD && dist(orig[i], bg.at(i % w, i / w)) < match;
    }

    /** Skin, by its colour in YCbCr: wide enough for dark and light skin tones, real and drawn. Hair of a similar
     *  colour counts as skin too, so a gap in it stays closed (the safe way round). */
    static boolean skin(int rgb) {
        int r = (rgb >> 16) & 0xff, g = (rgb >> 8) & 0xff, b = rgb & 0xff;
        double y = 0.299 * r + 0.587 * g + 0.114 * b, cb = 128 - 0.168736 * r - 0.331264 * g + 0.5 * b, cr = 128 + 0.5 * r - 0.418688 * g - 0.081312 * b;
        return y > 25 && cb >= 77 && cb <= 127 && cr >= 133 && cr <= 173;
    }

    static int alpha(int argb) { return argb >>> 24; }

    static double dist(int p, int q) {
        int dr = ((p >> 16) & 0xff) - ((q >> 16) & 0xff), dg = ((p >> 8) & 0xff) - ((q >> 8) & 0xff), db = (p & 0xff) - (q & 0xff);
        return Math.sqrt(dr * dr + dg * dg + db * db);
    }
}
