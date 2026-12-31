package pixelstudios.videos.service;

import pixelstudios.http.Response;
import pixelstudios.scenes.Scenes;
import pixelstudios.scenes.script.SceneScript;
import pixelstudios.scenes.script.ScriptEdits;
import pixelstudios.store.Records;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.videos.Model;
import pixelstudios.videos.api.ScriptService;
import pixelstudios.videos.validation.ClipEditValidator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A script edited by hand changes its scenes, the same way the Clips editor does (2026-12-31). */
public final class ScriptServiceImpl implements ScriptService {
    private final SceneServiceImpl scenes = new SceneServiceImpl();
    private final ClipServiceImpl clips = new ClipServiceImpl();

    @Override public Response refused(Map<String, Object> reel, Map<String, Object> body) {
        if (Boolean.TRUE.equals(body.get(SCENES_WIN))) return null;
        ScriptEdits.Plan p = plan(reel, body);
        if (!p.gone().isEmpty() && !Boolean.TRUE.equals(body.get(REMOVE_SCENES)))
            return Response.err(409, "This script leaves out " + String.join(", ", p.gone().stream().map(id -> name(reel, id)).toList()) + ". A scene goes only when remove_scenes is true (it is then in Recently deleted).");
        String bad = problem(reel, p.scenes());
        return bad == null ? null : Response.err(400, bad);
    }

    @Override public void write(Map<String, Object> reel, Map<String, Object> body) {
        String text = Util.str(body, Keys.SCRIPT);
        ScriptEdits.Plan p = Boolean.TRUE.equals(body.get(SCENES_WIN)) ? null : plan(reel, body);
        SceneScript.write(reel, text, () -> {
            if (p == null) return;
            for (String id : p.gone()) scenes.delete(reel, Records.findClip(reel, id));
            List<Object> order = apply(reel, p.scenes());
            List<Object> now = new ArrayList<>(Util.maps(reel.get(Keys.CLIPS)).stream().map(c -> (Object) Util.str(c, Keys.ID)).toList());
            if (!order.equals(now)) clips.order(reel, Util.obj(Keys.CLIP_IDS, order));
        });
    }

    @Override public Response check(Map<String, Object> reel, Map<String, Object> body) {
        ScriptEdits.Plan p = plan(reel, body);
        return Response.ok(Util.obj("changes", p.scenes().stream().filter(w -> w.id() != null && !w.change().isEmpty()).count(), "adds", p.scenes().stream().filter(w -> w.id() == null).count(),
                "removes", p.gone().stream().map(id -> (Object) Util.obj(Keys.ID, id, Keys.NAME, name(reel, id))).toList()));
    }

    @Override public Response split(Map<String, Object> reel, List<Object> parts, String how) {
        List<Map<String, Object>> there = Util.maps(reel.get(Keys.CLIPS));
        List<ScriptEdits.Want> want = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) want.add(new ScriptEdits.Want("use".equals(how) && i < there.size() ? Util.str(there.get(i), Keys.ID) : null, ScriptEdits.piece(String.valueOf(parts.get(i)))));
        String bad = parts.isEmpty() ? "parts: at least one piece of the script" : problem(reel, want);
        if (bad != null) return Response.err(400, bad);
        List<Object> ids = new ArrayList<>();
        SceneScript.write(reel, Util.str(reel, Keys.SCRIPT), () -> ids.addAll(apply(reel, want)));
        Map<String, Object> out = new LinkedHashMap<>(Model.reelOut(reel));
        out.put("split_into", ids);
        return Response.ok(out);
    }

    private static final String SCENES_WIN = "scenes_win", REMOVE_SCENES = "remove_scenes", MAKE_SCENES = "make_scenes";

    private static ScriptEdits.Plan plan(Map<String, Object> reel, Map<String, Object> body) { return ScriptEdits.plan(reel, Util.str(body, Keys.SCRIPT), Boolean.TRUE.equals(body.get(MAKE_SCENES))); }

    /** Everything is asked before anything is changed: a script is taken whole or not at all. */
    private static String problem(Map<String, Object> reel, List<ScriptEdits.Want> want) {
        long more = want.stream().filter(w -> w.id() == null).count();
        if (more > 0 && Util.list(reel.get(Keys.CLIPS)).size() + more > Scenes.MAX_SCENES) return "A video has at most " + Scenes.MAX_SCENES + " scenes.";
        for (int i = 0; i < want.size(); i++) {
            Map<String, Object> change = new LinkedHashMap<>(want.get(i).change());
            if (change.isEmpty()) continue;
            Map<String, Object> clip = want.get(i).id() == null ? Scenes.newClip("") : Records.findClip(reel, want.get(i).id());
            String bad = ClipEditValidator.fieldsError(change);
            if (bad == null) bad = ClipEditValidator.error(reel, clip, change);
            if (bad != null) return "Scene " + (i + 1) + ": " + bad;
        }
        return null;
    }

    /** → the ids of these scenes, in order, the new ones made. */
    private List<Object> apply(Map<String, Object> reel, List<ScriptEdits.Want> want) {
        List<Object> ids = new ArrayList<>();
        for (ScriptEdits.Want w : want) {
            String id = w.id();
            if (id == null) id = Util.str(Util.map(clips.add(reel, Util.obj(Keys.PROMPT, "")).body()), Keys.ID);
            if (!w.change().isEmpty()) scenes.edit(reel, Records.findClip(reel, id), new LinkedHashMap<>(w.change()));
            ids.add(id);
        }
        return ids;
    }

    private static String name(Map<String, Object> reel, String id) {
        List<Map<String, Object>> all = Util.maps(reel.get(Keys.CLIPS));
        for (int i = 0; i < all.size(); i++) if (Util.str(all.get(i), Keys.ID).equals(id)) { String n = Util.str(all.get(i), Keys.NAME); return "scene " + (i + 1) + (n.isBlank() || n.matches("(?i)(clip|scene)\\s*\\d+.*") ? "" : " (" + n + ")"); }
        return "a scene";
    }
}
