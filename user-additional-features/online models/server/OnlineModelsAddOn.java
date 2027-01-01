package pixelstudios.addons.onlinemodels;

import pixelstudios.addons.AddOns;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * The online models add-on (2027-01-01, the owner: "add a different sound connection provider and ask user to enter a different
 * key"): models that run at a company's computers. The studio asks one exactly as it asks a model on this Mac, by its role
 * ({@code pixelstudios.ai.Models}), so a voice card names either; it is never picked by itself, only by name, since it sends
 * the words away. Each model that can be connected is a folder in user-accessible-models/ (online-model.json).
 */
public final class OnlineModelsAddOn implements AddOns.Server, AddOns.ModelHost {
    private static final String PATH = "online-models";
    private static final Object JOB = new Object();

    public OnlineModelsAddOn() {}

    @Override public void start() { OnlineFiles.moveOldKeys(); }

    /** POST /online-models {from, key, model} connects one, or {own: {name, role, address, model, format, voices?}, key} adds one
     *  of his own; /online-models/try {from, key?, model, text, style?, voice} speaks without keeping anything, or {own, key?,
     *  id?, text?} tests his own; /online-models/&lt;id&gt; {model?, key?, fields?, usage_notes?} changes one; DELETE /online-models/&lt;id&gt;;
     *  /online-models/&lt;id&gt;/make makes something from its card ({@link Make}); GET /online-models/made/&lt;name&gt; shows it, and
     *  POST /online-models/made/&lt;name&gt;/save puts it in the Library. */
    @Override public Response route(Request q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals(PATH)) return null;
        if (q.is("POST", PATH, "try")) return OnlineModels.tryIt(q.body());
        if (q.is("POST", PATH)) return OnlineModels.connect(q.body());
        if (p.size() == 3 && q.method().equals("POST") && p.get(2).equals("make")) return Make.make(p.get(1), q.body());
        if (p.size() == 3 && q.method().equals("GET") && p.get(1).equals("made")) return Make.show(p.get(2));
        if (p.size() == 4 && q.method().equals("POST") && p.get(1).equals("made") && p.get(3).equals("save")) return Make.save(p.get(2), q.body());
        if (p.size() == 2 && q.method().equals("POST")) return OnlineModels.change(p.get(1), q.body());
        if (p.size() == 2 && q.method().equals("DELETE")) return OnlineModels.remove(p.get(1));
        return null;
    }

    /** What can be connected, for the Online models part of ＋ Create → Agents. */
    @Override public Map<String, Object> config() { return Map.of("online_models", OnlineModels.offered(), "own_online_models", OwnModels.offered()); }

    // ------------------------------------------------------------ what the studio asks of a model
    @Override public Map<String, Object> entry(String id) { return OnlineModels.entry(id); }

    @Override public List<Map<String, Object>> entries() { return OnlineModels.entries(); }

    /** Nothing to start: it is ready once it has a key. */
    @Override public String ensure(String id) { return OnlineModels.ready(id); }

    @Override public void used(String id) { /* nothing runs here, so nothing goes idle */ }

    @Override public void status(String id, String status, String error) { /* the same */ }

    @Override public HttpResponse<byte[]> post(Map<String, Object> entry, String path, byte[] data, String type, Map<String, String> headers, int timeout) throws IOException, InterruptedException {
        return OnlineModels.ask(entry, path, data, type, headers == null ? Map.of() : headers, timeout);
    }

    @Override public HttpResponse<byte[]> postStoppable(Map<String, Object> entry, String path, byte[] data, String type, int timeout, BooleanSupplier stop) throws IOException, InterruptedException {
        return stop.getAsBoolean() ? null : post(entry, path, data, type, Map.of(), timeout);
    }

    @Override public Object job() { return JOB; }

    /** None: they aren't websites, and the studio's page lists them with the models. */
    @Override public Map<String, Map<String, Object>> asSites() { return Map.of(); }

    @Override public List<Object> list() { return List.copyOf(OnlineModels.entries()); }

    @Override public void reload() { /* read from the disk each time */ }
}
