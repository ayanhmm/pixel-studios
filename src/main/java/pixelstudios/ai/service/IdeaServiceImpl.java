package pixelstudios.ai.service;

import pixelstudios.ai.api.AiKeys;
import pixelstudios.util.Keys;
import pixelstudios.ai.Ideas;
import pixelstudios.ai.api.IdeaFiles;
import pixelstudios.ai.api.IdeaService;
import pixelstudios.ai.api.IdeaStore;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.http.Internal;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import pixelstudios.util.Who;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Making, changing and removing ideas and their pictures. (2027-01-02) Each change is made to a copy from the
 *  {@link IdeaStore} and kept only when it is saved, so an edit that is refused leaves the idea as it was. */
public final class IdeaServiceImpl implements IdeaService {
    private static final int MAX_PICTURES = 20;
    private static final int PICTURE_SIDE = 1600;

    private static final int MAX_HTML = 300_000;

    private static String checkColor(Object c) {
        String s = c == null ? "" : c.toString().strip();
        return s.isEmpty() || s.matches("#[0-9a-fA-F]{6}") ? s : null;
    }

    private static Response apply(Map<String, Object> idea, Map<String, Object> body) {
        if (body.containsKey(Keys.COLOR)) {
            String c = checkColor(body.get(Keys.COLOR));
            if (c == null) return Response.err(400, "color must look like #a1b2c3 (or be empty)");
            idea.put(Keys.COLOR, c);
        }
        if (body.containsKey(Keys.PROJECT_ID)) {
            String pid = Util.str(body, Keys.PROJECT_ID);
            if (!pid.isEmpty() && !Store.PROJECTS.containsKey(pid)) return Response.err(400, "Unknown project_id");
            idea.put(Keys.PROJECT_ID, pid);
        }
        if (body.containsKey(Keys.TAGS)) {   // (2026-12-26, owner) an idea has tags too
            List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
            if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
            idea.put(Keys.TAGS, tags);
        }
        if (body.containsKey(Keys.TITLE)) idea.put(Keys.TITLE, Util.str(body, Keys.TITLE).strip());
        if (body.containsKey(Keys.HTML)) {   // formatted notes (fonts, sizes, colours…); the page filters it when shown
            String html = Util.str(body, Keys.HTML);
            if (html.length() > MAX_HTML) return Response.err(400, "Those notes are too long.");
            idea.put(Keys.HTML, html);
            if (!body.containsKey(Keys.TEXT)) idea.put(Keys.TEXT, Ideas.htmlToText(html));
        }
        if (body.containsKey(Keys.TEXT)) idea.put(Keys.TEXT, Util.str(body, Keys.TEXT));
        if (body.containsKey(Keys.TEXT) && !body.containsKey(Keys.HTML)) idea.remove(Keys.HTML);   // plain text replaces formatted notes
        if (body.containsKey(Keys.PINNED)) idea.put(Keys.PINNED, Util.truthy(body.get(Keys.PINNED)));
        if (Util.str(idea, Keys.TITLE).isEmpty() && Util.str(idea, Keys.TEXT).isBlank() && Util.list(idea.get(Keys.IMAGES)).isEmpty() && !body.containsKey(AiKeys._ALLOW_EMPTY))
            return Response.err(400, "Give the idea a title, some text or a picture.");
        return null;
    }

    private static Map<String, Object> picture(Map<String, Object> idea, String pictureId) {
        Map<String, Object> img = null;
        for (Map<String, Object> x : Util.maps(idea.get(Keys.IMAGES))) if (Util.str(x, Keys.ID).equals(pictureId)) img = x;
        return img;
    }

    private static IdeaStore store() { return IdeaStore.get(); }

    /** The idea as it is kept now (a copy); the route asked {@link #missing} first. */
    private static IdeaStore.Stored one(Who who, String id) {
        return store().one(who, id).orElseThrow(() -> new pixelstudios.util.StorageException("That idea is gone."));
    }

    @Override public Response missing(Who who, String id) {
        return store().one(who, id).isEmpty() ? Response.err(404, "Idea not found") : null;
    }

    @Override public Response missingPicture(Who who, String id, String pictureId) {
        return store().one(who, id).map(s -> picture(s.idea(), pictureId)).orElse(null) == null ? Response.err(404, "Picture not found") : null;
    }

    @Override public Response create(Who who, Map<String, Object> body) throws IOException {
        Map<String, Object> idea = Util.obj(Keys.ID, Util.newId("i"), Keys.TITLE, "", Keys.TEXT, "", Keys.COLOR, "", Keys.PINNED, false, Keys.PROJECT_ID, "",
                Keys.IMAGES, new ArrayList<>(), Keys.CREATED, Util.stamp(), Keys.UPDATED, Util.stamp());
        Map<String, Object> b = new LinkedHashMap<>(body);
        if (Util.truthy(body, AiKeys.EXPECT_PICTURES)) b.put(AiKeys._ALLOW_EMPTY, true);   // pictures follow in the next requests
        Response err = apply(idea, b);
        if (err != null) return err;
        return Response.ok(store().add(who, idea).idea());
    }

