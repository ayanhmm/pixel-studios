package pixelstudios.catalog;

import pixelstudios.util.Util;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests (2026-12-29, the owner: "enable/disable alerts or add alerts of his own"): what is kept on an item, and how the alerts the
 * studio finds are sorted into on and off. The pages are checked in src/test/frontend/selftest/platform-fixes-2.js and warnings.js.
 */
public final class AlertsTest {
    private AlertsTest() {}

    private static Map<String, Object> saved(Object alerts) {
        Map<String, Object> item = new LinkedHashMap<>(), body = new LinkedHashMap<>();
        body.put("alerts", alerts);
        Alerts.apply(item, body);
        return item;
    }

    private static List<String> kinds(List<Map<String, Object>> ws) { return ws.stream().map(w -> Util.str(w, "kind")).toList(); }

    public static void run() {
        // refused: another key, an own alert with no words, too long, not a list of names
        check(Alerts.error(null) == null && Alerts.error(Util.obj("off", List.of("Cover"))) == null, "fine");
        check(Alerts.error(Util.obj("foo", 1)) != null && Alerts.error("off") != null, "another shape");
        check(Alerts.error(Util.obj("own", List.of(Util.obj("text", " ")))) != null && Alerts.error(Util.obj("own", List.of(Util.obj("text", "x".repeat(301))))) != null, "words");
        check(Alerts.error(Util.obj("off", List.of(3))) != null, "names");

        // kept: once each, ids made when missing or the same; nothing to say takes the field off, and so does null
        Map<String, Object> item = saved(Util.obj("off", List.of("A", "A"), "own", List.of(Util.obj("text", " one "), Util.obj("id", "a-1", "text", "two", "off", true))));
        Map<String, Object> kept = Util.map(item.get("alerts"));
        eq(kept.get("off"), List.of("A"));
        List<Map<String, Object>> own = Util.maps(kept.get("own"));
        check(own.size() == 2 && "one".equals(own.get(0).get("text")) && !own.get(0).get("id").equals(own.get(1).get("id")), kept);
        check(saved(Util.obj("off", List.of())).isEmpty() && saved(null).isEmpty(), "nothing kept");
        Alerts.apply(item, Util.obj("name", "x"));
        check(item.containsKey("alerts"), "an edit of something else leaves them");

        // sorted: what is turned off apart, the owner's own that are on after the rest; all off shows none
        List<Map<String, Object>> found = List.of(Util.obj("kind", "A", "text", "a"), Util.obj("kind", "B", "text", "b"));
        Alerts.Split s = Alerts.ofItem(item, found);
        eq(kinds(s.on()), List.of("B", Alerts.OWN_KIND));
        eq(kinds(s.off()), List.of("A"));
        eq(kinds(Alerts.ofItem(new LinkedHashMap<>(), found).on()), List.of("A", "B"));
        Alerts.Split none = Alerts.ofItem(saved(Util.obj("all_off", true, "own", List.of(Util.obj("text", "mine")))), found);
        check(none.on().isEmpty() && none.off().size() == 2, none);
        // a video's: a kind in one scene
        Alerts.Split v = Alerts.split(saved(Util.obj("off", List.of("c1|A"))), List.of(Util.obj("scene_id", "c1", "kind", "A"), Util.obj("scene_id", "c2", "kind", "A")), w -> Util.str(w, "scene_id") + "|" + Util.str(w, "kind"));
        check(v.on().size() == 1 && "c2".equals(v.on().get(0).get("scene_id")) && v.off().size() == 1, v);
        // a sound or video whose file is gone, or whose licence asks for care
        eq(kinds(Alerts.ofFile(Util.obj("file", "media/not-there-" + System.nanoTime() + ".wav", "license_warning", "Not for monetised videos"), "x")), List.of("Missing file", "Licence"));
    }
}
