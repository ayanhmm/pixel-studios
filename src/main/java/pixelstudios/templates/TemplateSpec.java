package pixelstudios.templates;

import pixelstudios.templates.api.TemplateKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.Records;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Cards;
import pixelstudios.store.Store;
import pixelstudios.config.Fonts;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The instructions text: what to make. */
public final class TemplateSpec {
    // ------------------------------------------------------------ instructions: what to make, exactly
    /** A block's instruction with its values filled in ({key} → value; a picture or track id → its name too). */
    public static String fill(Map<String, Object> blk, Map<String, Object> values) {
        String text = Util.str(blk, TemplateKeys.INSTRUCTION);
        for (Map<String, Object> s : Util.maps(blk.get(Keys.SETTINGS))) {
            String k = Util.str(s, Keys.KEY);
            Object v = values.containsKey(k) ? values.get(k) : s.get(Keys.DEFAULT);
            String shown = v == null ? "" : String.valueOf(v);
            if (v instanceof Double d && d == Math.floor(d)) shown = String.valueOf(d.longValue());
            if (Util.str(s, Keys.TYPE).equals("image")) shown = shown.isEmpty() ? "(none: use the place)" : shown + " (" + Util.str(Store.IMAGES.getOrDefault(shown, Util.obj()), Keys.NAME) + ")";
            if (Util.str(s, Keys.TYPE).equals("audio")) shown = shown.isEmpty() ? "(none: choose by mood)" : shown + " (" + Util.str(Store.AUDIO.getOrDefault(shown, Util.obj()), Keys.NAME) + "; the studio plays it at Compile, so the scene itself has no music)";
            if (Util.str(s, Keys.TYPE).equals("font")) for (String[] f : Fonts.all()) if (f[0].equals(shown)) shown = f[1];
            text = text.replace("{" + k + "}", shown);
        }
        return text;
    }

    /** Each slot of a template (with a scene's own blocks and tweaks): its block, the values that apply and the filled
     *  instruction. Values: the block's own, then the template's settings, then the scene's tweaks. */
    static Map<String, Object> slotsSpec(Map<String, Object> t, Map<String, Object> overrides, Map<String, Object> tweaks) {
        Map<String, Object> slots = Util.map(TemplateNeeds.withOverrides(t, overrides).get(Keys.SLOTS)), out = new LinkedHashMap<>();
        for (String k : Templates.SLOTS) {
            Map<String, Object> b = Templates.block(Util.str(slots, k));
            if (b == null) continue;
            Map<String, Object> values = new LinkedHashMap<>();
            for (Map<String, Object> s : Util.maps(b.get(Keys.SETTINGS))) values.put(Util.str(s, Keys.KEY), s.get(Keys.DEFAULT));
            if (!overrides.containsKey(k)) values.putAll(Util.map(Util.map(t.get(Keys.SETTINGS)).get(k)));   // the template's own settings (for its own block)
            values.putAll(Util.map(tweaks.get(k)));
            out.put(k, Util.obj(Keys.BLOCK, Util.str(b, Keys.ID), Keys.NAME, Util.str(b, Keys.NAME), Keys.MOTION, Util.str(b, Keys.MOTION), Keys.VALUES, values, TemplateKeys.INSTRUCTION, fill(b, values)));
        }
        return out;
    }

