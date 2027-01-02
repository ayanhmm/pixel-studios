package pixelstudios.web.catalog;

import testsupport.helpers.Group;

import java.util.Map;

/** The catalog groups. */
public final class CatalogGroups {
    private CatalogGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("catalog_cards", CatalogCardsTests::catalogCards);
        groups.put("generate", GenerateTests::generate);
        groups.put("commons", CommonsTests::commons);
        groups.put("nasa", NasaTests::nasa);
        groups.put("lottie", LottieTests::lottie);
        groups.put("bin", BinTests::bin);
        groups.put("transparency", CommonsTests::transparency);
        groups.put("library_tags", BinTests::libraryTags);
        groups.put("variants", VariantsTests::variants);
        groups.put("variants_migrate", VariantsMigrateTests::variantsMigrate);
        groups.put("pictures", PicturesTests::pictures);
        groups.put("ideas", IdeasTests::ideas);
        groups.put("openverse", OpenverseTests::openverse);
        groups.put("ambientcg", AmbientCgTests::ambientcg);
        groups.put("cremad", CremaDTests::cremad);
        groups.put("svg_images", SvgImagesTests::svgImages);
        groups.put("videos", VideosTests::videos);
        groups.put("sound_suggestions", SoundSuggestionsTests::soundSuggestions);
        groups.put("sound_cues", SoundCuesTests::soundCues);   // (2027-01-02) Catalog → Audio → Sound cues
        groups.put("media_details", MediaDetailsTests::mediaDetails);
        groups.put("rigged_pictures", RiggedPicturesTests::riggedPictures);
        groups.put("movements_catalog", RiggedPicturesTests::movementsCatalog);
        groups.put("bin_sites_and_voices", BinRestoreTests::binSitesAndVoices);
        groups.put("bin_thumbnail", BinRestoreTests::binThumbnail);
        groups.put("bin_video_card", BinRestoreTests::binVideoCard);
        groups.put("bin_replaced_files", BinRestoreTests::binReplacedFiles);
        groups.put("delete_in_use", DeletingTests::deleteInUse);
        groups.put("delete_while_processing", DeletingTests::deleteWhileProcessing);
        groups.put("idea_bin_name", DeletingTests::ideaBinName);
        groups.put("search_sources", SearchSourcesChecks::searchSources);
        groups.put("accuracy_filter", AccuracyFilterTests::accuracyFilter);
        groups.put("media_find", MediaFindTests::mediaFind);   // (2026-12-28) the paged search of pictures and sounds
        groups.put("queues", QueueTests::queues);   // (2026-12-29) card pictures in their connection's line
        groups.put("cutout_clean", CutoutCleanTests::cutoutClean);   // (2026-12-29) a cut-out cleaned up after removal
    }
}
