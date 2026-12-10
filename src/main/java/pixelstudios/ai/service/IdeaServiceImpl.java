package pixelstudios.ai.service;

import pixelstudios.ai.api.AiKeys;
import pixelstudios.util.Keys;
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
        if (body.containsKey(Keys.COLOR)) {
            String c = checkColor(body.get(Keys.COLOR));
            if (c == null) return Resp.err(400, "color must look like #a1b2c3 (or be empty)");
            idea.put(Keys.COLOR, c);
        }
        if (body.containsKey(Keys.PROJECT_ID)) {
            String pid = U.str(body, Keys.PROJECT_ID);
            if (!pid.isEmpty() && !Store.PROJECTS.containsKey(pid)) return Resp.err(400, "Unknown project_id");
            idea.put(Keys.PROJECT_ID, pid);
        }
        if (body.containsKey(Keys.TITLE)) idea.put(Keys.TITLE, U.str(body, Keys.TITLE).strip());
        if (body.containsKey(Keys.HTML)) {   // formatted notes (fonts, sizes, colours…); the page filters it when shown
            String html = U.str(body, Keys.HTML);
            if (html.length() > MAX_HTML) return Resp.err(400, "Those notes are too long.");
            idea.put(Keys.HTML, html);
            if (!body.containsKey(Keys.TEXT)) idea.put(Keys.TEXT, Ideas.htmlToText(html));
        }
        if (body.containsKey(Keys.TEXT)) idea.put(Keys.TEXT, U.str(body, Keys.TEXT));
        if (body.containsKey(Keys.TEXT) && !body.containsKey(Keys.HTML)) idea.remove(Keys.HTML);   // plain text replaces formatted notes
        if (body.containsKey(Keys.PINNED)) idea.put(Keys.PINNED, U.truthy(body.get(Keys.PINNED)));
        if (U.str(idea, Keys.TITLE).isEmpty() && U.str(idea, Keys.TEXT).isBlank() && U.list(idea.get(Keys.IMAGES)).isEmpty() && !body.containsKey(AiKeys._ALLOW_EMPTY))
            return Resp.err(400, "Give the idea a title, some text or a picture.");
        return null;
    }

    private static Map<String, Object> picture(Map<String, Object> idea, String pictureId) {
        Map<String, Object> img = null;
        for (Map<String, Object> x : U.maps(idea.get(Keys.IMAGES))) if (U.str(x, Keys.ID).equals(pictureId)) img = x;
        return img;
    }

    @Override public Resp missing(String id) {
        return Store.IDEAS.get(id) == null ? Resp.err(404, "Idea not found") : null;
    }

    @Override public Resp missingPicture(String id, String pictureId) {
        return picture(Store.IDEAS.get(id), pictureId) == null ? Resp.err(404, "Picture not found") : null;
    }

    @Override public Resp create(Map<String, Object> body) throws IOException {
        Map<String, Object> idea = U.obj(Keys.ID, U.newId("i"), Keys.TITLE, "", Keys.TEXT, "", Keys.COLOR, "", Keys.PINNED, false, Keys.PROJECT_ID, "",
                Keys.IMAGES, new ArrayList<>(), Keys.CREATED, U.stamp(), Keys.UPDATED, U.stamp());
        Map<String, Object> b = new LinkedHashMap<>(body);
        if (U.truthy(body, AiKeys.EXPECT_PICTURES)) b.put(AiKeys._ALLOW_EMPTY, true);   // pictures follow in the next requests
        Resp err = apply(idea, b);
        if (err != null) return err;
        Store.IDEAS.put(U.str(idea, Keys.ID), idea);
        Ideas.save(idea);
        return Resp.ok(idea);
    }

    @Override public Resp edit(String id, Map<String, Object> body) throws IOException {
        Map<String, Object> idea = Store.IDEAS.get(id);
        Map<String, Object> b = new LinkedHashMap<>(body);
        b.put(AiKeys._ALLOW_EMPTY, true);   // an edit may clear the text while pictures remain; checked below
        Resp err = apply(idea, b);
        if (err != null) return err;
        return saved(idea);
    }

    @Override public Resp delete(String id) throws IOException {
        Map<String, Object> idea = Store.IDEAS.get(id);
        List<Path> files = new java.util.ArrayList<>(List.of(IdeaDao.file(U.str(idea, Keys.ID))));   // into Recently deleted
        for (Map<String, Object> img : U.maps(idea.get(Keys.IMAGES))) files.add(Images.picture(U.str(img, Keys.FILE)));
        Store.IDEAS.remove(U.str(idea, Keys.ID));
        String t = U.str(idea, Keys.TITLE).isBlank() ? U.str(idea, Keys.TEXT).replaceAll("\\s+", " ").strip() : U.str(idea, Keys.TITLE);
        Bin.put(Keys.IDEA, t.length() > 80 ? U.head(t, 80) + "…" : t, files, U.obj(Keys.ID, U.str(idea, Keys.ID)));
        return Resp.ok(U.obj(Keys.OK, true));
    }

    @Override public Resp addPicture(String id, Path upload, String filename) throws IOException {
        Map<String, Object> idea = Store.IDEAS.get(id);
        if (upload == null) return Resp.err(400, "Send the picture's bytes.");
        List<Object> images = U.list(idea.get(Keys.IMAGES));
        if (images.size() >= MAX_PICTURES) return Resp.err(400, "An idea can hold up to " + MAX_PICTURES + " pictures.");
        String saved;
        try {
            saved = Images.save(upload, filename, "ideas", U.str(idea, Keys.ID), PICTURE_SIDE);
        } catch (IllegalArgumentException e) {
            return Resp.err(400, e.getMessage());
        }
        images.add(U.obj(Keys.ID, U.newId("p"), Keys.FILE, saved, Keys.CAPTION, ""));
        idea.put(Keys.IMAGES, images);
        return saved(idea);
    }

    @Override public Resp changePicture(String id, String pictureId, Map<String, Object> body) throws IOException {
        Map<String, Object> idea = Store.IDEAS.get(id);
        Map<String, Object> img = picture(idea, pictureId);
        if (body.containsKey(Keys.CAPTION)) img.put(Keys.CAPTION, U.str(body, Keys.CAPTION));
        return saved(idea);
    }

    @Override public Resp removePicture(String id, String pictureId) throws IOException {
        Map<String, Object> idea = Store.IDEAS.get(id);
        Map<String, Object> img = picture(idea, pictureId);
        // (code review 2026-12-08 #6) into Recently deleted, not deleted for good: restoring it puts it back in the idea
        String cap = U.str(img, Keys.CAPTION).strip(), t = U.str(idea, Keys.TITLE).strip();
        Bin.put("idea-picture", (cap.isEmpty() ? "A picture" : cap.length() > 60 ? U.head(cap, 60) + "…" : cap) + (t.isEmpty() ? "" : " (from “" + (t.length() > 40 ? U.head(t, 40) + "…" : t) + "”)"),
                java.util.Arrays.asList(Images.picture(U.str(img, Keys.FILE))), U.obj(Keys.IDEA, U.str(idea, Keys.ID), Keys.PICTURE, new java.util.LinkedHashMap<>(img)));
        U.list(idea.get(Keys.IMAGES)).remove(img);
        return saved(idea);
    }

    @Override public Resp toVideo(String id, Map<String, Object> body) throws IOException {
        Map<String, Object> idea = Store.IDEAS.get(id);
        String pid = U.truthy(body, Keys.PROJECT_ID) ? U.str(body, Keys.PROJECT_ID) : U.str(idea, Keys.PROJECT_ID);
        if (!Store.PROJECTS.containsKey(pid)) return Resp.err(400, "Pick a project for the video.");
        Map<String, Object> rb = U.obj(Keys.PROJECT_ID, pid,
                Keys.TITLE, U.str(idea, Keys.TITLE).isEmpty() ? "Idea from " + U.str(idea, Keys.CREATED).substring(0, 10) : U.str(idea, Keys.TITLE),
                Keys.SCRIPT, U.str(idea, Keys.TEXT), Keys.STAGE, "script", Keys.PROMPTS, U.list(body.get(Keys.PROMPTS)));
        Resp r = Internal.call("POST", rb, "reels");
        if (r == null || r.status() != 200) return r;
        String rid = U.str(U.map(r.body()), Keys.ID);
        List<Object> videos = U.list(idea.get(Keys.VIDEOS));
        videos.add(rid);
        idea.put(Keys.VIDEOS, videos);
        idea.put(Keys.UPDATED, U.stamp());
        Ideas.save(idea);
        return r;
    }

    /** Marks the idea as just changed, saves it and answers with it. */
    private static Resp saved(Map<String, Object> idea) {
        idea.put(Keys.UPDATED, U.stamp());
        Ideas.save(idea);
        return Resp.ok(idea);
    }
}
