package pixelstudios.addons.autopilot.tools;

import pixelstudios.addons.AddOns;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-16, the owner: "if some addons are absent for a user, the auto pilot will be able to handle those scenarios for all
 * addons right?") Some of Auto-pilot's tools work through another add-on's routes or page parts. Auto-pilot never imports
 * those add-ons (separate add-ons stay independent); it asks core's {@link AddOns#has}. A route tool whose route another
 * add-on serves isn't offered while that add-on is off or missing; a group that works only through other add-ons counts as
 * not installed while none of them is on (load_tools and the Permissions tab then name the add-on it needs). A call that
 * still reaches a missing route gets AutopilotTools.api's contact-the-administrator answer, and the 3D page jobs say the same.
 */
final class AutopilotAddOnNeeds {
    private AutopilotAddOnNeeds() {}

    /** A route's first path segments → the add-on that serves them (the longest match wins). */
    static final Map<String, String> ROUTES = Map.ofEntries(
            Map.entry("drawing-desk", "drawing-desk"), Map.entry("voice-studio", "voice-studio"), Map.entry("film-editor", "film-editor"),
            Map.entry("cover-maker", "cover-maker"), Map.entry("studio-packs", "studio-packs"), Map.entry("dev-test-studio", "dev-test-studio"),
            Map.entry("watermarks", "watermarks"), Map.entry("3d-characters", "3d-characters"), Map.entry("3d-player", "3d-player"),
            Map.entry("local-models", "locally-hosted-models"), Map.entry("publish", "publishing"), Map.entry("openverse/images", "openverse-pictures"),
            Map.entry("openverse", "openverse-sounds"), Map.entry("commons", "wikimedia-commons-pictures"),
            Map.entry("nasa", "nasa-api"), Map.entry("audio-bridge", "audio-bridge"));

    /** Groups that work only through other add-ons: any one of these makes the group usable. */
    static final Map<String, List<String>> GROUPS = Map.of(
            "film", List.of("film-editor"), "watermarks", List.of("watermarks"), "characters3d", List.of("3d-characters"),
            "props3d", List.of("prop-maker", "sculta-prop-maker", "movement-maker", "basic-world", "3d-scenes"), "look3d", List.of("3d-player"), "blocky", List.of("blocky-world"),
            "localmodels", List.of("locally-hosted-models"), "packs", List.of("studio-packs"), "testing", List.of("dev-test-studio"));

    /** Names the owner knows the add-ons by. */
    static final Map<String, String> NAMES = Map.ofEntries(
            Map.entry("drawing-desk", "Drawing desk"), Map.entry("voice-studio", "Voice studio"), Map.entry("film-editor", "Film editor"),
            Map.entry("watermarks", "Watermarks"), Map.entry("3d-characters", "3D characters"), Map.entry("3d-player", "3D player"),
            Map.entry("blocky-world", "Blocky world maker"), Map.entry("basic-world", "World maker"), Map.entry("3d-scenes", "3D scene maker"), Map.entry("cover-maker", "Cover maker"), Map.entry("studio-packs", "Studio packs"), Map.entry("dev-test-studio", "Dev test studio"), Map.entry("prop-maker", "Prop maker"), Map.entry("sculta-prop-maker", "Sculta prop maker"), Map.entry("movement-maker", "Movement maker"),
            Map.entry("locally-hosted-models", "Locally hosted models"), Map.entry("publishing", "Publishing"),
            Map.entry("openverse-pictures", "Openverse pictures"), Map.entry("openverse-sounds", "Openverse sounds"),
            Map.entry("wikimedia-commons-pictures", "Wikimedia Commons pictures"),
            Map.entry("nasa-api", "NASA library"), Map.entry("audio-bridge", "Audio bridge"));

    /** The add-on a route needs (null when core or Auto-pilot itself serves it). */
    static String routeNeeds(String path) {
        String p = path;
        int q = p.indexOf('?');
        if (q >= 0) p = p.substring(0, q);
        String best = null;
        for (String k : ROUTES.keySet()) if ((p.equals(k) || p.startsWith(k + "/")) && (best == null || k.length() > best.length())) best = k;
        return best == null ? null : ROUTES.get(best);
    }

    /** Whether a tool can work here: its route's add-on (a route tool) is on. */
    static boolean usable(AutopilotTools.Part part, AutopilotTools.Tool t) {
        if (part.needs() != null && !AddOns.has(part.needs())) return false;
        if (!(part instanceof AutopilotTools.RoutePart rp)) return true;
        for (AutopilotTools.RouteTool r : rp.routes()) if (r.tool() == t) { String id = routeNeeds(r.path()); return id == null || AddOns.has(id); }
        return true;
    }

    /** Whether a group's add-ons are there (true for a group that needs none). */
    static boolean groupUsable(String group) {
        List<String> ids = GROUPS.get(group);
        if (ids == null) return true;
        for (String id : ids) if (AddOns.has(id)) return true;
        return false;
    }

    /** "the Film editor add-on" / "the Prop maker, Sculta prop maker or Movement maker add-on", or "" when nothing is missing. */
    static String missingFor(String group) {
        if (groupUsable(group)) return "";
        List<String> names = new ArrayList<>();
        for (String id : GROUPS.get(group)) names.add(NAMES.getOrDefault(id, id));
        String last = names.remove(names.size() - 1);
        return "the " + (names.isEmpty() ? last : String.join(", ", names) + " or " + last) + " add-on";
    }
}
