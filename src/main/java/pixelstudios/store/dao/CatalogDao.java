package pixelstudios.store.dao;

import pixelstudios.store.Layout;
import java.nio.file.Path;

/** Where what is in the Catalog is saved: each entry's own file, and the pictures and sounds themselves. */
public final class CatalogDao {
    private CatalogDao() {}

    public static Path videosDir() { return Layout.dir("videos"); }

    public static Path videoFile(String id) { return videosDir().resolve(id + ".json"); }

    public static Path videoFiles() { return videosDir().resolve("files"); }

    /** A library of cards of one kind (instructions, creation styles, guides). */
    public static Path cards(String kind) { return Layout.dir(kind); }

    public static Path audioDir() { return Layout.dir("audio"); }

    public static Path audioFile(String id) { return audioDir().resolve(id + ".json"); }

    /** The sound files themselves. */
    public static Path audioFiles() { return audioDir().resolve("files"); }

    public static Path imageEntriesDir() { return Layout.dir("image-library"); }

    public static Path imageEntryFile(String id) { return imageEntriesDir().resolve(id + ".json"); }

    /** Every picture file is somewhere under this. */
    public static Path picturesDir() { return Layout.dir("images"); }

    /** The pictures of one use: projects, thumbs, a project's own… */
    public static Path pictures(String use) { return picturesDir().resolve(use); }

    public static Path libraryPictures() { return pictures("library"); }

    /** Pictures as they were before a crop or an edit. */
    public static Path originals() { return pictures("originals"); }

    public static Path thumbs() { return pictures("thumbs"); }

    /** Saved LottieFiles animations. */
    public static Path lottie() { return pictures("lottie"); }

    /** A file about the Catalog as a whole, beside the pictures folder (the picture index, the owner's tabs). */
    public static Path catalogFile(String name) { return picturesDir().getParent().resolve(name); }

    public static Path watermarksDir() { return Layout.dir("watermarks"); }

    public static Path watermarkFile(String id) { return watermarksDir().resolve(id + ".json"); }

    public static Path watermarkFoldersFile() { return Layout.dir("watermark-folders.json"); }

    /** The caption and hashtag library. */
    public static Path captionsDir() { return Layout.dir("library"); }

    public static Path captionFile(String id) { return captionsDir().resolve(id + ".json"); }
}
