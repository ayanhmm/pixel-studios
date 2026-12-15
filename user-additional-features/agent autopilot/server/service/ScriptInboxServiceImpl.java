package pixelstudios.addons.autopilot.service;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.ScriptInboxService;
import pixelstudios.addons.autopilot.dao.ScriptInboxDao;
import pixelstudios.addons.autopilot.validation.ScriptCleaner;
import pixelstudios.connections.Posts;
import pixelstudios.http.Internal;
import pixelstudios.http.Resp;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import pixelstudios.videos.Model;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The script inbox: AI agents write video scripts here for the owner to review, change and turn into videos.
 * Agents may write the file themselves (the studio needn't be running) or POST /api/agent-scripts.
 * Nothing becomes a video until the owner presses Create in the Script inbox. The folder isn't watched (2026-12-03,
 * The owner): the AI Scripts page reads it when asked, with its Refresh button (POST /api/agent-scripts/refresh).
 * Its methods are called under Store.LOCK (except {@link #count}).
 */
public final class ScriptInboxServiceImpl implements ScriptInboxService {
    private static final long MAX_BYTES = 512 * 1024;

    @Override public int count() { return ScriptInboxDao.files().size(); }

    /** One file as the page sees it: the cleaned script, or an error the owner can read. */
    static Map<String, Object> read(Path f) {
        String name = f.getFileName().toString();
        Map<String, Object> out = U.obj(Keys.NAME, name);
        try {
            out.put(AutopilotKeys.MODIFIED, U.stamp(Files.getLastModifiedTime(f).toMillis()));
            if (Files.size(f) > MAX_BYTES) return err(out, "This file is too big (over 512 KB) to be a script.");
            Object v = Json.parse(Files.readString(f));
            if (!(v instanceof Map)) return err(out, "This file isn't a script: it should hold one JSON object {\"title\": …}.");
            out.putAll(ScriptCleaner.clean(U.map(v)));
            out.put(Keys.OK, true);
        } catch (IllegalArgumentException e) {
            return err(out, "This file isn't valid JSON: " + e.getMessage());
        } catch (IOException e) {
            return err(out, "Couldn't read this file: " + e.getMessage());
        }
        return out;
    }

    private static Map<String, Object> err(Map<String, Object> out, String message) {
        out.put(Keys.OK, false);
        out.put(Keys.ERROR, message);
        return out;
    }

    @Override public Resp list() {
        List<Object> out = new ArrayList<>();
        for (Path f : ScriptInboxDao.files()) out.add(read(f));
        return Resp.ok(U.obj(Keys.SCRIPTS, out, Keys.FOLDER, ScriptInboxDao.dir().toString()));
    }

    /** An agent hands in a script through the API. */
    @Override public Resp handIn(Map<String, Object> body) throws IOException {
        Map<String, Object> s = ScriptCleaner.clean(body);
        if (U.str(s, Keys.TITLE).isEmpty() && U.str(s, Keys.SCRIPT).isEmpty() && U.list(s.get(Keys.PROMPTS)).isEmpty())
            return Resp.err(400, "A script needs at least a title, a script or clip ideas.");
        if (!U.str(body, Keys.PROJECT).isEmpty() && U.str(s, Keys.PROJECT).isEmpty())
            s.put(Keys.PROJECT, U.str(body, Keys.PROJECT));   // kept as written; the owner picks a project if it's unknown
        s.remove(AutopilotKeys.PROJECT_UNKNOWN);
        String name = U.slug(U.str(s, Keys.TITLE), "script") + "-" + U.hex(2) + ".json";
        StoreFiles.writeJson(ScriptInboxDao.dir().resolve(name), s);
        return Resp.ok(read(ScriptInboxDao.dir().resolve(name)));
    }

    /** The file of a script {@link #has} found (the other methods are only asked after it, under the same lock). */
    private static Path path(String name) { return ScriptInboxDao.dir().resolve(name); }

    @Override public boolean has(String name) { return ScriptInboxDao.file(name) != null; }

    @Override public Resp get(String name) { return Resp.ok(read(path(name))); }

    @Override public Resp change(String name, Map<String, Object> body) throws IOException {
        Path f = path(name);
        Map<String, Object> was = StoreFiles.readJson(f, new LinkedHashMap<>());
        Map<String, Object> merged = new LinkedHashMap<>(U.clean(was));
        for (String k : ScriptCleaner.TEXT_FIELDS) if (body.containsKey(k)) merged.put(k, body.get(k));
        if (body.containsKey(Keys.PROMPTS)) merged.put(Keys.PROMPTS, body.get(Keys.PROMPTS));
        for (String k : Records.VIDEO_KEYS) if (body.containsKey(k)) merged.put(k, body.get(k));
        if (body.containsKey(Keys.IMAGES)) merged.put(Keys.IMAGES, body.get(Keys.IMAGES));
        Map<String, Object> s = ScriptCleaner.clean(merged);
        s.remove(AutopilotKeys.PROJECT_UNKNOWN);
        if (U.str(s, Keys.PROJECT).isEmpty() && !body.containsKey(Keys.PROJECT)) s.put(Keys.PROJECT, U.str(was, Keys.PROJECT));
        StoreFiles.writeJson(f, s);
        return Resp.ok(read(f));
    }

    @Override public Resp discard(String name) throws IOException {
        ScriptInboxDao.moveTo(path(name), "discarded", null);
        return Resp.ok(U.obj(Keys.OK, true));
    }

    @Override public Resp create(String name, Map<String, Object> body) throws IOException {
        Path f = path(name);
        Map<String, Object> s = read(f);
        if (!Boolean.TRUE.equals(s.get(Keys.OK))) return Resp.err(400, U.str(s, Keys.ERROR));
        for (String k : ScriptCleaner.TEXT_FIELDS) if (body.containsKey(k)) s.put(k, U.str(body, k).strip());
        if (body.containsKey(Keys.PROMPTS)) s.put(Keys.PROMPTS, ScriptCleaner.clean(U.obj(Keys.PROMPTS, body.get(Keys.PROMPTS))).get(Keys.PROMPTS));
        Map<String, Object> changed = ScriptCleaner.clean(body);   // the owner's own choices on the page win over the agent's
        for (String k : Records.VIDEO_KEYS) if (body.containsKey(k)) { if (changed.containsKey(k)) s.put(k, changed.get(k)); else s.remove(k); }
        if (body.containsKey(Keys.IMAGES)) s.put(Keys.IMAGES, changed.get(Keys.IMAGES));
        String pid = U.truthy(body, Keys.PROJECT_ID) ? U.str(body, Keys.PROJECT_ID) : U.str(s, Keys.PROJECT);
        if (!Store.PROJECTS.containsKey(pid)) return Resp.err(400, "Pick a project for this video.");
        String stage = body.containsKey(Keys.STAGE) ? U.str(body, Keys.STAGE) : "script";
        Map<String, Object> make = U.obj(Keys.PROJECT_ID, pid, Keys.TITLE, s.get(Keys.TITLE), Keys.SCRIPT, s.get(Keys.SCRIPT), Keys.PROMPTS, s.get(Keys.PROMPTS), Keys.STAGE, stage);
        for (String k : Records.VIDEO_KEYS) if (s.containsKey(k)) make.put(k, s.get(k));
        if (s.containsKey(Keys.IMAGES)) make.put(Keys.IMAGES, s.get(Keys.IMAGES));
        Resp r = Internal.call("POST", make, "reels");
        if (r == null || r.status() != 200) return r;
        String rid = U.str(U.map(r.body()), Keys.ID);
        Map<String, Object> reel = Store.REELS.get(rid);
        // the agent's caption and YouTube text go to every account the project posts to (kept in the video's records,
        // whether or not the publishing add-on is there to send them)
        Map<String, Object> ig = new LinkedHashMap<>(), yt = new LinkedHashMap<>();
        if (!U.str(s, Keys.CAPTION).isEmpty()) ig.put(Keys.CAPTION, s.get(Keys.CAPTION));
        if (!U.str(s, AutopilotKeys.YOUTUBE_TITLE).isEmpty()) yt.put(Keys.TITLE, U.str(s, AutopilotKeys.YOUTUBE_TITLE));
        if (!U.str(s, AutopilotKeys.YOUTUBE_DESCRIPTION).isEmpty()) yt.put(Keys.DESCRIPTION, U.str(s, AutopilotKeys.YOUTUBE_DESCRIPTION));
        if (!U.str(s, AutopilotKeys.YOUTUBE_TAGS).isEmpty()) yt.put(Keys.TAGS, U.str(s, AutopilotKeys.YOUTUBE_TAGS));
        keepText(reel, "instagram", ig);
        keepText(reel, "youtube", yt);
        ScriptInboxDao.moveTo(f, "done", U.obj(Keys.VIDEO, rid, Keys.MADE, U.stamp()));
        return Resp.ok(Model.reelOut(reel));
    }

    private static void keepText(Map<String, Object> reel, String platform, Map<String, Object> text) {
        if (text.isEmpty()) return;
        for (String acc : Model.linked(reel, platform)) {
            Posts.rec(reel, platform, acc).putAll(text);
            StoreSaves.savePublish(reel, platform, acc);
        }
    }
}
