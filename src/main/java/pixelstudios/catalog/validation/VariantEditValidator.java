package pixelstudios.catalog.validation;

import pixelstudios.catalog.LibraryRigs;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Variants;
import pixelstudios.util.U;
import java.util.Map;

/** Whether a change to a variant can be made. */
public final class VariantEditValidator {
    private VariantEditValidator() {}

    /** img: the picture; v: the variant (null for the default one). The problem with the name, movements or details sent, or null. */
    public static String error(Map<String, Object> img, Map<String, Object> v, String vid, Map<String, Object> body) {
        boolean isDefault = v == null;
        if (body.containsKey("name")) {
            String bad = Variants.nameError(img, U.str(body, "name"), vid);
            if (bad != null) return bad;
        }
        if (body.containsKey("moves") && body.get("moves") != null) {
            Map<String, Object> shown = isDefault || Movements.pictureType(v).isEmpty() ? img : v;
            String bad = LibraryRigs.movesError(body.get("moves"), Movements.pictureType(shown));
            if (bad != null) return bad;
        }
        return Variants.detailsError(body);
    }
}
