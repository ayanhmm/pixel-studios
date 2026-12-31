package pixelstudios.search;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.IndexSource;
import pixelstudios.addons.IndexSource.Field;
import pixelstudios.addons.IndexSource.Item;
import pixelstudios.catalog.Aspects;
import pixelstudios.catalog.CatalogSearch;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Deliveries;
import pixelstudios.catalog.VoiceSamples;
import pixelstudios.catalog.Poses;
import pixelstudios.instructions.Guides;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.search.api.SearchKeys;
import pixelstudios.store.Store;
import pixelstudios.templates.Templates;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Everything the studio can search (2026-12-16, owner: "index project details, video details, all other elements of
 * catalog like movements, the user's instructions, creation styles, guides, readymades for drawing desk, and whatever
 * else"): the studio's own sources, then the installed add-ons' ({@link AddOns.Indexable}). Each is read as it is now.
 * Which of them the semantic index reads, and which fields, is the owner's choice in Connections → AI agents → Semantic
 * index; a search of a source the index doesn't read goes by words.
 */
public final class SearchSources {
    private SearchSources() {}

    /** The Catalog's own three, which the semantic index read before sources could be chosen. */
    public static final List<String> CATALOG = List.copyOf(CatalogSearch.KINDS);

    private static final Field NAME = new Field(Keys.NAME, "Name", ""), DESCRIPTION = new Field(Keys.DESCRIPTION, "Description", ""),
            ALIASES = new Field(Keys.ALIASES, "Other names", "Also called: "), TAGS = new Field(Keys.TAGS, "Tags", "Tags: "),
            VARIANTS = new Field(Keys.VARIANTS, "Variants", "Variants: ");   // (2026-12-17, owner) a picture's variants: their names, descriptions and tags

    /** Every source: the studio's, then the add-ons'. An add-on source whose id the studio already uses is left out. */
    public static List<IndexSource> all() {
        List<IndexSource> out = new ArrayList<>(core());
        List<String> ids = new ArrayList<>(out.stream().map(IndexSource::id).toList());
        for (IndexSource s : AddOns.addOnSources())
            if (s.id().matches("[a-z0-9][a-z0-9-]{0,40}") && !ids.contains(s.id())) { out.add(s); ids.add(s.id()); }
        return out;
    }

    /** A source by id, or null. */
    public static IndexSource get(String id) {
        for (IndexSource s : all()) if (s.id().equals(id)) return s;
        return null;
    }

    /** The studio's own sources. */
    static List<IndexSource> core() {
        List<IndexSource> out = new ArrayList<>();
        for (String k : CATALOG) {
            String label = switch (k) { case "images" -> "Catalog pictures"; case "audio" -> "Catalog sounds"; default -> "Catalog videos"; };
            out.add(new IndexSource(k, label, "Catalog → " + (k.equals("images") ? "Pictures" : k.equals("audio") ? "Sounds" : "Videos") + "; GET /api/" + k + " lists them",
                    k.equals("images") ? List.of(NAME, DESCRIPTION, ALIASES, TAGS, VARIANTS) : List.of(NAME, DESCRIPTION, ALIASES, TAGS), () -> catalog(k)));
        }
        out.add(new IndexSource("projects", "Projects", "a project's name, topic and description; GET /api/state lists them",
                List.of(NAME, new Field(SearchKeys.TOPIC, "Topic", "About: "), DESCRIPTION), () -> locked(() -> rows(Store.PROJECTS.values(), x -> "project", Keys.NAME,
                        Map.of(Keys.NAME, x -> Util.str(x, Keys.NAME), SearchKeys.TOPIC, x -> Util.str(x, SearchKeys.TOPIC), Keys.DESCRIPTION, x -> Util.str(x, Keys.DESCRIPTION)), ""))));
        out.add(new IndexSource("reels", "Videos in projects", "a video's title, script and what its scenes say; GET /api/reels/<id>",
                List.of(new Field(Keys.TITLE, "Title", ""), new Field(Keys.SCRIPT, "Script", "Script: "), new Field(Keys.NARRATION, "What the scenes say", "Says: ")),
                () -> locked(() -> rows(Store.REELS.values(), x -> "video", Keys.TITLE,
                        Map.of(Keys.TITLE, x -> Util.str(x, Keys.TITLE), Keys.SCRIPT, x -> Util.cut(pixelstudios.scenes.script.SceneScript.now(x), 4000), Keys.NARRATION, SearchSources::narration), "/api/reels/"))));
        out.add(listed("movements", "Movements", "Catalog → Templates → Movements; GET /api/movements", () -> Movements.list(), x -> "movement (" + Movements.typeOf(x) + ")"));
        out.add(listed("poses", "Poses", "Catalog → Templates → Poses; GET /api/poses", () -> Poses.list(), x -> "pose"));
        out.add(listed("deliveries", "Dialogue deliveries", "Catalog → Audio → Dialogue delivery (ways of saying a line); GET /api/deliveries", () -> Deliveries.list(), x -> "dialogue delivery"));
        out.add(listed("voice-samples", "Voice samples", "Catalog → Audio → Voice samples (a person's voice: how it sounds, and a recording); GET /api/voice-samples", () -> VoiceSamples.list(), x -> "voice sample"));
        out.add(listed("aspects", "Movable aspects", "Catalog → Templates → Movable aspects; GET /api/aspects", () -> Aspects.list(), x -> "movable aspect"));
        Field note = new Field(Keys.NOTE, "Note", ""), instruction = new Field(SearchKeys.INSTRUCTION, "Instruction", "");
        out.add(new IndexSource("templates", "Templates", "Catalog → Templates; GET /api/templates", List.of(NAME, note),
                () -> locked(() -> rows(Util.maps(Templates.out().get(Keys.TEMPLATES)), x -> "template", Keys.NAME,
                        Map.of(Keys.NAME, x -> Util.str(x, Keys.NAME), Keys.NOTE, x -> Util.str(x, Keys.NOTE)), ""))));
        out.add(new IndexSource("blocks", "Template blocks", "the blocks templates are made of (layout, background, camera…); GET /api/templates", List.of(NAME, note, instruction),
                () -> locked(() -> rows(Util.maps(Templates.out().get(Keys.BLOCKS)), x -> Util.str(x, Keys.KIND).replace('_', ' ') + " block", Keys.NAME,
                        Map.of(Keys.NAME, x -> Util.str(x, Keys.NAME), Keys.NOTE, x -> Util.str(x, Keys.NOTE), SearchKeys.INSTRUCTION, x -> Util.str(x, SearchKeys.INSTRUCTION)), ""))));
        Field title = new Field(Keys.TITLE, "Title", ""), text = new Field(Keys.TEXT, "Text", ""), group = new Field(Keys.GROUP, "Group", "Group: ");
        out.add(new IndexSource("instructions", "Your instructions", "Instructions → your instruction cards (on or off); GET /api/instructions",
                List.of(title, text, group), () -> locked(() -> cards(Instructions.list(), "instruction", List.of(Keys.TITLE, Keys.TEXT, Keys.GROUP)))));
        out.add(new IndexSource("styles", "Creation styles", "Instructions → Creation styles; GET /api/styles",
                List.of(title, new Field(Keys.HEADER, "Header", "Header: "), text), () -> locked(() -> cards(Styles.list(), "creation style", List.of(Keys.TITLE, Keys.HEADER, Keys.TEXT)))));
        out.add(new IndexSource("guides", "Guides", "Instructions → Guides (how-tos and skills); GET /api/guides",
                List.of(title, new Field(Keys.WHEN, "Read it when", "Read it when: "), text, group), () -> locked(() -> cards(Guides.list(), "guide", List.of(Keys.TITLE, Keys.WHEN, Keys.TEXT, Keys.GROUP)))));
        return out;
    }

    private static List<Item> locked(Supplier<List<Item>> f) { synchronized (Store.LOCK) { return f.get(); } }

    private static List<Item> catalog(String k) {
        synchronized (Store.LOCK) {
            Map<String, Map<String, Object>> list = switch (k) { case "images" -> Store.IMAGES; case "audio" -> Store.AUDIO; default -> Store.VIDEOS; };
            List<Item> out = new ArrayList<>();
            for (Map<String, Object> x : list.values()) {
                if (Util.truthy(x, Keys.HIDDEN)) continue;
                List<String> also = new ArrayList<>();
                for (Object a : Util.list(x.get(Keys.ALIASES))) if (!String.valueOf(a).isBlank()) also.add(String.valueOf(a).strip());
                List<String> tags = tags(x);
                out.add(new Item(Util.str(x, Keys.ID), CatalogSearch.type(k, x), Util.str(x, Keys.NAME), Map.of(Keys.NAME, Util.str(x, Keys.NAME), Keys.DESCRIPTION, Util.str(x, Keys.DESCRIPTION),
                        Keys.ALIASES, String.join(", ", also), Keys.TAGS, String.join(", ", tags), Keys.VARIANTS, CatalogSearch.variantText(x)), tags, Map.of()));
            }
            return out;
        }
    }

    /** A list of the Catalog's other kinds (movements, poses, aspects): name, description, tags. */
    private static IndexSource listed(String id, String label, String about, Supplier<List<Object>> list, Function<Map<String, Object>, String> type) {
        return new IndexSource(id, label, about, List.of(NAME, DESCRIPTION, TAGS), () -> locked(() -> {
            List<Item> out = new ArrayList<>();
            for (Map<String, Object> x : Util.maps(list.get())) {
                List<String> tags = tags(x);
                out.add(new Item(Util.str(x, Keys.ID), type.apply(x), Util.str(x, Keys.NAME),
                        Map.of(Keys.NAME, Util.str(x, Keys.NAME), Keys.DESCRIPTION, Util.str(x, Keys.DESCRIPTION), Keys.TAGS, String.join(", ", tags)), tags, Map.of()));
            }
            return out;
        }));
    }

    private static List<Item> rows(java.util.Collection<Map<String, Object>> xs, Function<Map<String, Object>, String> type, String nameKey,
                                   Map<String, Function<Map<String, Object>, String>> values, String route) {
        List<Item> out = new ArrayList<>();
        for (Map<String, Object> x : xs) {
            if (Util.truthy(x, Keys.HIDDEN) || !Util.truthy(x, Keys.ID)) continue;
            Map<String, String> v = new LinkedHashMap<>();
            values.forEach((k, f) -> v.put(k, f.apply(x)));
            String id = Util.str(x, Keys.ID);
            out.add(new Item(id, type.apply(x), Util.str(x, nameKey), v, tags(x), route.isEmpty() ? Map.of() : Map.of(SearchKeys.GET, route + id)));
        }
        return out;
    }

    private static List<Item> cards(List<Object> list, String type, List<String> keys) {
        List<Item> out = new ArrayList<>();
        for (Map<String, Object> x : Util.maps(list)) {
            Map<String, String> v = new LinkedHashMap<>();
            for (String k : keys) v.put(k, k.equals(Keys.TEXT) ? Util.cut(Util.str(x, k), 6000) : Util.str(x, k));
            out.add(new Item(Util.str(x, Keys.ID), type, Util.str(x, Keys.TITLE), v, List.of(), Map.of()));
        }
        return out;
    }

    private static String narration(Map<String, Object> reel) {
        StringBuilder b = new StringBuilder();
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) {
            String n = Util.str(c, Keys.NARRATION).strip();
            if (!n.isEmpty()) b.append(b.length() == 0 ? "" : " ").append(n);
            if (b.length() > 4000) break;
        }
        return Util.cut(b.toString(), 4000);
    }

    static List<String> tags(Map<String, Object> x) {
        List<String> out = new ArrayList<>();
        for (Object t : Util.list(x.get(Keys.TAGS))) if (!String.valueOf(t).isBlank()) out.add(String.valueOf(t).strip().toLowerCase(Locale.ROOT));
        return out;
    }
}
