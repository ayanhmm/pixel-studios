package pixelstudios.config;

import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads sites/&lt;category&gt;/&lt;id&gt;.json: one built-in site each. */
final class SiteConfigReader {
    private SiteConfigReader() {}

    /** A site's file: the site, its place in the list, and its default limit, watermarks, usage notes and logo (null or "" when it says none). */
    record Entry(Site site, long order, Map<String, Object> limits, Map<String, Object> watermarks, String usageNotes, String logo) {}

    private static final List<String> FIELDS = List.of("id", "name", "url", "description", "freePlan", "notes", "plan", "domains", "order",
            "kind", "type", "media", "testUrl", "testBody", "status", "checkedOn", "limits", "watermarks", "usageNotes", "logo");
    private static final List<String> PERIODS = List.of("hour", "day", "week", "month");

    /** The sites of one configs folder, by their "order" (sites with the same one, or none, by their file's path). */
    static List<Entry> read(ConfigSource src, String owner) {
        Map<String, String> fileOf = new LinkedHashMap<>();
        List<Entry> out = new ArrayList<>();
        for (ConfigEntry c : src.all(owner, "sites")) {
            String where = c.from();
            Entry e = entry(ConfigObject.of(c.value(), where), c.id());
            String other = fileOf.put(e.site().id(), where);
            if (other != null) throw new ConfigException(where + ": \"id\" " + e.site().id() + " is already used by " + other);
            out.add(e);
        }
        out.sort(Comparator.comparingLong(Entry::order));   // stable: ties stay in path order
        return out;
    }

    private static Entry entry(ConfigObject o, String fileId) {
        o.only(FIELDS);
        if (o.has("description") && o.has("freePlan")) throw o.bad("freePlan", "and \"description\" are the same text: keep one");
        Site site = new Site(o.required("id"), o.required("name"), o.required("url"), o.text(o.has("freePlan") ? "freePlan" : "description"),
                o.text("plan").isEmpty() ? "free + paid" : o.text("plan"), Util.splitDomains(String.join(",", o.texts("domains"))),
                o.required("kind"), o.text("type").isEmpty() ? "website" : o.text("type"),
                o.has("media") ? o.texts("media") : null, o.text("testUrl"), o.text("testBody"));
        SiteValidator.check(site, fileId, o);
        for (String note : List.of("notes", "status", "checkedOn")) o.text(note);   // for the reader: only checked to be text
        String logo = o.text("logo");   // (2027-01-02) its picture, by a short name (connections.Logos finds the file)
        if (!logo.isEmpty() && !logo.matches("[a-z0-9-]+")) throw o.bad("logo", "is a short name: small letters, numbers and dashes (the picture's file name without .png)");
        return new Entry(site, o.number("order", Long.MAX_VALUE), limits(o.object("limits")), watermarks(o.object("watermarks")), String.join("\n", o.texts("usageNotes")), logo);
    }

    private static Map<String, Object> limits(ConfigObject l) {
        if (l == null) return null;
        l.only(List.of("count", "per", "note"));
        if (!l.has("count") || l.number("count", 0) < 0) throw l.bad("count", "must be 0 (no limit) or more");
        if (!PERIODS.contains(l.text("per"))) throw l.bad("per", "must be one of: " + String.join(", ", PERIODS));
        l.text("note");
        return l.map();
    }

    private static Map<String, Object> watermarks(ConfigObject w) {
        if (w == null) return null;
        w.only(List.of("areas", "note", "times", "times_note"));
        for (String list : List.of("areas", "times")) if (w.has(list) && !(w.map().get(list) instanceof List<?>)) throw w.bad(list, "must be a list [ … ]");
        w.text("note");
        w.text("times_note");
        return w.map();
    }
}
