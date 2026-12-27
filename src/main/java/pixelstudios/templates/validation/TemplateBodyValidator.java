package pixelstudios.templates.validation;

import pixelstudios.templates.api.TemplateKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.Videos;
import pixelstudios.templates.TemplateElements;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.Templates;
import pixelstudios.util.Util;
import java.util.Map;

/** Whether what is sent to save a template or block can be kept. Each answers with the problem, or null. */
public final class TemplateBodyValidator {
    private TemplateBodyValidator() {}

    /** name: the one the block would get. */
    public static String blockNameError(String name) {
        return name.isEmpty() || name.length() > 60 ? "Give the block a name of at most 60 characters." : null;
    }

    /** name: the one the template would get; id: the template being changed ("" for a new one). */
    public static String nameError(String name, String id) {
        if (name.isEmpty() || name.length() > 60) return "Give the template a name of at most 60 characters.";
        for (Object o : Templates.allTemplates()) {
            Map<String, Object> other = Util.map(o);
            if (Util.str(other, Keys.NAME).equalsIgnoreCase(name) && !Util.str(other, Keys.ID).equals(id)) return "There's already a template called “" + name + "”.";
        }
        return null;
    }

    /** Every slot sent names a block of that slot. */
    public static String slotsError(Map<String, Object> body) {
        if (body.get(Keys.SLOTS) != null) for (Map.Entry<String, Object> e : Util.map(body.get(Keys.SLOTS)).entrySet()) {
            String bid = Templates.SLOTS.contains(e.getKey()) ? TemplateNeeds.resolveBlock(e.getKey(), e.getValue()) : null;
            if (bid == null) return "slot " + e.getKey() + ": no such " + e.getKey().replace('_', ' ') + " block “" + e.getValue() + "”";
        }
        return null;
    }

    /** The template's note and its own parts, as far as they're sent. note: the one the template would get. */
    public static String partsError(Map<String, Object> body, String note) {
        if (note.length() > 300) return "The note is at most 300 characters.";
        if (body.containsKey(TemplateKeys.INSTRUCTIONS_OWN)) {
            String io = body.get(TemplateKeys.INSTRUCTIONS_OWN) == null ? "" : Util.str(body, TemplateKeys.INSTRUCTIONS_OWN).strip();
            if (io.length() > 6000) return "Its instructions are at most 6,000 characters.";
        }
        if (body.containsKey(Keys.CAST)) {
            String badCast = TemplateNeeds.castError(body.get(Keys.CAST));
            if (badCast != null) return badCast;
        }
        if (body.containsKey(Keys.SFX)) {
            String badSfx = TemplateElements.sfxError(body.get(Keys.SFX));
            if (badSfx != null) return badSfx;
        }
        if (body.containsKey(Keys.ELEMENTS)) {
            String badEl = TemplateElements.elementsError(body.get(Keys.ELEMENTS));
            if (badEl != null) return badEl;
        }
        // (2026-12-27) the video style the template's scenes have (the template editor's Video style tab), and its settings
        if (body.get(Keys.VIDEO_STYLE) != null) { String bad = pixelstudios.scenes.Scenes.styleError(body.get(Keys.VIDEO_STYLE)); if (bad != null) return bad; }
        if (body.get(Keys.VIDEO_STYLE_SETTINGS) != null) { String bad = pixelstudios.scenes.Scenes.styleSettingsError(body.get(Keys.VIDEO_STYLE_SETTINGS)); if (bad != null) return bad; }
        if (body.containsKey(TemplateKeys.BG_MOTION) && Videos.motions(body.get(TemplateKeys.BG_MOTION)) == null)
            return "bg_motion is a list of at most 6 of " + String.join(", ", Videos.MOTIONS);
        if (body.containsKey(TemplateKeys.NEEDS_OWN)) {
            String badNeeds = TemplateNeeds.needsOwnError(body.get(TemplateKeys.NEEDS_OWN));
            if (badNeeds != null) return badNeeds;
        }
        if (body.get(Keys.PREVIEW) != null) {
            String badPreview = TemplateNeeds.previewError(body.get(Keys.PREVIEW));
            if (badPreview != null) return badPreview;
        }
        return null;
    }
}
