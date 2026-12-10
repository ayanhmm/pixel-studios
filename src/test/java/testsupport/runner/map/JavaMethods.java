package testsupport.runner.map;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Splits a Java file into its methods, so a change inside one method runs only the groups that ran that method. */
public final class JavaMethods {
    private JavaMethods() {}

    /** A file's fields, initialisers and class lines: everything outside its methods. */
    public static final String BODY = "(class body)";

    /** Where a method is (lines, and characters in the text) and a hash of its code. */
    public record Part(int first, int last, String hash, int from, int to) {}

    private static final Set<String> KEYWORDS = Set.of("if", "for", "while", "switch", "catch", "synchronized", "try", "do", "else", "return", "new", "throw", "finally");
    private static final Pattern CLASS = Pattern.compile("\\b(class|interface|enum|record)\\s+(\\w+)");
    private static final Pattern METHOD = Pattern.compile("(\\w+)\\s*\\([^()]*(?:\\([^()]*\\)[^()]*)*\\)\\s*(throws\\s[\\w\\s.,<>]+)?$");

    /** The text with comments (and, unless keepStrings, string and char literals) turned into spaces; lines kept. */
    public static String blank(String text, boolean keepStrings) {
        StringBuilder out = new StringBuilder(text.length());
        int i = 0, n = text.length();
        while (i < n) {
            char c = text.charAt(i);
            if (text.startsWith("//", i)) {
                int j = text.indexOf('\n', i);
                j = j < 0 ? n : j;
                spaces(out, text, i, j);
                i = j;
            } else if (text.startsWith("/*", i)) {
                int j = text.indexOf("*/", i + 2);
                j = j < 0 ? n : j + 2;
                spaces(out, text, i, j);
                i = j;
            } else if (text.startsWith("\"\"\"", i)) {
                int j = text.indexOf("\"\"\"", i + 3);
                j = j < 0 ? n : j + 3;
                if (keepStrings) out.append(text, i, j);
                else spaces(out, text, i, j);
                i = j;
            } else if (c == '"' || c == '\'') {
                int j = i + 1;
                while (j < n && text.charAt(j) != c && text.charAt(j) != '\n') j += text.charAt(j) == '\\' ? 2 : 1;
                j = Math.min(j + 1, n);
                if (keepStrings) out.append(text, i, j);
                else spaces(out, text, i, j);
                i = j;
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    private static void spaces(StringBuilder out, String text, int from, int to) {
        for (int k = from; k < to; k++) out.append(text.charAt(k) == '\n' ? '\n' : ' ');
    }

    private record Open(String kind, String name, int start) {}
    private record Span(String name, int from, int to) {}

    /**
     * Every method and constructor, plus BODY for the rest. A key is Class.method (Outer.Inner.method for nested
     * classes), with #2, #3 … for overloads; comments never count, and neither do the import lines.
     */
    public static Map<String, Part> of(String text) {
        String code = blank(text, true), skel = blank(text, false);
        int[] lineAt = new int[skel.length() + 1];
        int ln = 1;
        for (int i = 0; i < skel.length(); i++) {
            lineAt[i] = ln;
            if (skel.charAt(i) == '\n') ln++;
        }
        lineAt[skel.length()] = ln;
        List<Open> stack = new ArrayList<>();
        List<Span> spans = new ArrayList<>();
        int last = 0;
        for (int i = 0; i < skel.length(); i++) {
            char ch = skel.charAt(i);
            if (ch == ';' || ch == '}') {
                if (ch == '}' && !stack.isEmpty()) {
                    Open o = stack.remove(stack.size() - 1);
                    if (o.kind().equals("method")) spans.add(new Span(o.name(), o.start(), i + 1));
                }
                last = i + 1;
            } else if (ch == '{') {
                String header = skel.substring(last, i);
                String top = stack.isEmpty() ? "class" : stack.get(stack.size() - 1).kind();
                String kind = "block", name = null;
                if (top.equals("class")) {
                    String h = header.replaceAll("@\\w+(\\([^()]*\\))?", " ").strip();
                    Matcher m = CLASS.matcher(h);
                    if (m.find() && !h.substring(0, m.start()).contains("=") && !h.substring(0, m.start()).contains("new ")) {
                        kind = "class";
                        name = m.group(2);
                    } else {
                        m = METHOD.matcher(h);
                        List<String> classes = stack.stream().filter(o -> o.kind().equals("class")).map(Open::name).toList();
                        if (m.find() && !KEYWORDS.contains(m.group(1))) {
                            String before = h.substring(0, m.start());
                            if (!before.contains("=") && !before.contains("new ")
                                    && (before.matches("(?s).*[\\w>\\]?]\\s+$") || (!classes.isEmpty() && m.group(1).equals(classes.get(classes.size() - 1))))) {
                                kind = "method";
                                List<String> full = new ArrayList<>(classes);
                                full.add(m.group(1));
                                name = String.join(".", full);
                            }
                        }
                    }
                }
                int start = last + header.length() - header.stripLeading().length();
                stack.add(new Open(kind, name, start));
                if (!kind.equals("method")) last = i + 1;
            }
        }
        spans.sort(Comparator.comparingInt(Span::from));
        Map<String, Part> out = new LinkedHashMap<>();
        Map<String, Integer> seen = new HashMap<>();
        StringBuilder outside = new StringBuilder();
        int pos = 0;
        for (Span s : spans) {
            int k = seen.merge(s.name(), 1, Integer::sum);
            String key = k == 1 ? s.name() : s.name() + "#" + k;
            String body = String.join("\n", code.substring(s.from(), s.to()).lines().map(String::stripTrailing).toList());
            out.put(key, new Part(lineAt[s.from()], lineAt[s.to() - 1], hash(body), s.from(), s.to()));
            if (s.from() >= pos) outside.append(code, pos, s.from());
            pos = Math.max(pos, s.to());
        }
        outside.append(code.substring(pos));
        String rest = String.join("\n", Arrays.stream(outside.toString().split("\n")).map(String::stripTrailing)
                .filter(l -> !l.isBlank() && !l.matches("\\s*(import|package)\\s.*")).toList());
        out.put(BODY, new Part(0, 0, hash(rest), 0, 0));
        return out;
    }

    /** The key of the method a line is in (BODY when it is in none). */
    public static String at(Map<String, Part> parts, int line) {
        for (var e : parts.entrySet())
            if (!e.getKey().equals(BODY) && e.getValue().first() <= line && line <= e.getValue().last()) return e.getKey();
        return BODY;
    }

    /** The first 16 characters of the text's SHA-1. */
    public static String hash(String s) { return hash(s.getBytes(StandardCharsets.UTF_8)); }

    public static String hash(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(b)).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
