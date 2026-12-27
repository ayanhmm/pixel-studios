package pixelstudios.templates;

import pixelstudios.templates.api.TemplateKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Ranges;
import pixelstudios.store.Records;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.CardNames;
import pixelstudios.catalog.Variants;
import pixelstudios.templates.Facing;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Checks of a template's pictures and layers. */
public final class TemplateLayerChecks {
    /** Why a scene's own pictures can't be used, or null: {place?: image id, characters?: [ids] (at most MAX_CHARS), things?: [ids] (at most MAX_THINGS; more than a Things block shows are spread out),
     *  thing_sizes?: [% for each thing, 50 to 200; 100 = as the template says], morphs?, layers?}. */
    static String picturesError(Object v) { return picturesError(v, null); }

    /** As above; with a video, a picture may also be one of its (or its project's) cards: character, place or thing. */
    public static String picturesError(Object v, Map<String, Object> reel) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "images must be {place, characters, things}";
        Map<String, Object> m = Util.map(v);
        for (String k : m.keySet()) if (!List.of("place", "characters", "things", "thing_sizes", "morphs", "layers", "variants").contains(k)) return "unknown part '" + k + "' (place, characters, things, thing_sizes, morphs, layers or variants)";
        String badMorph = morphsError(m.get(Keys.MORPHS));
        if (badMorph != null) return badMorph;
        String badLayers = layersError(m.get(Keys.LAYERS));
        if (badLayers != null) return badLayers;
        if (m.get(Keys.THING_SIZES) != null) {
            if (!(m.get(Keys.THING_SIZES) instanceof List<?> sz) || sz.size() > Cards.MAX_THINGS) return "thing_sizes must be a list of at most " + Cards.MAX_THINGS + " sizes";
            for (Object o : sz) if (!(o instanceof Number n) || n.doubleValue() < 50 || n.doubleValue() > 200) return "each thing size is 50 to 200 (%)";
        }
        if (reel != null) {   // (2026-12-01) only the video's or its project's own pictures
            List<String> all = new ArrayList<>();
            if (Util.truthy(m, Keys.PLACE)) all.add(Util.str(m, Keys.PLACE));
            for (String k : List.of("characters", "things")) if (m.get(k) instanceof List) for (Object o : Util.list(m.get(k))) all.add(String.valueOf(o));
            for (String id : all) if (!Cards.ownPicture(reel, id)) return "'" + id + "' isn't one of this video's or its project's images." + CardNames.useHint(reel, id) + " (To add it: add it to the video's Images first: POST /api/reels/<id>/images {kind, name}, then POST /api/reels/<id>/images/<card id>/image?from_image=<image id>)";
        }
        if (Util.truthy(m, Keys.PLACE) && Cards.picture(reel, Util.str(m, Keys.PLACE)) == null) return "no image or card '" + Util.str(m, Keys.PLACE) + "'";
        String badVar = Variants.sceneError(m, reel);   // (2026-12-03) the variant each picture shows, and when it changes
        if (badVar != null) return badVar;
        for (String k : List.of("characters", "things")) {
            if (m.get(k) != null && !(m.get(k) instanceof List)) return k + " must be a list of image ids";
            List<Object> ids = Util.list(m.get(k));
            int most = k.equals("characters") ? Cards.MAX_CHARS : Cards.MAX_THINGS;   // more than the template shows are spread out as best fits
            if (ids.size() > most) return "at most " + most + " " + k;
            for (Object id : ids) if (Cards.picture(reel, String.valueOf(id)) == null) return "no image or card '" + id + "'";
        }
        return null;
    }

    /** A morph's settings: [min, max] for each number; tint is a colour, flip true or false, preset a name. */
    static final Map<String, double[]> MORPH = Map.of("brightness", new double[]{-80, 80}, "blur", new double[]{0, 20}, "saturation", new double[]{-100, 100},
            "contrast", new double[]{-60, 60}, "grayscale", new double[]{0, 100}, "tint_amount", new double[]{0, 100}, "vignette", new double[]{0, 100},
            "focus_x", new double[]{0, 100}, "focus_y", new double[]{0, 100});

    /** Why a scene's pictures' morphs can't be used, or null: {"place" | "characters.<0-2>" | "things.<0-9>": {brightness,
     *  blur, saturation, contrast, grayscale, tint: "#rrggbb", tint_amount, vignette, focus_x, focus_y, flip, preset}}. */
    public static String morphsError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "morphs must be {place | characters.<n> | things.<n>: {brightness, blur, …}}";
        for (var e : Util.map(v).entrySet()) {
            if (!e.getKey().matches("place|characters\\.\\d{1,2}|things\\.\\d{1,2}")) return "morphs: no picture '" + e.getKey() + "' (place, characters.<n>, things.<n>)";
            if (e.getValue() == null) continue;
            if (!(e.getValue() instanceof Map)) return "morphs → " + e.getKey() + " must be an object";
            for (var f : Util.map(e.getValue()).entrySet()) {
                String k = f.getKey();
                Object x = f.getValue();
                if (MORPH.containsKey(k)) {
                    double[] r = MORPH.get(k);
                    if (!(x instanceof Number n) || n.doubleValue() < r[0] || n.doubleValue() > r[1]) return "morphs → " + e.getKey() + " → " + k + " must be " + (long) r[0] + " to " + (long) r[1];
                } else if (k.equals("tint")) { if (!(x instanceof String s) || !s.matches("#[0-9a-fA-F]{6}")) return "morphs → tint must be a colour like #4a6cf7"; }
                else if (k.equals("flip")) { if (!(x instanceof Boolean)) return "morphs → flip must be true or false"; }
                else if (k.equals("preset")) { if (!(x instanceof String s) || s.length() > 20) return "morphs → preset must be a short name"; }
                else return "morphs: unknown setting '" + k + "' (brightness, blur, saturation, contrast, grayscale, tint, tint_amount, vignette, focus_x, focus_y, flip, preset)";
            }
        }
        return null;
    }

    /* A scene's layers (its Layers tab): {"characters.<n>" | "things.<n>": {x?: -150–250 %, y?: % (a character's is how far
     *  it's raised, -30–60; a thing's how far down, -150–250), size?: % (a character's height 5–150, a thing's width 2–150),
     *  rotate?: -180–180°, opacity?: 5–100 %, z?: 0–99 (higher is in front), hide?, overlap_ok?, carry? (characters)}};
     *  null when fine. static/video-format.json says the same (a test compares them). */
    /** (2026-12-02) The big text and the captions also have a place in the Layers: {x?, y?: their centre, 0–100 %; z?: 0–99; hide?}. */
    static final List<String> TEXT_LAYERS = List.of("text", "captions");
    static String textLayerError(String k, Object v) {
        if (!(v instanceof Map)) return "layers → " + k + " must be an object";
        Map<String, Object> x = Util.map(v);
        for (String f : x.keySet()) if (!List.of("x", "y", "z", "hide").contains(f)) return "layers → " + k + ": only x, y (its centre, 0–100 % across and down), z (0–99, higher is in front) and hide";
        if (x.get(TemplateKeys.Z) != null && (!(x.get(TemplateKeys.Z) instanceof Number) || !Ranges.inRange(x.get(TemplateKeys.Z), 0, 99))) return "layers → " + k + " → z is 0–99";
        for (String f : List.of("x", "y")) if (x.get(f) != null && (!(x.get(f) instanceof Number) || !Ranges.inRange(x.get(f), 0, 100))) return "layers → " + k + " → " + f + " is 0–100 (%)";   // (2026-12-02) moved on the screen
        if (x.get(Keys.HIDE) != null && !(x.get(Keys.HIDE) instanceof Boolean)) return "layers → " + k + " → hide is true or false";
        return null;
    }
    /** (2026-12-04) A template's watermark layer: {x?, y?: centre, 0–100 %; size?: 1–100 %; opacity?: 0–100; z?: 0–99; hide?}. */
    static String watermarkLayerError(Object v) {
        if (!(v instanceof Map)) return "layers → watermark must be an object";
        Map<String, Object> x = Util.map(v);
        for (String f : x.keySet()) if (!List.of("x", "y", "size", "opacity", "z", "hide").contains(f)) return "layers → watermark: only x, y, size, opacity, z and hide";
        for (String[] r : new String[][]{{"x", "0", "100"}, {"y", "0", "100"}, {"size", "1", "100"}, {"opacity", "0", "100"}, {"z", "0", "99"}})
            if (x.get(r[0]) != null && (!(x.get(r[0]) instanceof Number) || !Ranges.inRange(x.get(r[0]), Double.parseDouble(r[1]), Double.parseDouble(r[2])))) return "layers → watermark → " + r[0] + " is " + r[1] + " to " + r[2];
        if (x.get(Keys.HIDE) != null && !(x.get(Keys.HIDE) instanceof Boolean)) return "layers → watermark → hide is true or false";
        return null;
    }
    public static String layersError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "layers must be {characters.<n> | things.<n>: {x, y, size, turn, tilt, rotate, opacity, z, hide}}";
        for (var e : Util.map(v).entrySet()) {
            String k = e.getKey();
            boolean ch = k.startsWith("characters.");
            if (TEXT_LAYERS.contains(k)) { String bad = textLayerError(k, e.getValue()); if (bad != null) return bad; continue; }
            if (!k.matches("(characters|things)\\.\\d{1,2}")) return "layers: no picture '" + k + "' (characters.<n>, things.<n>, text or captions)";
            if (!(e.getValue() instanceof Map)) return "layers → " + k + " must be an object";
            Map<String, Object> x = Util.map(e.getValue());
            for (String f : x.keySet()) if (!List.of("x", "y", "size", "turn", "tilt", "rotate", "opacity", "z", "hide", "overlap_ok", "carry", "faces", "talks", "lipsync").contains(f)) return "layers → " + k + ": unknown setting '" + f + "' (x, y, size, turn, tilt, rotate, opacity, z, hide, overlap_ok, carry, faces, talks, lipsync)";
            String badFaces = Facing.error(x.get(TemplateKeys.FACES));   // (2026-12-03) which way it looks in this scene
            if (badFaces != null) return "layers → " + k + ": " + badFaces;
            if (x.get(Keys.TALKS) != null && (!ch || !(x.get(Keys.TALKS) instanceof Boolean))) return "layers → " + k + ": talks is true or false, for a character";
            if (x.get(Keys.LIPSYNC) != null && (!ch || !(x.get(Keys.LIPSYNC) instanceof Boolean))) return "layers → " + k + ": lipsync is true or false, for a character";
            // a character's loops across a cut (2026-12-01): go on from the scene before when the place does (place,
            // the default), at any cut (any), or start fresh (never)
            if (x.get(Keys.CARRY) != null && (!k.startsWith("characters.") || !List.of("place", "any", "never").contains(Util.str(x, Keys.CARRY)))) return "layers → " + k + ": carry is place, any or never (a character's loops going on from the scene before)";
            if (x.get(Keys.OVERLAP_OK) != null && !(x.get(Keys.OVERLAP_OK) instanceof Boolean)) return "layers → " + k + ": overlap_ok is true or false (it may overlap others: meant)";
            String bad = TemplateNeeds.placeError(x, ch, "y");
            if (bad != null) return "layers → " + k + ": " + bad;
            if (x.get(Keys.HIDE) != null && !(x.get(Keys.HIDE) instanceof Boolean)) return "layers → " + k + " → hide is true or false";
        }
        return null;
    }

    /** The pictures as kept: empty parts left out. */
    public static Map<String, Object> cleanPictures(Object v) {
        Map<String, Object> m = Util.map(v), out = new LinkedHashMap<>();
        if (Util.truthy(m, Keys.PLACE)) out.put(Keys.PLACE, Util.str(m, Keys.PLACE));
        for (String k : List.of("characters", "things")) if (!Util.list(m.get(k)).isEmpty()) out.put(k, new ArrayList<>(Util.list(m.get(k))));
        List<Object> sz = new ArrayList<>();
        for (Object o : Util.list(m.get(Keys.THING_SIZES))) sz.add(Math.round(((Number) o).doubleValue()));
        if (sz.stream().anyMatch(x -> ((Number) x).longValue() != 100)) out.put(Keys.THING_SIZES, sz);   // all 100 = as the template says
        Map<String, Object> mo = new LinkedHashMap<>();   // each picture's morph (empty ones left out)
        for (var e : Util.map(m.get(Keys.MORPHS)).entrySet()) if (e.getValue() instanceof Map<?, ?> x && !x.isEmpty()) mo.put(e.getKey(), e.getValue());
        if (!mo.isEmpty()) out.put(Keys.MORPHS, mo);
        Map<String, Object> ly = new LinkedHashMap<>();   // each picture's layer (empty ones left out)
        for (var e : Util.map(m.get(Keys.LAYERS)).entrySet()) if (e.getValue() instanceof Map<?, ?> x && !x.isEmpty()) ly.put(e.getKey(), e.getValue());
        if (!ly.isEmpty()) out.put(Keys.LAYERS, ly);
        Map<String, Object> va = new LinkedHashMap<>();   // (2026-12-03) each picture's variant and its changes (empty ones left out)
        for (var e : Util.map(m.get(Keys.VARIANTS)).entrySet()) if (e.getValue() instanceof Map<?, ?> x && !x.isEmpty()) va.put(e.getKey(), e.getValue());
        if (!va.isEmpty()) out.put(Keys.VARIANTS, va);
        return out;
    }

    /** A scene's own settings for its template's parts ({slot: {key: value}}), checked against the blocks it will use. */
    public static String tweaksError(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> body) {
        if (!body.containsKey(Keys.TEMPLATE_SETTINGS) || body.get(Keys.TEMPLATE_SETTINGS) == null) return null;
        if (!(body.get(Keys.TEMPLATE_SETTINGS) instanceof Map)) return "template_settings must be {slot: {setting: value}}";
        Map<String, Object> video = Records.effective(Records.project(reel), reel);
        String tid = body.containsKey(Keys.TEMPLATE) ? String.valueOf(TemplateNeeds.resolve(body.get(Keys.TEMPLATE))) : Util.truthy(clip, Keys.TEMPLATE) ? Util.str(clip, Keys.TEMPLATE) : Util.str(video, Keys.TEMPLATE);
        Map<String, Object> t = Templates.rawTemplate(tid);
        if (t == null) return "Pick a template for this scene (or its video) before changing its settings.";
        Map<String, Object> ov = new LinkedHashMap<>(Util.map(clip.get(Keys.OVERRIDES)));
        if (body.containsKey(Keys.OVERRIDES)) { ov.clear(); for (Map.Entry<String, Object> e : Util.map(body.get(Keys.OVERRIDES)).entrySet()) { String b = TemplateNeeds.resolveBlock(e.getKey(), e.getValue()); if (b != null) ov.put(e.getKey(), b); } }
        Map<String, Object> slots = Util.map(TemplateNeeds.withOverrides(t, ov).get(Keys.SLOTS));
        for (Map.Entry<String, Object> e : Util.map(body.get(Keys.TEMPLATE_SETTINGS)).entrySet()) {
            if (!Templates.SLOTS.contains(e.getKey())) return "template_settings: no slot " + e.getKey();
            String bad = TemplateSettingsChecks.valuesError(Templates.block(Util.str(slots, e.getKey())), Util.map(e.getValue()));
            if (bad == null) bad = ownImagesError(reel, Templates.block(Util.str(slots, e.getKey())), Util.map(e.getValue()));
            if (bad != null) return bad;
        }
        return null;
    }

    /** A scene's picture settings (a background block's picture…) only name the video's or its project's own pictures, as
     *  its Images do (code review 2026-12-02 #21: this was a way round that rule). Templates themselves aren't held to it. */
    static String ownImagesError(Map<String, Object> reel, Map<String, Object> blk, Map<String, Object> values) {
        for (Map<String, Object> st : Util.maps(blk.get(Keys.SETTINGS))) {
            if (!"image".equals(Util.str(st, Keys.TYPE))) continue;
            String v = Util.str(values, Util.str(st, Keys.KEY));
            if (!v.isEmpty() && !Cards.ownPicture(reel, v))
                return Util.str(blk, Keys.NAME) + " → " + Util.str(st, Keys.KEY) + ": “" + Util.str(Store.IMAGES.get(v), Keys.NAME) + "” isn't one of this video's or its project's images (add it to the video's images first)";
        }
        return null;
    }

    /** A cast member's own settings (code review 2026-12-02 #2): each value checked against the first block of that
     *  kind that has the setting (Characters blocks for a character, Things blocks for a thing), so a colour is #rrggbb
     *  and numbers stay in range, as on the template itself. */
    static String kindValuesError(String kind, Map<String, Object> values) {
        for (Map.Entry<String, Object> e : values.entrySet()) {
            Map<String, Object> found = null;
            for (Object o : Templates.allBlocks()) {
                Map<String, Object> b = Util.map(o);
                if (!Util.str(b, Keys.KIND).equals(kind)) continue;
                for (Map<String, Object> st : Util.maps(b.get(Keys.SETTINGS))) if (Util.str(st, Keys.KEY).equals(e.getKey())) { found = b; break; }
                if (found != null) break;
            }
            if (found == null) return "setting '" + e.getKey() + "' isn't one of its block's";
            String bad = TemplateSettingsChecks.valuesError(found, Map.of(e.getKey(), e.getValue() == null ? "" : e.getValue()));
            if (bad != null) return bad;
        }
        return null;
    }
}
