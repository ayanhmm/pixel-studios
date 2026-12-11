package pixelstudios.catalog.validation;

import pixelstudios.util.Keys;
import pixelstudios.catalog.CatalogNeeds;
import pixelstudios.catalog.Story;
import java.util.Map;

/** Whether what is sent for a character, place or thing can be kept. */
public final class CardValidator {
    private CardValidator() {}

    /** name, kind and notes as they would be kept; body for gen. The 400 message, or null. */
    public static String error(String name, String kind, String notes, Map<String, Object> body) {
        if (name.isEmpty()) return "Give it a name.";
        if (name.length() > 60) return "Names are at most 60 characters.";
        if (!Story.KINDS.contains(kind)) return "kind must be one of " + Story.KINDS + ".";
        if (notes.length() > 1000) return "Notes are at most 1000 characters.";
        if (body.containsKey(Keys.GEN) && body.get(Keys.GEN) != null) {   // its picture got from a prompt (Generate)
            String bad = CatalogNeeds.generation().specError(body.get(Keys.GEN), "image", kind);
            if (bad != null) return bad;
        }
        return null;
    }
}
