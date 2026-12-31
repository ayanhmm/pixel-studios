package pixelstudios.web.basics.layout;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * A card (a box with an outline) that is a grid says how wide its column is. Left unsaid, the column is as wide as its widest row
 * and the card's contents hang over its edge. The studio's cards are listed in styles/shell/cards-keep-their-width.css.
 */
public final class CardColumns {
    private CardColumns() {}

    private static final Pattern RULE = Pattern.compile("([^{}]+)\\{([^{}]*)\\}"), COMMENT = Pattern.compile("(?s)/\\*.*?\\*/");
    private static final Pattern OUTLINE = Pattern.compile("(?<![a-z-])border(-left)?: *[12]px");
    private static final Pattern FLOATS = Pattern.compile("position: *(absolute|fixed)");   // a menu is as wide as its words
    private static final String LIST = "static/styles/shell/cards-keep-their-width.css";

    /** The cards of one style sheet that say no columns and aren't in the shared list. */
    public static List<String> of(String path, String css, String listed) {
        List<String> out = new ArrayList<>();
        Matcher m = RULE.matcher(COMMENT.matcher(css).replaceAll(""));
        while (m.find()) {
            String body = m.group(2);
            if (!body.contains("display: grid") || body.contains("grid-template") || body.contains("grid-auto") || body.contains("place-")
                    || !OUTLINE.matcher(body).find() || FLOATS.matcher(body).find()) continue;
            for (String one : m.group(1).strip().split("\\s*,\\s*")) {
                String name = one.substring(one.lastIndexOf(' ') + 1);
                if (!Pattern.compile("[( ]" + Pattern.quote(name) + "[,)]").matcher(listed).find())
                    out.add(path + ": the card " + one + " is a grid that doesn't say its columns, so a long row makes its contents hang over its edge; add it to "
                            + LIST + " (an add-on: grid-template-columns: minmax(0, 1fr) in its own rule)");
            }
        }
        return out;
    }

    /** Every style sheet of the studio (against the shared list) and of its add-ons (on their own). */
    public static List<String> problems() throws IOException {
        List<String> out = new ArrayList<>();
        String listed = COMMENT.matcher(Files.readString(Path.of(LIST))).replaceAll("");
        for (String root : List.of("static/styles", "user-additional-features"))
            try (Stream<Path> all = Files.walk(Path.of(root))) {
                for (Path p : all.filter(f -> f.toString().endsWith(".css")).sorted().toList())
                    out.addAll(of(p.toString(), Files.readString(p), root.startsWith("static") ? listed : ""));
            }
        return out;
    }
}
