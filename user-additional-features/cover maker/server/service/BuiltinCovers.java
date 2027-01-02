package pixelstudios.addons.covermaker.service;

import pixelstudios.addons.covermaker.validation.LayoutValidator;
import pixelstudios.addons.covermaker.validation.TemplateValidator;
import pixelstudios.config.Config;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The cover templates every studio has. (2027-01-02, the owner: "One file per card") They are cards in this add-on's
 * resources/configs/catalog/cover-templates/, read by the studio at start ({@code Config.builtinCards}), each checked as a
 * person's own is (its name, description and layout); a wrong one is left out and named in the log.
 */
final class BuiltinCovers {
    private BuiltinCovers() {}

    private static volatile List<Map<String, Object>> readFrom, all = List.of();

    static List<Map<String, Object>> all() {
        List<Map<String, Object>> cards = Config.builtinCards("cover-templates");
        if (cards != readFrom) {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> c : cards) {
                String bad = TemplateValidator.nameError(Util.str(c, Keys.NAME));
                if (bad == null) bad = TemplateValidator.descriptionError(Util.str(c, Keys.DESCRIPTION));
                if (bad == null) bad = LayoutValidator.layoutError(c.get(Keys.LAYOUT));
                if (bad != null) Log.warn("Built-in cards: configs/catalog/cover-templates/" + Util.str(c, Keys.ID) + ".json (cover maker): " + bad + "; left out");
                else out.add(c);
            }
            all = List.copyOf(out);
            readFrom = cards;
        }
        return all;
    }

    static boolean has(String id) { return all().stream().anyMatch(b -> Util.str(b, Keys.ID).equals(id)); }
}
