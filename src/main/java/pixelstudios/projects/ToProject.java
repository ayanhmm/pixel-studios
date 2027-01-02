package pixelstudios.projects;

import pixelstudios.videos.api.VideoFiles;
import pixelstudios.util.Keys;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Images;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.Templates;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** (2026-12-08, owner: "every card gets 'add to project': the card moves to the project's components and leaves the
 *  video's") {@code POST /reels/<rid>/to-project {kind: images|videos|elements, id (images, videos) | index (elements),
 *  clash?: "use"|"both"}}. The card keeps its id, so this video's scenes go on using it (they look in the project too);
 *  an image card's own picture moves into the project's folder.
 *  <p>When the project already has a card of the same name (owner chose: ask each time) and no {@code clash} is given, the
 *  answer is 409 {@code {clash: true, name, project_card}} and nothing changes. {@code clash: "use"}: this video's scenes
 *  use the project's card instead and the video's goes (into Recently deleted, like a delete); {@code "both"}: the moved
 *  card is renamed "Name (2)" (the next free number). Under Store.LOCK. */
public final class ToProject {
    private ToProject() {}

    public static final List<String> KINDS = List.of("images", "videos", "elements");
    public static final int MAX_ELEMENTS = pixelstudios.config.Limits.value("component-elements");   // Components → BG Elements (the page's MAX_COMP_ELEMENTS)

    public static String nameOf(Map<String, Object> x, String kind) {
        String n = Util.str(x, Keys.NAME).strip();
        if (n.isEmpty() && kind.equals("elements")) n = Util.str(x, Keys.ELEMENT);
        return n;
    }

    /** "Name (2)", "Name (3)"… not taken in the project (at most 60 characters). */
    public static String free(List<Object> theirs, String kind, String name) {
        java.util.Set<String> taken = new java.util.HashSet<>();
        for (Object o : theirs) taken.add(nameOf(Util.map(o), kind).toLowerCase(Locale.ROOT));
        for (int k = 2; ; k++) {
            String tail = " (" + k + ")", n = (name.length() + tail.length() > 60 ? name.substring(0, 60 - tail.length()) : name) + tail;
            if (!taken.contains(n.toLowerCase(Locale.ROOT))) return n;
        }
    }

    /** One scene: what named the video's card names the project's instead. True when it changed. */
    public static boolean swap(Map<String, Object> c, String kind, Map<String, Object> from, Map<String, Object> to) {
        boolean changed = false;
        if (kind.equals("images")) {
            String a = Util.str(from, Keys.ID), b = Util.str(to, Keys.ID);
            Map<String, Object> pics = new LinkedHashMap<>(Util.map(c.get(Keys.IMAGES)));
            if (Util.str(pics, Keys.PLACE).equals(a)) { pics.put(Keys.PLACE, b); changed = true; }
            for (String k : List.of("characters", "things")) {
                List<Object> l = new ArrayList<>(Util.list(pics.get(k)));
                for (int i = 0; i < l.size(); i++) if (a.equals(String.valueOf(l.get(i)))) { l.set(i, b); changed = true; }
                if (pics.containsKey(k)) pics.put(k, l);
            }
            if (changed) c.put(Keys.IMAGES, pics);
            List<Object> refs = new ArrayList<>(Util.list(c.get(Keys.IMAGE_REFS)));
            boolean r = false;
            for (int i = 0; i < refs.size(); i++) if (a.equals(String.valueOf(refs.get(i)))) { refs.set(i, b); r = true; }
            if (r) { c.put(Keys.IMAGE_REFS, refs); changed = true; }
        } else if (kind.equals("videos")) {
            Map<String, Object> bg = Util.map(c.get(Keys.BG));
            if (Util.str(bg, Keys.VIDEO).equals(Util.str(from, Keys.ID))) { bg = new LinkedHashMap<>(bg); bg.put(Keys.VIDEO, Util.str(to, Keys.ID)); c.put(Keys.BG, bg); changed = true; }
        } else {
            String el = TemplateNeeds.resolveBlock(Templates.ELEMENT, from.get(Keys.ELEMENT)), im = Util.str(from, Keys.IMAGE);
            List<Object> els = new ArrayList<>(Util.list(c.get(Keys.ELEMENTS)));
            for (int i = 0; i < els.size(); i++) {
                Map<String, Object> e = Util.map(els.get(i));
                if (!TemplateNeeds.resolveBlock(Templates.ELEMENT, e.get(Keys.ELEMENT)).equals(el) || !Util.str(e, Keys.IMAGE).equals(im)) continue;
                e = new LinkedHashMap<>(e);
                e.put(Keys.ELEMENT, to.get(Keys.ELEMENT));
                e.put(Keys.IMAGE, Util.str(to, Keys.IMAGE));
                els.set(i, e);
                changed = true;
            }
            if (changed) c.put(Keys.ELEMENTS, els);
        }
        return changed;
    }

    /** An image card's own picture, kept in the video's folder, moves to the project's (a Catalog picture stays). */
    public static void movePicture(Map<String, Object> reel, Map<String, Object> p, Map<String, Object> card) throws IOException {
        Path pic = Images.owned(Util.str(card, Keys.IMAGE));
        if (pic == null || !Files.isRegularFile(pic) || !pic.startsWith(VideoFiles.get().dir(reel).toAbsolutePath().normalize())) return;
        Path dir = new Story.Owner(null, p).dir();
        Files.createDirectories(dir);
        Path to = dir.resolve(pic.getFileName().toString());
        for (int k = 2; Files.exists(to); k++) to = dir.resolve(k + "-" + pic.getFileName());
        Files.move(pic, to);
        card.put(Keys.IMAGE, Config.ud().toAbsolutePath().normalize().relativize(to.toAbsolutePath().normalize()).toString().replace('\\', '/'));
    }
}
