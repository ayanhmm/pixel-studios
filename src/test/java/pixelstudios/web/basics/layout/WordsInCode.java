package pixelstudios.web.basics.layout;

import pixelstudios.util.Json;
import testsupport.helpers.TestEnvironment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * (2027-01-02, the owner: "no built-in cards or Auto-pilot descriptions written in code again") Two layout rules.
 * <ul><li>The words of Auto-pilot's tools live in the words files: outside {@code tools/AutopilotTools.java}, no code of the
 * agent autopilot add-on makes a tool, a route tool or a text block (a """ text) itself. The exception: the fresh reader's
 * instructions (chat/AutopilotFreshReader.java), which the owner's list didn't move.</li>
 * <li>No page script or Java file holds a copy of a text from a words file or a built-in card file (configs/catalog): each
 * text of 40 letters or more is looked for by its first 40 letters.</li></ul>
 */
public final class WordsInCode {
    private WordsInCode() {}

    private static final String AUTOPILOT = "user-additional-features/agent autopilot/";
    /** The files that may: the one place tools are made, and the one text block the owner's list left in code. */
    public static final List<String> MAY = List.of(AUTOPILOT + "server/tools/AutopilotTools.java", AUTOPILOT + "server/chat/AutopilotFreshReader.java");
    private static final Pattern COMMENT_OR_TEXT = Pattern.compile("(\"(?:\\\\.|[^\"\\\\\\n])*\")|//[^\\n]*|/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern MAKES = Pattern.compile("new\\s+(?:AutopilotTools\\s*\\.\\s*)?(?:Tool|RouteTool)\\s*\\(|\"\"\"");
    private static final Pattern PART = Pattern.compile("\\{\\{[a-z0-9_]+}}");
    private static final int LONG = 40;

    /** What is wrong with one of the agent autopilot add-on's Java files. */
    public static List<String> of(String path, String javaText) {
        List<String> out = new ArrayList<>();
        if (!path.startsWith(AUTOPILOT) || MAY.contains(path)) return out;
        Matcher c = COMMENT_OR_TEXT.matcher(javaText);
        StringBuilder code = new StringBuilder();
        while (c.find()) c.appendReplacement(code, Matcher.quoteReplacement(c.group(1) != null ? "\"\"" : " "));
        c.appendTail(code);
        Matcher m = MAKES.matcher(code);
        if (m.find()) out.add(path + " writes Auto-pilot's words in code (" + m.group().strip() + "); make the tool with AutopilotTools.tool(...) and put its words in its folder's resources/configs/autopilot/words.json");
        return out;
    }

    /** The first 40 letters of each long text in a words or card file, with the file, from a file's JSON. */
    public static Map<String, String> texts(String file, Object json) {
        Map<String, String> out = new LinkedHashMap<>();
        collect(json, file, out);
        return out;
    }

    private static void collect(Object v, String file, Map<String, String> out) {
        if (v instanceof String s) {
            for (String piece : PART.split(s)) {
                String plain = piece.split("[\"\\\\\\n]", 2)[0];   // a quote or a new line is written another way in code
                if (plain.length() >= LONG) out.putIfAbsent(plain.substring(0, LONG), file);
            }
        } else if (v instanceof List<?> l) for (Object o : l) collect(o, file, out);
        else if (v instanceof Map<?, ?> m) for (Map.Entry<?, ?> e : m.entrySet()) if (!"id".equals(e.getKey())) collect(e.getValue(), file, out);
    }

    /** A source that holds one of the texts: what to say. */
    public static List<String> copies(String path, String text, Map<String, String> texts) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, String> t : texts.entrySet())
            if (text.contains(t.getKey())) out.add(path + " holds a copy of a text in " + t.getValue() + " (\"" + t.getKey() + "…\"); write it once, in that file");
        return out;
    }

    public static List<String> problems() throws IOException {
        Path root = TestEnvironment.ROOT;
        List<String> out = new ArrayList<>();
        Map<String, String> texts = new LinkedHashMap<>();
        List<Path> sources = new ArrayList<>();
        for (String top : List.of("src/main", "static", "user-additional-features")) {
            try (Stream<Path> all = Files.walk(root.resolve(top))) {
                for (Path p : all.filter(Files::isRegularFile).toList()) {
                    String rel = root.relativize(p).toString().replace('\\', '/');
                    if (rel.contains("/user-data/") || rel.contains("/test/")) continue;
                    if (rel.endsWith("configs/autopilot/words.json") || rel.contains("/configs/catalog/") && rel.endsWith(".json")) texts.putAll(texts(rel, Json.parse(Files.readString(p))));
                    else if ((rel.endsWith(".java") || rel.endsWith(".js")) && !rel.contains("/resources/")) sources.add(p);
                }
            }
        }
        for (Path p : sources) {
            String rel = root.relativize(p).toString().replace('\\', '/'), text = Files.readString(p);
            if (rel.endsWith(".java")) out.addAll(of(rel, text));
            out.addAll(copies(rel, text, texts));
        }
        if (texts.size() < 300) out.add("the words and card files weren't found (" + texts.size() + " long texts)");
        return out;
    }
}
