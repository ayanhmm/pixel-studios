package pixelstudios.addons.autopilot.reading;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotChoices;
import pixelstudios.catalog.Accuracy;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.Map;

/**
 * search_catalog and accuracy scores (2026-12-17, owner). Every hit says its accuracy (0 to 100, from its scores; none:
 * unscored). The model may ask for a minimum and a formula itself. With the owner's setting "Use accuracy scores when
 * picking Catalog items" (Auto-pilot → Settings → Permissions, off by default), each hit also says what to do with it:
 * use it (at or above "use", default 80), review it, that is look at it before using it (at or above "review",
 * default 50, and unscored items), and hits below "review" are left out, so a new one is made when nothing else fits.
 */
final class AutopilotAccuracyAdvice {
    private AutopilotAccuracyAdvice() {}

    /** The owner's choice: on, use and review thresholds (0 to 100), formula ("" = the average). */
    record Choice(boolean on, double use, double review, String formula) {
        static Choice load() {
            Map<String, Object> c = Util.map(AutopilotChoices.load().all().get(AutopilotKeys.CATALOG_ACCURACY));
            return new Choice(Util.truthy(c, Keys.ON), c.get(AutopilotKeys.USE_AT) instanceof Number n ? n.doubleValue() : 80,
                    c.get(AutopilotKeys.REVIEW_AT) instanceof Number n ? n.doubleValue() : 50, Util.str(c, pixelstudios.catalog.api.CatalogKeys.FORMULA));
        }
    }

    /** An item's accuracy by the formula the model asked for, else the owner's, else the average; null when unscored. */
    static Double value(Map<String, Object> x, String formula, Choice c) {
        String f = !formula.isBlank() ? formula : c.on() ? c.formula() : "";
        try { return Accuracy.value(x, f); } catch (IllegalArgumentException e) { return Accuracy.value(x, ""); }
    }

    /** "use", "review" or "create" for a value with the owner's thresholds. */
    static String advice(Double v, Choice c) {
        if (v == null) return "review";
        return v >= c.use() ? "use" : v >= c.review() ? "review" : "create";
    }

    /** What each advice means, for the line before the hits. */
    static String header(Choice c) {
        return "Accuracy (0 to 100, how well a file matches its name and description; none = unscored) is on each hit. advice: use = use it as it is (accuracy "
                + fmt(c.use()) + " or more); review = look at it (look_at_picture) before using it (" + fmt(c.review()) + " or more, or unscored); items below "
                + fmt(c.review()) + " were left out: if nothing fits, make a new one.\n";
    }

    private static String fmt(double d) { return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d); }
}
