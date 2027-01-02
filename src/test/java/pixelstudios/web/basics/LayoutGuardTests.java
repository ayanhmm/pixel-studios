package pixelstudios.web.basics;

import pixelstudios.web.basics.layout.AddOnIndependence;
import pixelstudios.web.basics.layout.CardColumns;
import pixelstudios.web.basics.layout.ConfigFiles;
import pixelstudios.web.basics.layout.WordsInCode;
import pixelstudios.web.basics.layout.PageNames;
import pixelstudios.web.basics.layout.SharedState;
import pixelstudios.web.basics.layout.FeatureData;
import pixelstudios.web.basics.layout.FixedColours;
import pixelstudios.web.basics.layout.HelpTexts;
import pixelstudios.web.basics.layout.Sources;
import pixelstudios.web.basics.layout.Sources.Source;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: layout_guard. Reads the source files only (no studio), so the layout can't quietly slip back. */
final class LayoutGuardTests {
    private LayoutGuardTests() {}

    /** The longest a live source file may be. */
    private static final int MOST_LINES = 500;
    /** The packages at the bottom: they use nothing of the studio but each other. */
    private static final Set<String> BOTTOM = Set.of("util", "config", "http");
    /** What an api package (a package's own interfaces and records) may use of the studio. */
    private static final Set<String> FOR_API = Set.of("util", "http");