    static String specText(Map<String, Object> slots) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Object> e : slots.entrySet()) sb.append(Util.str(Util.map(e.getValue()), TemplateKeys.INSTRUCTION)).append('\n');
        return sb.toString().strip();
    }

    /** Everything a renderer or a model needs to make one scene with its template: the frame, the scene's words and
     *  story items (with their pictures), each slot's block, values and instruction, and one text of instructions. */
    public static Map<String, Object> sceneSpec(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> video = Records.effective(Records.project(reel), reel);
        String tid = Util.truthy(clip, Keys.TEMPLATE) ? Util.str(clip, Keys.TEMPLATE) : Util.str(video, Keys.TEMPLATE);
        Map<String, Object> t = tid.isEmpty() ? null : Templates.rawTemplate(tid);
        boolean wide = "landscape".equals(Records.projectFormat(Records.project(reel)));
        Map<String, Object> scene = Util.obj(Keys.VISUAL, Util.str(clip, Keys.PROMPT), Keys.NARRATION, Util.str(clip, Keys.NARRATION), Keys.ON_SCREEN_TEXT, Util.str(clip, Keys.ON_SCREEN_TEXT), Keys.CAPTION_TEXT, Util.str(clip, Keys.CAPTION_TEXT),
                TemplateKeys.LENGTH_HINT, clip.get(Keys.LENGTH), TemplateKeys.CAMERA_WORDS, Util.str(clip, Keys.CAMERA), Keys.LANGUAGE, video.get(Keys.LANGUAGE), Keys.VOICE, video.get(Keys.VOICE), Keys.SUBTITLES, video.get(Keys.SUBTITLES));
        for (String kind : Story.KINDS) {
            List<Object> xs = new ArrayList<>();
            for (Object o : Util.list(clip.get(Keys.IMAGE_REFS))) {
                Map<String, Object> x = Story.item(reel, String.valueOf(o));
                if (x != null && Util.str(x, Keys.KIND).equals(kind))
                    xs.add(Util.obj(Keys.NAME, Util.str(x, Keys.NAME), Keys.NOTES, Util.str(x, Keys.NOTES), Keys.PICTURE, Util.truthy(x, Keys.IMAGE) ? "user-data/" + Util.str(x, Keys.IMAGE) : ""));
            }
            List<Object> own = kind.equals("place") ? (Util.truthy(clip, Keys.IMAGES) && Util.truthy(Util.map(clip.get(Keys.IMAGES)), Keys.PLACE) ? List.of(Util.map(clip.get(Keys.IMAGES)).get(Keys.PLACE)) : List.of())
                    : Util.list(Util.map(clip.get(Keys.IMAGES)).get(kind + "s"));
            if (!own.isEmpty()) {   // the scene's own pictures (from your images) instead of the story's
                xs.clear();
                for (Object id : own) { Map<String, Object> img = Cards.picture(reel, String.valueOf(id)); if (img != null) xs.add(Util.obj(Keys.NAME, Util.str(img, Keys.NAME), Keys.NOTES, "", Keys.PICTURE, Util.truthy(img, Keys.FILE) ? "user-data/" + Util.str(img, Keys.FILE) : "")); }
            }
            scene.put(kind + "s", xs);
        }
        Map<String, Object> out = Util.obj(Keys.FRAME, Util.obj(Keys.WIDTH, wide ? 1920 : 1080, Keys.HEIGHT, wide ? 1080 : 1920, Keys.FPS, 30), Keys.SCENE, scene);
        if (t == null) { out.put(Keys.TEMPLATE, null); out.put(Keys.INSTRUCTIONS, "No template: make this scene from its visual description."); return out; }
        Map<String, Object> slots = slotsSpec(t, Util.map(clip.get(Keys.OVERRIDES)), Util.map(clip.get(Keys.TEMPLATE_SETTINGS)));
        out.put(Keys.TEMPLATE, Util.obj(Keys.ID, tid, Keys.NAME, Util.str(t, Keys.NAME)));
        Map<String, Object> ts0 = TemplateMembers.forScene(t, clip);
        out.put(Keys.NEEDS, TemplateNeeds.needs(ts0));
        if (Util.truthy(t, TemplateKeys.INSTRUCTIONS_OWN)) out.put(TemplateKeys.TEMPLATE_NOTES, Util.str(t, TemplateKeys.INSTRUCTIONS_OWN));   // the owner's words about the template
        if (ts0.get(Keys.CAST) != null) out.put(Keys.CAST, ts0.get(Keys.CAST));   // who stands where, and how each moves (the scene's own, else the template's)
        if (ts0.get(Keys.SFX) != null) out.put(Keys.SFX, ts0.get(Keys.SFX));   // its sound effects, pinned to moments
        List<Object> els = TemplateElements.elementsSpec(ts0.get(Keys.ELEMENTS));
        if (!els.isEmpty()) out.put(Keys.ELEMENTS, els);   // things moving in its background: birds, stars, the sun…
        if (clip.get(Keys.SFX_TIMES) != null) out.put(Keys.SFX_TIMES, clip.get(Keys.SFX_TIMES));   // … and when each plays (seconds into the scene, worked out by the page)
        out.put(Keys.SLOTS, slots);
        out.put(TemplateKeys.CHECK, TemplateNeeds.check(reel, clip, tid));
        out.put(Keys.INSTRUCTIONS, "Make a " + (wide ? "1920×1080" : "1080×1920") + " scene, 30 fps, as long as its narration (or " + (clip.get(Keys.LENGTH) == null ? "about 5" : Util.str(clip, Keys.LENGTH)) + " s). "
                + "Pictures come from the scene's characters, places and things; text from its on-screen text and " + (Util.str(clip, Keys.CAPTION_TEXT).isBlank() ? "narration" : "caption_text (its captions are words of their own)") + ".\n" + (specText(slots) + "\n" + TemplateElements.elementsText(els)).strip());
        return out;
    }
}
