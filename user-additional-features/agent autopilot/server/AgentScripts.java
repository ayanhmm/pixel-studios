package pixelstudios.addons.autopilot;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.AddOnDao;
import pixelstudios.http.Internal;
import pixelstudios.store.Records;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Story;
import pixelstudios.connections.Posts;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreSaves;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.videos.Model;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The script inbox: AI agents write video scripts here for the owner to review, change and turn into videos.
 *
 * <pre>
 *   user-data/work/agent-scripts/&lt;name&gt;.json            waiting for review (one script per file)
 *   user-data/work/agent-scripts/done/&lt;name&gt;.json       made into a video ("video" = its id)
 *   user-data/work/agent-scripts/discarded/&lt;name&gt;.json  set aside by the owner
 * </pre>
 *
 * A script: {title, project?, script, prompts: [scenes], caption?, youtube_title?, youtube_description?, youtube_tags?,
 * notes?, by?, language?, voice?, subtitles?, template?, music_mood?, maker?, camera?, story_items?: [{kind, name, notes}]}.
 * A scene is a line of text (the idea) or {visual, narration, characters, places, things, on_screen_text, camera, length, maker}
 * (see Scenes). Agents may write the file themselves (the studio needn't be running) or POST /api/agent-scripts.
 * Nothing becomes a video until the owner presses Create in the Script inbox. The folder isn't watched (2026-12-03,
 * Ayan): the AI Scripts page reads it when asked, with its Refresh button (POST /api/agent-scripts/refresh).
 */
public final class AgentScripts {
    private AgentScripts() {}

