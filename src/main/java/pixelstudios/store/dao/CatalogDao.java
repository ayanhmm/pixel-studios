package pixelstudios.store.dao;

import pixelstudios.store.Layout;
import java.nio.file.Path;

/** Where what is in the Catalog is saved: each entry's own file, and the pictures and sounds themselves. */
public final class CatalogDao {
    private CatalogDao() {}

    /** Catalog → Videos, one entry per video. */
    public static final EntryFolder VIDEOS = EntryFolder.at("videos");
    /** Catalog → Audio, one entry per sound. */
    public static final EntryFolder AUDIO = EntryFolder.at("audio");
    /** Catalog → Images, one entry per picture. */
    public static final EntryFolder IMAGE_ENTRIES = EntryFolder.at("image-library");
    public static final EntryFolder WATERMARKS = EntryFolder.at("watermarks");

    public static Path videosDir() { return VIDEOS.dir(); }

    public static Path videoFile(String id) { return VIDEOS.file(id); }

    public static Path videoFiles() { return videosDir().resolve("files"); }

    /** A library of cards of one kind (instructions, creation styles, guides). */
    public static Path cards(String kind) { return Layout.dir(kind); }

    public static Path audioDir() { return AUDIO.dir(); }

    public static Path audioFile(String id) { return AUDIO.file(id); }

    /** The sound files themselves. */
    public static Path audioFiles() { return audioDir().resolve("files"); }

    public static Path imageEntriesDir() { return IMAGE_ENTRIES.dir(); }

    public static Path imageEntryFile(String id) { return IMAGE_ENTRIES.file(id); }

    /** Every picture file is somewhere under this. */
    public static Path picturesDir() { return Layout.dir("images"); }

    /** The pictures of one use: projects, thumbs, a project's own… */
    public static Path pictures(String use) { return picturesDir().resolve(use); }

    public static Path libraryPictures() { return pictures("library"); }

    /** Pictures as they were before a crop or an edit. */
    public static Path originals() { return pictures("originals"); }

    /** Saved LottieFiles animations. */
    public static Path lottie() { return pictures("lottie"); }

    /** A file about the Catalog as a whole, beside the pictures folder (the picture index, the owner's tabs). */
    public static Path catalogFile(String name) { return picturesDir().getParent().resolve(name); }

    public static Path watermarksDir() { return WATERMARKS.dir(); }

    public static Path watermarkFile(String id) { return WATERMARKS.file(id); }

    public static Path watermarkFoldersFile() { return Layout.dir("watermark-folders.json"); }
}
