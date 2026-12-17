package pixelstudios.store;

import pixelstudios.util.Log;
import pixelstudios.util.Keys;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** (2026-12-08, owner: "clip rearranging renames the default names of clips: do not rename those clips ever unless the
 *  writer does that manually") Every clip keeps a saved name. A clip without one gets the label it shows at that moment
 *  ("Clip 3" at the third place) when no other clip has it, else the next free number; moving clips never changes a name.
 *  Clips made before this got their label then written in once, at start (marker work/migrations/clip-names-2026-12-08.done). */
public final class ClipNames {
    private ClipNames() {}

    /** Names the unnamed clips of a video; the clips it named (to save). Under Store.LOCK. */
    public static List<Map<String, Object>> fill(Map<String, Object> reel) {
        List<Map<String, Object>> clips = Util.maps(reel.get(Keys.CLIPS)), named = new java.util.ArrayList<>();
        Set<String> taken = new HashSet<>();
        int max = 0;
        for (Map<String, Object> c : clips) {
            String n = Util.str(c, Keys.NAME).strip();
            if (n.isEmpty()) continue;
            taken.add(n.toLowerCase(java.util.Locale.ROOT));
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)clip (\\d{1,6})").matcher(n);
            if (m.matches()) max = Math.max(max, Integer.parseInt(m.group(1)));
        }
        for (int i = 0; i < clips.size(); i++) {
            Map<String, Object> c = clips.get(i);
            if (!Util.str(c, Keys.NAME).isBlank()) continue;
            String n = "Clip " + (i + 1);
            if (taken.contains(n.toLowerCase(java.util.Locale.ROOT))) n = "Clip " + (max + 1);
            while (taken.contains(n.toLowerCase(java.util.Locale.ROOT))) n = "Clip " + (++max + 1);
            taken.add(n.toLowerCase(java.util.Locale.ROOT));
            max = Math.max(max, Integer.parseInt(n.substring(5)));
            c.put(Keys.NAME, n);
            named.add(c);
        }
        return named;
    }

    private static Path marker() { return Config.ud().resolve("work").resolve("migrations").resolve("clip-names-2026-12-08.done"); }

    /** Once: every video's unnamed clips get the label they show now, written in. */
    public static void migrate() {
        if (Files.exists(marker())) return;
        int n = 0;
        for (Map<String, Object> reel : new java.util.ArrayList<>(Store.REELS.values())) {
            List<Map<String, Object>> named = fill(reel);
            for (Map<String, Object> c : named) StoreSaves.saveClip(reel, c);
            n += named.size();
        }
        try {
            Files.createDirectories(marker().getParent());
            Files.writeString(marker(), "Unnamed clips given the label they showed (" + n + " clips), " + Util.stamp() + "\n");
        } catch (java.io.IOException e) { Log.warn("Clip names: " + e.getMessage()); }
        if (n > 0) Log.info("Clip names: " + n + " unnamed clips now keep the name they showed.");
    }
}
