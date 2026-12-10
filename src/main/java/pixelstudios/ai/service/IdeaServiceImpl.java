package pixelstudios.ai.service;

import pixelstudios.ai.Ideas;
import pixelstudios.ai.api.IdeaService;
import pixelstudios.catalog.Images;
import pixelstudios.http.Internal;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.dao.IdeaDao;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Making, changing and removing ideas and their pictures. */
public final class IdeaServiceImpl implements IdeaService {
    private static final int MAX_PICTURES = 20;
    private static final int PICTURE_SIDE = 1600;

    private static final int MAX_HTML = 300_000;

    private static String checkColor(Object c) {
        String s = c == null ? "" : c.toString().strip();
        return s.isEmpty() || s.matches("#[0-9a-fA-F]{6}") ? s : null;
    }

    private static Resp apply(Map<String, Object> idea, Map<String, Object> body) {
        if (body.containsKey("color")) {
            String c = checkColor(body.get("color"));
            if (c == null) return Resp.err(400, "color must look like #a1b2c3 (or be empty)");
            idea.put("color", c);
        }
        if (body.containsKey("project_id")) {
            String pid = U.str(body, "project_id");
            if (!pid.isEmpty() && !Store.PROJECTS.containsKey(pid)) return Resp.err(400, "Unknown project_id");
            idea.put("project_id", pid);
        }
        if (body.containsKey("title")) idea.put("title", U.str(body, "title").strip());
        if (body.containsKey("html")) {   // formatted notes (fonts, sizes, colours…); the page filters it when shown
            String html = U.str(body, "html");
            if (html.length() > MAX_HTML) return Resp.err(400, "Those notes are too long.");
            idea.put("html", html);
            if (!body.containsKey("text")) idea.put("text", Ideas.htmlToText(html));
        }
        if (body.containsKey("text")) idea.put("text", U.str(body, "text"));
        if (body.containsKey("text") && !body.containsKey("html")) idea.remove("html");   // plain text replaces formatted notes
        if (body.containsKey("pinned")) idea.put("pinned", U.truthy(body.get("pinned")));
        if (U.str(idea, "title").isEmpty() && U.str(idea, "text").isBlank() && U.list(idea.get("images")).isEmpty() && !body.containsKey("_allow_empty"))
            return Resp.err(400, "Give the idea a title, some text or a picture.");
        return null;
    }

    private static Map<String, Object> picture(Map<String, Object> idea, String pictureId) {
        Map<String, Object> img = null;
        for (Map<String, Object> x : U.maps(idea.get("images"))) if (U.str(x, "id").equals(pictureId)) img = x;
        return img;
    }

    @Override public Resp missing(String id) {
        return Store.IDEAS.get(id) == null ? Resp.err(404, "Idea not found") : null;
    }

    @Override public Resp missingPicture(String id, String pictureId) {
        return picture(Store.IDEAS.get(id), pictureId) == null ? Resp.err(404, "Picture not found") : null;
    }

    @Override public Resp create(Map<String, Object> body) throws IOException {
        Map<String, Object> idea = U.obj("id", U.newId("i"), "title", "", "text", "", "color", "", "pinned", false, "project_id", "",
                "images", new ArrayList<>(), "created", U.stamp(), "updated", U.stamp());
        Map<String, Object> b = new LinkedHashMap<>(body);
        if (U.truthy(body, "expect_pictures")) b.put("_allow_empty", true);   // pictures follow in the next requests
        Resp err = apply(idea, b);
        if (err != null) return err;
        Store.IDEAS.put(U.str(idea, "id"), idea);
        Ideas.save(idea);
        return Resp.ok(idea);
    }

    @Override public Resp edit(String id, Map<String, Object> body) throws IOException {
        Map<String, Object> idea = Store.IDEAS.get(id);
        Map<String, Object> b = new LinkedHashMap<>(body);
        b.put("_allow_empty", true);   // an edit may clear the text while pictures remain; checked below
        Resp err = apply(idea, b);
        if (err != null) return err;
        return saved(idea);
    }

