package pixelstudios.web.basics.layout;

import testsupport.helpers.TestEnvironment;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The layout rule "no shared changing state": no public static field that can be set again, and no public static
 * collection, array or Atomic that can be changed. A public collection is a read-only view or an unchangeable one.
 */
public final class SharedState {
    private SharedState() {}

    private static final Pattern MODIFIERS = Pattern.compile("(?<![\\w.])(?:(?:public|protected|private|static|final|volatile|transient|synchronized)\\s+)+");
    private static final Set<String> COLLECTIONS = Set.of("Collection", "List", "Set", "Map", "Queue", "Deque", "SortedMap", "SortedSet",
            "NavigableMap", "NavigableSet", "ArrayList", "LinkedList", "HashMap", "LinkedHashMap", "TreeMap", "EnumMap", "HashSet",
            "LinkedHashSet", "TreeSet", "EnumSet", "ArrayDeque", "ConcurrentMap", "ConcurrentHashMap", "CopyOnWriteArrayList",
            "CopyOnWriteArraySet", "BlockingQueue", "LinkedBlockingQueue", "ArrayBlockingQueue", "BitSet", "StringBuilder");
    /** A value nobody can change. */
    private static final Pattern UNCHANGEABLE = Pattern.compile(
            "\\s*(?:java\\.util\\.)?(?:(?:List|Set|Map)\\.(?:of|ofEntries|copyOf)|Collections\\.(?:unmodifiable|empty|singleton)\\w*)\\s*\\(.*", Pattern.DOTALL);

    /** What is wrong with one file's public static fields. */
    public static List<String> of(String path, String javaText) {
        String code = Sources.code(javaText);
        List<String> out = new ArrayList<>();
        Matcher m = MODIFIERS.matcher(code);
        while (m.find()) {
            List<String> words = List.of(m.group().strip().split("\\s+"));
            if (words.contains("public") && words.contains("static")) field(path, code, m.end(), words.contains("final"), out);
        }
        // an interface's constants are public static final without saying so
        Matcher i = Pattern.compile("\\binterface\\s+\\w+[^{;]*\\{").matcher(code);
        while (i.find()) {
            for (String member : topLevel(code, i.end()).split(";")) {
                if (member.matches("(?s)\\s*[A-Z][\\w.]*(\\s*<[^=(]*>)?(\\s*\\[\\s*\\])*\\s+\\w+\\s*=.*")) field(path, member + ";", 0, true, out);
            }
        }
        return out;
    }

    /** The text of a block from just inside its brace, without anything in further braces. */
    private static String topLevel(String code, int from) {
        StringBuilder out = new StringBuilder();
        for (int i = from, depth = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            if (c == '{') depth++;
            else if (c == '}') {
                if (depth-- == 0) break;
                if (depth == 0) out.append(';');   // the end of a method or a type
            } else if (depth == 0) out.append(c);
        }
        return out.toString();
    }

    /** The declaration starting at {@code from}, if it is a field: checked name by name (A = …, B = …). */
    private static void field(String path, String code, int from, boolean isFinal, List<String> out) {
        List<String> parts = new ArrayList<>();   // split at the commas outside any brackets
        int start = from, depth = 0, angle = 0;
        for (int i = from; i < code.length(); i++) {
            char c = code.charAt(i);
            boolean valueSeen = code.substring(start, i).indexOf('=') >= 0;
            if (depth == 0 && angle == 0 && !valueSeen && parts.isEmpty() && (c == '(' || c == '{')) return;   // a method or a type
            if (c == '(' || c == '[' || c == '{') depth++;
            else if (c == ')' || c == ']' || c == '}') depth--;
            else if (c == '<' && i > 0 && (Character.isLetterOrDigit(code.charAt(i - 1)) || code.charAt(i - 1) == '.')) angle++;
            else if (c == '>' && angle > 0 && code.charAt(i - 1) != '-') angle--;
            else if (depth == 0 && angle == 0 && (c == ',' || c == ';')) {
                parts.add(code.substring(start, i));
                start = i + 1;
                if (c == ';') break;
            }
        }
        if (parts.isEmpty()) return;
        String head = parts.get(0).split("=", 2)[0].strip();   // "Map<String, X> NAME"
        String type = head.replaceAll("\\s*\\w+(\\s*\\[\\s*\\])*$", "");
        for (String part : parts) {
            String[] sides = part.split("=", 2);
            String name = sides[0].strip().replaceAll("(\\s*\\[\\s*\\])+$", "").replaceAll("(?s).*[\\s>\\]]", "");
            String bare = type;
            while (bare.contains("<")) {
                String less = bare.replaceAll("<[^<>]*>", "");
                if (less.equals(bare)) break;
                bare = less;
            }
            String simple = bare.replaceAll("\\[.*", "").strip().replaceAll(".*\\.", "");
            boolean array = bare.contains("[") || sides[0].substring(sides[0].lastIndexOf('>') + 1).contains("[");   // not one inside <…>
            if (!isFinal) out.add(path + ": the public static field " + name + " can be set again; make it private, with methods");
            else if (array || simple.startsWith("Atomic") || simple.equals("LongAdder"))
                out.add(path + ": the public static " + (array ? "array " : simple + " ") + name + " can be changed from outside; make it private, with methods");
            else if (COLLECTIONS.contains(simple) && (sides.length < 2 || !UNCHANGEABLE.matcher(sides[1]).matches()))
                out.add(path + ": the public static collection " + name + " can be changed from outside; give out Collections.unmodifiable…, List.of or Map.of");
        }
    }

    /** Every break of the rule, in the studio and the add-ons. */
    public static List<String> problems() throws IOException {
        List<String> out = new ArrayList<>();
        List<Sources.Source> all = new ArrayList<>(Sources.core());
        all.addAll(Sources.addOns());
        for (Sources.Source s : all) out.addAll(of(s.path(), Files.readString(TestEnvironment.ROOT.resolve(s.path()))));
        return out;
    }
}
