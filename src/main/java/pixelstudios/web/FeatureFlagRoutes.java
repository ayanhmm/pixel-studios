package pixelstudios.web;

import pixelstudios.addons.AddOns;
import pixelstudios.config.AddOnFolders;
import pixelstudios.config.Config;
import pixelstudios.config.FeatureFlags;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Site Settings → Feature flags (2026-12-21, owner): GET /api/feature-flags lists every add-on folder (and the features inside
 * add-ons, which are add-ons in a "user-accessible-…" folder), each with whether it is on now, whether it will be on at the next
 * start, and why it can't be switched (marked false in configs/features/feature-flags.json, or turned off in server.json's
 * "addons"); add-ons the file names that aren't installed are listed as off for good. POST /api/feature-flags {id, on} saves the
 * person's switch for one add-on (user-data/settings/feature-flags.json); (2026-12-24, owner) it applies at once: every add-on the
 * file allows is built at start and {@link AddOns#refresh} turns each on or off, so off is as if its folder weren't there; the
 * pages on screen change when reloaded (the settings panel offers a Reload bar).
 * <p>
 * (2026-12-24) Built-in features ({@link FeatureFlags#BUILT_IN}, today Developer tools) are listed too, under "features": off for
 * good unless the file's "features" section says true; when it does, the same POST switches them for the person, at the next start.
 */
public final class FeatureFlagRoutes {
    private FeatureFlagRoutes() {}

    public static Response route(Request q) throws IOException {
        if (q.parts().size() != 1 || !q.parts().get(0).equals("feature-flags")) return null;
        if (q.method().equals("GET")) return Response.ok(state());
        if (!q.method().equals("POST")) return null;
        String id = Util.str(q.body(), "id");
        if (!q.body().containsKey("on") || !(q.body().get("on") instanceof Boolean)) return Response.err(400, "Say on: true or false.");
        boolean on = (Boolean) q.body().get("on");
        if (FeatureFlags.BUILT_IN.containsKey(id)) {   // (2026-12-24) a built-in feature: the administrator's word first, then the person's
            if (on && AddOnFolders.flags().featureLocked(id)) return Response.err(400, FeatureFlags.BUILT_IN.get(id) + " is turned off for this studio in feature-flags.json, so it can't be turned on here. Ask the administrator.");
            saveUserSwitch(id, on);
            return Response.ok(state());
        }
        AddOnFolders.Entry e = AddOnFolders.every(AddOnFolders.dir()).stream().filter(x -> x.id().equals(id)).findFirst().orElse(null);
        if (e == null) return Response.err(404, "There is no add-on " + id + " here, so it stays off.");
        FeatureFlags start = AddOnFolders.flags();
        if (on && start.locked(e.chain())) return Response.err(400, e.name() + " is turned off for this studio in feature-flags.json, so it can't be turned on here. Ask the administrator.");
        if (on && !AddOnFolders.switches().on(e.chain())) return Response.err(400, e.name() + " is turned off for this studio in server.json (\"addons\"), so it can't be turned on here. Ask the administrator.");
        saveUserSwitch(id, on);
        return Response.ok(state());
    }

    private static synchronized void saveUserSwitch(String id, boolean on) throws IOException {
        Set<String> off = new LinkedHashSet<>(FeatureFlags.readUser(Config.ud()));
        if (on) off.remove(id); else off.add(id);
        FeatureFlags.saveUser(Config.ud(), off);
        AddOns.refresh();   // (2026-12-24, owner) takes effect now, not at the next start
    }

    /** (2026-12-24) The built-in features that are on now (the file allows them and the person hasn't switched them off): id → on (the page reads it as S.config.features). */
    static Map<String, Object> featuresNow() {
        FeatureFlags now = AddOnFolders.flagsNow();
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        for (String id : new java.util.TreeSet<>(FeatureFlags.BUILT_IN.keySet())) out.put(id, now.featureOn(id));
        return out;
    }

    /** The add-ons this run left out because the person switched them (or an add-on they sit inside) off, and that the file
     *  doesn't lock: the page tells them it's their own switch, not the administrator's (worked out each time: a switch applies at once). */
    static List<String> offByYou() {
        FeatureFlags start = AddOnFolders.flagsNow();
        List<String> out = new ArrayList<>();
        if (!start.userOff().isEmpty())
            for (AddOnFolders.Entry e : AddOnFolders.every(AddOnFolders.dir()))
                if (!start.locked(e.chain()) && e.chain().stream().anyMatch(start.userOff()::contains)) out.add(e.id());
        return List.copyOf(out);
    }

    /** Every add-on with its state now and at the next start. */
    static Map<String, Object> state() {
        FeatureFlags start = AddOnFolders.flags(), next = AddOnFolders.flagsNow();   // (2026-12-24) a switch applies at once: "now" and "next" agree
        List<Map<String, Object>> rows = new ArrayList<>();
        Set<String> present = new LinkedHashSet<>();
        boolean restart = false;
        for (AddOnFolders.Entry e : AddOnFolders.every(AddOnFolders.dir())) {
            present.add(e.id());
            boolean locked = start.locked(e.chain()), installOff = !AddOnFolders.switches().on(e.chain());
            boolean onNow = AddOns.ON.containsKey(e.id()), onNext = !installOff && next.on(e.chain());
            restart |= onNow != onNext;
            rows.add(Util.obj("id", e.id(), "name", e.name(), "parent", e.chain().size() > 1 ? e.chain().get(e.chain().size() - 2) : "",
                    "depth", e.chain().size() - 1, "present", true, "locked", locked, "install_off", installOff,
                    "user_off", next.userOff().contains(e.id()), "on_now", onNow, "on_next", onNext));
        }
        for (Map.Entry<String, Boolean> l : start.listedAll().entrySet())   // named in the file but not installed: off for good
            if (!present.contains(l.getKey()))
                rows.add(Util.obj("id", l.getKey(), "name", l.getKey(), "parent", "", "depth", 0, "present", false, "locked", true,
                        "install_off", false, "user_off", false, "on_now", false, "on_next", false));
        List<Map<String, Object>> features = new ArrayList<>();
        for (String id : new java.util.TreeSet<>(FeatureFlags.BUILT_IN.keySet())) {
            boolean onNow = next.featureOn(id), onNext = onNow;
            restart |= onNow != onNext;
            features.add(Util.obj("id", id, "name", FeatureFlags.BUILT_IN.get(id), "locked", start.featureLocked(id),
                    "user_off", next.userOff().contains(id), "on_now", onNow, "on_next", onNext));
        }
        return Util.obj("addons", rows, "features", features, "restart", restart);
    }
}
