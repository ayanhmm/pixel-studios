package pixelstudios.templates;

import pixelstudios.store.Records;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Cards;
import pixelstudios.store.Store;
import pixelstudios.util.Fonts;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The instructions text: what to make. */
public final class TemplateSpec {
    // ------------------------------------------------------------ instructions: what to make, exactly
    /** A block's instruction with its values filled in ({key} → value; a picture or track id → its name too). */
    public static String fill(Map<String, Object> blk, Map<String, Object> values) {
        String text = U.str(blk, "instruction");
        for (Map<String, Object> s : U.maps(blk.get("settings"))) {
            String k = U.str(s, "key");
            Object v = values.containsKey(k) ? values.get(k) : s.get("default");
            String shown = v == null ? "" : String.valueOf(v);
            if (v instanceof Double d && d == Math.floor(d)) shown = String.valueOf(d.longValue());
            if (U.str(s, "type").equals("image")) shown = shown.isEmpty() ? "(none: use the place)" : shown + " (" + U.str(Store.IMAGES.getOrDefault(shown, U.obj()), "name") + ")";
            if (U.str(s, "type").equals("audio")) shown = shown.isEmpty() ? "(none: choose by mood)" : shown + " (" + U.str(Store.AUDIO.getOrDefault(shown, U.obj()), "name") + ")";
            if (U.str(s, "type").equals("font")) for (String[] f : Fonts.ALL) if (f[0].equals(shown)) shown = f[1];
            text = text.replace("{" + k + "}", shown);
        }
        return text;
    }

    /** Each slot of a template (with a scene's own blocks and tweaks): its block, the values that apply and the filled
     *  instruction. Values: the block's own, then the template's settings, then the scene's tweaks. */
    static Map<String, Object> slotsSpec(Map<String, Object> t, Map<String, Object> overrides, Map<String, Object> tweaks) {
        Map<String, Object> slots = U.map(TemplateNeeds.withOverrides(t, overrides).get("slots")), out = new LinkedHashMap<>();
        for (String k : Templates.SLOTS) {
            Map<String, Object> b = Templates.block(U.str(slots, k));
            if (b == null) continue;
            Map<String, Object> values = new LinkedHashMap<>();
            for (Map<String, Object> s : U.maps(b.get("settings"))) values.put(U.str(s, "key"), s.get("default"));
            if (!overrides.containsKey(k)) values.putAll(U.map(U.map(t.get("settings")).get(k)));   // the template's own settings (for its own block)
            values.putAll(U.map(tweaks.get(k)));
            out.put(k, U.obj("block", U.str(b, "id"), "name", U.str(b, "name"), "motion", U.str(b, "motion"), "values", values, "instruction", fill(b, values)));
        }
        return out;
    }

    static String specText(Map<String, Object> slots) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Object> e : slots.entrySet()) sb.append(U.str(U.map(e.getValue()), "instruction")).append('\n');
        return sb.toString().strip();
    }

    /** Everything a renderer or a model needs to make one scene with its template: the frame, the scene's words and
     *  story items (with their pictures), each slot's block, values and instruction, and one text of instructions. */
    public static Map<String, Object> sceneSpec(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> video = Records.effective(Records.project(reel), reel);
        String tid = U.truthy(clip, "template") ? U.str(clip, "template") : U.str(video, "template");
        Map<String, Object> t = tid.isEmpty() ? null : Templates.rawTemplate(tid);
        boolean wide = "landscape".equals(Records.projectFormat(Records.project(reel)));
        Map<String, Object> scene = U.obj("visual", U.str(clip, "prompt"), "narration", U.str(clip, "narration"), "on_screen_text", U.str(clip, "on_screen_text"),
                "length_hint", clip.get("length"), "camera_words", U.str(clip, "camera"), "language", video.get("language"), "voice", video.get("voice"), "subtitles", video.get("subtitles"));
        for (String kind : Story.KINDS) {
            List<Object> xs = new ArrayList<>();
            for (Object o : U.list(clip.get("image_refs"))) {
                Map<String, Object> x = Story.item(reel, String.valueOf(o));
                if (x != null && U.str(x, "kind").equals(kind))
                    xs.add(U.obj("name", U.str(x, "name"), "notes", U.str(x, "notes"), "picture", U.truthy(x, "image") ? "user-data/" + U.str(x, "image") : ""));
            }
            List<Object> own = kind.equals("place") ? (U.truthy(clip, "images") && U.truthy(U.map(clip.get("images")), "place") ? List.of(U.map(clip.get("images")).get("place")) : List.of())
                    : U.list(U.map(clip.get("images")).get(kind + "s"));
            if (!own.isEmpty()) {   // the scene's own pictures (from your images) instead of the story's
                xs.clear();
                for (Object id : own) { Map<String, Object> img = Cards.picture(reel, String.valueOf(id)); if (img != null) xs.add(U.obj("name", U.str(img, "name"), "notes", "", "picture", U.truthy(img, "file") ? "user-data/" + U.str(img, "file") : "")); }
            }
            scene.put(kind + "s", xs);
        }
        Map<String, Object> out = U.obj("frame", U.obj("width", wide ? 1920 : 1080, "height", wide ? 1080 : 1920, "fps", 30), "scene", scene);
        if (t == null) { out.put("template", null); out.put("instructions", "No template: make this scene from its visual description."); return out; }
        Map<String, Object> slots = slotsSpec(t, U.map(clip.get("overrides")), U.map(clip.get("template_settings")));
        out.put("template", U.obj("id", tid, "name", U.str(t, "name")));
        Map<String, Object> ts0 = TemplateMembers.forScene(t, clip);
        out.put("needs", TemplateNeeds.needs(ts0));
        if (U.truthy(t, "instructions_own")) out.put("template_notes", U.str(t, "instructions_own"));   // the owner's words about the template
        if (ts0.get("cast") != null) out.put("cast", ts0.get("cast"));   // who stands where, and how each moves (the scene's own, else the template's)
        if (ts0.get("sfx") != null) out.put("sfx", ts0.get("sfx"));   // its sound effects, pinned to moments
        List<Object> els = TemplateElements.elementsSpec(ts0.get("elements"));
        if (!els.isEmpty()) out.put("elements", els);   // things moving in its background: birds, stars, the sun…
        if (clip.get("sfx_times") != null) out.put("sfx_times", clip.get("sfx_times"));   // … and when each plays (seconds into the scene, worked out by the page)
        out.put("slots", slots);
        out.put("check", TemplateNeeds.check(reel, clip, tid));
        out.put("instructions", "Make a " + (wide ? "1920×1080" : "1080×1920") + " scene, 30 fps, as long as its narration (or " + (clip.get("length") == null ? "about 5" : U.str(clip, "length")) + " s). "
                + "Pictures come from the scene's characters, places and things; text from its on-screen text and narration.\n" + (specText(slots) + "\n" + TemplateElements.elementsText(els)).strip());
        return out;
    }
}
