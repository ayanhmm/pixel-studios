package pixelstudios.catalog.validation;

import pixelstudios.catalog.api.LibraryTab;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: the owner's Catalog tabs, cropping a picture, and the words sent for Suggested sounds. */
public final class CatalogValidatorsTest {
    private CatalogValidatorsTest() {}

    public static void run() {
        eq(LibraryTabsValidator.error("no", "images"), "tabs must be a list");
        eq(LibraryTabsValidator.error(List.of(Util.obj("name", "")), "images"), "each tab needs a name of at most 40 characters");
        eq(LibraryTabsValidator.error(List.of(Util.obj("name", "Cats", "colour", "red")), "images"), "a tab has id, name, tags, q, kind and any");
        eq(LibraryTabsValidator.error(List.of(Util.obj("name", "Cats", "tags", List.of("cat"))), "images"), null);
        Map<String, Object> saved = LibraryTab.of(Util.obj("name", " Cats ", "tags", List.of(" Cat ", ""), "q", "  ")).saved();
        eq(saved.get("name"), "Cats");
        eq(saved.get("tags"), List.of("cat"));
        check(!saved.containsKey("q") && !saved.containsKey("any") && saved.containsKey("id"), "only what the tab has is saved", saved);

        Map<String, Object> picture = Util.obj("file", "media/images/library/a.png");
        eq(CropBoxValidator.error(picture, Util.obj("x", 0L, "y", 0L, "w", 0.5, "h", 0.5)), null);
        eq(CropBoxValidator.error(picture, Util.obj("x", 0.9, "y", 0L, "w", 0.5, "h", 0.5)), "the box is {x, y, w, h} in parts of the picture");
        eq(CropBoxValidator.error(Util.obj("file", "media/images/other/a.png"), Util.obj("x", 0L, "y", 0L, "w", 0.5, "h", 0.5)), "only pictures in Catalog → Images are cropped");

        // (2026-12-11) a scene's spoken words, looked through for sound effects
        eq(SoundSuggestValidator.error(Util.obj("words", List.of("conch", Util.obj("word", "bell", "start", 1.5)))), null);
        eq(SoundSuggestValidator.error(Util.obj("words", "conch")), "words is a list of at most 400 spoken words");
        eq(SoundSuggestValidator.error(Util.obj("words", List.of(5))), "each word is text of at most 60 characters, or {word, start}");
        eq(SoundSuggestValidator.error(Util.obj("words", List.of(Util.obj("word", "x", "start", -1)))), "a word's start is seconds into the scene");
        eq(SoundSuggestValidator.error(Util.obj("words", List.of(), "sfx", "x")), "sfx is the scene's sounds now: a list of at most 48");
        itemDetails();
    }

    /** (2026-12-28) What a script or an agent adds needs a real name, description and tags. */
    private static void itemDetails() {
        List<String> up = List.of("images", "upload"), sound = List.of("audio", "upload"), look = List.of("images", "img-1", "variants", "upload");
        Map<String, Object> good = Util.obj("name", "Old steel lift", "description", "An old lift seen from the front at night, for horror and waiting scenes.", "tags", "place, lift, corridor, night");
        eq(ItemDetailsValidator.problem("POST", up, good), null);
        eq(ItemDetailsValidator.problem("GET", up, Map.of()), null);
        eq(ItemDetailsValidator.problem("POST", List.of("projects", "p", "picture"), Map.of()), null, "only the Catalog's items");
        String none = ItemDetailsValidator.problem("POST", up, Map.of());
        check(none.contains("no name") && none.contains("no description") && none.contains("no tags") && none.contains("media.md"), "everything missing is said at once, with how to write it", none);
        for (String n : List.of("LSw_dl", "scene3", "lift.png")) check(ItemDetailsValidator.problem("POST", up, with(good, "name", n)).contains("file name"), n);
        check(ItemDetailsValidator.problem("POST", up, with(good, "description", "Night Show: lift")).contains("too short"));
        check(ItemDetailsValidator.problem("POST", up, with(good, "tags", "thing, claude generated, uploaded, picture")).contains("at least 4 tags"), "source tags don't count");
        check(ItemDetailsValidator.problem("POST", up, with(good, "tags", "lift, corridor, night, metal")).contains("first tag"));
        eq(ItemDetailsValidator.problem("POST", sound, with(good, "tags", "lift, bell, ding, arrival")), null, "a sound has no kind tag");
        eq(ItemDetailsValidator.problem("POST", look, Util.obj("name", "Lamp off", "description", "Almost dark.", "tags", "dark")), null, "a variant needs less");
        check(ItemDetailsValidator.problem("POST", look, Util.obj("name", "Lamp off")).contains("no description"));
        check(ItemDetailsValidator.problem("POST", List.of("images", "img-1"), Util.obj("description", "")).startsWith("Not changed"), "details aren't taken away");
        eq(ItemDetailsValidator.problem("POST", List.of("images", "img-1"), Util.obj("name", "Any name")), null);
    }

    private static Map<String, Object> with(Map<String, Object> m, String key, Object v) { Map<String, Object> out = new java.util.LinkedHashMap<>(m); out.put(key, v); return out; }
}
