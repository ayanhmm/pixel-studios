package pixelstudios.templates.validation;

import pixelstudios.catalog.Videos;
import pixelstudios.templates.TemplateElements;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.Templates;
import pixelstudios.util.U;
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
            Map<String, Object> other = U.map(o);
            if (U.str(other, "name").equalsIgnoreCase(name) && !U.str(other, "id").equals(id)) return "There's already a template called “" + name + "”.";
        }
        return null;
    }

    /** Every slot sent names a block of that slot. */
    public static String slotsError(Map<String, Object> body) {
        if (body.get("slots") != null) for (Map.Entry<String, Object> e : U.map(body.get("slots")).entrySet()) {
            String bid = Templates.SLOTS.contains(e.getKey()) ? TemplateNeeds.resolveBlock(e.getKey(), e.getValue()) : null;
            if (bid == null) return "slot " + e.getKey() + ": no such " + e.getKey().replace('_', ' ') + " block “" + e.getValue() + "”";
        }
        return null;
    }

    /** The template's note and its own parts, as far as they're sent. note: the one the template would get. */
    public static String partsError(Map<String, Object> body, String note) {
        if (note.length() > 300) return "The note is at most 300 characters.";
        if (body.containsKey("instructions_own")) {
            String io = body.get("instructions_own") == null ? "" : U.str(body, "instructions_own").strip();
            if (io.length() > 6000) return "Its instructions are at most 6,000 characters.";
        }
        if (body.containsKey("cast")) {
            String badCast = TemplateNeeds.castError(body.get("cast"));
            if (badCast != null) return badCast;
        }
        if (body.containsKey("sfx")) {
            String badSfx = TemplateElements.sfxError(body.get("sfx"));
            if (badSfx != null) return badSfx;
        }
        if (body.containsKey("elements")) {
            String badEl = TemplateElements.elementsError(body.get("elements"));
            if (badEl != null) return badEl;
        }
        if (body.containsKey("bg_motion") && Videos.motions(body.get("bg_motion")) == null)
            return "bg_motion is a list of at most 6 of " + String.join(", ", Videos.MOTIONS);
        if (body.containsKey("needs_own")) {
            String badNeeds = TemplateNeeds.needsOwnError(body.get("needs_own"));
            if (badNeeds != null) return badNeeds;
        }
        return null;
    }
}
