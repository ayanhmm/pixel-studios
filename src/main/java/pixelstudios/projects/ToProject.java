package pixelstudios.projects;

import pixelstudios.store.dao.VideoDao;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.Images;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.Templates;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** (2026-12-08, Ayan: "every card gets 'add to project': the card moves to the project's components and leaves the
 *  video's") {@code POST /reels/<rid>/to-project {kind: images|videos|elements, id (images, videos) | index (elements),
 *  clash?: "use"|"both"}}. The card keeps its id, so this video's scenes go on using it (they look in the project too);
 *  an image card's own picture moves into the project's folder.
 *  <p>When the project already has a card of the same name (Ayan chose: ask each time) and no {@code clash} is given, the
 *  answer is 409 {@code {clash: true, name, project_card}} and nothing changes. {@code clash: "use"}: this video's scenes
 *  use the project's card instead and the video's goes (into Recently deleted, like a delete); {@code "both"}: the moved
 *  card is renamed "Name (2)" (the next free number). Under Store.LOCK. */
public final class ToProject {
    private ToProject() {}

    static final List<String> KINDS = List.of("images", "videos", "elements");
    static final int MAX_ELEMENTS = 40;   // Components → BG Elements (the page's MAX_COMP_ELEMENTS)

    public static Resp route(Req q, Map<String, Object> reel, List<String> sub) throws IOException {
        if (sub.size() != 1 || !sub.get(0).equals("to-project") || !q.method().equals("POST")) return null;
        Map<String, Object> body = q.body();
        String kind = U.str(body, "kind"), clash = U.str(body, "clash");
        if (!KINDS.contains(kind)) return Resp.err(400, "kind must be one of " + KINDS + ".");
        if (!clash.isEmpty() && !List.of("use", "both").contains(clash)) return Resp.err(400, "clash is \"use\" (the project's card) or \"both\" (keep both).");
        Map<String, Object> p = Store.PROJECTS.get(U.str(reel, "project"));
        if (p == null) return Resp.err(400, "This video isn't in a project.");
        if (U.map(reel.get("frozen")).containsKey(kind)) return Resp.err(400, "This video keeps its own copy of the project's " + kind + " (frozen), so a card added to the project wouldn't show in it.");
        List<Object> mine = new ArrayList<>(kind.equals("videos") ? Cards.videos(reel) : U.list(reel.get(kind)));
        List<Object> theirs = new ArrayList<>(kind.equals("videos") ? Cards.videos(p) : U.list(p.get(kind)));
        int at = -1;
        if (kind.equals("elements")) {
            at = body.get("index") instanceof Number n ? n.intValue() : -1;
            if (at < 0 || at >= mine.size()) return Resp.err(404, "No such element in this video.");
        } else for (int i = 0; i < mine.size(); i++) if (U.str(U.map(mine.get(i)), "id").equals(U.str(body, "id"))) at = i;
        if (at < 0) return Resp.err(404, "No such card in this video.");
        Map<String, Object> card = new LinkedHashMap<>(U.map(mine.get(at)));
        String name = nameOf(card, kind);
        Map<String, Object> same = null;
        for (Object o : theirs) if (nameOf(U.map(o), kind).equalsIgnoreCase(name)) same = U.map(o);
        if (same != null && clash.isEmpty())
            return new Resp(409, U.obj("error", "The project already has “" + name + "”.", "clash", true, "name", name, "project_card", kind.equals("elements") ? "" : U.str(same, "id")));
        int max = kind.equals("images") ? Story.MAX : kind.equals("videos") ? Cards.MAX_VIDEOS : MAX_ELEMENTS;
        boolean adding = same == null || clash.equals("both");
        if (adding && theirs.size() >= max) return Resp.err(400, "The project has " + max + " already, the most it can keep.");
        mine.remove(at);
        String rid = U.str(reel, "id");
        if (!adding) {   // "use": this video's scenes switch to the project's card; the video's goes
            for (Map<String, Object> c : U.maps(reel.get("clips"))) if (swap(c, kind, card, same)) StoreSaves.saveClip(reel, c);
            if (kind.equals("images")) {
                Path pic = Images.owned(U.str(card, "image"));
                if (pic != null && !pic.startsWith(VideoDao.dir(reel).toAbsolutePath().normalize())) pic = null;   // only its own picture
                Bin.put("card", name, pic == null ? List.of() : List.of(pic), U.obj("owner", "reel", "owner_id", rid, "card", new LinkedHashMap<>(card)));
            } else if (kind.equals("videos")) Bin.put("video-card", name, List.of(), U.obj("owner", "reel", "owner_id", rid, "card", new LinkedHashMap<>(card)));
        } else {
            if (same != null) card.put("name", free(theirs, kind, name));
            if (!kind.equals("elements")) for (Object o : theirs) if (U.str(U.map(o), "id").equals(U.str(card, "id"))) card.put("id", U.newId(kind.equals("images") ? "s" : "v"));   // never two of one id
            if (kind.equals("images")) movePicture(reel, p, card);
            theirs.add(card);
            p.put(kind, theirs);
            StoreSaves.saveProject(p);
        }
        reel.put(kind, mine);
        StoreSaves.saveReel(reel);
        return Resp.ok(U.obj("ok", true, "kind", kind, "name", nameOf(card, kind), "used", adding ? "" : nameOf(same, kind)));
    }

