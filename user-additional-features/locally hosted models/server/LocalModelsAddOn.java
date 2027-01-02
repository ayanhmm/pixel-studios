package pixelstudios.addons.localmodels;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.localmodels.service.LocalModelServiceImpl;
import pixelstudios.addons.localmodels.service.LocalModels;
import pixelstudios.addons.localmodels.service.ModelRunner;
import pixelstudios.addons.localmodels.service.ModelTests;
import pixelstudios.addons.localmodels.web.LocalModelRoutes;
import pixelstudios.config.Config;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * The locally hosted models add-on (2026-12-13): tools and models running on this Mac (voices, word timing, a renderer,
 * picture makers, scorers, background removers), their entries in Connections → Locally hosted, starting, stopping and
 * testing them, and the hosts that come with the app (user-accessible-models/). The studio asks a model of a role through
 * {@link AddOns.ModelHost} ({@code pixelstudios.ai.Models}); without this folder it has none.
 */
public final class LocalModelsAddOn implements AddOns.Server, AddOns.ModelHost {
    private final LocalModelRoutes routes = new LocalModelRoutes(new LocalModelServiceImpl());

    public LocalModelsAddOn() {}

    @Override public Response route(Request q) { return routes.route(q); }

    /** At start: the saved entries, and the watch that stops idle hosts (not for one tool on its own, as before). */
    @Override public void start() {
        if (Config.tool()) return;
        LocalModels.load();
        ModelRunner.startWatching();
    }

    // ------------------------------------------------------------ what the studio asks of a model
    @Override public Map<String, Object> entry(String id) { return ModelRunner.entry(id); }

    @Override public List<Map<String, Object>> entries() {
        List<Map<String, Object>> out = new ArrayList<>();
        synchronized (Store.LOCK) { for (Map<String, Object> e : LocalModels.ALL.values()) out.add(new LinkedHashMap<>(e)); }
        for (Map<String, Object> e : out) pixelstudios.addons.localmodels.service.HostNotes.addActing(e);   // (2026-12-29) what each does itself
        return out;
    }

    @Override public String ensure(String id) { return ModelRunner.ensure(id); }

    @Override public void rest(String id) { ModelRunner.rest(id); }
    @Override public void used(String id) { ModelRunner.used(id); }

    @Override public void status(String id, String status, String error) { ModelRunner.setStatus(id, status, error); }

    @Override public HttpResponse<byte[]> post(Map<String, Object> entry, String path, byte[] data, String type, Map<String, String> headers, int timeout) throws IOException, InterruptedException {
        return ModelTests.post(entry, path, data, type, headers, timeout);
    }

    @Override public HttpResponse<byte[]> postStoppable(Map<String, Object> entry, String path, byte[] data, String type, int timeout, BooleanSupplier stop) throws IOException, InterruptedException {
        return ModelTests.postStoppable(entry, path, data, type, timeout, stop);
    }

    @Override public Object job() { return LocalModels.JOB; }

    @Override public Map<String, Map<String, Object>> asSites() { return LocalModels.asSites(); }

    @Override public List<Object> list() { return LocalModels.list(); }

    @Override public void reload() { LocalModels.load(); }

    @Override public List<String> offered(String role) { return pixelstudios.addons.localmodels.service.HostNotes.offered(role); }
}
