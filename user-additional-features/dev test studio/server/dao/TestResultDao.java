package pixelstudios.addons.devtests.dao;

import pixelstudios.addons.devtests.api.TestStudioKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Each case's results, newest first: {@code user-data/results/<case>.json}, and a picture of one in {@code user-data/screenshots/<run>.png|.jpg}. */
public final class TestResultDao {
    /** The most a case keeps: older ones go, with their pictures. */
    public static final int MOST = 40;
    private final Supplier<Path> user;

    public TestResultDao(Supplier<Path> user) { this.user = user; }

    public List<Map<String, Object>> of(String caseId) { return new ArrayList<>(Util.maps(TestCaseDao.read(file(caseId)).get(TestStudioKeys.RESULTS))); }

    public Map<String, Object> last(String caseId) { List<Map<String, Object>> all = of(caseId); return all.isEmpty() ? null : all.get(0); }

    public void add(String caseId, Map<String, Object> result) throws IOException {
        List<Map<String, Object>> all = of(caseId);
        all.add(0, result);
        while (all.size() > MOST) dropPicture(all.remove(all.size() - 1));
        save(caseId, all);
    }

    public void save(String caseId, List<Map<String, Object>> all) throws IOException { TestCaseDao.write(file(caseId), Util.obj(TestStudioKeys.RESULTS, new ArrayList<Object>(all))); }

    public void delete(String caseId) throws IOException {
        for (Map<String, Object> r : of(caseId)) dropPicture(r);
        Files.deleteIfExists(file(caseId));
    }

    /** Keeps the picture under the run's id; answers its file name. */
    public String keepPicture(Map<String, Object> result, Path from, String ending) throws IOException {
        dropPicture(result);
        Path to = user.get().resolve("screenshots").resolve(Util.str(result, Keys.ID) + ending);
        Files.createDirectories(to.getParent());
        Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING);
        return to.getFileName().toString();
    }

    /** The run's picture, or null when it has none. */
    public Path picture(Map<String, Object> result) {
        String name = Util.str(result, TestStudioKeys.SCREENSHOT);
        if (!name.matches("run-[0-9a-f]{16}\\.(png|jpg)")) return null;
        Path p = user.get().resolve("screenshots").resolve(name);
        return Files.isRegularFile(p) ? p : null;
    }

    public void dropPicture(Map<String, Object> result) throws IOException { Path p = picture(result); if (p != null) Files.delete(p); }

    private Path file(String caseId) {
        if (!TestCaseDao.isId(caseId)) throw new IllegalArgumentException("that isn't a test case's id");
        return user.get().resolve(TestStudioKeys.RESULTS).resolve(caseId + ".json");
    }
}
