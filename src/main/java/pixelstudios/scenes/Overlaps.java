package pixelstudios.scenes;

import pixelstudios.util.Keys;
import pixelstudios.templates.Facing;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Variants;
import pixelstudios.store.Store;
import pixelstudios.templates.Templates;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where a scene's characters (and the things placed by hand) end up, and which of them overlap (2026-12-01). An
 * estimate from the template's cast and the scene's layers, the same way the page draws them: a character stands in a
 * 1:2 box (width = half its height) whose height is its size (% of the frame's height), its picture drawn in that box
 * as big as fits and standing on its bottom, 3% (plus its lift) above the frame's bottom; the second character faces the
 * first (mirrored). What it really covers is its picture's measured footprint ({@code fit}: the drawing as it stands;
 * a rigged one's {@code fit.reach}, as far as a swung sword goes, isn't counted: a sword passing over someone in a fight
 * isn't two people standing in each other, and counting it pushed fighters out of the frame, 2026-12-01). A thing placed by hand sits centred on its x and y,
 * its size its width (% of the frame's width). Used by the import check (the page measures the real scene at Compile).
 * A cast member or layer with {@code overlap_ok: true} is left out (a crowd in rows, a thing held or worn).
 */
public final class Overlaps {
    private Overlaps() {}

    /** The frame: 100 wide, 16/9 × 100 tall (a 9:16 video). */
    static final double W = 100, H = 100 * 16.0 / 9;
    /** Reported from this much overlap across (% of the frame's width). */
    static final double MIN = 1.5;

    /** One picture's box in the frame (x0, y0, x1, y1 in frame units), its x and size as set (to suggest new ones). */
    record Box(String key, String name, double x0, double y0, double x1, double y1, double x, double size, boolean thing) {
        double w() { return x1 - x0; }
        double h() { return y1 - y0; }
    }

    /** The overlaps in a scene: [{a, b, a_name, b_name, across (% of the frame's width), apart: {a: x, b: x}, smaller: {a: size, b: size}}]. */
    static List<Map<String, Object>> check(Map<String, Object> reel, Map<String, Object> tpl, Map<String, Object> sceneCast, Map<String, Object> images) {
        return check(reel, tpl, sceneCast, images, Map.of());
    }
    /** pics: a card id (or "new:" + a name) → the library picture it will have (an import being checked). */
    public static List<Map<String, Object>> check(Map<String, Object> reel, Map<String, Object> tpl, Map<String, Object> sceneCast, Map<String, Object> images, Map<String, String> pics) {
        List<Box> boxes = boxes(reel, tpl, sceneCast, images, pics);
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < boxes.size(); i++) for (int j = i + 1; j < boxes.size(); j++) {
            Box a = boxes.get(i), b = boxes.get(j);
            double ox = Math.min(a.x1(), b.x1()) - Math.max(a.x0(), b.x0()), oy = Math.min(a.y1(), b.y1()) - Math.max(a.y0(), b.y0());
            if (ox <= 0 || oy <= 0.15 * Math.min(a.h(), b.h())) continue;   // side by side, or one well above the other
            double across = ox / W * 100;
            if (across < MIN) continue;
            Box l = (a.x0() + a.x1()) <= (b.x0() + b.x1()) ? a : b, r = l == a ? b : a;
            double d = across / 2 + 2;   // each moves this much away from the other (a little air between)
            // each kept wholly inside the frame (its drawing, not its box); when that leaves no room, no "apart"
            double lx = clamp(l.x() - d, l.x() - l.x0(), W - (l.x1() - l.x())), rx = clamp(r.x() + d, r.x() - r.x0(), W - (r.x1() - r.x()));
            Map<String, Object> apart = new LinkedHashMap<>();
            if ((r.x0() + rx - r.x()) - (l.x1() + lx - l.x()) >= -0.5) { apart.put(l.key(), round(lx)); apart.put(r.key(), round(rx)); }
            Map<String, Object> smaller = new LinkedHashMap<>();
            if (a.thing() != b.thing()) {   // (2026-12-24, found in a video a workflow made: a mother half her family's size) a person keeps their size: only the thing shrinks
                Box t = a.thing() ? a : b;
                smaller.put(t.key(), round(t.size() * Math.max(0.4, 1 - (ox + 3) / t.w())));
            } else {
                double f = Math.max(0.5, 1 - (ox + 3) / (a.w() + b.w()));   // both smaller by this much
                smaller.put(a.key(), round(a.size() * f));
                smaller.put(b.key(), round(b.size() * f));
            }
            out.add(Util.obj(Keys.A, a.key(), Keys.B, b.key(), Keys.A_NAME, a.name(), Keys.B_NAME, b.name(), Keys.ACROSS, round(across), Keys.APART, apart, Keys.SMALLER, smaller));
        }
        return out;
    }

    static List<Box> boxes(Map<String, Object> reel, Map<String, Object> tpl, Map<String, Object> sceneCast, Map<String, Object> images, Map<String, String> pics) {
        List<Box> out = new ArrayList<>();
        if (tpl == null) return out;
        Map<String, Object> slots = Util.map(tpl.get(Keys.SLOTS)), settings = Util.map(tpl.get(Keys.SETTINGS));
        Map<String, Object> cast = sceneCast != null ? sceneCast : Util.map(tpl.get(Keys.CAST)), layers = Util.map(images.get(Keys.LAYERS));
        Map<String, Object> layout = Templates.block(Util.str(slots, Keys.LAYOUT));
        List<Object> chars = Util.list(images.get(Keys.CHARACTERS));
        List<Map<String, Object>> castC = Util.maps(cast.get(Keys.CHARACTERS));
        int n = cast.get(Keys.CHARACTERS) instanceof List ? castC.size() : (int) Util.num(Util.map(layout == null ? null : layout.get(Keys.NEEDS)), Keys.CHARACTERS);
        n = Math.min(n, chars.size());   // only the ones the scene has pictures for
        double size0 = num(settings, layout, "layout", "size", 55) * (n > 3 ? Math.max(0.4, Math.sqrt(3.0 / n)) : 1), gap = num(settings, layout, "layout", "gap", 30);
        boolean oneLeft = layout != null && "one-left".equals(Util.str(layout, Keys.MOTION));
        for (int i = 0; i < n; i++) {
            Map<String, Object> cc = i < castC.size() ? castC.get(i) : Util.obj(), ly = Util.map(layers.get("characters." + i));
            if (Boolean.TRUE.equals(cc.get(Keys.OVERLAP_OK)) || Boolean.TRUE.equals(ly.get(Keys.OVERLAP_OK)) || Boolean.TRUE.equals(ly.get(Keys.HIDE))) continue;
            double x = n == 1 ? (oneLeft ? 28 : 50) : n == 2 ? (i == 0 ? 50 - gap / 2 - 10 : 50 + gap / 2 + 10) : n == 3 ? new double[]{20, 50, 80}[i] : 8 + 84.0 * i / (n - 1);
            if (cc.get(Keys.X) instanceof Number v) x = v.doubleValue();
            if (ly.get(Keys.X) instanceof Number v) x = v.doubleValue();
            double size = ly.get(Keys.SIZE) instanceof Number v ? v.doubleValue() : cc.get(Keys.SIZE) instanceof Number v2 && v2.doubleValue() > 0 ? v2.doubleValue() : size0;
            double lift = ly.get(Keys.Y) instanceof Number v ? v.doubleValue() : Util.num(cc, Keys.LIFT);
            Map<String, Object> morph = Util.map(Util.map(images.get(Keys.MORPHS)).get("characters." + i));
            Map<String, Object> im = picture(reel, String.valueOf(chars.get(i)), pics);
            Map<String, Object> drawnOf = Variants.imageOf(reel, String.valueOf(chars.get(i)));   // (2026-12-03) its faces, as drawn now
            boolean flip = Facing.mirrored(Facing.facesOf(ly, cc), drawnOf == null ? "" : Util.str(drawnOf, Keys.DRAWN_FACING)) != Boolean.TRUE.equals(morph.get(Keys.FLIP));
            double[] fp = footprint(im);   // x, y, w, h in parts of the picture; ar = its width / height
            double bh = size / 100 * H, bw = bh / 2, ar = fp[4] > 0 ? fp[4] : 0.5;
            double dh = ar <= 0.5 ? bh : bw / ar, dw = ar <= 0.5 ? bh * ar : bw;
            double cx = x / 100 * W, bottom = H * (1 - (3 + lift) / 100), left = cx - dw / 2, top = bottom - dh;
            double fx = flip ? 1 - fp[0] - fp[2] : fp[0];
            out.add(new Box("characters." + i, im == null ? "character " + (i + 1) : Util.str(im, Keys.NAME), left + fx * dw, top + fp[1] * dh, left + (fx + fp[2]) * dw, top + (fp[1] + fp[3]) * dh, x, size, false));
        }
        List<Object> things = Util.list(images.get(Keys.THINGS));
        List<Map<String, Object>> items = Util.maps(Util.map(cast.get(Keys.THINGS)).get(Keys.ITEMS));
        for (int i = 0; i < things.size(); i++) {   // only the ones placed by hand (the rest go where their block puts them)
            Map<String, Object> it = i < items.size() ? items.get(i) : Util.obj(), ly = Util.map(layers.get("things." + i));
            if (Boolean.TRUE.equals(it.get(Keys.OVERLAP_OK)) || Boolean.TRUE.equals(ly.get(Keys.OVERLAP_OK)) || Boolean.TRUE.equals(ly.get(Keys.HIDE))) continue;
            Object ox = ly.get(Keys.X) != null ? ly.get(Keys.X) : it.get(Keys.X), oy = ly.get(Keys.Y) != null ? ly.get(Keys.Y) : it.get(Keys.Y);
            if (!(ox instanceof Number xn) || !(oy instanceof Number yn)) continue;
            double size = ly.get(Keys.SIZE) instanceof Number v ? v.doubleValue() : it.get(Keys.SIZE) instanceof Number v2 ? v2.doubleValue() : 18;
            Map<String, Object> im = picture(reel, String.valueOf(things.get(i)), pics);
            double[] fp = footprint(im);
            double far = fp[4] > 0 ? fp[4] * fp[2] / Math.max(0.01, fp[3]) : 1;   // the drawing's own shape (a thing is drawn by its drawing)
            double dw = size / 100 * W, dh = dw / far, cx = xn.doubleValue() / 100 * W, cy = yn.doubleValue() / 100 * H;
            out.add(new Box("things." + i, im == null ? "thing " + (i + 1) : Util.str(im, Keys.NAME), cx - dw / 2, cy - dh / 2, cx + dw / 2, cy + dh / 2, xn.doubleValue(), size, true));
        }
        return out;
    }

    /** A scene's picture: a card's library picture (or one of your images by id); null when unknown. */
    static Map<String, Object> picture(Map<String, Object> reel, String ref, Map<String, String> pics) {
        if (pics.get(ref) != null) return Store.IMAGES.get(pics.get(ref));   // what an import being checked gives it
        Map<String, Object> card = Story.item(reel, ref);
        String lib = card != null ? Util.str(card, Keys.LIBRARY) : ref;
        return Store.IMAGES.get(lib);
    }

    /** [x, y, w, h, ar] of what a picture covers: its measured drawing as it stands, else all of it. */
    static double[] footprint(Map<String, Object> im) {
        Map<String, Object> fit = Util.map(im == null ? null : im.get(Keys.FIT));
        double ar = Util.num(fit, Keys.AR);
        if (!fit.isEmpty() && Util.num(fit, Keys.W) > 0) return new double[]{Util.num(fit, Keys.X), Util.num(fit, Keys.Y), Util.num(fit, Keys.W), Util.num(fit, Keys.H), ar};
        return new double[]{0, 0, 1, 1, ar};
    }

    private static double num(Map<String, Object> settings, Map<String, Object> block, String slot, String key, double d) {
        Object v = Util.map(settings.get(slot)).get(key);
        if (v instanceof Number n) return n.doubleValue();
        if (block != null) for (Map<String, Object> s : Util.maps(block.get(Keys.SETTINGS))) if (Util.str(s, Keys.KEY).equals(key) && s.get(Keys.DEFAULT) instanceof Number n) return n.doubleValue();
        return d;
    }
    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
    private static double round(double v) { return Math.round(v * 10) / 10.0; }
}
