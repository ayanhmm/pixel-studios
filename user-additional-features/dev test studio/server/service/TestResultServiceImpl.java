package pixelstudios.addons.devtests.service;

import pixelstudios.addons.devtests.api.TestResultService;
import pixelstudios.addons.devtests.api.TestStudioKeys;
import pixelstudios.addons.devtests.dao.TestResultDao;
import pixelstudios.addons.devtests.validation.TestCaseValidator;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/** The results of the runs. */
public final class TestResultServiceImpl implements TestResultService {
    private static final long MOST_BYTES = 6_000_000;
    private final TestResultDao results;

    public TestResultServiceImpl(TestResultDao results) { this.results = results; }

    @Override public synchronized Response save(String caseId, Map<String, Object> body) {
        String result = Util.str(body, TestStudioKeys.RESULT).strip().toLowerCase(java.util.Locale.ROOT), reason = Util.str(body, TestStudioKeys.REASON).replaceAll("\\s+", " ").strip();
        String bad = TestCaseValidator.resultError(result, reason);
        if (bad != null) return Response.err(400, bad);
        String by = Util.cut(Util.str(body, TestStudioKeys.BY).strip(), 60);
        Map<String, Object> run = Util.obj(Keys.ID, Util.newId("run"), TestStudioKeys.AT, Util.stamp(), TestStudioKeys.RESULT, result, TestStudioKeys.REASON, reason, TestStudioKeys.BY, by.isEmpty() ? "You" : by);
        try { results.add(caseId, run); } catch (IOException e) { return cant(e); }
        return Response.ok(run);
    }

    private static Response cant(IOException e) { return Response.err(500, "That couldn't be saved: " + e.getMessage()); }
    private static Map<String, Object> run(List<Map<String, Object>> all, String id) { return all.stream().filter(r -> Util.str(r, Keys.ID).equals(id)).findFirst().orElse(null); }
    private static Response none() { return Response.err(404, "No such result."); }

    @Override public synchronized Response delete(String caseId, String runId) {
        List<Map<String, Object>> all = results.of(caseId);
        Map<String, Object> run = run(all, runId);
        if (run == null) return none();
        try { results.dropPicture(run); all.remove(run); results.save(caseId, all); } catch (IOException e) { return cant(e); }
        return Response.ok(Util.obj(Keys.OK, true));
    }

    @Override public synchronized Response setScreenshot(String caseId, String runId, Path picture) {
        List<Map<String, Object>> all = results.of(caseId);
        Map<String, Object> run = run(all, runId);
        if (run == null) return none();
        try {
            String ending = picture == null ? null : ending(picture);
            if (ending == null) return Response.err(400, "The screenshot is a PNG or JPEG picture.");
            if (Files.size(picture) > MOST_BYTES) return Response.err(400, "That picture is too big: 6 MB at most.");
            run.put(TestStudioKeys.SCREENSHOT, results.keepPicture(run, picture, ending));
            results.save(caseId, all);
        } catch (IOException e) { return cant(e); }
        return Response.ok(run);
    }

    /** By what is in the file, never by its name: ".png", ".jpg", or null for anything else. */
    private static String ending(Path p) throws IOException {
        byte[] b;
        try (InputStream in = Files.newInputStream(p)) { b = in.readNBytes(8); }
        if (b.length == 8 && (b[0] & 0xff) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return ".png";
        return b.length == 8 && (b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xd8 && (b[2] & 0xff) == 0xff ? ".jpg" : null;
    }

    @Override public synchronized Response screenshot(String caseId, String runId) {
        Map<String, Object> run = run(results.of(caseId), runId);
        Path p = run == null ? null : results.picture(run);
        if (p == null) return Response.err(404, "This result has no screenshot.");
        try { return Response.ok(Util.obj("data", "data:image/" + (p.toString().endsWith(".png") ? "png" : "jpeg") + ";base64," + Base64.getEncoder().encodeToString(Files.readAllBytes(p)))); }
        catch (IOException e) { return Response.err(500, "The screenshot can't be read: " + e.getMessage()); }
    }
}
