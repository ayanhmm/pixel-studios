package pixelstudios.addons.devtests.service;

import pixelstudios.addons.devtests.api.TestCaseService;
import pixelstudios.addons.devtests.api.TestStudioKeys;
import pixelstudios.addons.devtests.dao.TestCaseDao;
import pixelstudios.addons.devtests.dao.TestResultDao;
import pixelstudios.addons.devtests.validation.TestCaseValidator;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The test cases: the ones that come with the add-on, with the user's own over them. */
public final class TestCaseServiceImpl implements TestCaseService {
    private static final int LATELY_DAYS = 30;
    private final TestCaseDao cases;
    private final TestResultDao results;

    public TestCaseServiceImpl(TestCaseDao cases, TestResultDao results) { this.cases = cases; this.results = results; }

    /** Every case by id as it is used, each saying where it comes from; deleted ones only when asked for. */
    private Map<String, Map<String, Object>> every(boolean deleted) {
        Map<String, Map<String, Object>> built = cases.builtIn(), out = new LinkedHashMap<>();
        if (!deleted) built.forEach((id, c) -> out.put(id, from(c, TestStudioKeys.STUDIO)));
        cases.own().forEach((id, c) -> { if (Util.truthy(c, TestStudioKeys.DELETED) == deleted) out.put(id, from(c, built.containsKey(id) ? TestStudioKeys.CHANGED_COPY : TestStudioKeys.YOURS)); });
        return out;
    }

    private static Map<String, Object> from(Map<String, Object> c, String where) { Map<String, Object> m = new LinkedHashMap<>(c); m.put(TestStudioKeys.FROM, where); return m; }

    private Map<String, Object> withLast(Map<String, Object> c) {
        Map<String, Object> last = results.last(Util.str(c, Keys.ID));
        c.put(TestStudioKeys.LAST, last);
        c.put(TestStudioKeys.LATELY, last != null && lately(Util.str(last, TestStudioKeys.AT), Util.str(c, TestStudioKeys.CHANGED)));
        return c;
    }

    private static boolean lately(String at, String changed) {
        try {
            OffsetDateTime ran = OffsetDateTime.parse(at);
            return ran.isAfter(OffsetDateTime.now().minusDays(LATELY_DAYS)) && (changed.isEmpty() || !OffsetDateTime.parse(changed).isAfter(ran));
        } catch (java.time.format.DateTimeParseException e) { return false; }
    }

    @Override public synchronized Response all() {
        List<Object> list = new ArrayList<>(every(false).values().stream().map(this::withLast).toList());
        return Response.ok(Util.obj(TestStudioKeys.CASES, list, TestStudioKeys.FOLDERS, folders(), TestStudioKeys.DELETED, new ArrayList<Object>(every(true).values())));
    }

    /** Every folder with a case in it, the folders around those, and the empty ones the user made. */
    private List<Object> folders() {
        Set<String> out = new LinkedHashSet<>();
        List<String> all = new ArrayList<>();
        for (Map<String, Object> c : every(false).values()) for (Object f : Util.list(c.get(TestStudioKeys.FOLDERS))) all.add(String.valueOf(f));
        all.addAll(cases.folders());
        for (String f : all) { int at = -1; while ((at = f.indexOf('/', at + 1)) > 0) out.add(f.substring(0, at)); out.add(f); }
        return new ArrayList<>(out);
    }

    @Override public synchronized Response summary() {
        long pass = 0, fail = 0, blocked = 0, stale = 0, n = 0;
        for (Map<String, Object> c : every(false).values()) {
            withLast(c);
            n++;
            String r = Util.str(Util.map(c.get(TestStudioKeys.LAST)), TestStudioKeys.RESULT);
            if (r.equals(TestStudioKeys.FAIL)) fail++;   // a fail stays a fail until it is run again, however old it is
            else if (!Util.truthy(c, TestStudioKeys.LATELY)) stale++;
            else if (r.equals(TestStudioKeys.PASS)) pass++;
            else blocked++;
        }
        return Response.ok(Util.obj(TestStudioKeys.CASES, n, TestStudioKeys.PASS, pass, TestStudioKeys.FAIL, fail, TestStudioKeys.BLOCKED, blocked, "stale", stale));
    }

    @Override public synchronized Response one(String id) {
        Map<String, Object> c = every(false).get(id);
        if (c == null) return none();
        withLast(c).put(TestStudioKeys.RESULTS, new ArrayList<Object>(results.of(id)));
        return Response.ok(c);
    }

    private static Response none() { return Response.err(404, "No such test case."); }

    @Override public synchronized Response add(Map<String, Object> body) {
        Map<String, Object> c = Util.obj(Keys.ID, Util.newId("tc"), Keys.NAME, "", Keys.DESCRIPTION, "", TestStudioKeys.FOLDERS, List.of(), TestStudioKeys.START, "", TestStudioKeys.STEPS, List.of(), TestStudioKeys.EXPECT, "", TestStudioKeys.CLEAN_UP, "", TestStudioKeys.COVERS, List.of());
        c.putAll(TestCaseValidator.fields(body));
        c.put(TestStudioKeys.BY, Util.cut(Util.str(body, TestStudioKeys.BY).strip(), 60));
        c.put(TestStudioKeys.MADE, Util.stamp());
        return keep(c);
    }

