package pixelstudios.ai.service;

import pixelstudios.ai.LocalModels;
import pixelstudios.ai.ModelRunner;
import pixelstudios.ai.ModelTests;
import pixelstudios.ai.api.LocalModelService;
import pixelstudios.config.Config;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Keeping the entries of locally hosted models, and starting, stopping and testing them. */
public final class LocalModelServiceImpl implements LocalModelService {
    @Override public Resp readFolder(Map<String, Object> body) { return LocalModels.readFolder(body); }

    @Override public Resp log(String id) {
        if (!LocalModels.ALL.containsKey(id)) return Resp.err(404, "No such entry.");
        return Resp.ok(U.obj("log", ModelRunner.logTail(id, 200)));
    }

    @Override public Resp save(Map<String, Object> body) {
        String id = U.str(body, "id");
        Map<String, Object> was = id.isEmpty() ? null : LocalModels.ALL.get(id);
        if (!id.isEmpty() && was == null) return Resp.err(404, "No such entry.");
        Map<String, Object> e = new LinkedHashMap<>(was == null ? U.obj("type", "service", "health", "/health", "page_path", "/", "idle_minutes", 10L, "start_timeout", 120L,
                "folder", "", "start", "", "note", "", "languages", List.of(), "voices", List.of()) : was);
        for (String k : List.of("name", "role", "type", "folder", "port", "start", "health", "page_path", "idle_minutes", "start_timeout", "note"))
            if (body.containsKey(k)) e.put(k, body.get(k) instanceof String s ? s.strip() : body.get(k));
        if (body.containsKey("media")) {   // a scorer or remover: which media it works on (pictures when not said)
            List<Object> media = Config.mediaList(body.get("media"));
            if (media == null) return Resp.err(400, "media must be image, video or audio (or a list of them).");
            if (media.isEmpty()) e.remove("media"); else e.put("media", media);
        }
        for (String k : List.of("languages", "voices")) if (body.containsKey(k)) {
            List<Object> xs = new ArrayList<>();
            for (Object o : body.get(k) instanceof String s ? List.of((Object[]) s.split(",")) : U.list(body.get(k))) { String v = String.valueOf(o).strip(); if (!v.isEmpty()) xs.add(v); }
            e.put(k, xs);
        }
        e.put("show_in", LocalModels.defaultSection(U.str(e, "role")));   // the role decides Connections section
        if (was != null && !U.str(was, "role").equals(U.str(e, "role")) && LocalModels.usedBy(id) != null)
            return Resp.err(400, "The project “" + LocalModels.usedBy(id) + "” makes its videos with this, so its role can't change. Change that project's site first.");
        String bad = LocalModels.error(e, id);
        if (bad != null) return Resp.err(400, bad);
        if (was == null) { e.put("id", U.newId("lm")); e.put("created", U.stamp()); }
        LocalModels.ALL.put(U.str(e, "id"), e);
        StoreFiles.writeJson(LocalModels.path(U.str(e, "id")), e);
        return Resp.ok(LocalModels.out(e));
    }

    @Override public Resp remove(String id) {
        Map<String, Object> e = LocalModels.ALL.get(id);
        if (e == null) return Resp.err(404, "No such entry.");
        if (LocalModels.usedBy(id) != null) return Resp.err(400, "The project “" + LocalModels.usedBy(id) + "” makes its videos with this. Change that project's site first.");
        ModelRunner.stop(id);
        LocalModels.ALL.remove(id);
        Bin.put("local-model", U.str(e, "name"), List.of(LocalModels.path(id)), U.obj("id", id));   // into Recently deleted (2026-12-02)
        StoreChanges.touch(LocalModels.path(id));
        return Resp.ok(U.obj("ok", true));   // its model folder is the owner's: left as it is
    }

    @Override public Resp pickFolder(Map<String, Object> body) { return LocalModels.pickFolder(body); }

    @Override public Resp action(String id, String action, Map<String, Object> body) {
        if (ModelRunner.entry(id) == null) return Resp.err(404, "No such entry.");
        return switch (action) {
            case "start" -> { String bad = ModelRunner.ensure(id); yield bad == null ? Resp.ok(LocalModels.out(ModelRunner.entry(id))) : Resp.err(502, bad); }
            case "stop" -> { String bad = ModelRunner.stop(id); yield bad == null ? Resp.ok(LocalModels.out(ModelRunner.entry(id))) : Resp.err(400, bad); }
            case "check" -> {
                Map<String, Object> e = ModelRunner.entry(id);
                boolean up = ModelRunner.healthy(e);
                if (up) { LocalModels.RUNNING.putIfAbsent(id, new LocalModels.Run(null, System.currentTimeMillis(), new long[]{System.currentTimeMillis()})); ModelRunner.setStatus(id, "running", null); }
                else if (LocalModels.RUNNING.get(id) == null || LocalModels.RUNNING.get(id).process() == null) { LocalModels.RUNNING.remove(id); ModelRunner.setStatus(id, "stopped", null); }
                yield Resp.ok(LocalModels.out(e));
            }
            case "test" -> ModelTests.test(id, body);
            default -> null;
        };
    }
}