    static void layoutGuard(TestContext ctx) throws Exception {
        // the guard reads references the way javac would: comments and text don't count, a full name does
        eq(Sources.uses("""
                package pixelstudios.a;
                import pixelstudios.util.Util;
                import static pixelstudios.store.backup.Zip.write;
                // import pixelstudios.commented.Out;
                /* pixelstudios.commented.Too */
                class A { String s = "pixelstudios.quoted.Text"; Object o = pixelstudios.http.Request.class; }
                """).stream().toList(), List.of("http", "store.backup", "util"));
        // …and it sees a feature using another's DAO, and shared state that can be changed
        String asks = "import pixelstudios.store.dao.VideoDao; import pixelstudios.store.dao.UserData;";
        eq((long) FeatureData.of("A.java", "videos.service", asks).size(), 0L);
        eq((long) FeatureData.of("A.java", "app", asks).size(), 0L);
        eq((long) FeatureData.of("A.java", "catalog", asks).size(), 1L);
        eq((long) FeatureData.of("A.java", "addons.x.dao", asks).size(), 1L);
        String ideaDao = "import pixelstudios.store.dao.IdeaDao;";   // (2027-01-02) only the ideas' store and IdeaFiles know their files
        eq((long) FeatureData.of("src/main/java/pixelstudios/ai/service/X.java", "ai.service", ideaDao).size(), 1L);
        eq((long) FeatureData.of("src/main/java/pixelstudios/app/X.java", "app", ideaDao).size(), 1L);
        eq((long) FeatureData.of("src/main/java/pixelstudios/ai/JsonIdeaStore.java", "ai", ideaDao).size(), 0L);
        eq((long) SharedState.of("A.java", """
                class A {
                    public static final int N = 1, M = 2;
                    public static final List<String> L = List.of("a", "b");
                    public static final Map<String, int[]> V = Collections.unmodifiableMap(inside);
                    public static final Object LOCK = new Object();
                    static final Map<String, String> own = new HashMap<>();
                    private static int count;
                    public static String name() { return ""; }
                    public static <T> Map<T, T> none(Map<T, T> in) { return in; }
                    public static final class B {}
                }
                interface C { List<String> OK = List.of(); String S = "s"; default int n() { int[] a = {1}; return a[0]; } }
                """).size(), 0L);
        for (String bad : List.of("public static int count;", "public static volatile String now = \"\";", "static public Runnable then;",
                "public static final Map<String, List<String>> M = new LinkedHashMap<>();", "public static final java.util.List<String> L = new java.util.ArrayList<>();",
                "public static final int[] SIZES = {1, 2};", "public static final String NAMES[] = {};", "public static final AtomicLong REV = new AtomicLong(1);",
                "public static final Set<String> BUSY = ConcurrentHashMap.newKeySet();"))
            eq((long) SharedState.of("A.java", "class A { " + bad + " }").size(), 1L, bad);
        eq((long) SharedState.of("A.java", "class A { public static final Map<String, String> A = new HashMap<>(), B = Map.of(), C = new HashMap<>(); }").size(), 2L);
        eq((long) SharedState.of("A.java", "interface A { List<String> L = new ArrayList<>(); }").size(), 1L);

        // …and an add-on naming a sibling add-on's folder, code or files (the independence rule), but not asking whether it is there
        List<AddOnIndependence.Names> beside = List.of(new AddOnIndependence.Names("film editor", Set.of("film-editor"), Set.of("pixelstudios.addons.filmeditor")));
        eq((long) AddOnIndependence.naming("a/B.java", "import pixelstudios.addons.filmeditor.api.FilmService;", beside).size(), 1L);
        eq((long) AddOnIndependence.naming("a/B.java", "Path p = AddOns.folder(\"film-editor\").resolve(\"x\");", beside).size(), 1L);
        eq((long) AddOnIndependence.naming("a/b.js", "fetch('/addons/film-editor/page/x.js')", beside).size(), 1L);
        eq((long) AddOnIndependence.naming("a/b.sh", "cat ../film editor/README.md; ls user-additional-features/film editor/", beside).size(), 1L);
        eq((long) AddOnIndependence.naming("a/addon.json", "{\"id\": \"x\", \"requires\": [\"film-editor\"]}", beside).size(), 1L);
        eq((long) AddOnIndependence.naming("a/b.js", "if (!ADDONS[\"film-editor\"]) return; // user-additional-features/film editor/ is not read\n/* pixelstudios.addons.filmeditor */", beside).size(), 0L);
        eq((long) AddOnIndependence.naming("a/B.java", "if (AddOns.has(\"film-editor\")) { fetch(\"/api/film-editor/projects\"); } pixelstudios.addons.autopilot.filmeditor.X x;", beside).size(), 0L);

        // …and a card that is a grid without saying its columns, unless it is in the shared list
        String card = ".x-card { display: grid; gap: 6px; border: 1px solid red; }";
        eq((long) CardColumns.of("a.css", card, "").size(), 1L);
        eq((long) CardColumns.of("a.css", card, ":where(.a, .x-card) {}").size(), 0L);
        eq((long) CardColumns.of("a.css", card.replace("gap", "grid-template-columns: 1fr; gap") + ".y { display: grid; }", "").size(), 0L);

        // …and code opening a config file itself, outside the package config (2027-01-02, the storage layer)
        eq((long) ConfigFiles.of("A.java", "scenes", "Path p = Config.options().resolve(\"render-options.json\");").size(), 1L);
        eq((long) ConfigFiles.of("A.java", "ai", "Path p = AddOns.folder(\"x\").resolve(\"resources\").resolve(\"configs\");").size(), 1L);
        eq((long) ConfigFiles.of("A.java", "ai", "read(\"resources/configs/memory.json\");").size(), 1L);
        eq((long) ConfigFiles.of("A.java", "config", "Path p = app.resolve(\"configs\");").size(), 0L);
        eq((long) ConfigFiles.of("A.java", "ai", "// resources/configs/memory.json\nConfig.map(owner, \"memory\", d); String u = \"https://a.example/configs\";").size(), 0L);
        // (2027-01-02) Auto-pilot's words and the built-in cards are written once, in their files
        String ap = "user-additional-features/agent autopilot/user-accessible-functionalities/x/server/X.java";
        eq((long) WordsInCode.of(ap, "Tool t = new AutopilotTools.Tool(\"a\", \"reading\", \"Does a.\", s);").size(), 1L);
        eq((long) WordsInCode.of(ap, "String s = \"\"\"\n  words\n  \"\"\";").size(), 1L);
        eq((long) WordsInCode.of(ap, "Tool t = AutopilotTools.tool(\"a\", \"reading\", s); // new Tool( in a comment \nString w = \"new Tool(\";").size(), 0L);
        eq((long) WordsInCode.of("src/main/java/pixelstudios/a/X.java", "Tool t = new Tool(1);").size(), 0L);
        Map<String, String> long40 = WordsInCode.texts("w.json", pixelstudios.util.Json.parse("{\"tools\": [{\"id\": \"an id that is long enough to be forty letters\", \"description\": \"Look at a picture in the Catalog and say what it shows, {{part}} then more\"}]}"));
        eq(long40.keySet().stream().toList(), List.of("Look at a picture in the Catalog and say"));
        eq((long) WordsInCode.copies("a.js", "const d = 'Look at a picture in the Catalog and say what it shows';", long40).size(), 1L);
        eq((long) WordsInCode.copies("a.js", "const d = 'Look at a picture';", long40).size(), 0L);

        Map<String, String> pages = Map.of("0-studio.js", "function card() {}", "a.js", "const mine = (x) => card(x) + theirs(x);", "b.js", "function theirs() {}\nfunction card() {}");
        List<String> shared = PageNames.problems(new TreeMap<>(pages), Map.of("0-studio.js", PageNames.CORE, "a.js", "a", "b.js", "b"));
        eq((long) shared.size(), 2L);   // b's second card(), and a calling b's theirs(); a calling the studio's card() is as it should be

        List<Source> java = Sources.core();
        check(java.size() > 100, "the sources weren't found", java.size());
        List<String> problems = new ArrayList<>();
        Map<String, Set<String>> uses = new TreeMap<>();
        for (Source s : java) {
            if (!s.declared().equals(s.folder()))
                problems.add(s.path() + " says it is in package '" + s.declared() + "' but sits in the folder for '" + s.folder() + "'");
            Set<String> others = new TreeSet<>(s.uses());
            others.remove(s.declared());
            uses.computeIfAbsent(s.declared(), k -> new TreeSet<>()).addAll(others);
            for (String other : others) {
                if (BOTTOM.contains(s.declared()) && !BOTTOM.contains(other))
                    problems.add(s.path() + " uses '" + other + "', but " + s.declared() + " is at the bottom and uses nothing above it");
                if (isApi(s.declared()) && !FOR_API.contains(other))
                    problems.add(s.path() + " uses '" + other + "', but an api package may only use util and http");
            }
        }
        List<Source> addOns = Sources.addOns();
        check(addOns.size() > 50, "the add-ons' sources weren't found", addOns.size());
        Map<String, String> ownerOf = new TreeMap<>();   // an add-on's package → the add-on it is part of
        for (Source s : addOns) ownerOf.put(s.declared(), Sources.addOnOf(s));
        for (Source s : addOns) {
            if (!(s.folder().isEmpty() || s.declared().endsWith("." + s.folder())))
                problems.add(s.path() + " says it is in package '" + s.declared() + "' but sits in the folder for '…" + s.folder() + "'");
            Set<String> others = new TreeSet<>(s.uses());
            others.remove(s.declared());
            uses.computeIfAbsent(s.declared(), k -> new TreeSet<>()).addAll(others);
            for (String other : others) {
                String owner = ownerOf.get(other);
                if (owner != null && !owner.equals(Sources.addOnOf(s)))   // (2026-12-15) not even its api package: add-ons stay independent
                    problems.add(s.path() + " uses '" + other + "', inside the add-on " + owner + "; separate add-ons never use each other's code");
                if (isApi(s.declared()) && !FOR_API.contains(other))
                    problems.add(s.path() + " uses '" + other + "', but an api package may only use util and http");
            }
        }
        for (Source s : java)
            for (String other : s.uses())
                if (ownerOf.containsKey(other)) problems.add(s.path() + " uses the add-on package '" + other + "'; the studio works without any add-on");
        problems.addAll(AddOnIndependence.problems());
        for (String folder : Sources.withoutReadme())
            problems.add(folder + " has no README.md saying what is in it");
        for (String a : uses.keySet())
            for (String b : uses.get(a))
                if (a.compareTo(b) < 0 && uses.getOrDefault(b, Set.of()).contains(a))
                    problems.add("the packages " + a + " and " + b + " use each other; dependencies go one way");
        for (String path : Sources.reachingIntoStorage())
            problems.add(path + " works out a path under user-data/ itself; ask a class in store.dao");
        for (String path : Sources.routingOutsideWeb())
            problems.add(path + " routes requests; a request is matched in web and handled by a service");
        for (String path : Sources.writingTheirOwnHelpButton())
            problems.add(path + " writes a ? button by hand; call help(\"…\") from ui/help-button.js, the one source of them");
        problems.addAll(CardColumns.problems());
        problems.addAll(PageNames.problems());
        problems.addAll(FeatureData.problems());
        problems.addAll(ConfigFiles.problems());
        problems.addAll(WordsInCode.problems());
        problems.addAll(SharedState.problems());
        // (2026-12-30) a colour written by hand where a variable belongs, so a colour theme can change it (step 8 of the colour themes)
        eq((long) FixedColours.count("a { color: #fff; border: 1px solid rgba(0,0,0,.2) } /* #123456 */ b { color: var(--text) } [id=\"#top\"] &#160;"), 2L);
        check(FixedColours.now().getOrDefault("static/styles/shell", 0) > 100, "the style sheets weren't found", FixedColours.now());
        FixedColours.now().forEach((folder, n) -> {
            int most = FixedColours.MOST.getOrDefault(folder, 0);
            if (n > most) problems.add(folder + " has " + n + " colours written by hand (at most " + most + "); use a variable from shell/themes-and-basics.css (see static/styles/README.md)");
        });
        Sources.live().forEach((path, lines) -> {
            if (lines > MOST_LINES) problems.add(path + " is " + lines + " lines; split it (at most " + MOST_LINES + ")");
        });
        helpTexts(problems);
        check(problems.isEmpty(), "the layout rules are broken:\n  " + String.join("\n  ", problems.subList(0, Math.min(25, problems.size()))));
    }

