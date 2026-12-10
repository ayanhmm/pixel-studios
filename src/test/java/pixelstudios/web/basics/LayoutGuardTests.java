package pixelstudios.web.basics;

import pixelstudios.web.basics.layout.Sources;
import pixelstudios.web.basics.layout.Sources.Source;
import testsupport.helpers.Ctx;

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

    static void layoutGuard(Ctx ctx) throws Exception {
        // the guard reads references the way javac would: comments and text don't count, a full name does
        eq(Sources.uses("""
                package pixelstudios.a;
                import pixelstudios.util.U;
                import static pixelstudios.store.backup.Zip.write;
                // import pixelstudios.commented.Out;
                /* pixelstudios.commented.Too */
                class A { String s = "pixelstudios.quoted.Text"; Object o = pixelstudios.http.Req.class; }
                """).stream().toList(), List.of("http", "store.backup", "util"));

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
                if (owner != null && !owner.equals(Sources.addOnOf(s)) && !isApi(other))
                    problems.add(s.path() + " uses '" + other + "', inside the add-on " + owner + "; only its api package may be used");
                if (isApi(s.declared()) && !FOR_API.contains(other))
                    problems.add(s.path() + " uses '" + other + "', but an api package may only use util and http");
            }
        }
        for (Source s : java)
            for (String other : s.uses())
                if (ownerOf.containsKey(other)) problems.add(s.path() + " uses the add-on package '" + other + "'; the studio works without any add-on");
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
        Sources.live().forEach((path, lines) -> {
            if (lines > MOST_LINES) problems.add(path + " is " + lines + " lines; split it (at most " + MOST_LINES + ")");
        });
        check(problems.isEmpty(), "the layout rules are broken:\n  " + String.join("\n  ", problems.subList(0, Math.min(25, problems.size()))));
    }

    private static boolean isApi(String pkg) { return pkg.equals("api") || pkg.endsWith(".api"); }
}
