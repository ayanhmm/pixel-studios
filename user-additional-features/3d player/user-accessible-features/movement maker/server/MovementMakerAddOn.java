package pixelstudios.addons.player3d.movementmaker;

import pixelstudios.util.Log;
import pixelstudios.util.Keys;
import pixelstudios.addons.player3d.api.Movement3d;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Movements;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The 3D player's Movement maker (2026-12-09): the starter pack of movement clips as built-in 3D movements. The clips
 * (clips/starter-clips.json) were made with BoneDry (MIT) outside the app, fitted onto a built character by this add-on's
 * clip importer and looked at before they were kept; here they are plain keys movements ({@code m3d-clip-…}, tag {@code clip}).
 * A missing or damaged file means no clips; the rest of the movements still load. The maker's form and importer run in the page.
 */
public final class MovementMakerAddOn implements AddOns.Server {
    public MovementMakerAddOn() {}

    @Override public List<Map<String, Object>> movements() {
        Path f = AddOns.folder("movement-maker").resolve("clips").resolve("starter-clips.json");
        List<Map<String, Object>> out = new ArrayList<>();
        try {
            if (!Files.isRegularFile(f)) return out;
            for (Object o : Util.list(Util.map(Json.parse(Files.readString(f))).get(Keys.MOVEMENTS))) {
                Map<String, Object> c = Util.map(o);
                if (!Util.str(c, Keys.ID).startsWith("m3d-clip-") || !(c.get(Keys.STEPS) instanceof List) || Movements.stepsError(c.get(Keys.STEPS)) != null) { Log.warn("Movement maker: a starter clip was left out (" + Util.str(c, Keys.ID) + ")"); continue; }
                Map<String, Object> m = Movement3d.m(Util.str(c, Keys.ID), Util.str(c, Keys.NAME), Util.str(c, Keys.DESCRIPTION), Util.str(c, Keys.WHEN).isEmpty() ? "always" : Util.str(c, Keys.WHEN), Boolean.TRUE.equals(c.get(Keys.ONCE)), Util.list(c.get(Keys.STEPS)));
                m.put(Keys.TAGS, List.of("3d", "clip"));
                out.add(m);
            }
        } catch (IOException | RuntimeException e) { Log.warn("Movement maker: the starter clips couldn't be read: " + e.getMessage()); }
        return out;
    }
}
