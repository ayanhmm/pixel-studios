package testsupport.helpers;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Files, patterns and addresses, without the checked exceptions. */
public final class Text {
    private Text() {}

    public static String read(Path p) {
        try {
            return Files.readString(p);
        } catch (IOException e) {
            throw new AssertionError("cannot read " + p + ": " + e);
        }
    }

    public static byte[] bytes(Path p) {
        try {
            return Files.readAllBytes(p);
        } catch (IOException e) {
            throw new AssertionError("cannot read " + p + ": " + e);
        }
    }

    public static JsonValue json(Path p) { return JsonValue.parse(read(p)); }

    /** Write text (or bytes), making the folders on the way. */
    public static Path write(Path p, String text) { return write(p, text.getBytes(StandardCharsets.UTF_8)); }

    public static Path write(Path p, byte[] data) {
        try {
            Files.createDirectories(p.toAbsolutePath().getParent());
            Files.write(p, data);
            return p;
        } catch (IOException e) {
            throw new AssertionError("cannot write " + p + ": " + e);
        }
    }

    /** Python's re.findall: group 1 when the pattern has one, else the whole match. */
    public static List<String> findAll(String regex, String text) {
        Matcher m = Pattern.compile(regex).matcher(text);
        List<String> out = new ArrayList<>();
        while (m.find()) out.add(m.groupCount() > 0 ? m.group(1) : m.group());
        return out;
    }

    /** Python's re.search: the match, or null. */
    public static Matcher search(String regex, String text) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m : null;
    }

    public static int count(String text, String part) {
        int n = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) n++;
        return n;
    }

    /** Percent-encoding as Python's urllib.parse.quote does it (a space is %20, / is kept). */
    public static String quote(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20").replace("%2F", "/").replace("*", "%2A").replace("%7E", "~");
    }

    public static String unquote(String s) { return URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8); }

    /** "a=1&b=2" as a map (the first value of each name; empty values left out, as Python's parse_qs does). */
    public static Map<String, String> query(String q) {
        Map<String, String> out = new LinkedHashMap<>();
        if (q == null) return out;
        for (String pair : q.split("&")) {
            int k = pair.indexOf('=');
            if (k < 0 || k == pair.length() - 1) continue;
            out.putIfAbsent(URLDecoder.decode(pair.substring(0, k), StandardCharsets.UTF_8), URLDecoder.decode(pair.substring(k + 1), StandardCharsets.UTF_8));
        }
        return out;
    }
}
