package pixelstudios.addons.drawingdesk.service;

import pixelstudios.addons.drawingdesk.api.DrawingDeskKeys;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.web.RequestExecutor;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Putting ready-made shapes together into a character or a scene. */
final class ReadymadeCompose {
    private ReadymadeCompose() {}

    static final List<String> CHAR_ORDER = List.of("hair-back", "leg-l", "leg-r", "body", "arm-l", "held-l", "arm-r", "held", "head", "face", "eyes", "mouth-closed", "mouth-open");
    static final List<String> SCENE_ORDER = List.of("sky", "far", "middle", "ground", "front");
    static final List<String> OBJECT_ORDER = List.of("back", "main", "details", "front");
    static Response compose(Map<String, Object> b, PackLibrary library) throws IOException {
        String kind = Util.str(b, Keys.KIND).isBlank() ? "character" : Util.str(b, Keys.KIND);
        if (!List.of("character", "scene", "object").contains(kind)) return Response.err(400, "kind is character, scene or object.");
        Map<String, Object> all = library.read();
        String uid = "d" + Long.toHexString(System.nanoTime() & 0xffffffL);
        Map<String, StringBuilder> by = new java.util.LinkedHashMap<>();
        List<String> order = new ArrayList<>(kind.equals("character") ? CHAR_ORDER : kind.equals("scene") ? SCENE_ORDER : OBJECT_ORDER);
        List<Object> missing = new ArrayList<>();
        String skin = Util.str(b, DrawingDeskKeys.SKIN).strip();
        if (!skin.isEmpty() && !ShapeColors.isColour(skin)) return Response.err(400, "Nothing saved: skin is one colour like #a1b2c3.");
        int n = 0;
        for (Map<String, Object> pc : Util.maps(b.get(Keys.PIECES))) {
            Map<String, Object> sh = PackLibrary.find(all, Util.str(pc, DrawingDeskKeys.PACK), Util.str(pc, Keys.CATEGORY), Util.str(pc, Keys.SHAPE));
            if (sh == null) { missing.add(Util.str(pc, DrawingDeskKeys.PACK) + " → " + Util.str(pc, Keys.CATEGORY) + " → " + Util.str(pc, Keys.SHAPE) + " (" + library.elsewhere(List.of(Util.str(pc, Keys.SHAPE))).strip() + PackLibrary.choices(all, Util.str(pc, DrawingDeskKeys.PACK), Util.str(pc, Keys.CATEGORY)) + ")"); continue; }
            String svg = Util.str(sh, Keys.SVG).replace("{ID}", uid + "-" + (n++));
            Map<String, Object> colors = ShapeColors.read(pc.get(DrawingDeskKeys.COLORS));
            if (colors == null) return Response.err(400, "Nothing saved: “" + Util.str(sh, Keys.NAME) + "”: " + ShapeColors.SAY);
            svg = ShapeColors.recolour(ShapeColors.skin(svg, skin), colors);
            // (found testing: a model moved the diya out of the hand onto the chest) a character's pieces are drawn in place on
            // the rig, so they aren't moved; places and things can be
            Map<String, Object> mv = kind.equals("character") ? Map.of() : Util.map(pc.get(Keys.MOVE));
            String tr = mv.isEmpty() ? "" : "translate(" + Util.num(mv, Keys.X) + " " + Util.num(mv, Keys.Y) + ") scale(" + (Util.num(mv, Keys.SCALE) > 0 ? Util.num(mv, Keys.SCALE) : 1) + ")";
            List<String[]> ls = SvgLayers.layersOf(svg);
            if (ls.isEmpty()) { missing.add(Util.str(sh, Keys.NAME) + " (no layers in it)"); continue; }
            for (String[] l : ls) {
                String layer = l[0].isEmpty() ? (kind.equals("character") ? "body" : order.get(Math.min(2, order.size() - 1))) : l[0];
                if (!order.contains(layer)) order.add(kind.equals("character") ? order.indexOf("mouth-open") + 1 : order.size(), layer);
                String part = tr.isEmpty() ? l[1] : "<g transform=\"" + tr + "\">" + l[1] + "</g>";
                // (found trying it: a bun given before the face went behind it) a face is the bottom of its layer
                if (Util.str(sh, Keys.CATEGORY).toLowerCase().startsWith("faces")) by.computeIfAbsent(layer, k -> new StringBuilder()).insert(0, part);
                else by.computeIfAbsent(layer, k -> new StringBuilder()).append(part);
            }
        }
        if (by.isEmpty()) return Response.err(400, "No pieces could be used" + (missing.isEmpty() ? "" : ": " + missing) + ".");
        // (found testing) a piece with a wrong name isn't saved quietly without it
        if (!missing.isEmpty() && !Util.truthy(b, DrawingDeskKeys.SKIP_MISSING)) return Response.err(400, "Nothing saved: these pieces aren't there: " + missing + ". Fix their names (or send skip_missing: true).");
        String name = Util.str(b, Keys.NAME).isBlank() ? "Drawing" : Util.cut(Util.str(b, Keys.NAME), 80);
        int w = kind.equals("character") ? 200 : kind.equals("scene") ? 540 : 200, h = kind.equals("character") ? 400 : kind.equals("scene") ? 960 : 200;
        StringBuilder out = new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + w + " " + h + "\" width=\"" + w + "\" height=\"" + h + "\"><title>" + name.replaceAll("[<>&\"]", "") + "</title>");
        if (!kind.equals("character")) {
            for (String k : order) if (by.containsKey(k)) out.append("<g data-desk-layer=\"").append(k).append("\">").append(by.get(k)).append("</g>");
        } else out.append(CharacterRig.character(by, order, Util.truthy(b, DrawingDeskKeys.JOINTED), uid));
        out.append("</svg>");
        String svg = out.toString();
        if (b.containsKey(Keys.SAVE) && !Util.truthy(b, Keys.SAVE)) return Response.ok(Util.obj(Keys.SVG, svg, Keys.MISSING, missing));
        List<Object> tags = new ArrayList<>(Util.list(b.get(Keys.TAGS)));
        String first = kind.equals("character") ? "character" : kind.equals("scene") ? "place" : "thing";
        if (!tags.contains(first)) tags.add(0, first);
        String redo = Util.str(b, Keys.IMAGE_ID);   // (2026-12-09) put together again over a drawing of the Catalog (its id stays)
        if (!redo.isBlank() && !redo.matches("[A-Za-z0-9_.:-]{1,100}")) return Response.err(400, "image_id must be an id.");
        Response r = redo.isBlank() ? RequestExecutor.call(new Request("POST", List.of("images", "code"), Util.obj(Keys.NAME, name, Keys.SVG, svg, Keys.TAGS, tags), new byte[0], null, "", Map.of(), false))
                : RequestExecutor.call(new Request("POST", List.of("images", redo, "svg"), Util.obj(Keys.SVG, svg), new byte[0], null, "", Map.of(), false));
        if (r.status() == 200 && !missing.isEmpty() && r.body() instanceof Map<?, ?> m) { Map<String, Object> o = new java.util.LinkedHashMap<>(Util.map(m)); o.put(Keys.MISSING, missing); return Response.ok(o); }
        return r;
    }
}