    private Response keep(Map<String, Object> c) {
        String bad = TestCaseValidator.error(c);
        if (bad != null) return Response.err(400, bad);
        c.keySet().removeAll(List.of(TestStudioKeys.FROM, TestStudioKeys.LAST, TestStudioKeys.LATELY, TestStudioKeys.RESULTS));
        c.put(TestStudioKeys.CHANGED, Util.stamp());
        write(() -> cases.save(c));
        return one(Util.str(c, Keys.ID));
    }

    @Override public synchronized Response change(String id, Map<String, Object> body) {
        Map<String, Object> c = every(false).get(id);
        if (c == null) return none();
        c.putAll(TestCaseValidator.fields(body));
        return keep(c);
    }

    @Override public synchronized Response duplicate(String id) {
        Map<String, Object> c = every(false).get(id);
        if (c == null) return none();
        c.put(Keys.ID, Util.newId("tc"));
        c.put(Keys.NAME, Util.cut(Util.str(c, Keys.NAME), 130) + " (copy)");
        c.put(TestStudioKeys.MADE, Util.stamp());
        return keep(c);
    }

    @Override public synchronized Response delete(String id) {
        Map<String, Object> own = cases.own().get(id);
        boolean built = cases.builtIn().containsKey(id);
        if (own == null) return built ? Response.err(400, "This case comes with the studio, so it stays. You can change it or make a copy.") : none();
        if (built) { write(() -> cases.delete(id)); return one(id); }
        own.put(TestStudioKeys.DELETED, Util.stamp());
        write(() -> cases.save(own));
        return Response.ok(Util.obj(Keys.OK, true));
    }

    @Override public synchronized Response restore(String id) {
        Map<String, Object> own = every(true).get(id);
        if (own == null) return none();
        own.keySet().removeAll(List.of(TestStudioKeys.DELETED, TestStudioKeys.FROM));
        write(() -> cases.save(own));
        return one(id);
    }

    @Override public synchronized Response deleteForGood(String id) {
        if (!every(true).containsKey(id)) return none();
        write(() -> { cases.delete(id); results.delete(id); });
        return Response.ok(Util.obj(Keys.OK, true));
    }

    @Override public synchronized Response addFolder(String text) {
        String path = TestCaseValidator.path(text), bad = TestCaseValidator.folderError(path);
        if (bad != null) return Response.err(400, bad);
        if (folders().contains(path)) return Response.err(400, "There's already a folder called that.");
        List<String> list = cases.folders();
        list.add(path);
        write(() -> cases.saveFolders(list));
        return all();
    }

    @Override public synchronized Response renameFolder(String from, String text) {
        String to = TestCaseValidator.path(text), bad = TestCaseValidator.folderError(to);
        if (bad != null) return Response.err(400, bad);
        if (!folders().contains(from)) return Response.err(404, "No such folder.");
        if (to.equals(from)) return all();
        if (folders().contains(to)) return Response.err(400, "There's already a folder called that.");
        if (to.startsWith(from + "/")) return Response.err(400, "A folder can't go inside itself.");
        List<Map<String, Object>> in = every(false).values().stream().filter(c -> inside(c, from)).toList();
        if (in.stream().anyMatch(c -> !Util.str(c, TestStudioKeys.FROM).equals(TestStudioKeys.YOURS))) return Response.err(400, "Some of its cases come with the studio, so this folder keeps its name. Your own cases can be moved one by one.");
        for (Map<String, Object> c : in) {
            c.put(TestStudioKeys.FOLDERS, new ArrayList<Object>(Util.list(c.get(TestStudioKeys.FOLDERS)).stream().map(f -> moved(String.valueOf(f), from, to)).distinct().toList()));
            c.remove(TestStudioKeys.FROM);   // (its date stays: moving a folder isn't a change to what is tested)
            write(() -> cases.save(c));
        }
        List<String> list = new ArrayList<>(cases.folders().stream().map(f -> moved(f, from, to)).distinct().toList());
        if (!list.contains(to)) list.add(to);
        write(() -> cases.saveFolders(list));
        return all();
    }

    private static boolean under(String folder, String path) { return folder.equals(path) || folder.startsWith(path + "/"); }
    private static boolean inside(Map<String, Object> c, String path) { return Util.list(c.get(TestStudioKeys.FOLDERS)).stream().anyMatch(f -> under(String.valueOf(f), path)); }
    private static String moved(String folder, String from, String to) { return under(folder, from) ? to + folder.substring(from.length()) : folder; }

    @Override public synchronized Response deleteFolder(String path) {
        if (!folders().contains(path)) return Response.err(404, "No such folder.");
        if (every(false).values().stream().anyMatch(c -> inside(c, path))) return Response.err(400, "This folder still has test cases. Move or delete them first.");
        List<String> list = new ArrayList<>(cases.folders().stream().filter(f -> !under(f, path)).toList());
        write(() -> cases.saveFolders(list));
        return all();
    }

    private interface Write { void run() throws IOException; }
    private static void write(Write w) { try { w.run(); } catch (IOException e) { throw new UncheckedIOException("That couldn't be saved: " + e.getMessage(), e); } }
}
