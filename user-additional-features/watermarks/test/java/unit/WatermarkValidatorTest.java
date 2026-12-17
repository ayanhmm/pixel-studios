package addontests.watermarks.unit;

import pixelstudios.addons.watermarks.validation.WatermarkValidator;
import pixelstudios.util.Util;

import static testsupport.helpers.Check.eq;

/** Unit tests: what a watermark and a folder's name may be. */
public final class WatermarkValidatorTest {
    private WatermarkValidatorTest() {}

    public static void run() {
        eq(WatermarkValidator.error(Util.obj("name", "Logo"), null), null);
        eq(WatermarkValidator.error(Util.obj(), null), "A watermark needs a name.");
        eq(WatermarkValidator.error(Util.obj("name", "x".repeat(41)), null), "Names are at most 40 characters.");
        eq(WatermarkValidator.error(Util.obj("name", "x", "kind", "film"), null), "kind must be 'picture' or 'text'.");
        eq(WatermarkValidator.error(Util.obj("name", "x", "kind", "text"), null), "Write the watermark's text.");
        eq(WatermarkValidator.error(Util.obj(), Util.obj("kind", "text", "text", "@me")), null);
        eq(WatermarkValidator.error(Util.obj("name", "x", "color", "red"), null), "color must look like #ffffff");
        eq(WatermarkValidator.error(Util.obj("name", "x", "place", "top"), null), "place must be {x, y, size, opacity}.");
        eq(WatermarkValidator.error(Util.obj("name", "x", "places", Util.obj("square", Util.obj("x", 101L))), null), "Place for square: x must be 0 to 100 (%)");
        eq(WatermarkValidator.folderNameError(""), "A folder needs a name.");
        eq(WatermarkValidator.folderNameError("Logos"), null);
    }
}
