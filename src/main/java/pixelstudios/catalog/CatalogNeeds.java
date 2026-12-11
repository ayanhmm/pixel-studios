package pixelstudios.catalog;

import pixelstudios.catalog.api.CardGeneration;

/** What the Catalog needs from other packages; app.Main fills it in before anything runs. */
public final class CatalogNeeds {
    private CatalogNeeds() {}

    private static CardGeneration generation;

    public static void use(CardGeneration cards) { generation = cards; }

    public static CardGeneration generation() { return generation; }
}
