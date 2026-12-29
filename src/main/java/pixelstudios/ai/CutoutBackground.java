package pixelstudios.ai;

/**
 * The background's colour, area by area (step 1 of {@link CutoutClean}): the original picture averaged over the parts the
 * remover took away, in a grid of about 32 squares a side; squares with nothing removed take their neighbours' colour.
 * Read at any pixel by blending the four nearest squares.
 */
final class CutoutBackground {
    private final float[] r, g, b;
    private final int cell, gw, gh;

    private CutoutBackground(float[] r, float[] g, float[] b, int cell, int gw, int gh) {
        this.r = r; this.g = g; this.b = b; this.cell = cell; this.gw = gw; this.gh = gh;
    }

    /** null when nothing was removed. */
    static CutoutBackground of(int[] orig, int[] cut, int w, int h) {
        int cell = Math.max(8, Math.max(w, h) / 32), gw = (w + cell - 1) / cell, gh = (h + cell - 1) / cell, n = gw * gh;
        double[] sr = new double[n], sg = new double[n], sb = new double[n];
        int[] count = new int[n];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * w + x;
            if (CutoutClean.alpha(cut[i]) >= CutoutClean.GONE) continue;
            int c = (y / cell) * gw + x / cell, p = orig[i];
            sr[c] += (p >> 16) & 0xff; sg[c] += (p >> 8) & 0xff; sb[c] += p & 0xff;
            count[c]++;
        }
        float[] r = new float[n], g = new float[n], b = new float[n];
        boolean[] have = new boolean[n];
        int enough = Math.max(4, cell * cell / 16), filled = 0;
        for (int c = 0; c < n; c++) if (count[c] >= enough) { r[c] = (float) (sr[c] / count[c]); g[c] = (float) (sg[c] / count[c]); b[c] = (float) (sb[c] / count[c]); have[c] = true; filled++; }
        if (filled == 0) {   // little removed anywhere: one colour for the whole picture, if any at all
            long all = 0; double ar = 0, ag = 0, ab = 0;
            for (int c = 0; c < n; c++) { all += count[c]; ar += sr[c]; ag += sg[c]; ab += sb[c]; }
            if (all < 16) return null;
            java.util.Arrays.fill(r, (float) (ar / all)); java.util.Arrays.fill(g, (float) (ag / all)); java.util.Arrays.fill(b, (float) (ab / all));
            return new CutoutBackground(r, g, b, cell, gw, gh);
        }
        while (filled < n) {   // spread into the squares with nothing removed, a ring at a time
            boolean[] next = have.clone();
            for (int c = 0; c < n; c++) {
                if (have[c]) continue;
                int cx = c % gw, cy = c / gw, k = 0; float tr = 0, tg = 0, tb = 0;
                for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
                    int x = cx + dx, y = cy + dy;
                    if (x < 0 || y < 0 || x >= gw || y >= gh || !have[y * gw + x]) continue;
                    int o = y * gw + x; tr += r[o]; tg += g[o]; tb += b[o]; k++;
                }
                if (k == 0) continue;
                r[c] = tr / k; g[c] = tg / k; b[c] = tb / k; next[c] = true; filled++;
            }
            have = next;
        }
        return new CutoutBackground(r, g, b, cell, gw, gh);
    }

    /** The background's colour at a pixel, as 0xRRGGBB. */
    int at(int x, int y) {
        float fx = Math.max(0, Math.min(gw - 1, (x + 0.5f) / cell - 0.5f)), fy = Math.max(0, Math.min(gh - 1, (y + 0.5f) / cell - 0.5f));
        int x0 = (int) fx, y0 = (int) fy, x1 = Math.min(gw - 1, x0 + 1), y1 = Math.min(gh - 1, y0 + 1);
        float tx = fx - x0, ty = fy - y0;
        int a = y0 * gw + x0, bq = y0 * gw + x1, c = y1 * gw + x0, d = y1 * gw + x1;
        return (mix(r, a, bq, c, d, tx, ty) << 16) | (mix(g, a, bq, c, d, tx, ty) << 8) | mix(b, a, bq, c, d, tx, ty);
    }

    private static int mix(float[] v, int a, int b, int c, int d, float tx, float ty) {
        float top = v[a] + (v[b] - v[a]) * tx, bottom = v[c] + (v[d] - v[c]) * tx;
        return Math.max(0, Math.min(255, Math.round(top + (bottom - top) * ty)));
    }
}
