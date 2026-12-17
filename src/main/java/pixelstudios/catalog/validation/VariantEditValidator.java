package pixelstudios.catalog.validation;

import pixelstudios.util.Keys;
import pixelstudios.catalog.LibraryRigs;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Variants;
import pixelstudios.util.Util;
import java.util.Map;

/** Whether a change to a variant can be made. */
public final class VariantEditValidator {
    private VariantEditValidator() {}

    /** img: the picture; v: the variant (null for the default one). The problem with the name, movements or details sent, or null. */
    public static String error(Map<String, Object> img, Map<String, Object> v, String vid, Map<String, Object> body) {
        boolean isDefault = v == null;
        if (body.containsKey(Keys.NAME)) {
            String bad = Variants.nameError(img, Util.str(body, Keys.NAME), vid);
            if (bad != null) return bad;
        }
        if (body.containsKey(Keys.MOVES) && body.get(Keys.MOVES) != null) {
            Map<String, Object> shown = isDefault || Movements.pictureType(v).isEmpty() ? img : v;
            String bad = LibraryRigs.movesError(body.get(Keys.MOVES), Movements.pictureType(shown));
            if (bad != null) return bad;
        }
        return Variants.detailsError(body);
    }
}
