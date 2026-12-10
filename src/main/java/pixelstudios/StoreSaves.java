package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

/** Saving projects, videos and clips. */
public final class StoreSaves {
    // ------------------------------------------------------------ saving
    public static void saveProject(Map<String, Object> p) { StoreFiles.writeJson(Store.projectPath(U.str(p, "id")), p); }

    public static void saveScript(Map<String, Object> reel) { StoreFiles.writeText(Store.reelDir(reel).resolve("script.md"), U.str(reel, "script")); }

    public static void saveReel(Map<String, Object> reel) {
        for (Map<String, Object> c : ClipNames.fill(reel)) saveClip(reel, c);   // (2026-12-08) a new clip keeps a name of its own: moving it never renames it
        Map<String, Object> body = new LinkedHashMap<>();
        reel.forEach((k, v) -> { if (!List.of("clips", "folder", "script", "publish", "damaged_clips").contains(k)) body.put(k, v); });
        List<Object> order = new ArrayList<>();
        for (Map<String, Object> c : U.maps(reel.get("clips"))) order.add(c.get("id"));
        for (Object d : U.list(reel.get("damaged_clips"))) if (!order.contains(d)) order.add(d);   // scenes whose file couldn't be read (2026-12-02)
        body.put("clip_order", order);
        StoreFiles.writeJson(Store.reelDir(reel).resolve("reel.json"), body);
    }

    public static void saveClip(Map<String, Object> reel, Map<String, Object> clip) {
        if (U.str(clip, "name").isBlank()) for (Map<String, Object> c : ClipNames.fill(reel)) if (c != clip) StoreFiles.writeJson(Store.clipPath(reel, U.str(c, "id")), c);   // (2026-12-08) never left unnamed
        StoreFiles.writeJson(Store.clipPath(reel, U.str(clip, "id")), clip);
    }

    public static void savePublish(Map<String, Object> reel, String platform, String accountId) {
        StoreFiles.writeJson(Store.publishPath(reel, platform, accountId), U.map(U.map(U.map(reel.get("publish")).get(platform)).get(accountId)));
    }

    /** First run: create user-data/ with the example projects. */
    public static void seedDefaults() throws IOException {
        Path styles = Store.ud().resolve("styles"), projects = Store.ud().resolve("projects");
        if (Files.isDirectory(styles) && !Files.exists(projects) && !Files.exists(Layout.dir("projects"))) Files.move(styles, projects);   // "styles" were renamed "projects"
        Layout.migrate();   // an older user-data/ moves into folders (settings, work, branding, media, catalog)
        if (Config.tool()) {   // one tool on its own: its settings only; its own folders are made when it saves
            if (!Files.exists(Store.settingsPath())) StoreFiles.writeJson(Store.settingsPath(), Store.DEFAULT_SETTINGS);
            return;
        }
        for (String d : List.of("projects", "sites", "reels", "downloads", "versions", "images", "ideas")) Files.createDirectories(Layout.dir(d));
        if (!Files.exists(Store.settingsPath())) StoreFiles.writeJson(Store.settingsPath(), Store.DEFAULT_SETTINGS);
        // examples in Captions & hashtags, once (removing them doesn't bring them back)
        Map<String, Object> st = U.clean(StoreFiles.readJson(Store.settingsPath(), Map.of()));
        if (!U.truthy(st, "library_examples")) {
            for (Object o : U.list(U.map(StoreFiles.readJson(Config.DEFAULTS.resolve("library.json"), Map.of())).get("items"))) {
                Map<String, Object> x = new LinkedHashMap<>(U.map(o));
                Path f = Layout.dir("library").resolve(U.str(x, "id") + ".json");
                if (Files.exists(f)) continue;
                x.put("demo", true);
                x.put("created", U.stamp());
                StoreFiles.writeJson(f, x);
            }
            st.put("library_examples", true);
            StoreFiles.writeJson(Store.settingsPath(), st);
        }
        // example projects, once, and only into an empty projects folder (code review 2026-12-02 #1: this used to
        // look in the old user-data/projects/, find nothing, and write the examples over the owner's on every start)
        if (!U.truthy(st, "project_examples")) {
            if (StoreLoader.sortedJson(Layout.dir("projects")).isEmpty()) {
                for (Path f : StoreLoader.sortedJson(Config.DEFAULTS.resolve("projects"))) {
                    Map<String, Object> p = StoreFiles.readJson(f);
                    if (p != null) StoreFiles.writeJson(Store.projectPath(U.str(p, "id")), U.clean(p));
                }
            }
            st.put("project_examples", true);
            StoreFiles.writeJson(Store.settingsPath(), st);
        }
    }
}
