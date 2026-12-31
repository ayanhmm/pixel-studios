package pixelstudios.web.basics.layout;

import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The "?" help texts (2026-12-31, the owner: "Every "?" button on the site gets its words from help-text files instead of
 * from page code, all of them follow one short, easy shape"). The files: static/help-texts/&lt;area&gt;.json, and each add-on's
 * own file named in its addon.json as "help_texts" (its id is the area). This finds, reading the files only:
 * an id the code uses that no file has, an entry nothing uses, an id found twice or not starting with its file's area, a
 * named blank ({site}) a use doesn't fill, a first line over 18 words, more than three points, HTML in a text, and page code
 * passing plain words to help() instead of an id (apart from {@link #PLAIN_WORDS}).
 */
public final class HelpTexts {
    private HelpTexts() {}

    /** One help-texts file: where it is (shown), its area, its entries. */
    public record HelpFile(String shown, String area, JsonValue texts) {}

    public static final Pattern ID = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*(?:\\.[a-z0-9]+(?:-[a-z0-9]+)*)+");
    private static final Set<String> FIELDS = Set.of("title", "where", "short", "points", "more", "link", "go", "words");
    private static final Pattern BLANK = Pattern.compile("\\{([a-z][a-z0-9_]*)}", Pattern.CASE_INSENSITIVE);
    private static final Pattern HTML = Pattern.compile("</?[a-zA-Z!][^>]*>|&[a-z]+;|&#\\d+;");
    private static final Pattern QUOTED = Pattern.compile("[\"'`]([a-z0-9]+(?:-[a-z0-9]+)*(?:\\.[a-z0-9]+(?:-[a-z0-9]+)*)+)[\"'`]");
    private static final Pattern FILE_NAME = Pattern.compile(".*\\.(js|mjs|json|css|md|html|svg|png|jpg|mp4|glb|wav|mp3|java|txt)");
    private static final Pattern LITERAL_CALL = Pattern.compile("\\bhelp(?:More)?\\(\\s*([\"'`])((?:\\\\.|(?!\\1).)*)\\1", Pattern.DOTALL);
    private static final Set<String> SKIPPED = Set.of("test", "vendor", "archive", "user-data", "node_modules", "wasm", "build");
    /** Where the "?" machinery itself lives (its comments show ids as examples). */
    private static final Set<String> MACHINERY = Set.of("static/js/ui/help-button.js", "static/js/ui/help-texts.js", "static/js/ui/help-search.js");

    /**
     * The few places that still hand help() words instead of an id, on purpose (file → why). Each must still be there, so the
     * list stays true. Words written in page code as a literal (help("…")) are never allowed.
     */
    public static final Map<String, String> PLAIN_WORDS = Map.of(
            "user-additional-features/agent autopilot/page/side-panel.js", "Auto-pilot's tool descriptions and tool groups: the owner keeps their wording as the model is told it (help(t.description), help(g.what))",
            "user-additional-features/agent autopilot/user-accessible-functionalities/mcp server/page/mcp-panel.js", "the same tool groups' words, over the MCP server (help(g.what))",
            "user-additional-features/locally hosted models/page/local-models.js", "a local model's settings help lives in its pixel-host.json (the owner: left in place)",
            "user-additional-features/locally hosted models/page/model-setup.js", "a local model's usage note, from its pixel-host.json",
            "user-additional-features/video styles/page/style-settings.js", "a video style's settings help lives in its addon.json (the owner: left in place)",
            "user-additional-features/semantic search/page/semantic-index.js", "a search source's own line, sent by the server from what each source says of itself",
            "static/js/ui/page-help.js", "an add-on page with no \"<id>.page\" text: core's own line about the add-on (ADDON_INFO), also shown when it is missing",
            "static/js/ui/catalog-button.js", "fromCatalog's what: plain words from an add-on outside this repository still work");
    /** What each place above still has to hold. */
    private static final Map<String, String> PLAIN_HOLDS = Map.of(
            "user-additional-features/agent autopilot/page/side-panel.js", "help(g.what",
            "user-additional-features/agent autopilot/user-accessible-functionalities/mcp server/page/mcp-panel.js", "help(g.what",
            "user-additional-features/locally hosted models/page/local-models.js", "help(s.help",
            "user-additional-features/locally hosted models/page/model-setup.js", "help(m.use",
            "user-additional-features/video styles/page/style-settings.js", "help(x.help",
            "user-additional-features/semantic search/page/semantic-index.js", "help(s.about",
            "static/js/ui/page-help.js", "ADDON_INFO",
            "static/js/ui/catalog-button.js", "isHelpId(what)");

    /** Every help-texts file: the studio's, then every add-on's (turned on here or not), as the studio finds them. */
    public static List<HelpFile> files(Path root) {
        List<HelpFile> out = new ArrayList<>();
        Path core = root.resolve("static/help-texts");
        for (Path p : list(core)) if (p.getFileName().toString().endsWith(".json")) {
            String name = p.getFileName().toString();
            out.add(new HelpFile("static/help-texts/" + name, name.substring(0, name.length() - 5), Text.json(p)));
        }
        Path addOns = root.resolve("user-additional-features");
        for (Path m : walk(addOns)) if (m.getFileName().toString().equals("addon.json")) {
            JsonValue man = Text.json(m);
            if (!man.opt("help_texts").isString()) continue;
            Path f = m.getParent().resolve(man.str("help_texts")).normalize();
            String shown = root.relativize(f).toString().replace('\\', '/');
            out.add(new HelpFile(shown, man.str("id"), Files.isRegularFile(f) ? Text.json(f) : JsonValue.NULL));
        }
        return out;
    }

    /** The page code to look through: path → text. */
    public static Map<String, String> code(Path root) {
        Map<String, String> out = new TreeMap<>();
        for (Path base : List.of(root.resolve("static/js"), root.resolve("user-additional-features")))
            for (Path p : walk(base)) if (p.toString().endsWith(".js")) out.put(root.relativize(p).toString().replace('\\', '/'), Text.read(p));
        return out;
    }

    /** What is wrong with the files themselves. */
    public static List<String> entryProblems(List<HelpFile> files) {
        List<String> out = new ArrayList<>();
        Map<String, String> seen = new TreeMap<>();
        for (HelpFile f : files) {
            if (f.texts().isNull() || !f.texts().isMap()) { out.add(f.shown() + ": missing, or not a list of texts by id"); continue; }
            for (String id : f.texts().keys()) {
                String at = f.shown() + " " + id;
                JsonValue e = f.texts().get(id);
                if (!ID.matcher(id).matches()) out.add(at + ": not a readable id (lower-case words joined by - and .)");
                if (!id.startsWith(f.area() + ".")) out.add(at + ": doesn't start with its file's area \"" + f.area() + ".\"");
                if (seen.containsKey(id)) out.add(at + ": the same id is in " + seen.get(id));
                seen.putIfAbsent(id, f.shown());
                if (!e.isMap()) { out.add(at + ": not a text"); continue; }
                for (String k : e.keys()) if (!FIELDS.contains(k)) out.add(at + ": unknown field " + k);
                for (String k : List.of("title", "where", "short")) if (!e.opt(k).isString() || e.str(k).isBlank()) out.add(at + ": no " + k);
                if (e.opt("short").isString() && words(e.str("short")) > 18) out.add(at + ": its first line has " + words(e.str("short")) + " words (18 at most)");
                if (e.has("points") && (!e.get("points").isList() || e.get("points").size() > 3 || e.get("points").size() == 0)) out.add(at + ": points must be one to three lines");
                if (e.has("link") && !(e.get("link").opt("href").isString() && e.get("link").opt("label").isString())) out.add(at + ": link must be {href, label}");
                if (HTML.matcher(String.join("\n", texts(e))).find()) out.add(at + ": holds HTML (only **bold** is allowed)");
            }
        }
        return out;
    }

    /** What is wrong between the files and the code. */
    public static List<String> codeProblems(List<HelpFile> files, Map<String, String> code) {
        List<String> out = new ArrayList<>();
        Map<String, JsonValue> all = new LinkedHashMap<>();
        Set<String> areas = new TreeSet<>(), addOnAreas = new TreeSet<>();
        for (HelpFile f : files) {
            areas.add(f.area());
            if (f.shown().startsWith("user-additional-features/")) addOnAreas.add(f.area());
            if (f.texts().isMap()) for (String id : f.texts().keys()) all.putIfAbsent(id, f.texts().get(id));
        }
        Map<String, List<String[]>> used = new TreeMap<>();   // id → [path, the lines around]
        code.forEach((path, text) -> {
            String[] lines = text.split("\n", -1);
            for (int n = 0; n < lines.length; n++) {
                String l = lines[n].strip();
                if (l.startsWith("//") || l.startsWith("*") || l.startsWith("/*")) continue;
                Matcher m = QUOTED.matcher(lines[n]);
                while (m.find()) {
                    String id = m.group(1);
                    if (!areas.contains(id.substring(0, id.indexOf('.'))) || FILE_NAME.matcher(id).matches()) continue;
                    String near = String.join(" ", List.of(lines).subList(Math.max(0, n - 2), Math.min(lines.length, n + 3)));
                    used.computeIfAbsent(id, k -> new ArrayList<>()).add(new String[] {path + ":" + (n + 1), near});
                }
            }
            if (MACHINERY.contains(path)) return;
            Matcher c = LITERAL_CALL.matcher(text);
            while (c.find()) if (!ID.matcher(c.group(2)).matches())
                out.add(path + ":" + (text.substring(0, c.start()).split("\n", -1).length) + ": passes plain words to help() instead of an id: " + cut(c.group(2)));
        });
        used.forEach((id, at) -> { if (!all.containsKey(id)) out.add(at.get(0)[0] + ": uses \"" + id + "\", which no help-texts file has"); });
        // an add-on's "<id>.page" is the top bar's "?" on its page: ui/page-help.js asks for it by the add-on's id
        boolean pages = code.getOrDefault("static/js/ui/page-help.js", "").contains("\".page\"");
        all.forEach((id, e) -> {
            boolean page = pages && id.endsWith(".page") && addOnAreas.contains(id.substring(0, id.length() - 5));
            if (!used.containsKey(id) && !page) out.add(id + ": used nowhere in the code");
            Set<String> blanks = new TreeSet<>();
            for (String t : texts(e)) { Matcher b = BLANK.matcher(t); while (b.find()) blanks.add(b.group(1)); }
            if (blanks.isEmpty() || !used.containsKey(id)) return;
            for (String[] u : used.get(id)) {
                // fromCatalog (ui/catalog-button.js) fills {page} for the id it is given as what:
                boolean viaCatalog = u[1].contains("what: \"" + id + "\"") && blanks.equals(Set.of("page"));
                for (String b : blanks) if (!viaCatalog && !Pattern.compile("\\b" + Pattern.quote(b) + "\\b\\s*:|[{,]\\s*" + Pattern.quote(b) + "\\s*[,}]").matcher(u[1]).find())
                    out.add(u[0] + ": \"" + id + "\" has the blank {" + b + "} but this use gives it no value");
            }
        });
        PLAIN_WORDS.keySet().forEach(p -> { if (!code.getOrDefault(p, "").contains(PLAIN_HOLDS.get(p))) out.add(p + ": listed as passing plain words on purpose, but it no longer does (take it off HelpTexts.PLAIN_WORDS)"); });
        return out;
    }

    /** Every piece of text an entry shows. */
    private static List<String> texts(JsonValue e) {
        List<String> t = new ArrayList<>();
        for (String k : List.of("title", "where", "short", "more")) if (e.opt(k).isString()) t.add(e.str(k));
        if (e.opt("points").isList()) for (JsonValue p : e.get("points")) if (p.isString()) t.add(p.str());
        return t;
    }

    private static String cut(String s) { return s.length() > 60 ? s.substring(0, 60) + "…" : s; }

    public static int words(String s) {
        String t = s.replace("**", "").strip();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }

    private static List<Path> list(Path dir) {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.list(dir)) { return s.sorted().toList(); } catch (IOException e) { throw new RuntimeException(e); }
    }

    private static List<Path> walk(Path dir) {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(Files::isRegularFile).filter(p -> {
                for (Path part : dir.relativize(p)) if (SKIPPED.contains(part.toString()) || part.toString().startsWith(".")) return false;
                return true;
            }).sorted().toList();
        } catch (IOException e) { throw new RuntimeException(e); }
    }
}