    /** (2026-12-31) the "?" texts: the guard finds each kind of mistake in a made-up file, then looks at the real ones. */
    private static void helpTexts(List<String> problems) {
        JsonValue ok = JsonValue.obj("title", "Timeline", "where", "Clips editor → Timeline", "short", "Drag clips here to set their order.");
        List<HelpTexts.HelpFile> made = List.of(new HelpTexts.HelpFile("static/help-texts/clips-editor.json", "clips-editor", JsonValue.obj(
                "clips-editor.timeline", ok,
                "clips-editor.site", ok.copy().put("short", "Made on {site}."),
                "clips-editor.unused", ok,
                "library.wrong-area", ok,
                "clips-editor.Bad_Id", ok,
                "clips-editor.long", ok.copy().put("short", "one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen"),
                "clips-editor.points", ok.copy().put("points", JsonValue.arr("a", "b", "c", "d")),
                "clips-editor.markup", ok.copy().put("more", "Press <b>Split</b>.")
        )), new HelpTexts.HelpFile("user-additional-features/x/help-texts.json", "x", JsonValue.obj("clips-editor.timeline", ok)));
        Map<String, String> code = Map.of(
                "static/js/a.js", "help(\"clips-editor.timeline\")\n\n\n\nhelp(\"clips-editor.site\")\n\n\n\nhelp(\"clips-editor.site\", { vals: { site: s.name } })\n\n\n\nhelp(\"clips-editor.gone\")",
                "static/js/b.js", "help(\"Some plain words\")\n// help(\"clips-editor.unused\") in a comment doesn't count\nhelp(\"library.wrong-area\") + help(\"clips-editor.Bad_Id\") + help(\"clips-editor.long\") + help(\"clips-editor.points\") + help(\"clips-editor.markup\")");
        List<String> found = new ArrayList<>(HelpTexts.entryProblems(made));
        found.addAll(HelpTexts.codeProblems(made, code));
        for (String kind : List.of("not a readable id", "doesn't start with its file's area", "the same id is in", "18 at most", "one to three lines", "holds HTML",
                "which no help-texts file has", "clips-editor.unused: used nowhere", "gives it no value", "passes plain words"))
            check(found.stream().anyMatch(p -> p.contains(kind)), "the help-texts guard doesn't see: " + kind, found);
        eq(found.stream().filter(p -> p.contains("gives it no value")).count(), 1L, found);   // the use with vals is fine
        // …and the real files
        List<HelpTexts.HelpFile> files = HelpTexts.files(TestEnvironment.ROOT);
        check(files.size() > 20 && files.stream().anyMatch(f -> f.shown().equals("static/help-texts/clips-editor.json")), "the help-texts files weren't found", files.size());
        problems.addAll(HelpTexts.entryProblems(files));
        problems.addAll(HelpTexts.codeProblems(files, HelpTexts.code(TestEnvironment.ROOT)));
    }

    private static boolean isApi(String pkg) { return pkg.equals("api") || pkg.endsWith(".api"); }
}
