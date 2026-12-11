package pixelstudios.addons.filmeditor.dao;

import pixelstudios.videos.api.VideoFiles;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.dao.UserData;
import pixelstudios.config.Config;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Where the film editor's files are, and reading and writing its edit lists. */
public final class FilmDao {
    private FilmDao() {}

    public static Path home() { return Config.ud().resolve("film-editor"); }
    public static Path space(String key) { return home().resolve(key); }   // a project's folder, or "video-<rid>" for a studio video's files
    public static Path media(String space) { return space(space).resolve("media"); }
    public static Path frames(String space) { return space(space).resolve("frames"); }
    public static Path exports(String space) { return space(space).resolve("exports"); }
    public static Path projectFile(String id) { return space(id).resolve("project.json"); }
    public static Path reelDoc(Map<String, Object> reel) { return VideoFiles.get().dir(reel).resolve("post-production.json"); }
    public static Path reelPieces(Map<String, Object> reel) { return VideoFiles.get().dir(reel).resolve("post-production"); }
    public static String url(Path f) { return "user-data/" + UserData.relative(f); }

    public static Map<String, Object> read(Path f) { return StoreFiles.readJson(f); }
    public static void write(Path f, Map<String, Object> doc) { StoreFiles.writeJson(f, doc); }

    /** The folders of its own projects (fp-…), as the disk lists them. */
    public static List<Path> projectDirs() throws IOException {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(home())) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(home(), "fp-*")) {
            for (Path d : ds) out.add(d);
        }
        return out;
    }
}
