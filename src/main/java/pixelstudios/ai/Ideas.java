package pixelstudios.ai;

import pixelstudios.http.Internal;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Images;
import pixelstudios.store.Bin;
import pixelstudios.store.Layout;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The Idea Board: notes with text and pictures for future videos. One file per idea in user-data/work/ideas/,
 *  pictures in user-data/media/images/ideas/. Routes under /api/ideas; called under Store.LOCK. */
public final class Ideas {
    private Ideas() {}

    static final int MAX_PICTURES = 20;
    static final int PICTURE_SIDE = 1600;

    static final int MAX_HTML = 300_000;

    /** Plain text from formatted notes: line breaks kept, tags dropped, common entities decoded. */
    static String htmlToText(String html) {
        String t = html.replaceAll("(?is)<(script|style|template)\\b[^>]*>.*?</\\1\\s*>", "")   // never keep code as text
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)<li[^>]*>", "• ")
                .replaceAll("(?i)</(p|div|li|h[1-6]|ul|ol)>", "\n")
                .replaceAll("<[^>]*>", "")
                .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
                .replace("&amp;", "&")
                .replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n");
        return t.strip();
    }

    static Path path(String id) { return Layout.dir("ideas").resolve(id + ".json"); }

    public static void save(Map<String, Object> idea) { StoreFiles.writeJson(path(U.str(idea, "id")), idea); }

    /** Pinned first, then the most recently changed. */
    /** Ideas for the board's list: notes cut to a short plain preview (GET /api/ideas/<id> has them in full). */
    public static List<Object> light() {
        List<Object> out = new ArrayList<>();
        for (Object o : list()) {
            Map<String, Object> i = new LinkedHashMap<>(U.map(o));
            String text = U.str(i, "text");
            boolean formatted = !U.str(i, "html").isBlank();
            i.remove("html");
            i.put("text", text.length() > PREVIEW ? U.head(text, PREVIEW) : text);
            i.put("more", text.length() > PREVIEW || formatted);
            i.put("light", true);
            out.add(i);
        }
        return out;
    }
    static final int PREVIEW = 280;

    /** Ids of ideas whose title, notes or picture captions contain q (any case). */
    public static List<Object> find(String q) {
        String needle = q.toLowerCase(java.util.Locale.ROOT).strip();
        List<Object> ids = new ArrayList<>();
        for (Object o : list()) {
            Map<String, Object> i = U.map(o);
            StringBuilder hay = new StringBuilder(U.str(i, "title")).append(' ').append(U.str(i, "text"));
            for (Map<String, Object> img : U.maps(i.get("images"))) hay.append(' ').append(U.str(img, "caption"));
            if (needle.isEmpty() || hay.toString().toLowerCase(java.util.Locale.ROOT).contains(needle)) ids.add(i.get("id"));
        }
        return ids;
    }

    public static List<Object> list() {
        List<Map<String, Object>> all = new ArrayList<>(Store.IDEAS.values());
        all.sort(Comparator.comparing((Map<String, Object> i) -> !U.truthy(i, "pinned"))
                .thenComparing(Comparator.comparing((Map<String, Object> i) -> U.str(i, "updated")).reversed()));
        return new ArrayList<>(all);
    }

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
            if (!body.containsKey("text")) idea.put("text", htmlToText(html));
        }
        if (body.containsKey("text")) idea.put("text", U.str(body, "text"));
        if (body.containsKey("text") && !body.containsKey("html")) idea.remove("html");   // plain text replaces formatted notes
        if (body.containsKey("pinned")) idea.put("pinned", U.truthy(body.get("pinned")));
        if (U.str(idea, "title").isEmpty() && U.str(idea, "text").isBlank() && U.list(idea.get("images")).isEmpty() && !body.containsKey("_allow_empty"))
            return Resp.err(400, "Give the idea a title, some text or a picture.");
        return null;
    }

    public static Resp route(Req q) throws IOException {
        List<String> p = q.parts();
        Map<String, Object> body = q.body();
        if (p.isEmpty() || !p.get(0).equals("ideas")) return null;
        if (q.is("POST", "ideas")) {
            Map<String, Object> idea = U.obj("id", U.newId("i"), "title", "", "text", "", "color", "", "pinned", false, "project_id", "",
                    "images", new ArrayList<>(), "created", U.stamp(), "updated", U.stamp());
            Map<String, Object> b = new LinkedHashMap<>(body);
            if (U.truthy(body, "expect_pictures")) b.put("_allow_empty", true);   // pictures follow in the next requests
            Resp err = apply(idea, b);
            if (err != null) return err;
            Store.IDEAS.put(U.str(idea, "id"), idea);
            save(idea);
            return Resp.ok(idea);
        }
        if (p.size() < 2) return null;
        Map<String, Object> idea = Store.IDEAS.get(p.get(1));
        if (idea == null) return Resp.err(404, "Idea not found");
        List<String> sub = p.subList(2, p.size());
        String m = q.method();
        if (sub.isEmpty() && m.equals("POST")) {
            Map<String, Object> b = new LinkedHashMap<>(body);
            b.put("_allow_empty", true);   // an edit may clear the text while pictures remain; checked below
            Resp err = apply(idea, b);
            if (err != null) return err;
            idea.put("updated", U.stamp());
            save(idea);
            return Resp.ok(idea);
        }
        if (sub.isEmpty() && m.equals("DELETE")) {
            List<Path> files = new java.util.ArrayList<>(List.of(path(U.str(idea, "id"))));   // into Recently deleted
            for (Map<String, Object> img : U.maps(idea.get("images"))) files.add(Images.picture(U.str(img, "file")));
            Store.IDEAS.remove(U.str(idea, "id"));
            String t = U.str(idea, "title").isBlank() ? U.str(idea, "text").replaceAll("\\s+", " ").strip() : U.str(idea, "title");
            Bin.put("idea", t.length() > 80 ? U.head(t, 80) + "…" : t, files, U.obj("id", U.str(idea, "id")));
            return Resp.ok(U.obj("ok", true));
        }
        if (sub.equals(List.of("images")) && m.equals("POST")) {
            if (q.upload() == null) return Resp.err(400, "Send the picture's bytes.");
            List<Object> images = U.list(idea.get("images"));
            if (images.size() >= MAX_PICTURES) return Resp.err(400, "An idea can hold up to " + MAX_PICTURES + " pictures.");
            String saved;
            try {
                saved = Images.save(q.upload(), q.filename(), "ideas", U.str(idea, "id"), PICTURE_SIDE);
            } catch (IllegalArgumentException e) {
                return Resp.err(400, e.getMessage());
            }
            images.add(U.obj("id", U.newId("p"), "file", saved, "caption", ""));
            idea.put("images", images);
            idea.put("updated", U.stamp());
            save(idea);
            return Resp.ok(idea);
        }
        if (sub.size() == 2 && sub.get(0).equals("images")) {
            Map<String, Object> img = null;
            for (Map<String, Object> x : U.maps(idea.get("images"))) if (U.str(x, "id").equals(sub.get(1))) img = x;
            if (img == null) return Resp.err(404, "Picture not found");
            if (m.equals("POST")) {
                if (body.containsKey("caption")) img.put("caption", U.str(body, "caption"));
            } else if (m.equals("DELETE")) {
                // (code review 2026-12-08 #6) into Recently deleted, not deleted for good: restoring it puts it back in the idea
                String cap = U.str(img, "caption").strip(), t = U.str(idea, "title").strip();
                Bin.put("idea-picture", (cap.isEmpty() ? "A picture" : cap.length() > 60 ? U.head(cap, 60) + "…" : cap) + (t.isEmpty() ? "" : " (from “" + (t.length() > 40 ? U.head(t, 40) + "…" : t) + "”)"),
                        java.util.Arrays.asList(Images.picture(U.str(img, "file"))), U.obj("idea", U.str(idea, "id"), "picture", new java.util.LinkedHashMap<>(img)));
                U.list(idea.get("images")).remove(img);
            } else return null;
            idea.put("updated", U.stamp());
            save(idea);
            return Resp.ok(idea);
        }
        if (sub.equals(List.of("to-video")) && m.equals("POST")) {   // a script-only video in a project, from this idea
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
            save(idea);
            return r;
        }
        return null;
    }
}
