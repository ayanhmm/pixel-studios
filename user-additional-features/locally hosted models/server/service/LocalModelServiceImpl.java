package pixelstudios.addons.localmodels.service;

import pixelstudios.ai.api.AiKeys;
import pixelstudios.util.Keys;
import pixelstudios.addons.localmodels.api.LocalModelService;
import pixelstudios.config.Config;
import pixelstudios.connections.UsageNotes;
import pixelstudios.connections.api.ConnectionKeys;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Keeping the entries of locally hosted models, and starting, stopping and testing them. */
public final class LocalModelServiceImpl implements LocalModelService {
    @Override public Response readFolder(Map<String, Object> body) { return LocalModels.readFolder(body); }

    @Override public Response log(String id) {
        if (!LocalModels.ALL.containsKey(id)) return Response.err(404, "No such entry.");
        return Response.ok(Util.obj(Keys.LOG, ModelRunner.logTail(id, 200)));
    }

    @Override public Response memory(String id) {
        Map<String, Object> e = ModelRunner.entry(id);
        if (e == null) return Response.err(404, "No such entry.");
        return Response.ok(Util.obj(HostSettings.NEEDS_GB, HostSettings.needsGb(e), "free_gb", Math.round(FreeMemory.gb() * 10) / 10.0));
    }

    @Override public Response save(Map<String, Object> body) {
        String id = Util.str(body, Keys.ID);
        Map<String, Object> was = id.isEmpty() ? null : LocalModels.ALL.get(id);
        if (!id.isEmpty() && was == null) return Response.err(404, "No such entry.");
        Map<String, Object> e = new LinkedHashMap<>(was == null ? Util.obj(Keys.TYPE, "service", AiKeys.HEALTH, "/health", AiKeys.PAGE_PATH, "/", AiKeys.IDLE_MINUTES, 10L, AiKeys.START_TIMEOUT, 120L,
                Keys.FOLDER, "", Keys.START, "", Keys.NOTE, "", AiKeys.LANGUAGES, List.of(), Keys.VOICES, List.of()) : was);
        for (String k : List.of("name", "role", "type", "folder", "port", "start", "health", "page_path", "idle_minutes", "start_timeout", "note"))
            if (body.containsKey(k)) e.put(k, body.get(k) instanceof String s ? s.strip() : body.get(k));
        if (body.containsKey(Keys.MEDIA)) {   // a scorer or remover: which media it works on (pictures when not said)
            List<Object> media = Config.mediaList(body.get(Keys.MEDIA));
            if (media == null) return Response.err(400, "media must be image, video or audio (or a list of them).");
            if (media.isEmpty()) e.remove(Keys.MEDIA); else e.put(Keys.MEDIA, media);
        }
        for (String k : List.of("languages", "voices")) if (body.containsKey(k)) {
            List<Object> xs = new ArrayList<>();
            for (Object o : body.get(k) instanceof String s ? List.of((Object[]) s.split(",")) : Util.list(body.get(k))) { String v = String.valueOf(o).strip(); if (!v.isEmpty()) xs.add(v); }
            e.put(k, xs);
        }
        if (body.containsKey(ConnectionKeys.USAGE_NOTES)) {   // the owner's notes on it: what it's good for, and a line for each voice
            String wrong = UsageNotes.error(body);
            if (wrong != null) return Response.err(400, wrong);
            UsageNotes.keep(e, body, HostNotes.builtIn(e));
        }
        if (body.containsKey(Keys.SETTINGS)) {   // (2026-12-30) the model's own settings
            String wrong = HostSettings.pick(e, body.get(Keys.SETTINGS));
            if (wrong != null) return Response.err(400, wrong);
        }
        e.put(AiKeys.SHOW_IN, LocalModels.defaultSection(Util.str(e, Keys.ROLE)));   // the role decides Connections section
        if (was != null && !Util.str(was, Keys.ROLE).equals(Util.str(e, Keys.ROLE)) && LocalModels.usedBy(id) != null)
            return Response.err(400, "The project “" + LocalModels.usedBy(id) + "” makes its videos with this, so its role can't change. Change that project's site first.");
        String bad = LocalModels.error(e, id);
        if (bad != null) return Response.err(400, bad);
        if (was == null) { e.put(Keys.ID, Util.newId("lm")); e.put(Keys.CREATED, Util.stamp()); }
        LocalModels.put(Util.str(e, Keys.ID), e);
        StoreFiles.writeJson(LocalModels.path(Util.str(e, Keys.ID)), e);
        return Response.ok(LocalModels.out(e));
    }

    @Override public Response remove(String id) {
        Map<String, Object> e = LocalModels.ALL.get(id);
        if (e == null) return Response.err(404, "No such entry.");
        if (LocalModels.usedBy(id) != null) return Response.err(400, "The project “" + LocalModels.usedBy(id) + "” makes its videos with this. Change that project's site first.");
        ModelRunner.stop(id);
        LocalModels.remove(id);
        Bin.put("local-model", Util.str(e, Keys.NAME), List.of(LocalModels.path(id)), Util.obj(Keys.ID, id));   // into Recently deleted (2026-12-02)
        StoreChanges.touch(LocalModels.path(id));
        return Response.ok(Util.obj(Keys.OK, true));   // its model folder is the owner's: left as it is
    }

    @Override public Response setups() { return ModelSetup.list(); }

    @Override public Response setUp(Map<String, Object> body) { return ModelSetup.begin(body); }

    @Override public Response stopSetup() { return ModelSetup.stop(); }

    @Override public Response pickFolder(Map<String, Object> body) { return LocalModels.pickFolder(body); }

    @Override public Response action(String id, String action, Map<String, Object> body) {
        if (ModelRunner.entry(id) == null) return Response.err(404, "No such entry.");
        return switch (action) {
            case "start" -> { String bad = ModelRunner.ensure(id); yield bad == null ? Response.ok(LocalModels.out(ModelRunner.entry(id))) : Response.err(502, bad); }
            case "stop" -> { String bad = ModelRunner.stop(id); yield bad == null ? Response.ok(LocalModels.out(ModelRunner.entry(id))) : Response.err(400, bad); }
            case "check" -> {
                Map<String, Object> e = ModelRunner.entry(id);
                boolean up = ModelRunner.healthy(e);
                if (up) { LocalModels.seenRunning(id, new LocalModels.Run(null, System.currentTimeMillis(), new long[]{System.currentTimeMillis()})); ModelRunner.setStatus(id, "running", null); }
                else if (LocalModels.RUNNING.get(id) == null || LocalModels.RUNNING.get(id).process() == null) { LocalModels.notRunning(id); ModelRunner.setStatus(id, "stopped", null); }
                yield Response.ok(LocalModels.out(e));
            }
            case "test" -> ModelTests.test(id, body);
            default -> null;
        };
    }
}
