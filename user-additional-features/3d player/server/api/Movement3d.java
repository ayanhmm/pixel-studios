package pixelstudios.addons.player3d.api;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** One built-in 3D movement, as the studio lists it: for the player's own and for the add-ons it holds. */
public final class Movement3d {
    private Movement3d() {}

    public static Map<String, Object> m(String id, String name, String description, String when, boolean once, List<Object> steps) {
        Map<String, Object> m = Util.obj(Keys.ID, id, Keys.NAME, name, Keys.DESCRIPTION, description, Keys.TAGS, List.of("3d"), Keys.TYPE, "3d", Keys.BUILTIN, true, Keys.STEPS, steps, Keys.WHEN, when);
        if (once) m.put(Keys.ONCE, true);
        return m;
    }
}
