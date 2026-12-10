package pixelstudios.addons.drawingdesk;

import pixelstudios.util.Keys;
import pixelstudios.util.U;
import pixelstudios.http.Resp;
import pixelstudios.http.Req;
import pixelstudios.web.RequestExecutor;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import java.io.IOException;

/** Putting ready-made shapes together into a character or a scene. */
public final class ReadymadeCompose {
    private ReadymadeCompose() {}

    static final List<String> CHAR_ORDER = List.of("hair-back", "leg-l", "leg-r", "body", "arm-l", "held-l", "arm-r", "held", "head", "face", "eyes", "mouth-closed", "mouth-open");
    static final List<String> SCENE_ORDER = List.of("sky", "far", "middle", "ground", "front");
    static final List<String> OBJECT_ORDER = List.of("back", "main", "details", "front");
    static Resp compose(Map<String, Object> b) throws IOException {
        String kind = U.str(b, Keys.KIND).isBlank() ? "character" : U.str(b, Keys.KIND);
        if (!List.of("character", "scene", "object").contains(kind)) return Resp.err(400, "kind is character, scene or object.");
        Map<String, Object> all = DrawingDeskAddOn.readPacks();
        String uid = "d" + Long.toHexString(System.nanoTime() & 0xffffffL);
        Map<String, StringBuilder> by = new java.util.LinkedHashMap<>();
        List<String> order = new ArrayList<>(kind.equals("character") ? CHAR_ORDER : kind.equals("scene") ? SCENE_ORDER : OBJECT_ORDER);
        List<Object> missing = new ArrayList<>();
        int n = 0;
        for (Map<String, Object> pc : U.maps(b.get(Keys.PIECES))) {
            Map<String, Object> sh = DrawingDeskAddOn.find(all, U.str(pc, DrawingDeskKeys.PACK), U.str(pc, Keys.CATEGORY), U.str(pc, Keys.SHAPE));
            if (sh == null) { missing.add(U.str(pc, DrawingDeskKeys.PACK) + " → " + U.str(pc, Keys.CATEGORY) + " → " + U.str(pc, Keys.SHAPE) + " (" + DrawingDeskAddOn.choices(all, U.str(pc, DrawingDeskKeys.PACK), U.str(pc, Keys.CATEGORY)).strip() + ")"); continue; }
            String svg = U.str(sh, Keys.SVG).replace("{ID}", uid + "-" + (n++));
            for (var e : U.map(pc.get(DrawingDeskKeys.COLORS)).entrySet()) {
                String from = e.getKey(), to = String.valueOf(e.getValue());
                if (!from.matches("#[0-9a-fA-F]{3,6}") || !to.matches("#[0-9a-fA-F]{3,6}")) return Resp.err(400, "colors maps a colour like #a1b2c3 to another.");
                svg = svg.replaceAll("(?i)" + java.util.regex.Pattern.quote(from) + "(?![0-9a-fA-F])", to);
            }
            // (found testing: a model moved the diya out of the hand onto the chest) a character's pieces are drawn in place on
            // the rig, so they aren't moved; places and things can be
            Map<String, Object> mv = kind.equals("character") ? Map.of() : U.map(pc.get(Keys.MOVE));
            String tr = mv.isEmpty() ? "" : "translate(" + U.num(mv, Keys.X) + " " + U.num(mv, Keys.Y) + ") scale(" + (U.num(mv, Keys.SCALE) > 0 ? U.num(mv, Keys.SCALE) : 1) + ")";
            List<String[]> ls = DrawingDeskAddOn.layersOf(svg);
            if (ls.isEmpty()) { missing.add(U.str(sh, Keys.NAME) + " (no layers in it)"); continue; }
            for (String[] l : ls) {
                String layer = l[0].isEmpty() ? (kind.equals("character") ? "body" : order.get(Math.min(2, order.size() - 1))) : l[0];
                if (!order.contains(layer)) order.add(kind.equals("character") ? order.indexOf("mouth-open") + 1 : order.size(), layer);
                String part = tr.isEmpty() ? l[1] : "<g transform=\"" + tr + "\">" + l[1] + "</g>";
                // (found trying it: a bun given before the face went behind it) a face is the bottom of its layer
                if (U.str(sh, Keys.CATEGORY).toLowerCase().startsWith("faces")) by.computeIfAbsent(layer, k -> new StringBuilder()).insert(0, part);
                else by.computeIfAbsent(layer, k -> new StringBuilder()).append(part);
            }
        }
        if (by.isEmpty()) return Resp.err(400, "No pieces could be used" + (missing.isEmpty() ? "" : ": " + missing) + ".");
        // (found testing) a piece with a wrong name isn't saved quietly without it
        if (!missing.isEmpty() && !U.truthy(b, DrawingDeskKeys.SKIP_MISSING)) return Resp.err(400, "Nothing saved: these pieces aren't there: " + missing + ". Fix their names (or send skip_missing: true).");
        String name = U.str(b, Keys.NAME).isBlank() ? "Drawing" : U.cut(U.str(b, Keys.NAME), 80);
        int w = kind.equals("character") ? 200 : kind.equals("scene") ? 540 : 200, h = kind.equals("character") ? 400 : kind.equals("scene") ? 960 : 200;
        StringBuilder out = new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + w + " " + h + "\" width=\"" + w + "\" height=\"" + h + "\"><title>" + name.replaceAll("[<>&\"]", "") + "</title>");
        if (!kind.equals("character")) {
            for (String k : order) if (by.containsKey(k)) out.append("<g data-desk-layer=\"").append(k).append("\">").append(by.get(k)).append("</g>");
        } else out.append(character(by, order, U.truthy(b, DrawingDeskKeys.JOINTED), uid));
        out.append("</svg>");
        String svg = out.toString();
        if (b.containsKey(Keys.SAVE) && !U.truthy(b, Keys.SAVE)) return Resp.ok(U.obj(Keys.SVG, svg, Keys.MISSING, missing));
        List<Object> tags = new ArrayList<>(U.list(b.get(Keys.TAGS)));
        String first = kind.equals("character") ? "character" : kind.equals("scene") ? "place" : "thing";
        if (!tags.contains(first)) tags.add(0, first);
        String redo = U.str(b, Keys.IMAGE_ID);   // (2026-12-09) put together again over a drawing of the Catalog (its id stays)
        if (!redo.isBlank() && !redo.matches("[A-Za-z0-9_.:-]{1,100}")) return Resp.err(400, "image_id must be an id.");
        Resp r = redo.isBlank() ? RequestExecutor.call(new Req("POST", List.of("images", "code"), U.obj(Keys.NAME, name, Keys.SVG, svg, Keys.TAGS, tags), new byte[0], null, "", Map.of(), false))
                : RequestExecutor.call(new Req("POST", List.of("images", redo, "svg"), U.obj(Keys.SVG, svg), new byte[0], null, "", Map.of(), false));
        if (r.status() == 200 && !missing.isEmpty() && r.body() instanceof Map<?, ?> m) { Map<String, Object> o = new java.util.LinkedHashMap<>(U.map(m)); o.put(Keys.MISSING, missing); return Resp.ok(o); }
        return r;
    }
    /** A character on the house rig, as the desk saves one: the layers as movable parts, each turning at its joint. */
    static String character(Map<String, StringBuilder> by, List<String> order, boolean jointed, String uid) {
        java.util.function.Function<String, String> in = k -> by.containsKey(k) ? by.get(k).toString() : "";
        StringBuilder o = new StringBuilder();
        if (jointed) o.append("<defs>")
                .append("<clipPath id=\"").append(uid).append("-up\"><rect x=\"-500\" y=\"-500\" width=\"1200\" height=\"716\"/></clipPath>")   // above y 216
                .append("<clipPath id=\"").append(uid).append("-lo\"><rect x=\"-500\" y=\"205\" width=\"1200\" height=\"1200\"/></clipPath>")   // below y 205
                .append("<clipPath id=\"").append(uid).append("-th\"><rect x=\"-500\" y=\"-500\" width=\"1200\" height=\"822\"/></clipPath>")   // above y 322
                .append("<clipPath id=\"").append(uid).append("-sh\"><rect x=\"-500\" y=\"311\" width=\"1200\" height=\"1200\"/></clipPath>")   // below y 311
                .append("</defs>");
        java.util.Set<String> head = new java.util.LinkedHashSet<>();
        for (String k : order) if (!List.of("hair-back", "leg-l", "leg-r", "body", "arm-l", "held-l", "arm-r", "held", "head").contains(k)) head.add(k);
        for (String k : order) {
            if (!by.containsKey(k) && !k.equals("head")) continue;
            switch (k) {
                case "hair-back", "body" -> o.append("<g>").append(in.apply(k)).append("</g>");
                case "leg-l", "leg-r" -> {
                    String x = k.endsWith("l") ? "89" : "111";
                    if (!jointed) o.append("<g id=\"ps-").append(k).append("\" data-pivot=\"").append(x).append(" 252\">").append(in.apply(k)).append("</g>");
                    else o.append("<g id=\"ps-").append(k).append("\" data-pivot=\"").append(x).append(" 252\"><g clip-path=\"url(#").append(uid).append("-th)\">").append(in.apply(k)).append("</g>")
                          .append("<g id=\"ps-shin-").append(k.substring(4)).append("\" data-pivot=\"").append(x).append(" 316\"><g clip-path=\"url(#").append(uid).append("-sh)\">").append(in.apply(k)).append("</g></g></g>");
                }
                case "arm-l", "arm-r" -> {
                    String side = k.substring(4), x = side.equals("l") ? "54.5" : "145.5", held = side.equals("l") ? "held-l" : "held";
                    String heldG = by.containsKey(held) ? "<g id=\"ps-" + held + "\" data-pivot=\"" + x + " 256\">" + in.apply(held) + "</g>" : "";
                    if (!jointed) o.append("<g id=\"ps-").append(k).append("\" data-pivot=\"").append(x).append(" 162\">").append(in.apply(k)).append(heldG).append("</g>");
                    else o.append("<g id=\"ps-").append(k).append("\" data-pivot=\"").append(x).append(" 162\"><g clip-path=\"url(#").append(uid).append("-up)\">").append(in.apply(k)).append("</g>")
                          .append("<g id=\"ps-forearm-").append(side).append("\" data-pivot=\"").append(x).append(" 210\"><g clip-path=\"url(#").append(uid).append("-lo)\">").append(in.apply(k)).append("</g>").append(heldG).append("</g></g>");
                }
                case "held", "held-l" -> { if (!by.containsKey(k.equals("held") ? "arm-r" : "arm-l")) o.append("<g id=\"ps-").append(k).append("\" data-pivot=\"").append(k.equals("held") ? "145.5" : "54.5").append(" 256\">").append(in.apply(k)).append("</g>"); }
                case "head" -> {
                    o.append("<g id=\"ps-head\" data-pivot=\"100 146\">").append(in.apply("head"));
                    java.util.Set<String> seenAspect = new java.util.HashSet<>();
                    for (String f : head) {
                        if (!by.containsKey(f)) continue;
                        if (f.equals("face")) { o.append("<g>").append(in.apply(f)).append("</g>"); continue; }
                        String aspect = f.contains("-") && !f.startsWith("mouth-") ? f.substring(0, f.lastIndexOf('-')) : f;
                        boolean hidden = f.equals("mouth-open") || (!f.equals(aspect) && !seenAspect.add(aspect));
                        String pv = f.startsWith("mouth") ? "100 120" : f.startsWith("eye") ? "100 95" : "100 80";
                        o.append("<g id=\"ps-").append(f).append("\" data-pivot=\"").append(pv).append("\"").append(hidden ? " style=\"opacity:0\"" : "").append(">").append(in.apply(f)).append("</g>");
                    }
                    o.append("</g>");
                }
                default -> { /* face layers are drawn inside the head */ }
            }
        }
        return o.toString();
    }
}