    static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,120}\\.json");
    static final long MAX_BYTES = 512 * 1024;
    static final List<String> TEXT_FIELDS = List.of("title", "project", "script", "caption", "youtube_title", "youtube_description",
            "youtube_tags", "notes", "by");

    static Path dir() { return AddOnDao.dir("agent-scripts"); }

    /** File names waiting for review, oldest first. */
    static List<Path> files() {
        List<Path> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir(), "*.json")) {
            for (Path f : ds) if (Files.isRegularFile(f) && NAME.matcher(f.getFileName().toString()).matches()) out.add(f);
        } catch (IOException ignored) { /* no inbox yet */ }
        out.sort((a, b) -> {
            try { return Files.getLastModifiedTime(a).compareTo(Files.getLastModifiedTime(b)); } catch (IOException e) { return a.compareTo(b); }
        });
        return out;
    }

    static int count() { return files().size(); }

    /** One file as the page sees it: the cleaned script, or an error the owner can read. */
    static Map<String, Object> read(Path f) {
        String name = f.getFileName().toString();
        Map<String, Object> out = U.obj(Keys.NAME, name);
        try {
            out.put(AutopilotKeys.MODIFIED, U.stamp(Files.getLastModifiedTime(f).toMillis()));
            if (Files.size(f) > MAX_BYTES) return err(out, "This file is too big (over 512 KB) to be a script.");
            Object v = Json.parse(Files.readString(f));
            if (!(v instanceof Map)) return err(out, "This file isn't a script: it should hold one JSON object {\"title\": …}.");
            out.putAll(clean(U.map(v)));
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

    /** Only the known fields, as text; prompts as a list of non-empty lines; an unknown project is dropped. */
    static Map<String, Object> clean(Map<String, Object> in) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : TEXT_FIELDS) out.put(k, in.get(k) == null ? "" : String.valueOf(in.get(k)).strip());
        if (in.get(AutopilotKeys.YOUTUBE_TAGS) instanceof List<?> tags) {   // a list is fine too
            List<String> t = new ArrayList<>();
            for (Object o : tags) t.add(String.valueOf(o).strip());
            out.put(AutopilotKeys.YOUTUBE_TAGS, String.join(", ", t));
        }
        List<Object> prompts = new ArrayList<>();
        Object raw = in.get(in.containsKey(Keys.PROMPTS) ? "prompts" : "scenes");
        if (raw instanceof String s) raw = List.of((Object[]) s.split("\n"));
        for (Object o : U.list(raw)) {
            Object sc = Scenes.cleanScene(o);
            if (sc != null) prompts.add(sc);
        }
        out.put(Keys.PROMPTS, prompts);
        for (String k : Records.VIDEO_KEYS)   // the video's settings: only ones that are fine (the rest come from the project)
            if (in.get(k) != null && !"".equals(in.get(k)) && Scenes.videoError(U.obj(k, in.get(k))) == null)
                out.put(k, k.equals("template") ? TemplateNeeds.resolve(in.get(k)) : in.get(k) instanceof String s ? s.strip() : in.get(k));
        List<Object> items = new ArrayList<>();
        for (Object o : U.list(in.get(in.containsKey(Keys.IMAGES) ? "images" : "story_items"))) {   // story_items: the older name
            Map<String, Object> x = U.map(o);
            if (U.str(x, Keys.NAME).isBlank()) continue;
            items.add(U.obj(Keys.KIND, Story.KINDS.contains(U.str(x, Keys.KIND)) ? U.str(x, Keys.KIND) : "character", Keys.NAME, U.str(x, Keys.NAME).strip(), Keys.NOTES, U.str(x, Keys.NOTES).strip()));
        }
        if (!items.isEmpty()) out.put(Keys.IMAGES, items);
        if (!Store.PROJECTS.containsKey(U.str(out, Keys.PROJECT))) {
            if (!U.str(out, Keys.PROJECT).isEmpty()) out.put(AutopilotKeys.PROJECT_UNKNOWN, U.str(out, Keys.PROJECT));
            out.put(Keys.PROJECT, "");
        }
        return out;
    }

    private static Path file(String name) {
        if (!NAME.matcher(name).matches()) return null;
        Path f = dir().resolve(name);
        return Files.isRegularFile(f) ? f : null;
    }

    private static void moveTo(Path f, String where, Map<String, Object> extra) throws IOException {
        Path dest = dir().resolve(where);
        Files.createDirectories(dest);
        Path target = dest.resolve(f.getFileName());
        if (Files.exists(target)) target = dest.resolve(f.getFileName().toString().replaceFirst("\\.json$", "") + "-" + U.hex(2) + ".json");
        if (extra != null) {
            Map<String, Object> m = StoreFiles.readJson(f, new LinkedHashMap<>());
            Map<String, Object> copy = new LinkedHashMap<>(m);
            copy.putAll(extra);
            Files.writeString(target, Json.pretty(copy));
            Files.delete(f);
        } else {
            Files.move(f, target, StandardCopyOption.REPLACE_EXISTING);
        }
        StoreChanges.REV.incrementAndGet();
    }

    private static Resp list() {
        List<Object> out = new ArrayList<>();
        for (Path f : files()) out.add(read(f));
        return Resp.ok(U.obj(Keys.SCRIPTS, out, Keys.FOLDER, dir().toString()));
    }

    /** /api/agent-scripts routes (called under Store.LOCK). */
    static Resp route(Req q) throws IOException {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("agent-scripts")) return null;
        String m = q.method();
        Map<String, Object> body = q.body();
        if (p.size() == 1 && m.equals("GET")) return list();
        if (p.size() == 1 && m.equals("POST")) {   // an agent hands in a script through the API
            Map<String, Object> s = clean(body);
            if (U.str(s, Keys.TITLE).isEmpty() && U.str(s, Keys.SCRIPT).isEmpty() && U.list(s.get(Keys.PROMPTS)).isEmpty())
                return Resp.err(400, "A script needs at least a title, a script or clip ideas.");
            if (!U.str(body, Keys.PROJECT).isEmpty() && U.str(s, Keys.PROJECT).isEmpty())
                s.put(Keys.PROJECT, U.str(body, Keys.PROJECT));   // kept as written; the owner picks a project if it's unknown
            s.remove(AutopilotKeys.PROJECT_UNKNOWN);
            String name = U.slug(U.str(s, Keys.TITLE), "script") + "-" + U.hex(2) + ".json";
            StoreFiles.writeJson(dir().resolve(name), s);
            return Resp.ok(read(dir().resolve(name)));
        }
        if (p.size() == 2 && m.equals("POST") && p.get(1).equals("refresh")) return list();   // the owner's Refresh button: look again
        if (p.size() < 2) return null;
        Path f = file(p.get(1));
        if (f == null) return Resp.err(404, "That script isn't in the inbox any more.");
        if (p.size() == 2 && m.equals("GET")) return Resp.ok(read(f));
        if (p.size() == 2 && m.equals("POST")) {   // the owner's changes, kept in the same file
            Map<String, Object> was = StoreFiles.readJson(f, new LinkedHashMap<>());
            Map<String, Object> merged = new LinkedHashMap<>(U.clean(was));
            for (String k : TEXT_FIELDS) if (body.containsKey(k)) merged.put(k, body.get(k));
            if (body.containsKey(Keys.PROMPTS)) merged.put(Keys.PROMPTS, body.get(Keys.PROMPTS));
            for (String k : Records.VIDEO_KEYS) if (body.containsKey(k)) merged.put(k, body.get(k));
            if (body.containsKey(Keys.IMAGES)) merged.put(Keys.IMAGES, body.get(Keys.IMAGES));
            Map<String, Object> s = clean(merged);
            s.remove(AutopilotKeys.PROJECT_UNKNOWN);
            if (U.str(s, Keys.PROJECT).isEmpty() && !body.containsKey(Keys.PROJECT)) s.put(Keys.PROJECT, U.str(was, Keys.PROJECT));
            StoreFiles.writeJson(f, s);
            return Resp.ok(read(f));
        }
        if (p.size() == 2 && m.equals("DELETE")) {   // set aside, not deleted
            moveTo(f, "discarded", null);
            return Resp.ok(U.obj(Keys.OK, true));
        }
        if (p.size() == 3 && p.get(2).equals("create") && m.equals("POST")) {
            Map<String, Object> s = read(f);
            if (!Boolean.TRUE.equals(s.get(Keys.OK))) return Resp.err(400, U.str(s, Keys.ERROR));
            for (String k : TEXT_FIELDS) if (body.containsKey(k)) s.put(k, U.str(body, k).strip());
            if (body.containsKey(Keys.PROMPTS)) s.put(Keys.PROMPTS, clean(U.obj(Keys.PROMPTS, body.get(Keys.PROMPTS))).get(Keys.PROMPTS));
            Map<String, Object> changed = clean(body);   // the owner's own choices on the page win over the agent's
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
            moveTo(f, "done", U.obj(Keys.VIDEO, rid, Keys.MADE, U.stamp()));
            return Resp.ok(Model.reelOut(reel));
        }
        return null;
    }

    private static void keepText(Map<String, Object> reel, String platform, Map<String, Object> text) {
        if (text.isEmpty()) return;
        for (String acc : Model.linked(reel, platform)) {
            Posts.rec(reel, platform, acc).putAll(text);
            StoreSaves.savePublish(reel, platform, acc);
        }
    }
}
