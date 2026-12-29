package pixelstudios.ai;

import pixelstudios.util.Json;
import java.util.Map;
import java.util.Random;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests (2026-12-29): a cut-out's clean-up, on pictures drawn here. Gaps in hair open; the whites of the eyes stay,
 *  on several skin tones, drawn and with noise as in a photo; the edge loses the background's colour; specks go and a held
 *  object stays; a background close to the hair leaves gaps and edges alone, with a reason; a card's generate settings
 *  without the switch keep their sig. */
public final class CutoutCleanTest {
    private CutoutCleanTest() {}

    static final int W = 200, H = 200, WHITE = 0xfafafa;

    public static void run() {
        hairGaps();
        eyeWhites();
        edgeColour();
        specksAndHeld();
        closeBackground();
        nothingRemoved();
        settingsSig();
    }

    /** Black hair on white; the remover kept three small gaps of background inside it, near its edge. */
    static void hairGaps() {
        int[] o = fill(WHITE), c = new int[W * H];
        disc(o, 100, 100, 70, 0x19191e);
        int[][] gaps = {{100, 37}, {60, 52}, {150, 70}};   // 7 to 10 px inside the outline
        for (int[] g : gaps) box(o, g[0], g[1], 4, 4, WHITE);
        cutOf(o, c, 100, 100, 70);
        CutoutClean.Result r = CutoutClean.clean(o, c, W, H, 50);
        eq(r.skipped(), "", "a white background is far from black hair");
        check(r.opened() == gaps.length, "the gaps opened: " + r.opened());
        for (int[] g : gaps) eq(alpha(r, g[0] + 1, g[1] + 1), 0, "a gap is see-through now");
        eq(alpha(r, 100, 100), 255, "the hair stays");
        eq(alpha(r, 100, 45), 255, "beside a gap too");
    }

    /** A face near the picture's edge with two eyes (white, a dark iris), on a white background that matches the eyes. */
    static void eyeWhites() {
        int[] tones = {0xffe0c4, 0xc68642, 0x8d5524, 0x462d23, 0xffcdaa};   // light, medium, brown, dark, a drawn face's peach
        for (int noise = 0; noise <= 12; noise += 12) for (int tone : tones) for (int strength : new int[] {50, 100}) {
            int[] o = fill(WHITE), c = new int[W * H];
            disc(o, 100, 100, 34, tone);
            for (int ex : new int[] {88, 112}) { box(o, ex - 5, 76, 10, 6, 0xf5f5f5); box(o, ex - 1, 77, 3, 4, 0x101018); }   // 6 px under the top
            if (noise > 0) addNoise(o, noise);
            cutOf(o, c, 100, 100, 34);
            CutoutClean.Result r = CutoutClean.clean(o, c, W, H, strength);
            String what = String.format("skin %06x, strength %d%s", tone, strength, noise > 0 ? ", with noise" : "");
            eq(r.opened(), 0, "no eye was opened: " + what);
            check(alpha(r, 84, 78) > 200 && alpha(r, 115, 78) > 200, "the whites of the eyes stay: " + what);
        }
        // the same white patches in something blue (not skin) are background showing through, and open: what keeps
        // the eyes is the skin around them
        int[] o = fill(WHITE), c = new int[W * H];
        disc(o, 100, 100, 34, 0x2050c0);
        for (int ex : new int[] {88, 112}) { box(o, ex - 5, 76, 10, 6, 0xf5f5f5); box(o, ex - 1, 77, 3, 4, 0x101018); }
        cutOf(o, c, 100, 100, 34);
        check(CutoutClean.clean(o, c, W, H, 50).opened() == 2, "the patches in blue open");
    }

