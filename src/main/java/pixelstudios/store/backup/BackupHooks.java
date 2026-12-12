package pixelstudios.store.backup;

/**
 * What a restore tells the features above store, so store never calls them itself: {@code app} connects these when
 * the studio starts (templates reload, the Catalog's picture index is written again). Until then they do nothing.
 */
public final class BackupHooks {
    private BackupHooks() {}

    private static volatile Runnable templates = () -> {}, images = () -> {};

    /** templatesChanged: your own blocks and templates came back from a backup; imagesAdded: Catalog pictures did. */
    public static void use(Runnable templatesChanged, Runnable imagesAdded) {
        templates = templatesChanged;
        images = imagesAdded;
    }

    static void templatesChanged() { templates.run(); }

    static void imagesAdded() { images.run(); }
}
