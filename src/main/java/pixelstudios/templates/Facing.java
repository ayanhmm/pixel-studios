package pixelstudios.templates;

import pixelstudios.store.TemplateData;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreSaves;
import pixelstudios.templates.Templates;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which way a picture faces in a scene (2026-12-03, Ayan, through the script session: "no hidden automatic flips, turns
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
        if (layer != null && layer.get("faces") != null) return U.str(layer, "faces");
        return member == null ? "" : U.str(member, "faces");
    }

    // ------------------------------------------------------------ the one-time conversion

    private static Path marker() { return Config.UD.resolve("work").resolve("migrations").resolve("faces-2026-12-03.done"); }

    /** Whether a template's layout arranges the cast itself (Custom: it never turned the second one). */
    static boolean custom(Map<String, Object> tpl, Map<String, Object> clip) {
        String lay = clip != null && U.truthy(U.map(clip.get("overrides")), "layout") ? U.str(U.map(clip.get("overrides")), "layout") : U.str(U.map(tpl == null ? null : tpl.get("slots")), "layout");
        Map<String, Object> b = Templates.block(lay);
        return b != null && "custom".equals(U.str(b, "motion"));
    }

    /** A cast's flips made faces, as the old rule showed them (custom: the layout never turned the second one).
     *  True when it changed. */
    static boolean castFaces(Map<String, Object> cast, boolean custom) {
        boolean changed = false;
        List<Map<String, Object>> cs = U.maps(cast.get("characters"));
        for (int i = 0; i < cs.size(); i++) {
            Map<String, Object> x = cs.get(i);
            boolean flip = Boolean.TRUE.equals(x.remove("flip"));
            if (flip) changed = true;
            if (x.containsKey("faces")) continue;
            boolean was = (i == 1 && !custom) != flip;   // mirrored before
            if (was) { x.put("faces", "left"); changed = true; }
        }
        for (Map<String, Object> it : U.maps(U.map(cast.get("things")).get("items"))) if (it.remove("flip") != null) changed = true;   // (a thing's flip did nothing)
        return changed;
    }

    /** Once, at start: every saved template's and scene's cast, and each scene whose second character was turned by
     *  the old rule without a cast entry, written out so it shows as before. Under the lock. */
    public static void convert() {
        if (Files.exists(marker())) return;
        int templates = 0, scenes = 0;
        for (Map<String, Object> t : new ArrayList<>(TemplateData.MY_TEMPLATES.values())) {
            Map<String, Object> cast = U.map(t.get("cast"));
            if (!cast.isEmpty() && castFaces(cast, custom(t, null))) { StoreFiles.writeJson(Templates.templatePath(U.str(t, "id")), t); templates++; }
        }
        for (Map<String, Object> reel : new ArrayList<>(Store.REELS.values())) {
            Map<String, Object> video = Records.effective(Records.project(reel), reel);
            for (Map<String, Object> c : U.maps(reel.get("clips"))) {
                String tid = U.truthy(c, "template") ? U.str(c, "template") : U.str(video, "template");
                Map<String, Object> t = Templates.rawTemplate(tid);
                boolean customHere = custom(t, c), changed = false;
                Map<String, Object> own = U.map(c.get("cast"));
                if (!own.isEmpty() && castFaces(own, customHere)) changed = true;
                Map<String, Object> cast = !own.isEmpty() ? own : U.map(t == null ? null : t.get("cast"));
                Map<String, Object> images = U.map(c.get("images"));
                int n = U.list(images.get("characters")).size();
                if (n >= 2) {   // its second character: the old rule turned it (unless the layout was Custom)
                    List<Map<String, Object>> cs = U.maps(cast.get("characters"));
                    Map<String, Object> layers = new LinkedHashMap<>(U.map(images.get("layers"))), ly = new LinkedHashMap<>(U.map(layers.get("characters.1")));
                    if (!ly.containsKey("faces")) {
                        boolean customCast = own.isEmpty() ? custom(t, null) : customHere;   // the rule its cast was converted by
                        boolean left = cs.size() > 1 && "left".equals(U.str(cs.get(1), "faces"));
                        boolean oldFlip = cs.size() > 1 && (left != !customCast);   // its flip before
                        boolean was = !customHere != oldFlip, now = left;   // mirrored before, and as its cast says now
                        if (was != now) {
                            ly.put("faces", was ? "left" : "as drawn");
                            layers.put("characters.1", ly);
                            images.put("layers", layers);
                            c.put("images", images);
                            changed = true;
                        }
                    }
                }
                if (changed) { StoreSaves.saveClip(reel, c); scenes++; }
            }
        }
        try {
            Files.createDirectories(marker().getParent());
            Files.writeString(marker(), "Faces written out " + U.stamp() + ": " + templates + " templates, " + scenes + " scenes.\n");
        } catch (java.io.IOException e) { System.err.println("Facing: " + e.getMessage()); }
        if (templates + scenes > 0) System.out.println("Facing: wrote out how " + templates + " template(s) and " + scenes + " scene(s) faced, so nothing turns.");
    }
}
