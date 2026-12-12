package pixelstudios.catalog.validation;

import pixelstudios.catalog.api.LibraryTab;
import pixelstudios.util.U;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: the owner's Catalog tabs, cropping a picture, and the words sent for Suggested sounds. */
public final class CatalogValidatorsTest {
    private CatalogValidatorsTest() {}

    public static void run() {
        eq(LibraryTabsValidator.error("no", "images"), "tabs must be a list");
        eq(LibraryTabsValidator.error(List.of(U.obj("name", "")), "images"), "each tab needs a name of at most 40 characters");
        eq(LibraryTabsValidator.error(List.of(U.obj("name", "Cats", "colour", "red")), "images"), "a tab has id, name, tags, q, kind and any");
        eq(LibraryTabsValidator.error(List.of(U.obj("name", "Cats", "tags", List.of("cat"))), "images"), null);
        Map<String, Object> saved = LibraryTab.of(U.obj("name", " Cats ", "tags", List.of(" Cat ", ""), "q", "  ")).saved();
        eq(saved.get("name"), "Cats");
        eq(saved.get("tags"), List.of("cat"));
        check(!saved.containsKey("q") && !saved.containsKey("any") && saved.containsKey("id"), "only what the tab has is saved", saved);

        Map<String, Object> picture = U.obj("file", "media/images/library/a.png");
        eq(CropBoxValidator.error(picture, U.obj("x", 0L, "y", 0L, "w", 0.5, "h", 0.5)), null);
        eq(CropBoxValidator.error(picture, U.obj("x", 0.9, "y", 0L, "w", 0.5, "h", 0.5)), "the box is {x, y, w, h} in parts of the picture");
        eq(CropBoxValidator.error(U.obj("file", "media/images/other/a.png"), U.obj("x", 0L, "y", 0L, "w", 0.5, "h", 0.5)), "only pictures in Catalog → Images are cropped");

        // (2026-12-11) a scene's spoken words, looked through for sound effects
        eq(SoundSuggestValidator.error(U.obj("words", List.of("conch", U.obj("word", "bell", "start", 1.5)))), null);
        eq(SoundSuggestValidator.error(U.obj("words", "conch")), "words is a list of at most 400 spoken words");
        eq(SoundSuggestValidator.error(U.obj("words", List.of(5))), "each word is text of at most 60 characters, or {word, start}");
        eq(SoundSuggestValidator.error(U.obj("words", List.of(U.obj("word", "x", "start", -1)))), "a word's start is seconds into the scene");
        eq(SoundSuggestValidator.error(U.obj("words", List.of(), "sfx", "x")), "sfx is the scene's sounds now: a list of at most 48");
    }
}
