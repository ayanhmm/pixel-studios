package pixelstudios.config;

import pixelstudios.util.Log;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * (2027-01-02, the owner: "One file per card … One shared loader sets "builtin": true and keeps today's order from an "order"
 * number") The built-in Catalog cards: {@code configs/catalog/<kind>/<id>.json} in the studio's resources, and the same in an
 * add-on's {@code resources/configs/}, read through the storage layer ({@link ConfigSource}) once at start. A file is one card, or,
 * for a set that code once made in a loop, {@code {"cards": [...]}}. Each card gets {@code "builtin": true}; cards are in the order
 * of their {@code "order"} number (the ones without one after, as read: by file name, then a set's own order), which is then taken off, so a card looks as it did. What is
 * wrong (not JSON, no id, an id that isn't the file's name, the same id twice) is named in the log and that card is left out.
 */
public final class CardFiles {
    private CardFiles() {}

    public static final String FOLDER = "catalog";
    private static final String ID = "[A-Za-z0-9][A-Za-z0-9_.-]{0,79}";

    /** The cards by kind, and what was wrong. */
    record Read(Map<String, List<Map<String, Object>>> cards, List<String> problems) {}

    /** One owner's cards added to {@code into}; an id already there (the studio's, or an add-on read before) is kept as it was. */
    static void add(Map<String, List<Map<String, Object>>> into, List<String> problems, ConfigSource src, String owner) {
        Map<String, List<Map<String, Object>>> mine = new LinkedHashMap<>();
        Map<String, Double> order = new LinkedHashMap<>();
        for (ConfigEntry e : src.allReadable(owner, FOLDER, problems)) {
            String rest = e.name().substring(FOLDER.length() + 1);
            int slash = rest.indexOf('/');
            if (slash < 0) { problems.add(e.from() + ": a card's file goes in a folder of its kind (" + FOLDER + "/<kind>/<id>.json)"); continue; }
            String kind = rest.substring(0, slash), file = rest.substring(rest.lastIndexOf('/') + 1);
            List<Object> each = e.value() instanceof Map<?, ?> m && m.get("cards") instanceof List<?> l && m.size() == 1 ? List.copyOf(l) : List.of(e.value());
            boolean set = each.size() != 1 || !(e.value() instanceof Map<?, ?> one) || !one.containsKey("id");
            for (Object o : each) {
                if (!(o instanceof Map<?, ?> m) || !(m.get("id") instanceof String id) || !id.matches(ID)) { problems.add(e.from() + ": a card needs an \"id\" of letters, digits, _ . and -"); continue; }
                if (!set && !id.equals(file)) { problems.add(e.from() + ": the card's id \"" + id + "\" isn't its file's name"); continue; }
                Map<String, Object> card = new LinkedHashMap<>();
                for (Map.Entry<?, ?> x : m.entrySet()) if (!"order".equals(x.getKey())) card.put(String.valueOf(x.getKey()), x.getValue());
                card.put("builtin", true);
                order.put(kind + "/" + id, m.get("order") instanceof Number n ? n.doubleValue() : Double.MAX_VALUE);
                mine.computeIfAbsent(kind, k -> new ArrayList<>()).add(card);
            }
        }
        for (Map.Entry<String, List<Map<String, Object>>> k : mine.entrySet()) {
            List<Map<String, Object>> list = into.computeIfAbsent(k.getKey(), x -> new ArrayList<>());
            Set<String> ids = new HashSet<>();
            for (Map<String, Object> c : list) ids.add(String.valueOf(c.get("id")));
            List<Map<String, Object>> sorted = new ArrayList<>(k.getValue());
            sorted.sort(Comparator.comparingDouble((Map<String, Object> c) -> order.get(k.getKey() + "/" + c.get("id"))));
            for (Map<String, Object> c : sorted) {
                if (ids.add(String.valueOf(c.get("id")))) list.add(java.util.Collections.unmodifiableMap(c));
                else problems.add(FOLDER + "/" + k.getKey() + ": the id \"" + c.get("id") + "\" is there twice" + (owner.isEmpty() ? "" : " (in " + owner + ")") + "; the first is kept");
            }
        }
    }

    /** Says what was wrong, once, at start. */
    static void log(List<String> problems) {
        for (String p : problems) Log.warn("Built-in cards: " + p + "; that card is left out");
    }

    /** The studio's and the add-ons' cards read now, as the studio reads them when it starts (the unit tests). */
    static Read readAll(Path configs) {
        Map<String, List<Map<String, Object>>> cards = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        JsonConfigSource src = new JsonConfigSource(configs, List.of(), AddOnFolders.dir());
        add(cards, problems, src, ConfigSource.STUDIO);
        for (Path folder : AddOnFolders.folders()) add(cards, problems, src, Config.owner(folder));
        return new Read(cards, problems);
    }
}
