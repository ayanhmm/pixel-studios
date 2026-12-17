package testsupport.runner.map;

import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Each group's test code, with the methods it calls (and theirs), as one text: what it names, and whether it changed. */
final class GroupSources {
    private GroupSources() {}

    private static final Pattern REGISTERED = Pattern.compile("\\.put\\(\\s*\"([^\"]+)\"\\s*,\\s*(?:[\\w.]+\\.)?(\\w+)::(\\w+)\\s*\\)");
    private static final Pattern QUALIFIED = Pattern.compile("\\b([A-Z]\\w*)(?:\\.|::)(\\w+)\\b");
    private static final Pattern BARE = Pattern.compile("(?<![\\w.:])(\\w+)\\s*\\(");
    private static final Pattern STATIC_IMPORT = Pattern.compile("(?m)^import static [\\w.]*?\\.(\\w+)\\.(\\w+);");

    /** One method: its code, its class, and the file's static imports (name → class). */
    private record Method(String cls, String code, Map<String, String> imports) {}

    static Map<String, String> of(List<String> groups) {
        Map<String, StringBuilder> code = new HashMap<>();   // "Class.method" → its text (overloads together)
        Map<String, Method> methods = new HashMap<>();
        Map<String, String> registered = new HashMap<>();
        for (String p : AppFiles.tracked()) {
            if (!AppFiles.isTestCode(p) || p.startsWith("src/test/java/testsupport/runner/")) continue;
            String text = Text.read(TestEnvironment.ROOT.resolve(p));
            Matcher r = REGISTERED.matcher(text);
            while (r.find()) registered.put(r.group(1), r.group(2) + "." + r.group(3));
            Map<String, String> imports = new HashMap<>();
            Matcher i = STATIC_IMPORT.matcher(text);
            while (i.find()) imports.put(i.group(2), i.group(1));
            JavaMethods.of(text).forEach((key, part) -> {
                if (key.equals(JavaMethods.BODY)) return;
                String[] names = key.replaceAll("#\\d+$", "").split("\\.");
                String cls = names[names.length - 2], name = cls + "." + names[names.length - 1];
                code.computeIfAbsent(name, k -> new StringBuilder()).append(text, part.from(), part.to()).append('\n');
                methods.put(name, new Method(cls, "", imports));
            });
        }
        Map<String, String> out = new LinkedHashMap<>();
        for (String g : groups) {
            Set<String> seen = new TreeSet<>();
            Deque<String> todo = new ArrayDeque<>();
            if (registered.containsKey(g)) todo.add(registered.get(g));
            while (!todo.isEmpty()) {
                String n = todo.pop();
                if (!code.containsKey(n) || !seen.add(n)) continue;
                String body = code.get(n).toString();
                Method m = methods.get(n);
                Set<String> calls = new HashSet<>();
                Matcher q = QUALIFIED.matcher(body);
                while (q.find()) calls.add(q.group(1) + "." + q.group(2));
                Matcher b = BARE.matcher(body);
                while (b.find()) calls.add(m.imports().getOrDefault(b.group(1), m.cls()) + "." + b.group(1));
                todo.addAll(calls);
            }
            out.put(g, String.join("\n", seen.stream().map(n -> code.get(n).toString()).toList()));   // sorted: the saved trace compares hashes of this text
        }
        return out;
    }
}