    static String nameOf(Map<String, Object> x, String kind) {
        String n = U.str(x, "name").strip();
        if (n.isEmpty() && kind.equals("elements")) n = U.str(x, "element");
        return n;
    }

    /** "Name (2)", "Name (3)"… not taken in the project (at most 60 characters). */
    static String free(List<Object> theirs, String kind, String name) {
        java.util.Set<String> taken = new java.util.HashSet<>();
        for (Object o : theirs) taken.add(nameOf(U.map(o), kind).toLowerCase(Locale.ROOT));
        for (int k = 2; ; k++) {
            String tail = " (" + k + ")", n = (name.length() + tail.length() > 60 ? name.substring(0, 60 - tail.length()) : name) + tail;
            if (!taken.contains(n.toLowerCase(Locale.ROOT))) return n;
        }
    }

    /** One scene: what named the video's card names the project's instead. True when it changed. */
    static boolean swap(Map<String, Object> c, String kind, Map<String, Object> from, Map<String, Object> to) {
        boolean changed = false;
        if (kind.equals("images")) {
            String a = U.str(from, "id"), b = U.str(to, "id");
            Map<String, Object> pics = new LinkedHashMap<>(U.map(c.get("images")));
            if (U.str(pics, "place").equals(a)) { pics.put("place", b); changed = true; }
            for (String k : List.of("characters", "things")) {
                List<Object> l = new ArrayList<>(U.list(pics.get(k)));
                for (int i = 0; i < l.size(); i++) if (a.equals(String.valueOf(l.get(i)))) { l.set(i, b); changed = true; }
                if (pics.containsKey(k)) pics.put(k, l);
            }
            if (changed) c.put("images", pics);
            List<Object> refs = new ArrayList<>(U.list(c.get("image_refs")));
            boolean r = false;
            for (int i = 0; i < refs.size(); i++) if (a.equals(String.valueOf(refs.get(i)))) { refs.set(i, b); r = true; }
            if (r) { c.put("image_refs", refs); changed = true; }
        } else if (kind.equals("videos")) {
            Map<String, Object> bg = U.map(c.get("bg"));
            if (U.str(bg, "video").equals(U.str(from, "id"))) { bg = new LinkedHashMap<>(bg); bg.put("video", U.str(to, "id")); c.put("bg", bg); changed = true; }
        } else {
            String el = TemplateNeeds.resolveBlock(Templates.ELEMENT, from.get("element")), im = U.str(from, "image");
            List<Object> els = new ArrayList<>(U.list(c.get("elements")));
            for (int i = 0; i < els.size(); i++) {
                Map<String, Object> e = U.map(els.get(i));
                if (!TemplateNeeds.resolveBlock(Templates.ELEMENT, e.get("element")).equals(el) || !U.str(e, "image").equals(im)) continue;
                e = new LinkedHashMap<>(e);
                e.put("element", to.get("element"));
                e.put("image", U.str(to, "image"));
                els.set(i, e);
                changed = true;
            }
            if (changed) c.put("elements", els);
        }
        return changed;
    }

    /** An image card's own picture, kept in the video's folder, moves to the project's (a Catalog picture stays). */
    static void movePicture(Map<String, Object> reel, Map<String, Object> p, Map<String, Object> card) throws IOException {
        Path pic = Images.owned(U.str(card, "image"));
        if (pic == null || !Files.isRegularFile(pic) || !pic.startsWith(VideoDao.dir(reel).toAbsolutePath().normalize())) return;
        Path dir = new Story.Owner(null, p).dir();
        Files.createDirectories(dir);
        Path to = dir.resolve(pic.getFileName().toString());
        for (int k = 2; Files.exists(to); k++) to = dir.resolve(k + "-" + pic.getFileName());
        Files.move(pic, to);
        card.put("image", Config.UD.toAbsolutePath().normalize().relativize(to.toAbsolutePath().normalize()).toString().replace('\\', '/'));
    }
}
