package pixelstudios.addons.autopilot;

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
        Map<String, Object> out = U.obj("name", name);
        try {
            out.put("modified", U.stamp(Files.getLastModifiedTime(f).toMillis()));
            if (Files.size(f) > MAX_BYTES) return err(out, "This file is too big (over 512 KB) to be a script.");
            Object v = Json.parse(Files.readString(f));
            if (!(v instanceof Map)) return err(out, "This file isn't a script: it should hold one JSON object {\"title\": …}.");
            out.putAll(clean(U.map(v)));
            out.put("ok", true);
        } catch (IllegalArgumentException e) {
            return err(out, "This file isn't valid JSON: " + e.getMessage());
        } catch (IOException e) {
            return err(out, "Couldn't read this file: " + e.getMessage());
        }
        return out;
    }

    private static Map<String, Object> err(Map<String, Object> out, String message) {
        out.put("ok", false);
        out.put("error", message);
        return out;
    }

    /** Only the known fields, as text; prompts as a list of non-empty lines; an unknown project is dropped. */
    static Map<String, Object> clean(Map<String, Object> in) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : TEXT_FIELDS) out.put(k, in.get(k) == null ? "" : String.valueOf(in.get(k)).strip());
        if (in.get("youtube_tags") instanceof List<?> tags) {   // a list is fine too
            List<String> t = new ArrayList<>();
            for (Object o : tags) t.add(String.valueOf(o).strip());
            out.put("youtube_tags", String.join(", ", t));
        }
        List<Object> prompts = new ArrayList<>();
        Object raw = in.get(in.containsKey("prompts") ? "prompts" : "scenes");
        if (raw instanceof String s) raw = List.of((Object[]) s.split("\n"));
        for (Object o : U.list(raw)) {
            Object sc = Scenes.cleanScene(o);
            if (sc != null) prompts.add(sc);
        }
        out.put("prompts", prompts);
        for (String k : Records.VIDEO_KEYS)   // the video's settings: only ones that are fine (the rest come from the project)
            if (in.get(k) != null && !"".equals(in.get(k)) && Scenes.videoError(U.obj(k, in.get(k))) == null)
                out.put(k, k.equals("template") ? TemplateNeeds.resolve(in.get(k)) : in.get(k) instanceof String s ? s.strip() : in.get(k));
        List<Object> items = new ArrayList<>();
        for (Object o : U.list(in.get(in.containsKey("images") ? "images" : "story_items"))) {   // story_items: the older name
            Map<String, Object> x = U.map(o);
            if (U.str(x, "name").isBlank()) continue;
            items.add(U.obj("kind", Story.KINDS.contains(U.str(x, "kind")) ? U.str(x, "kind") : "character", "name", U.str(x, "name").strip(), "notes", U.str(x, "notes").strip()));
        }
        if (!items.isEmpty()) out.put("images", items);
        if (!Store.PROJECTS.containsKey(U.str(out, "project"))) {
            if (!U.str(out, "project").isEmpty()) out.put("project_unknown", U.str(out, "project"));
            out.put("project", "");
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
        return Resp.ok(U.obj("scripts", out, "folder", dir().toString()));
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
            if (U.str(s, "title").isEmpty() && U.str(s, "script").isEmpty() && U.list(s.get("prompts")).isEmpty())
                return Resp.err(400, "A script needs at least a title, a script or clip ideas.");
            if (!U.str(body, "project").isEmpty() && U.str(s, "project").isEmpty())
                s.put("project", U.str(body, "project"));   // kept as written; the owner picks a project if it's unknown
            s.remove("project_unknown");
            String name = U.slug(U.str(s, "title"), "script") + "-" + U.hex(2) + ".json";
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
            if (body.containsKey("prompts")) merged.put("prompts", body.get("prompts"));
            for (String k : Records.VIDEO_KEYS) if (body.containsKey(k)) merged.put(k, body.get(k));
            if (body.containsKey("images")) merged.put("images", body.get("images"));
            Map<String, Object> s = clean(merged);
            s.remove("project_unknown");
            if (U.str(s, "project").isEmpty() && !body.containsKey("project")) s.put("project", U.str(was, "project"));
            StoreFiles.writeJson(f, s);
            return Resp.ok(read(f));
        }
        if (p.size() == 2 && m.equals("DELETE")) {   // set aside, not deleted
            moveTo(f, "discarded", null);
            return Resp.ok(U.obj("ok", true));
        }
        if (p.size() == 3 && p.get(2).equals("create") && m.equals("POST")) {
            Map<String, Object> s = read(f);
            if (!Boolean.TRUE.equals(s.get("ok"))) return Resp.err(400, U.str(s, "error"));
            for (String k : TEXT_FIELDS) if (body.containsKey(k)) s.put(k, U.str(body, k).strip());
            if (body.containsKey("prompts")) s.put("prompts", clean(U.obj("prompts", body.get("prompts"))).get("prompts"));
            Map<String, Object> changed = clean(body);   // the owner's own choices on the page win over the agent's
            for (String k : Records.VIDEO_KEYS) if (body.containsKey(k)) { if (changed.containsKey(k)) s.put(k, changed.get(k)); else s.remove(k); }
            if (body.containsKey("images")) s.put("images", changed.get("images"));
            String pid = U.truthy(body, "project_id") ? U.str(body, "project_id") : U.str(s, "project");
            if (!Store.PROJECTS.containsKey(pid)) return Resp.err(400, "Pick a project for this video.");
            String stage = body.containsKey("stage") ? U.str(body, "stage") : "script";
            Map<String, Object> make = U.obj("project_id", pid, "title", s.get("title"), "script", s.get("script"), "prompts", s.get("prompts"), "stage", stage);
            for (String k : Records.VIDEO_KEYS) if (s.containsKey(k)) make.put(k, s.get(k));
            if (s.containsKey("images")) make.put("images", s.get("images"));
            Resp r = Internal.call("POST", make, "reels");
            if (r == null || r.status() != 200) return r;
            String rid = U.str(U.map(r.body()), "id");
            Map<String, Object> reel = Store.REELS.get(rid);
            // the agent's caption and YouTube text go to every account the project posts to (kept in the video's records,
            // whether or not the publishing add-on is there to send them)
            Map<String, Object> ig = new LinkedHashMap<>(), yt = new LinkedHashMap<>();
            if (!U.str(s, "caption").isEmpty()) ig.put("caption", s.get("caption"));
            if (!U.str(s, "youtube_title").isEmpty()) yt.put("title", U.str(s, "youtube_title"));
            if (!U.str(s, "youtube_description").isEmpty()) yt.put("description", U.str(s, "youtube_description"));
            if (!U.str(s, "youtube_tags").isEmpty()) yt.put("tags", U.str(s, "youtube_tags"));
            keepText(reel, "instagram", ig);
            keepText(reel, "youtube", yt);
            moveTo(f, "done", U.obj("video", rid, "made", U.stamp()));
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
