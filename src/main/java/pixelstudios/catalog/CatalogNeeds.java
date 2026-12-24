package pixelstudios.catalog;

import pixelstudios.catalog.api.CardGeneration;
import java.util.Map;
import java.util.function.Consumer;

/** What the Catalog needs from other packages; app.Main fills it in before anything runs. */
public final class CatalogNeeds {
    private CatalogNeeds() {}

    private static CardGeneration generation;

    public static void use(CardGeneration cards) { generation = cards; }

    public static CardGeneration generation() { return generation; }

    private static Consumer<Map<String, Object>> templateSaver = t -> { }, blockSaver = b -> { };

    /** How one of the owner's templates and blocks is written to its file (theirs to know where). */
    public static void useTemplates(Consumer<Map<String, Object>> template, Consumer<Map<String, Object>> block) { templateSaver = template; blockSaver = block; }

    static void saveTemplate(Map<String, Object> template) { templateSaver.accept(template); }

    static void saveBlock(Map<String, Object> block) { blockSaver.accept(block); }
}
