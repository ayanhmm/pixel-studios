package pixelstudios.addons.autopilot.tools;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: a picture's other looks follow its change (2026-12-12). When a tool changes a picture's default drawing (change_drawing, or compose_from_shapes
 * redoing a picture), its answer lists the picture's other variants (side view, back, outfits…) and asks for the same change
 * in each; the chat keeps them as to do (variants_todo) until change_variant gives each a new SVG. If the model ends its
 * turn with some left, the studio reminds it once (nudge) and forgets them: it does them or tells the owner why one shouldn't change.
 */
public final class AutopilotVariantFollowUp {
    private AutopilotVariantFollowUp() {}

    /** The tools that change a picture's default drawing (and so may leave its variants behind). */
    static boolean changesDefault(String tool, Map<String, Object> args) {
        return tool.equals("change_drawing") && !Util.truthy(args, "undo") && Util.truthy(args, Keys.SVG)
            || tool.equals("compose_from_shapes") && Util.truthy(args, Keys.IMAGE_ID);
    }

    /**
     * Before the chat's lock: the picture's name and its variants (id to name) when this tool changed its default drawing,
     * else null. Takes only Store.LOCK, never inside AutopilotData.LOCK, so the two locks are never held together here.
     */
    public static Map<String, Object> look(String tool, Map<String, Object> args, boolean ok) {
        String id = Util.str(args, Keys.IMAGE_ID);
        if (!ok || !changesDefault(tool, args) || id.isBlank()) return null;
        Map<String, Object> vs = new LinkedHashMap<>();
        synchronized (Store.LOCK) {
            Map<String, Object> im = Store.IMAGES.get(id);
            if (im == null) return null;
            for (Map<String, Object> v : Util.maps(im.get(Keys.VARIANTS))) vs.put(Util.str(v, Keys.ID), Util.str(v, Keys.NAME).isBlank() ? Util.str(v, Keys.ID) : Util.str(v, Keys.NAME));
            return Util.obj(Keys.NAME, Util.str(im, Keys.NAME), Keys.VARIANTS, vs);
        }
    }

    /** After a tool ran: what to add to its answer ("" for nothing); keeps the chat's to-do list. Under the chat's lock; looked is look()'s answer. */
    public static String after(Map<String, Object> c, String tool, Map<String, Object> args, boolean ok, Map<String, Object> looked) {
        if (!ok) return "";
        String id = Util.str(args, Keys.IMAGE_ID);
        Map<String, Object> todo = new LinkedHashMap<>(Util.map(c.get(AutopilotKeys.VARIANTS_TODO)));
        if (tool.equals("change_variant")) {
            Map<String, Object> f = Util.map(args.get(AutopilotKeys.FIELDS));
            if (!Util.truthy(f, Keys.SVG) && !Util.truthy(args, Keys.SVG)) return "";
            Map<String, Object> t = Util.map(todo.get(id));
            Map<String, Object> left = new LinkedHashMap<>(Util.map(t.get(Keys.VARIANTS)));
            if (left.remove(Util.str(args, Keys.VARIANT_ID)) == null) return "";
            if (left.isEmpty()) todo.remove(id); else { t = new LinkedHashMap<>(t); t.put(Keys.VARIANTS, left); todo.put(id, t); }
            c.put(AutopilotKeys.VARIANTS_TODO, todo);
            return left.isEmpty() ? "\n\nEvery variant of this picture now has the change." : "\n\nVariants still to change the same way: " + names(left) + ".";
        }
        if (tool.equals("delete_picture") || tool.equals("delete_variant")) { todo.remove(id); c.put(AutopilotKeys.VARIANTS_TODO, todo); return ""; }
        if (looked == null || !changesDefault(tool, args) || id.isBlank()) return "";
        String name = Util.str(looked, Keys.NAME);
        Map<String, Object> vs = Util.map(looked.get(Keys.VARIANTS));
        if (vs.isEmpty()) { todo.remove(id); c.put(AutopilotKeys.VARIANTS_TODO, todo); return ""; }
        todo.put(id, Util.obj(Keys.NAME, name, Keys.VARIANTS, vs));
        c.put(AutopilotKeys.VARIANTS_TODO, todo);
        return "\n\n“" + name + "” has " + vs.size() + " other variant(s) that this didn't change: " + names(vs) + ". Unless the owner asked to change only this look, make the same change "
                + "in each now, so they match (a side view keeps the same face, hair, clothes and colours, seen from the side): read_drawing with image_id " + id + " and variant, change only what you changed here, "
                + "then change_variant {image_id, variant_id, fields: {svg}}, and look at it (look_at_picture with variant).";
    }

    /** When the model ends its turn: a reminder of variants left unchanged (then forgotten); null when none. Under the lock. */
    public static String nudge(Map<String, Object> c) {
        Map<String, Object> todo = Util.map(c.get(AutopilotKeys.VARIANTS_TODO));
        if (todo.isEmpty()) return null;
        c.remove(AutopilotKeys.VARIANTS_TODO);   // reminded once: the model does them or tells the owner why not
        List<String> pics = new ArrayList<>();
        for (Map.Entry<String, Object> e : todo.entrySet()) pics.add("“" + Util.str(Util.map(e.getValue()), Keys.NAME) + "” (" + e.getKey() + "): " + names(Util.map(Util.map(e.getValue()).get(Keys.VARIANTS))));
        return "You changed a picture's drawing but not its other variants: " + String.join("; ", pics) + ". Make the same change in each (read_drawing with variant, then change_variant with its svg), "
                + "or tell the owner why one should stay as it is.";
    }

    private static String names(Map<String, Object> vs) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Object> e : vs.entrySet()) out.add(e.getValue() + " (" + e.getKey() + ")");
        return String.join(", ", out);
    }
}