    @Override public Response edit(Who who, String id, Map<String, Object> body) throws IOException {
        IdeaStore.Stored now = one(who, id);
        Map<String, Object> idea = now.idea();
        Map<String, Object> b = new LinkedHashMap<>(body);
        b.put(AiKeys._ALLOW_EMPTY, true);   // an edit may clear the text while pictures remain; checked below
        Response err = apply(idea, b);
        if (err != null) return err;   // only the copy was changed
        return saved(who, now);
    }

    @Override public Response delete(Who who, String id) throws IOException {
        Map<String, Object> idea = one(who, id).idea();
        List<Path> files = new java.util.ArrayList<>(List.of(IdeaFiles.get().file(Util.str(idea, Keys.ID))));   // into Recently deleted
        for (Map<String, Object> img : Util.maps(idea.get(Keys.IMAGES))) files.add(Images.picture(Util.str(img, Keys.FILE)));
        store().remove(who, Util.str(idea, Keys.ID));
        String t = Util.str(idea, Keys.TITLE).isBlank() ? Util.str(idea, Keys.TEXT).replaceAll("\\s+", " ").strip() : Util.str(idea, Keys.TITLE);
        Bin.put(Keys.IDEA, t.length() > 80 ? Util.head(t, 80) + "…" : t, files, Util.obj(Keys.ID, Util.str(idea, Keys.ID)));
        return Response.ok(Util.obj(Keys.OK, true));
    }

    @Override public Response addPicture(Who who, String id, Path upload, String filename) throws IOException {
        IdeaStore.Stored now = one(who, id);
        Map<String, Object> idea = now.idea();
        if (upload == null) return Response.err(400, "Send the picture's bytes.");
        List<Object> images = Util.list(idea.get(Keys.IMAGES));
        if (images.size() >= MAX_PICTURES) return Response.err(400, "An idea can hold up to " + MAX_PICTURES + " pictures.");
        String saved;
        try {
            saved = Images.save(upload, filename, "ideas", Util.str(idea, Keys.ID), PICTURE_SIDE);
        } catch (IllegalArgumentException e) {
            return Response.err(400, e.getMessage());
        }
        images.add(Util.obj(Keys.ID, Util.newId("p"), Keys.FILE, saved, Keys.CAPTION, ""));
        idea.put(Keys.IMAGES, images);
        return saved(who, now);
    }

    @Override public Response changePicture(Who who, String id, String pictureId, Map<String, Object> body) throws IOException {
        IdeaStore.Stored now = one(who, id);
        Map<String, Object> img = picture(now.idea(), pictureId);
        if (body.containsKey(Keys.CAPTION)) img.put(Keys.CAPTION, Util.str(body, Keys.CAPTION));
        return saved(who, now);
    }

    @Override public Response removePicture(Who who, String id, String pictureId) throws IOException {
        IdeaStore.Stored now = one(who, id);
        Map<String, Object> idea = now.idea();
        Map<String, Object> img = picture(idea, pictureId);
        // (code review 2026-12-08 #6) into Recently deleted, not deleted for good: restoring it puts it back in the idea
        String cap = Util.str(img, Keys.CAPTION).strip(), t = Util.str(idea, Keys.TITLE).strip();
        Bin.put("idea-picture", (cap.isEmpty() ? "A picture" : cap.length() > 60 ? Util.head(cap, 60) + "…" : cap) + (t.isEmpty() ? "" : " (from “" + (t.length() > 40 ? Util.head(t, 40) + "…" : t) + "”)"),
                java.util.Arrays.asList(Images.picture(Util.str(img, Keys.FILE))), Util.obj(Keys.IDEA, Util.str(idea, Keys.ID), Keys.PICTURE, new java.util.LinkedHashMap<>(img)));
        Util.list(idea.get(Keys.IMAGES)).remove(img);
        return saved(who, now);
    }

    @Override public Response toVideo(Who who, String id, Map<String, Object> body) throws IOException {
        Map<String, Object> idea = one(who, id).idea();
        String pid = Util.truthy(body, Keys.PROJECT_ID) ? Util.str(body, Keys.PROJECT_ID) : Util.str(idea, Keys.PROJECT_ID);
        if (!Store.PROJECTS.containsKey(pid)) return Response.err(400, "Pick a project for the video.");
        Map<String, Object> rb = Util.obj(Keys.PROJECT_ID, pid,
                Keys.TITLE, Util.str(idea, Keys.TITLE).isEmpty() ? "Idea from " + Util.str(idea, Keys.CREATED).substring(0, 10) : Util.str(idea, Keys.TITLE),
                Keys.SCRIPT, Util.str(idea, Keys.TEXT), Keys.STAGE, "script", Keys.PROMPTS, Util.list(body.get(Keys.PROMPTS)));
        Response r = Internal.call("POST", rb, "reels");
        if (r == null || r.status() != 200) return r;
        String rid = Util.str(Util.map(r.body()), Keys.ID);
        IdeaStore.Stored now = one(who, id);   // read again: making the video may have taken a while
        List<Object> videos = new ArrayList<>(Util.list(now.idea().get(Keys.VIDEOS)));
        videos.add(rid);
        now.idea().put(Keys.VIDEOS, videos);
        saved(who, now);
        return r;
    }

    /** Marks the idea (the copy changed) as just changed, saves it and answers with it. */
    private static Response saved(Who who, IdeaStore.Stored changed) {
        changed.idea().put(Keys.UPDATED, Util.stamp());
        return Response.ok(store().save(who, changed.idea(), changed.version()).idea());
    }
}
