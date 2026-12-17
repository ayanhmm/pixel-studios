package pixelstudios.connections.validation;

import pixelstudios.connections.api.SiteForm;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: adding a site, and watermark areas. */
public final class SiteValidatorsTest {
    private SiteValidatorsTest() {}

    private static String error(Object... body) { return SiteFormValidator.error(SiteForm.of(Util.obj(body))); }

    public static void run() {
        eq(error("name", "My tool", "url", "https://my.tool/app"), null);
        eq(error("name", "", "url", "https://my.tool"), "A site needs a name and an address starting with https://");
        eq(error("name", "My tool", "url", "my.tool"), "A site needs a name and an address starting with https://");
        eq(error("name", "x", "url", "https://my.tool", "id", "../etc"), "A site's id is letters, digits, - and _ only.");
        eq(error("name", "x", "url", "https://my.tool", "plan", "gold"), "plan must be one of: free, free + paid, paid");
        eq(error("name", "x", "url", "https://my.tool", "test", "ftp://x.y"), "The Test address must start with https://");
        SiteForm f = SiteForm.of(Util.obj("name", "  My Tool ", "url", "https://my.tool"));
        eq(f.name(), "My Tool");
        eq(f.plan(), "free + paid");
        check(f.isNew() && !f.id().isEmpty(), "a new site gets an id from its name", f.id());

        List<Object> out = new ArrayList<>();
        eq(WatermarkAreaValidator.clean(List.of(Util.obj("x", 80L, "y", 90L, "w", 20L, "h", 10L)), out), null);
        eq(((Map<?, ?>) out.get(0)).get("label"), "watermark");
        eq(WatermarkAreaValidator.clean(List.of(Util.obj("x", 90L, "y", 0L, "w", 20L, "h", 5L)), new ArrayList<>()), "A watermark area must lie inside the picture.");
        eq(WatermarkAreaValidator.clean(List.of(Util.obj("x", 1L)), new ArrayList<>()), "Watermark areas need x, y, w and h from 0 to 100 (%).");
    }
}
