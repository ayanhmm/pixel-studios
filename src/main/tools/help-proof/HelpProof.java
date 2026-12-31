import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * The proofreading page for the "?" help texts (2026-12-31). Run from the studio folder:
 * {@code src/main/tools/help-proof/help-proof.sh} (macOS) or {@code help-proof.bat} (Windows).
 *
 * <p>It reads every help-text file, the studio's (static/help-texts/*.json) and every add-on's (the file its addon.json
 * names under "help_texts", turned on or not), and writes one page, user-data/help-proof.html, grouped by area, with each
 * text in full (More included), its id and its file. The page is made fresh each time, never edited by hand and never
 * committed (user-data/ is not in git). Plain Java 21 run as one source file: no build, no libraries.
 */
public final class HelpProof {
    private HelpProof() {}

    record Text(String id, String file, Map<String, Object> e) {}

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args.length > 0 ? args[0] : ".").toAbsolutePath().normalize();
        Map<String, List<Text>> areas = new TreeMap<>();
        List<String> problems = new ArrayList<>();
        Path core = root.resolve("static/help-texts");
        if (Files.isDirectory(core)) try (Stream<Path> s = Files.list(core)) {
            for (Path p : s.filter(f -> f.toString().endsWith(".json")).sorted().toList()) read(root, p, areas, problems);
        }
        Path addOns = root.resolve("user-additional-features");
        if (Files.isDirectory(addOns)) try (Stream<Path> s = Files.walk(addOns)) {
            for (Path m : s.filter(f -> f.getFileName().toString().equals("addon.json") && !skipped(addOns.relativize(f))).sorted().toList()) {
                Object o;
                try { o = new Json(Files.readString(m, StandardCharsets.UTF_8)).value(); }
                catch (RuntimeException e) { problems.add(shown(root, m) + ": can't be read: " + e.getMessage()); continue; }
                if (o instanceof Map<?, ?> man && man.get("help_texts") instanceof String rel && !rel.isBlank()) {
                    Path f = m.getParent().resolve(rel).normalize();
                    if (!f.startsWith(m.getParent()) || !Files.isRegularFile(f)) problems.add(shown(root, m) + ": its help_texts file " + rel + " isn't there");
                    else read(root, f, areas, problems);
                }
            }
        }
        Path out = args.length > 1 ? Path.of(args[1]).toAbsolutePath() : root.resolve("user-data/help-proof.html");   // a second argument: write it there instead (the tests do)
        Files.createDirectories(out.getParent());
        Files.writeString(out, page(areas, problems), StandardCharsets.UTF_8);
        int n = areas.values().stream().mapToInt(List::size).sum();
        System.out.println("Wrote " + n + " help texts in " + areas.size() + " areas to " + (out.startsWith(root) ? root.relativize(out) : out).toString().replace('\\', '/'));
        for (String p : problems) System.out.println("Problem: " + p);
    }

    private static boolean skipped(Path rel) {
        for (Path part : rel) { String s = part.toString(); if (s.equals("user-data") || s.equals("node_modules") || s.startsWith(".")) return true; }
        return false;
    }

    private static String shown(Path root, Path p) { return root.relativize(p).toString().replace('\\', '/'); }

    @SuppressWarnings("unchecked")
    private static void read(Path root, Path f, Map<String, List<Text>> areas, List<String> problems) {
        Object o;
        try { o = new Json(Files.readString(f, StandardCharsets.UTF_8)).value(); }
        catch (IOException | RuntimeException e) { problems.add(shown(root, f) + ": can't be read: " + e.getMessage()); return; }
        if (!(o instanceof Map<?, ?> all)) { problems.add(shown(root, f) + ": isn't a list of texts by id"); return; }
        for (Map.Entry<?, ?> x : all.entrySet()) {
            String id = String.valueOf(x.getKey());
            if (!(x.getValue() instanceof Map<?, ?> e)) { problems.add(shown(root, f) + ": " + id + " isn't a text"); continue; }
            String area = id.contains(".") ? id.substring(0, id.indexOf('.')) : id;
            areas.computeIfAbsent(area, k -> new ArrayList<>()).add(new Text(id, shown(root, f), (Map<String, Object>) e));
        }
    }

    private static String page(Map<String, List<Text>> areas, List<String> problems) {
        StringBuilder b = new StringBuilder("<!doctype html>\n<meta charset=\"utf-8\">\n<title>Help texts</title>\n<style>"
            + "body{font:15px/1.5 system-ui,sans-serif;max-width:46em;margin:2em auto;padding:0 1em}"
            + "h2{margin-top:2em;border-bottom:1px solid #8884}section{margin:1.2em 0;padding:.6em .9em;border:1px solid #8884;border-radius:6px}"
            + ".id{font:12px ui-monospace,monospace;opacity:.7}.where{opacity:.75}.more{margin-top:.4em;padding-left:.8em;border-left:3px solid #8884}"
            + ".problem{color:#b00}</style>\n"
            + "<h1>Help texts</h1>\n<p>Made by src/main/tools/help-proof. Every \"?\" text, grouped by area. Don't edit this page: edit the files named under each text.</p>\n");
        if (!problems.isEmpty()) {
            b.append("<h2>Problems</h2><ul>");
            for (String p : problems) b.append("<li class=\"problem\">").append(esc(p)).append("</li>");
            b.append("</ul>\n");
        }
        b.append("<p>Areas: ");
        for (String a : areas.keySet()) b.append("<a href=\"#").append(esc(a)).append("\">").append(esc(a)).append("</a> ");
        b.append("</p>\n");
        for (Map.Entry<String, List<Text>> a : areas.entrySet()) {
            b.append("<h2 id=\"").append(esc(a.getKey())).append("\">").append(esc(a.getKey())).append(" (").append(a.getValue().size()).append(")</h2>\n");
            for (Text t : a.getValue()) {
                Map<String, Object> e = t.e();
                b.append("<section><div class=\"id\">").append(esc(t.id())).append(" · ").append(esc(t.file())).append("</div>");
                b.append("<div><b>").append(md(str(e.get("title")))).append("</b> <span class=\"where\">").append(esc(str(e.get("where")))).append("</span></div>");
                b.append("<p><b>").append(md(str(e.get("short")))).append("</b></p>");
                if (e.get("points") instanceof List<?> ps && !ps.isEmpty()) {
                    b.append("<ul>");
                    for (Object p : ps) b.append("<li>").append(md(str(p))).append("</li>");
                    b.append("</ul>");
                }
                if (!str(e.get("more")).isBlank()) b.append("<div class=\"more\"><i>More:</i><br>").append(md(str(e.get("more"))).replace("\n", "<br>")).append("</div>");
                if (e.get("link") instanceof Map<?, ?> l) b.append("<p>Guide: ").append(esc(str(l.get("label")))).append(" (").append(esc(str(l.get("href")))).append(")</p>");
                if (e.get("go") instanceof Map<?, ?> g) b.append("<p class=\"id\">Go: ").append(esc(g.toString())).append("</p>");
                if (e.get("words") instanceof List<?> w && !w.isEmpty()) b.append("<p class=\"id\">Search words: ").append(esc(String.join(", ", w.stream().map(HelpProof::str).toList()))).append("</p>");
                b.append("</section>\n");
            }
        }
        return b.toString();
    }

    private static String str(Object o) { return o == null ? "" : o.toString(); }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    /** **bold**, the only formatting the files have; blanks like {site} are shown as they are. */
    private static String md(String s) { return esc(s).replaceAll("\\*\\*(.+?)\\*\\*", "<b>$1</b>"); }

    /** A small JSON reader: objects keep their order. */
    static final class Json {
        private final String s; private int i;
        Json(String s) { this.s = s; }
        Object value() { Object v = any(); ws(); if (i < s.length()) throw new IllegalArgumentException("extra text at " + i); return v; }
        private void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        private Object any() {
            ws();
            if (i >= s.length()) throw new IllegalArgumentException("ends too soon");
            char c = s.charAt(i);
            if (c == '{') {
                Map<String, Object> m = new LinkedHashMap<>(); i++; ws();
                if (s.charAt(i) == '}') { i++; return m; }
                while (true) {
                    ws(); String k = string(); ws(); expect(':'); m.put(k, any()); ws();
                    if (s.charAt(i) == ',') { i++; continue; }
                    expect('}'); return m;
                }
            }
            if (c == '[') {
                List<Object> l = new ArrayList<>(); i++; ws();
                if (s.charAt(i) == ']') { i++; return l; }
                while (true) {
                    l.add(any()); ws();
                    if (s.charAt(i) == ',') { i++; continue; }
                    expect(']'); return l;
                }
            }
            if (c == '"') return string();
            if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            int st = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (st == i) throw new IllegalArgumentException("unexpected " + c + " at " + i);
            return s.substring(st, i);
        }
        private void expect(char c) { if (i >= s.length() || s.charAt(i) != c) throw new IllegalArgumentException("expected " + c + " at " + i); i++; }
        private String string() {
            expect('"');
            StringBuilder b = new StringBuilder();
            while (true) {
                char c = s.charAt(i++);
                if (c == '"') return b.toString();
                if (c != '\\') { b.append(c); continue; }
                char e = s.charAt(i++);
                switch (e) {
                    case 'n' -> b.append('\n'); case 't' -> b.append('\t'); case 'r' -> b.append('\r');
                    case 'b' -> b.append('\b'); case 'f' -> b.append('\f');
                    case 'u' -> { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; }
                    default -> b.append(e);
                }
            }
        }
    }
}