    @Override public Resp delete(String id) throws IOException {
        Map<String, Object> idea = Store.IDEAS.get(id);
        List<Path> files = new java.util.ArrayList<>(List.of(IdeaDao.file(U.str(idea, "id"))));   // into Recently deleted
        for (Map<String, Object> img : U.maps(idea.get("images"))) files.add(Images.picture(U.str(img, "file")));
        Store.IDEAS.remove(U.str(idea, "id"));
        String t = U.str(idea, "title").isBlank() ? U.str(idea, "text").replaceAll("\\s+", " ").strip() : U.str(idea, "title");
        Bin.put("idea", t.length() > 80 ? U.head(t, 80) + "…" : t, files, U.obj("id", U.str(idea, "id")));
        return Resp.ok(U.obj("ok", true));
    }

    @Override public Resp addPicture(String id, Path upload, String filename) throws IOException {
        Map<String, Object> idea = Store.IDEAS.get(id);
        if (upload == null) return Resp.err(400, "Send the picture's bytes.");
        List<Object> images = U.list(idea.get("images"));
        if (images.size() >= MAX_PICTURES) return Resp.err(400, "An idea can hold up to " + MAX_PICTURES + " pictures.");
        String saved;
        try {
            saved = Images.save(upload, filename, "ideas", U.str(idea, "id"), PICTURE_SIDE);
        } catch (IllegalArgumentException e) {
            return Resp.err(400, e.getMessage());
        }
        images.add(U.obj("id", U.newId("p"), "file", saved, "caption", ""));
        idea.put("images", images);
        return saved(idea);
    }

    @Override public Resp changePicture(String id, String pictureId, Map<String, Object> body) throws IOException {
        Map<String, Object> idea = Store.IDEAS.get(id);
        Map<String, Object> img = picture(idea, pictureId);
        if (body.containsKey("caption")) img.put("caption", U.str(body, "caption"));
        return saved(idea);
    }

    @Override public Resp removePicture(String id, String pictureId) throws IOException {
        Map<String, Object> idea = Store.IDEAS.get(id);
        Map<String, Object> img = picture(idea, pictureId);
        // (code review 2026-12-08 #6) into Recently deleted, not deleted for good: restoring it puts it back in the idea
        String cap = U.str(img, "caption").strip(), t = U.str(idea, "title").strip();
        Bin.put("idea-picture", (cap.isEmpty() ? "A picture" : cap.length() > 60 ? U.head(cap, 60) + "…" : cap) + (t.isEmpty() ? "" : " (from “" + (t.length() > 40 ? U.head(t, 40) + "…" : t) + "”)"),
                java.util.Arrays.asList(Images.picture(U.str(img, "file"))), U.obj("idea", U.str(idea, "id"), "picture", new java.util.LinkedHashMap<>(img)));
        U.list(idea.get("images")).remove(img);
        return saved(idea);
    }

    @Override public Resp toVideo(String id, Map<String, Object> body) throws IOException {
        Map<String, Object> idea = Store.IDEAS.get(id);
        String pid = U.truthy(body, "project_id") ? U.str(body, "project_id") : U.str(idea, "project_id");
        if (!Store.PROJECTS.containsKey(pid)) return Resp.err(400, "Pick a project for the video.");
        Map<String, Object> rb = U.obj("project_id", pid,
                "title", U.str(idea, "title").isEmpty() ? "Idea from " + U.str(idea, "created").substring(0, 10) : U.str(idea, "title"),
                "script", U.str(idea, "text"), "stage", "script", "prompts", U.list(body.get("prompts")));
        Resp r = Internal.call("POST", rb, "reels");
        if (r == null || r.status() != 200) return r;
        String rid = U.str(U.map(r.body()), "id");
        List<Object> videos = U.list(idea.get("videos"));
        videos.add(rid);
        idea.put("videos", videos);
        idea.put("updated", U.stamp());
        Ideas.save(idea);
        return r;
    }

    /** Marks the idea as just changed, saves it and answers with it. */
    private static Resp saved(Map<String, Object> idea) {
        idea.put("updated", U.stamp());
        Ideas.save(idea);
        return Resp.ok(idea);
    }
}
