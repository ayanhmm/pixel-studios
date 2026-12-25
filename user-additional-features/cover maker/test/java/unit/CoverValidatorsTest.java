package addontests.covermaker.unit;

import pixelstudios.addons.covermaker.validation.CoverValidator;
import pixelstudios.addons.covermaker.validation.LayoutValidator;
import pixelstudios.addons.covermaker.validation.TemplateValidator;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.eq;

/** Unit tests: cover layouts, sizes, a video's cover designs and what is sent about a template. */
public final class CoverValidatorsTest {
    private CoverValidatorsTest() {}

    static Map<String, Object> layout() {
        return Util.obj("bg", "frame", "dim", 30L, "title", Util.obj("x", 50L, "y", 70L, "w", 90L, "size", 15L, "color", "#ffffff"), "chars", List.of());
    }

    public static void run() {
        eq(LayoutValidator.layoutError(layout()), null);
        eq(LayoutValidator.layoutError("x"), "layout is {bg, dim, title, chars, bgbox?, fit?}");
        Map<String, Object> dark = layout();
        dark.put("dim", 90L);
        eq(LayoutValidator.layoutError(dark), "dim is 0 to 80 (% darker)");
        eq(LayoutValidator.sizeError(Util.obj("w", 1280L, "h", 720L)), null);
        eq(LayoutValidator.sizeError(Util.obj("w", 10L, "h", 720L)), "the cover's width is a whole number of pixels, 200 to 4096");

        Map<String, Object> cover = Util.obj("way", "layout", "size", Util.obj("w", 1280L, "h", 720L), "layout", layout());
        eq(CoverValidator.coverError(null), null);
        eq(CoverValidator.coverError(cover), null);
        eq(CoverValidator.coversError(List.of(cover)), "covers[1] needs a name");
        cover.put("way", "image");   // (2026-12-25) one of your images: the page sent it and the studio refused it
        eq(CoverValidator.coverError(cover), "cover.image says which of your images (way image)");
        cover.put("image", "img-abc123");
        eq(CoverValidator.coverError(cover), null);
        cover.put("image", "../x");
        eq(CoverValidator.coverError(cover), "cover.image is one of your images (its id in Catalog → Images)");
        eq(CoverValidator.fieldError("cover", "x"), "cover is {way, size, layout, …} (the cover maker's design of this video)");
        eq(CoverValidator.fieldError("other", "x"), null);

        eq(TemplateValidator.fieldsError(Util.obj("name", "x")), null);
        eq(TemplateValidator.fieldsError(Util.obj("colour", "x")), "A cover template has name, description, size and layout.");
        eq(TemplateValidator.nameError(""), "Give the cover template a name of at most 40 characters.");
        eq(TemplateValidator.descriptionError("x".repeat(201)), "The description is at most 200 characters.");
    }
}
