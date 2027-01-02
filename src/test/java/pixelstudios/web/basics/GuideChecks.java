package pixelstudios.web.basics;

import pixelstudios.util.Json;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;

/**
 * The user guide (README.md and docs/guide/, 2026-12-15): what the app's help pages rely on. Every "## " part that
 * {@code configs/lists/menu-guides.json} names is in the joined guide, every relative link and picture in the files points at
 * something (and at a heading that is there), and the joined guide has no link that works only on GitHub.
 */
final class GuideChecks {
    private GuideChecks() {}

    private static final Pattern LINK = Pattern.compile("!?\\[[^\\]]*\\]\\(([^)\\s]+)\\)");

    /** {@code joined} is what GET /api/docs/human answers. */
    static void run(String joined) throws IOException {
        List<String> problems = new ArrayList<>();
        // the parts the help pages show, by the start of their heading (2027-01-02: in the Guides menu's list, no longer in guides.js)
        int named = 0;
        for (Map<String, Object> g : Util.maps(Util.map(Json.parse(Files.readString(TestEnvironment.ROOT.resolve("src/main/resources/configs/lists/menu-guides.json")))).get("pages"))) {
            if (!"human".equals(Util.str(g, "guide"))) continue;
            for (Object h : Util.list(g.get("headings"))) {
                named++;
                int at = 0, count = 0;
                while ((at = joined.indexOf("\n## " + h, at)) >= 0) { count++; at++; }
                if (count != 1) problems.add("menu-guides.json names the part '" + h + "', found " + count + " times in the guide (once is right)");
            }
        }
        if (named < 10) problems.add("only " + named + " parts named in menu-guides.json: the check can't read it");
        // links and pictures of the files
        List<Path> files = new ArrayList<>(List.of(TestEnvironment.ROOT.resolve("README.md")));
        try (Stream<Path> s2 = Files.list(TestEnvironment.ROOT.resolve("docs/guide"))) { s2.filter(p -> p.toString().endsWith(".md")).sorted().forEach(files::add); }
        for (Path f : files) {
            boolean fence = false;
            int n = 0;
            for (String line : Files.readAllLines(f)) {
                n++;
                if (line.startsWith("```")) fence = !fence;
                if (fence) continue;
                Matcher m = LINK.matcher(line);
                while (m.find()) {
                    String url = m.group(1);
                    if (url.matches("(?i)(https?|mailto):.*")) continue;
                    String at = TestEnvironment.ROOT.relativize(f).toString().replace('\\', '/') + ":" + n + " " + url;
                    int hash = url.indexOf('#');
                    String file = hash < 0 ? url : url.substring(0, hash), anchor = hash < 0 ? "" : url.substring(hash + 1);
                    Path target = file.isEmpty() ? f : f.getParent().resolve(file).normalize();
                    if (file.startsWith("/")) problems.add(at + " is an absolute path: GitHub can't follow it");
                    else if (!Files.exists(target)) problems.add(at + " points at nothing");
                    else if (!anchor.isEmpty() && target.toString().endsWith(".md") && !headings(target).contains(anchor)) problems.add(at + " points at no heading");
                }
            }
        }
        // the app shows the files joined: a link up and out of docs/guide/ would lead nowhere there (pictures are mapped)
        Matcher up = Pattern.compile("(?<!!)\\[[^\\]]*\\]\\((\\.\\./[^)\\s]+)\\)").matcher(joined);
        while (up.find()) problems.add("the joined guide links to " + up.group(1) + ", which works on GitHub only");
        check(problems.isEmpty(), "the guide has problems:\n  " + String.join("\n  ", problems.subList(0, Math.min(20, problems.size()))));
    }

    /** GitHub's address of each heading: lower case, letters and digits kept, spaces and dashes to dashes, the rest dropped. */
    private static List<String> headings(Path md) throws IOException {
        List<String> out = new ArrayList<>();
        boolean fence = false;
        for (String line : Files.readAllLines(md)) {
            if (line.startsWith("```")) fence = !fence;
            if (!fence && line.matches("#{1,6} .*"))
                out.add(line.replaceFirst("^#+\\s+", "").toLowerCase().replaceAll("[`*_]", "").replaceAll("[^\\p{L}\\p{N} -]", "").replace(' ', '-'));
        }
        return out;
    }
}