    /** A red ball on green, its edge mixed in the original; the remover kept the mixed pixels whole. */
    static void edgeColour() {
        int[] o = new int[W * H], c = new int[W * H];
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            double cover = coverage(x, y, 100, 100, 60);
            o[y * W + x] = mix(0xc81e1e, 0x28c83c, cover);
            c[y * W + x] = cover > 0.05 ? 0xff000000 | o[y * W + x] : 0;
        }
        CutoutClean.Result r = CutoutClean.clean(o, c, W, H, 50);
        check(r.edges(), "the edges were softened");
        int greenish = 0, partial = 0;
        for (int i = 0; i < W * H; i++) {
            double cover = coverage(i % W, i / W, 100, 100, 60);
            if (cover <= 0.05 || cover >= 0.95) continue;
            int p = r.argb()[i], a = p >>> 24;
            if (a > 0 && ((p >> 8) & 0xff) > 90) greenish++;
            if (a > 0 && a < 250) partial++;
        }
        check(greenish == 0, "no green outline left: " + greenish);
        check(partial > 50, "the mixed edge pixels are partly see-through: " + partial);
        eq(alpha(r, 100, 100), 255, "the middle stays whole");
    }

    /** Specks of the background left by the remover go; a held object (a separate square) stays. */
    static void specksAndHeld() {
        int[] o = fill(WHITE), c = new int[W * H];
        disc(o, 90, 100, 60, 0x2050c0);
        box(o, 165, 90, 16, 16, 0x806020);   // the held thing, apart from the body
        cutOf(o, c, 90, 100, 60);
        for (int y = 90; y < 106; y++) for (int x = 165; x < 181; x++) c[y * W + x] = 0xff000000 | o[y * W + x];
        int[][] specks = {{10, 10}, {185, 15}, {20, 185}, {175, 180}};
        for (int[] s : specks) for (int dy = 0; dy < 2; dy++) for (int dx = 0; dx < 2; dx++) c[(s[1] + dy) * W + s[0] + dx] = 0xff000000 | 0x808080;
        CutoutClean.Result r = CutoutClean.clean(o, c, W, H, 50);
        eq(r.specks(), specks.length, "the specks went");
        for (int[] s : specks) eq(alpha(r, s[0], s[1]), 0, "a speck is gone");
        eq(alpha(r, 172, 97), 255, "the held object stays");
        eq(alpha(r, 90, 100), 255, "the body stays");
    }

    /** Brown hair on a brown wall: too close to tell apart, so no gap opens and the edge stays as the remover left it. */
    static void closeBackground() {
        int wall = 0x69482f, hair = 0x5a3c28;
        int[] o = fill(wall), c = new int[W * H];
        disc(o, 100, 100, 70, hair);
        box(o, 100, 37, 4, 4, wall);
        cutOf(o, c, 100, 100, 70);
        CutoutClean.Result r = CutoutClean.clean(o, c, W, H, 100);
        check(!r.skipped().isEmpty() && r.skipped().contains("close"), "a plain reason: " + r.skipped());
        eq(r.opened(), 0, "no gap opened");
        check(!r.edges(), "the edges left alone");
        eq(alpha(r, 101, 38), 255, "the hair-coloured gap stays");
        for (int i = 0; i < W * H; i++) if ((c[i] >>> 24) == 255) check((r.argb()[i] >>> 24) == 255, "an edge pixel was kept whole");
    }

    static void nothingRemoved() {
        int[] o = fill(WHITE), c = new int[W * H];
        for (int i = 0; i < c.length; i++) c[i] = 0xff000000 | o[i];
        CutoutClean.Result r = CutoutClean.clean(o, c, W, H, 50);
        check(!r.skipped().isEmpty(), "said why: nothing was removed");
        check(java.util.Arrays.equals(r.argb(), c), "and nothing changed");
    }

    /** A card's generate settings without the switch are written as before (its sig doesn't change); with it, clean is kept. */
    @SuppressWarnings("unchecked")
    static void settingsSig() {
        Map<String, Object> before = (Map<String, Object>) Json.parse("{\"prompt\":\"a cat\",\"via\":\"lm-x\",\"cutout\":{\"via\":\"lm-cut\"}}");
        Map<String, Object> off = Generate.cleanSpec(before, null);
        eq(Json.write(off.get("cutout")), "{\"via\":\"lm-cut\"}", "no clean in the settings when it isn't set");
        Map<String, Object> on = Generate.cleanSpec(Json.parse("{\"prompt\":\"a cat\",\"via\":\"lm-x\",\"cutout\":{\"via\":\"lm-cut\",\"clean\":true}}"), null);
        check(Boolean.TRUE.equals(((Map<String, Object>) on.get("cutout")).get("clean")), "kept when set");
        check(!Generate.sig(on).equals(Generate.sig(off)), "and it's another setting");
        Map<String, Object> falsy = Generate.cleanSpec(Json.parse("{\"prompt\":\"a cat\",\"via\":\"lm-x\",\"cutout\":{\"via\":\"lm-cut\",\"clean\":false}}"), null);
        eq(Generate.sig(falsy), Generate.sig(off), "switched off is the same as never set");
    }

    // ---- drawing

    static int[] fill(int rgb) { int[] p = new int[W * H]; java.util.Arrays.fill(p, rgb); return p; }

    static void disc(int[] p, int cx, int cy, int r, int rgb) {
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r) p[y * W + x] = rgb;
    }

    static void box(int[] p, int x0, int y0, int w, int h, int rgb) {
        for (int y = y0; y < y0 + h; y++) for (int x = x0; x < x0 + w; x++) p[y * W + x] = rgb;
    }

    /** What a remover keeps: the disc, whole (gaps and all), nothing else. */
    static void cutOf(int[] o, int[] c, int cx, int cy, int r) {
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int i = y * W + x;
            c[i] = (x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r ? 0xff000000 | o[i] : 0;
        }
    }

    static void addNoise(int[] p, int n) {
        Random rnd = new Random(7);
        for (int i = 0; i < p.length; i++) {
            int r = clamp(((p[i] >> 16) & 0xff) + rnd.nextInt(2 * n + 1) - n), g = clamp(((p[i] >> 8) & 0xff) + rnd.nextInt(2 * n + 1) - n), b = clamp((p[i] & 0xff) + rnd.nextInt(2 * n + 1) - n);
            p[i] = r << 16 | g << 8 | b;
        }
    }

    static double coverage(int x, int y, int cx, int cy, int r) {
        int in = 0;
        for (int sy = 0; sy < 4; sy++) for (int sx = 0; sx < 4; sx++) {
            double px = x + (sx + 0.5) / 4, py = y + (sy + 0.5) / 4;
            if ((px - cx) * (px - cx) + (py - cy) * (py - cy) <= r * r) in++;
        }
        return in / 16.0;
    }

    static int mix(int fore, int back, double t) {
        int r = (int) Math.round(((fore >> 16) & 0xff) * t + ((back >> 16) & 0xff) * (1 - t)), g = (int) Math.round(((fore >> 8) & 0xff) * t + ((back >> 8) & 0xff) * (1 - t)), b = (int) Math.round((fore & 0xff) * t + (back & 0xff) * (1 - t));
        return r << 16 | g << 8 | b;
    }

    static int clamp(int v) { return Math.max(0, Math.min(255, v)); }
    static int alpha(CutoutClean.Result r, int x, int y) { return r.argb()[y * W + x] >>> 24; }
}
