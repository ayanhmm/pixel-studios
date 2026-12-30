package pixelstudios.ai;

import pixelstudios.ai.api.AiKeys;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The embedder role (2026-12-13, owner): a locally hosted model that turns texts into numbers (vectors), so texts that mean
 * alike get numbers that lie close. {@code POST /embed {"texts": ["…", …]}} answers {@code {"vectors": [[…], …]}}, one
 * vector per text, all the same length. The studio knows the role, never the model: any host that answers this does.
 * The semantic search add-on asks here; nothing in the studio calls a host's /embed another way. The models themselves
 * are the locally hosted models add-on's, reached through {@link Models} (none without it).
 */
public final class Embedders {
    private Embedders() {}

    public static final String ROLE = ModelRole.EMBEDDER.id;
    /** Most texts sent in one call. */
    public static final int BATCH = 32;

    /** The locally hosted embedders: [{id, name}]. */
    public static List<Map<String, Object>> list() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> e : Models.all(ModelRole.EMBEDDER))
            if (Util.str(e, Keys.TYPE).equals("service")) out.add(Util.obj(Keys.ID, Util.str(e, Keys.ID), Keys.NAME, Util.str(e, Keys.NAME)));
        return out;
    }

    /** Its name, or null when there is no such embedder. */
    public static String name(String id) {
        for (Map<String, Object> e : list()) if (Util.str(e, Keys.ID).equals(id)) return Util.str(e, Keys.NAME);
        return null;
    }

    /** One vector per text from that embedder (started if needed), in batches of {@link #BATCH}. Outside the lock. */
    public static List<float[]> embed(String id, List<String> texts) throws IOException, InterruptedException {
        List<float[]> out = new ArrayList<>();
        for (int i = 0; i < texts.size(); i += BATCH) {
            List<String> part = texts.subList(i, Math.min(texts.size(), i + BATCH));
            byte[] body = Json.write(Util.obj(AiKeys.TEXTS, new ArrayList<Object>(part))).getBytes(StandardCharsets.UTF_8);
            out.addAll(vectors(call(id, body), part.size(), out.isEmpty() ? 0 : out.get(0).length));
        }
        return out;
    }

    /** One /embed call, made once more when the model's server dropped the connection without answering (a busy
     *  server can close one it kept open); any other failure is thrown at once. */
    private static byte[] call(String id, byte[] body) throws IOException, InterruptedException {
        try { return Models.call(id, ModelRole.EMBEDDER, body, "application/json", 120); }
        catch (IOException e) {
            if (e.getMessage() == null || !e.getMessage().contains("received no bytes")) throw e;
            Thread.sleep(250);
            return Models.call(id, ModelRole.EMBEDDER, body, "application/json", 120);
        }
    }

    /** The vectors in an /embed answer, checked: n of them, all of one length (dims, when already known), finite. */
    static List<float[]> vectors(byte[] answer, int n, int dims) throws IOException {
        Object parsed;
        try { parsed = Json.parse(new String(answer, StandardCharsets.UTF_8)); }
        catch (RuntimeException e) { throw new IOException("its /embed answer isn't JSON"); }
        List<Object> vs = parsed instanceof Map<?, ?> ? Util.list(Util.map(parsed).get(AiKeys.VECTORS)) : List.of();
        if (vs.size() != n) throw new IOException("its /embed answer has " + vs.size() + " vectors for " + n + " texts");
        List<float[]> out = new ArrayList<>();
        for (Object v : vs) {
            List<Object> nums = Util.list(v);
            if (nums.isEmpty() || nums.size() > 8192) throw new IOException("a vector in its /embed answer has " + nums.size() + " numbers");
            if (dims == 0) dims = nums.size();
            if (nums.size() != dims) throw new IOException("its /embed vectors aren't all the same length");
            float[] f = new float[dims];
            for (int k = 0; k < dims; k++) {
                if (!(nums.get(k) instanceof Number x) || !Double.isFinite(x.doubleValue())) throw new IOException("a vector in its /embed answer has something that isn't a number");
                f[k] = x.floatValue();
            }
            out.add(f);
        }
        return out;
    }

    /** How alike two vectors are: -1 to 1 (1: the same direction). */
    public static double alike(float[] a, float[] b) {
        double dot = 0, na = 0, nb = 0;
        for (int k = 0; k < Math.min(a.length, b.length); k++) { dot += a[k] * b[k]; na += a[k] * a[k]; nb += b[k] * b[k]; }
        return na == 0 || nb == 0 ? 0 : dot / Math.sqrt(na * nb);
    }

    /** The Test button for an embedder (the locally hosted models add-on's ModelTests asks it): three short texts, and whether the two alike ones come out closest. */
    public static Map<String, Object> test(String id) throws IOException, InterruptedException {
        List<float[]> v = embed(id, List.of("a red apple on a table", "a green apple", "a city street at night"));
        double near = alike(v.get(0), v.get(1)), far = alike(v.get(0), v.get(2));
        String said = String.format(java.util.Locale.ROOT, "“a red apple on a table” is %.2f alike “a green apple” and %.2f alike “a city street at night”", near, far);
        return near > far ? Util.obj(Keys.OK, true, Keys.MESSAGE, "It answers /embed with " + v.get(0).length + " numbers a text; " + said + ".")
                : Util.obj(Keys.OK, false, Keys.MESSAGE, "It answers /embed, but the apples don't come out closest: " + said + ".");
    }
}
