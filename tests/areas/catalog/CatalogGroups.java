package areas.catalog;

import helpers.Group;

import java.util.Map;

/** The catalog groups. */
public final class CatalogGroups {
    private CatalogGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("generate", GenerateTests::generate);
        groups.put("commons", CommonsTests::commons);
        groups.put("lottie", LottieTests::lottie);
        groups.put("bin", BinTests::bin);
        groups.put("transparency", CommonsTests::transparency);
        groups.put("library_tags", BinTests::libraryTags);
        groups.put("variants", VariantsTests::variants);
        groups.put("variants_migrate", VariantsMigrateTests::variantsMigrate);
        groups.put("pictures", PicturesTests::pictures);
        groups.put("ideas", IdeasTests::ideas);
        groups.put("openverse", OpenverseTests::openverse);
        groups.put("svg_images", SvgImagesTests::svgImages);
        groups.put("videos", VideosTests::videos);
        groups.put("media_details", MediaDetailsTests::mediaDetails);
    }
}
