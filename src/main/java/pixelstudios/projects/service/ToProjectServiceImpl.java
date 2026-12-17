package pixelstudios.projects.service;

import pixelstudios.videos.api.VideoFiles;
import pixelstudios.projects.api.ProjectKeys;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.Images;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import pixelstudios.projects.ToProject;
import pixelstudios.projects.api.ToProjectService;
import pixelstudios.projects.validation.ToProjectValidator;

/** Moving a video's card to its project; what that takes is in {@link ToProject}. */
public final class ToProjectServiceImpl implements ToProjectService {
    @Override public Response move(Map<String, Object> reel, Map<String, Object> body) throws IOException {
        String kind = Util.str(body, Keys.KIND), clash = Util.str(body, ProjectKeys.CLASH);
        String refused = ToProjectValidator.error(kind, clash);
        if (refused != null) return Response.err(400, refused);
        Map<String, Object> p = Store.PROJECTS.get(Util.str(reel, Keys.PROJECT));
        if (p == null) return Response.err(400, "This video isn't in a project.");
        if (Util.map(reel.get(Keys.FROZEN)).containsKey(kind)) return Response.err(400, "This video keeps its own copy of the project's " + kind + " (frozen), so a card added to the project wouldn't show in it.");
        List<Object> mine = new ArrayList<>(kind.equals("videos") ? Cards.videos(reel) : Util.list(reel.get(kind)));
        List<Object> theirs = new ArrayList<>(kind.equals("videos") ? Cards.videos(p) : Util.list(p.get(kind)));
        int at = -1;
        if (kind.equals("elements")) {
            at = body.get(Keys.INDEX) instanceof Number n ? n.intValue() : -1;
            if (at < 0 || at >= mine.size()) return Response.err(404, "No such element in this video.");
        } else for (int i = 0; i < mine.size(); i++) if (Util.str(Util.map(mine.get(i)), Keys.ID).equals(Util.str(body, Keys.ID))) at = i;
        if (at < 0) return Response.err(404, "No such card in this video.");
        Map<String, Object> card = new LinkedHashMap<>(Util.map(mine.get(at)));
        String name = ToProject.nameOf(card, kind);
        Map<String, Object> same = null;
        for (Object o : theirs) if (ToProject.nameOf(Util.map(o), kind).equalsIgnoreCase(name)) same = Util.map(o);
        if (same != null && clash.isEmpty())
            return new Response(409, Util.obj(Keys.ERROR, "The project already has “" + name + "”.", ProjectKeys.CLASH, true, Keys.NAME, name, ProjectKeys.PROJECT_CARD, kind.equals("elements") ? "" : Util.str(same, Keys.ID)));
        int max = kind.equals("images") ? Story.MAX : kind.equals("videos") ? Cards.MAX_VIDEOS : ToProject.MAX_ELEMENTS;
        boolean adding = same == null || clash.equals("both");
        if (adding && theirs.size() >= max) return Response.err(400, "The project has " + max + " already, the most it can keep.");
        mine.remove(at);
        String rid = Util.str(reel, Keys.ID);
        if (!adding) {   // "use": this video's scenes switch to the project's card; the video's goes
            for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) if (ToProject.swap(c, kind, card, same)) StoreSaves.saveClip(reel, c);
            if (kind.equals("images")) {
                Path pic = Images.owned(Util.str(card, Keys.IMAGE));
                if (pic != null && !pic.startsWith(VideoFiles.get().dir(reel).toAbsolutePath().normalize())) pic = null;   // only its own picture
                Bin.put(Keys.CARD, name, pic == null ? List.of() : List.of(pic), Util.obj(Keys.OWNER, "reel", Keys.OWNER_ID, rid, Keys.CARD, new LinkedHashMap<>(card)));
            } else if (kind.equals("videos")) Bin.put("video-card", name, List.of(), Util.obj(Keys.OWNER, "reel", Keys.OWNER_ID, rid, Keys.CARD, new LinkedHashMap<>(card)));
        } else {
            if (same != null) card.put(Keys.NAME, ToProject.free(theirs, kind, name));
            if (!kind.equals("elements")) for (Object o : theirs) if (Util.str(Util.map(o), Keys.ID).equals(Util.str(card, Keys.ID))) card.put(Keys.ID, Util.newId(kind.equals("images") ? "s" : "v"));   // never two of one id
            if (kind.equals("images")) ToProject.movePicture(reel, p, card);
            theirs.add(card);
            p.put(kind, theirs);
            StoreSaves.saveProject(p);
        }
        reel.put(kind, mine);
        StoreSaves.saveReel(reel);
        return Response.ok(Util.obj(Keys.OK, true, Keys.KIND, kind, Keys.NAME, ToProject.nameOf(card, kind), Keys.USED, adding ? "" : ToProject.nameOf(same, kind)));
    }
}
