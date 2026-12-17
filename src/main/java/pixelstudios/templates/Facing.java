package pixelstudios.templates;

import pixelstudios.util.Log;
import pixelstudios.templates.api.TemplateKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.TemplateData;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreSaves;
import pixelstudios.templates.Templates;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which way a picture faces in a scene (2026-12-03, owner, through the script session: "no hidden automatic flips, turns
 * or placements"). Before, the studio mirrored the second character of every scene by itself (unless the layout was
 * Custom) and a cast member's {@code flip} meant "the other way". Now nothing is turned by its place in the cast:
 *
 * <ul>
 *   <li>A cast member (template or scene; characters and things) and a scene's layer ({@code images.layers
 *       ["characters.<n>" | "things.<n>"]}) take {@code faces}: {@code "left"}, {@code "right"} or {@code "as drawn"}
 *       (the default). The scene's layer wins over the cast.</li>
 *   <li>A Catalog picture says which way it's drawn: {@code drawn_facing} {@code "left"} or {@code "right"} (left out:
 *       right). Facing left mirrors a picture drawn facing right, and the other way round.</li>
 *   <li>A morph's {@code flip} still mirrors on top of that (it's the scene's own "mirror it").</li>
 *   <li>Who talks: a character's {@code talks} (true or false, cast or layer). When no character in the scene says,
 *       the first one talks (when its Characters block lets it: talk, wave, walk in), as before.</li>
 * </ul>
 * {@link #convert()} writes out, once, the facing every saved cast and scene showed before, so no video turns.
 */
public final class Facing {
    private Facing() {}

    static final List<String> FACES = List.of("left", "right", "as drawn");

    /** Why a faces value can't be used, or null. */
    public static String error(Object v) {
        return v == null || FACES.contains(String.valueOf(v)) ? null : "faces is left, right or as drawn (which way it looks on screen, whatever its place in the cast)";
    }

    /** Mirrored on screen: faces left of a picture drawn facing right (or the other way round). */
    public static boolean mirrored(String faces, String drawn) {
        boolean drawnLeft = "left".equals(drawn);
        return "left".equals(faces) ? !drawnLeft : "right".equals(faces) && drawnLeft;
    }

    /** The faces in force: the scene's layer, else the cast member's. */
    public static String facesOf(Map<String, Object> layer, Map<String, Object> member) {
        if (layer != null && layer.get(TemplateKeys.FACES) != null) return Util.str(layer, TemplateKeys.FACES);
        return member == null ? "" : Util.str(member, TemplateKeys.FACES);
    }

    // ------------------------------------------------------------ the one-time conversion

    private static Path marker() { return Config.ud().resolve("work").resolve("migrations").resolve("faces-2026-12-03.done"); }

    /** Whether a template's layout arranges the cast itself (Custom: it never turned the second one). */
    static boolean custom(Map<String, Object> tpl, Map<String, Object> clip) {
        String lay = clip != null && Util.truthy(Util.map(clip.get(Keys.OVERRIDES)), Keys.LAYOUT) ? Util.str(Util.map(clip.get(Keys.OVERRIDES)), Keys.LAYOUT) : Util.str(Util.map(tpl == null ? null : tpl.get(Keys.SLOTS)), Keys.LAYOUT);
        Map<String, Object> b = Templates.block(lay);
        return b != null && "custom".equals(Util.str(b, Keys.MOTION));
    }

    /** A cast's flips made faces, as the old rule showed them (custom: the layout never turned the second one).
     *  True when it changed. */
    static boolean castFaces(Map<String, Object> cast, boolean custom) {
        boolean changed = false;
        List<Map<String, Object>> cs = Util.maps(cast.get(Keys.CHARACTERS));
        for (int i = 0; i < cs.size(); i++) {
            Map<String, Object> x = cs.get(i);
            boolean flip = Boolean.TRUE.equals(x.remove(Keys.FLIP));
            if (flip) changed = true;
            if (x.containsKey(TemplateKeys.FACES)) continue;
            boolean was = (i == 1 && !custom) != flip;   // mirrored before
            if (was) { x.put(TemplateKeys.FACES, "left"); changed = true; }
        }
        for (Map<String, Object> it : Util.maps(Util.map(cast.get(Keys.THINGS)).get(Keys.ITEMS))) if (it.remove(Keys.FLIP) != null) changed = true;   // (a thing's flip did nothing)
        return changed;
    }

    /** Once, at start: every saved template's and scene's cast, and each scene whose second character was turned by
     *  the old rule without a cast entry, written out so it shows as before. Under the lock. */
    public static void convert() {
        if (Files.exists(marker())) return;
        int templates = 0, scenes = 0;
        for (Map<String, Object> t : new ArrayList<>(TemplateData.MY_TEMPLATES.values())) {
            Map<String, Object> cast = Util.map(t.get(Keys.CAST));
            if (!cast.isEmpty() && castFaces(cast, custom(t, null))) { StoreFiles.writeJson(Templates.templatePath(Util.str(t, Keys.ID)), t); templates++; }
        }
        for (Map<String, Object> reel : new ArrayList<>(Store.REELS.values())) {
            Map<String, Object> video = Records.effective(Records.project(reel), reel);
            for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) {
                String tid = Util.truthy(c, Keys.TEMPLATE) ? Util.str(c, Keys.TEMPLATE) : Util.str(video, Keys.TEMPLATE);
                Map<String, Object> t = Templates.rawTemplate(tid);
                boolean customHere = custom(t, c), changed = false;
                Map<String, Object> own = Util.map(c.get(Keys.CAST));
                if (!own.isEmpty() && castFaces(own, customHere)) changed = true;
                Map<String, Object> cast = !own.isEmpty() ? own : Util.map(t == null ? null : t.get(Keys.CAST));
                Map<String, Object> images = Util.map(c.get(Keys.IMAGES));
                int n = Util.list(images.get(Keys.CHARACTERS)).size();
                if (n >= 2) {   // its second character: the old rule turned it (unless the layout was Custom)
                    List<Map<String, Object>> cs = Util.maps(cast.get(Keys.CHARACTERS));
                    Map<String, Object> layers = new LinkedHashMap<>(Util.map(images.get(Keys.LAYERS))), ly = new LinkedHashMap<>(Util.map(layers.get("characters.1")));
                    if (!ly.containsKey(TemplateKeys.FACES)) {
                        boolean customCast = own.isEmpty() ? custom(t, null) : customHere;   // the rule its cast was converted by
                        boolean left = cs.size() > 1 && "left".equals(Util.str(cs.get(1), TemplateKeys.FACES));
                        boolean oldFlip = cs.size() > 1 && (left != !customCast);   // its flip before
                        boolean was = !customHere != oldFlip, now = left;   // mirrored before, and as its cast says now
                        if (was != now) {
                            ly.put(TemplateKeys.FACES, was ? "left" : "as drawn");
                            layers.put("characters.1", ly);
                            images.put(Keys.LAYERS, layers);
                            c.put(Keys.IMAGES, images);
                            changed = true;
                        }
                    }
                }
                if (changed) { StoreSaves.saveClip(reel, c); scenes++; }
            }
        }
        try {
            Files.createDirectories(marker().getParent());
            Files.writeString(marker(), "Faces written out " + Util.stamp() + ": " + templates + " templates, " + scenes + " scenes.\n");
        } catch (java.io.IOException e) { Log.warn("Facing: " + e.getMessage()); }
        if (templates + scenes > 0) Log.info("Facing: wrote out how " + templates + " template(s) and " + scenes + " scene(s) faced, so nothing turns.");
    }
}
