package pixelstudios.catalog;

import pixelstudios.ai.api.CardGeneration;

/** What the Catalog needs from other packages; app.Main fills it in before anything runs. */
public final class CatalogNeeds {
    private CatalogNeeds() {}

    public static CardGeneration generation;
}
