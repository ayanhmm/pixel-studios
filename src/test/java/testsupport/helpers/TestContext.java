package testsupport.helpers;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** What the groups share: the test studio's folders and videos, and what earlier groups left for later ones. */
public final class TestContext {
    /** The test studio's user-data folder. */
    public final Path data;
    /** A folder the watcher tests add. */
    public final Path extraWatch;
    /** Two ready test videos: "tall" (720x1280, with sound) and "wide" (1280x720, silent), 3 s each. */
    public final Path tall, wide;
    /** What one group hands to a later one (ig_main, yt_main, vertical_reel, landscape_reel, rv_ig, glb3d). */
    public final Map<String, Object> kept = new LinkedHashMap<>();

    public TestContext(Path data, Path extraWatch, Path tall, Path wide) {
        this.data = data;
        this.extraWatch = extraWatch;
        this.tall = tall;
        this.wide = wide;
    }

    public Path video(String name) { return name.equals("tall") ? tall : name.equals("wide") ? wide : null; }

    /** The temporary folder of this run (data's parent). */
    public Path tmp() { return data.getParent(); }

    public String str(String key) { return (String) kept.get(key); }
}
