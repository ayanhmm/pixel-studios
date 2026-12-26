package pixelstudios.web;

import pixelstudios.util.Computer;
import pixelstudios.addons.AddOns;
import pixelstudios.config.Config;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** The guide shown under How to use (2026-12-11): README.md's opening lines, then every docs/guide/*.md in the order of
 *  their names, each without its own "# " title. Together they are the guide README.md used to be, word for word, so
 *  the app's pages that show one "## " part of it still find it. A chapter that is an add-on's (2026-12-13: Local models) is
 *  the add-on's own guide/&lt;same name&gt;.md while the add-on is installed; without it, the studio's short chapter says so. */
final class HumanGuide {
    private HumanGuide() {}

    static final String FRONT = "README.md";
    static final String FOLDER = "docs/guide";

    /** The files it is made of, in order: README.md, then the guides. Missing ones are left out. */
    static List<Path> files() throws IOException {
        List<Path> out = new ArrayList<>();
        Path front = Config.app().resolve(FRONT), dir = Config.app().resolve(FOLDER);
        if (Files.exists(front)) out.add(front);
        if (Files.isDirectory(dir)) {
            try (Stream<Path> s = Files.list(dir)) {
                s.filter(p -> p.getFileName().toString().endsWith(".md") && !p.getFileName().toString().equals("README.md"))
                        .sorted().forEach(p -> out.add(ofAddOn(p)));
            }
        }
        return out;
    }

    /** An installed add-on's own copy of a chapter (its guide/ folder, the same file name), else the chapter. */
    static Path ofAddOn(Path chapter) {
        for (AddOns.AddOn a : AddOns.ON.values()) {
            if (a.problem() != null) continue;
            Path own = a.folder().resolve("guide").resolve(chapter.getFileName().toString());
            if (Files.isRegularFile(own)) return own;
        }
        return chapter;
    }

    /** The whole guide's text ("" when there is none). */
    static String text() throws IOException {
        StringBuilder b = new StringBuilder();
        for (Path p : files()) {
            String t = Computer.words(Files.readString(p));
            if (p.getFileName().toString().equals(FRONT) && p.getParent().equals(Config.app())) {
                int first = t.startsWith("## ") ? 0 : t.indexOf("\n## ");
                b.append((first < 0 ? t : t.substring(0, first)).replaceAll("(?m)^\\[!\\[.*\\R\\R?", ""));   // only its opening lines, without GitHub's badges: the rest is for GitHub
            } else {
                if (t.startsWith("# ")) {   // its own title is for reading the file on its own
                    int end = t.indexOf("\n\n");
                    t = end < 0 ? "" : t.substring(end + 2);
                }
                b.append('\n').append(t);
            }
        }
        return b.toString();
    }

    /** When any part last changed, in milliseconds (0 when there is none). */
    static long updated() throws IOException {
        long last = 0;
        for (Path p : files()) last = Math.max(last, Files.getLastModifiedTime(p).toMillis());
        return last;
    }
}
