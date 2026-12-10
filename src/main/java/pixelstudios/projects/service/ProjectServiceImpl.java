package pixelstudios.projects.service;

import pixelstudios.config.Config;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Images;
import pixelstudios.projects.ProjectFolders;
import pixelstudios.projects.api.ProjectService;
import pixelstudios.projects.validation.ProjectBodyValidator;
import pixelstudios.projects.validation.ProjectLayoutValidator;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.store.dao.ProjectDao;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import pixelstudios.videos.Extras;
import pixelstudios.videos.Model;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Projects: new and edit, delete, layout and pictures. */
public final class ProjectServiceImpl implements ProjectService {
    // ---- the left menu's layout: {folders: [names in order], items: [{id, folder}] in order}. Moves projects between
    // folders, reorders them, and keeps empty folders. Folders are only names, so renaming one = sending its projects with the new name.
    @Override public Resp saveLayout(Map<String, Object> body) {
        List<Object> names = new ArrayList<>();
        String badFolder = ProjectLayoutValidator.cleanFolders(U.list(body.get("folders")), names);
        if (badFolder != null) return Resp.err(400, badFolder);
        List<Object> order = new ArrayList<>();
        String badItem = ProjectLayoutValidator.itemsError(U.list(body.get("items")));
        if (badItem != null) return Resp.err(400, badItem);
        for (Object o : U.list(body.get("items"))) {
            Map<String, Object> it = U.map(o);
            Map<String, Object> p = Store.PROJECTS.get(U.str(it, "id"));
            String f = U.str(it, "folder").trim();
            if (!f.isEmpty() && !names.contains(f)) names.add(f);
            if (!f.equals(U.str(p, "folder").trim())) { p.put("folder", f); StoreSaves.saveProject(p); }
            if (!order.contains(U.str(p, "id"))) order.add(U.str(p, "id"));
        }
        for (String id : Store.PROJECTS.keySet()) if (!order.contains(id)) order.add(id);
        Store.LAYOUT.put("folders", names);
        Store.LAYOUT.put("order", order);
        Store.saveLayout();
        return Resp.ok(U.obj("folders", ProjectFolders.all(), "order", order));
    }

    // ---- New project and Edit project: POST /projects {id?, settings…}

    /** New project (no id, or one there's no project with) or Edit project: the body checked (the first problem is
     *  the 400), a new project made from its site's catalog marks, the settings sent put in, and the project saved.
     *  Its existing videos keep the settings they had (Model.freezeForVideos); new ones get the new defaults. */
    @Override public Resp save(Map<String, Object> body) {
        String bad = ProjectBodyValidator.error(body);
        if (bad != null) return Resp.err(400, bad);
        String pid = U.str(body, "id");
        Map<String, Object> p = pid.isEmpty() ? null : Store.PROJECTS.get(pid);
        if (p == null) {
            if (!U.truthy(body, "site")) return Resp.err(400, "Pick a site.");
            p = ProjectSettings.newProject(body, pid);
            pid = U.str(p, "id");
        }
        Map<String, Object> before = Json.copy(p);   // what its existing videos have been using
        ProjectSettings.apply(p, body);
        Store.PROJECTS.put(pid, p);
        StoreSaves.saveProject(p);
        int kept = before.containsKey("id") ? Model.freezeForVideos(before, p) : 0;   // existing videos keep their settings; new ones get the new defaults
        return Resp.ok(answer(p, kept));
    }

    /** The saved project as the page gets it back, with how many of its videos kept their old settings. */
    private static Map<String, Object> answer(Map<String, Object> p, int kept) {
        Map<String, Object> out = new LinkedHashMap<>(p);
        out.put("recropping", false);
        out.put("videos_kept", kept);
        return out;
    }

    @Override public Resp delete(String pid) {
        for (Map<String, Object> r : Store.REELS.values())
            if (U.str(r, "project").equals(pid)) return Resp.err(400, "Delete this project's reels first.");
        Map<String, Object> gone = Store.PROJECTS.remove(pid);
        if (gone != null) {
            List<Path> files = new ArrayList<>(java.util.Arrays.asList(ProjectDao.file(pid), Images.picture(U.str(gone, "picture"))));   // into Recently deleted
            for (Map<String, Object> x : U.maps(gone.get("images"))) files.add(Images.picture(U.str(x, "image")));
            Bin.put("project", U.str(gone, "name"), files, U.obj("id", pid));
        }
        return Resp.ok(U.obj("ok", true));
    }

    @Override public Resp thumbnailFrom(String pid, Map<String, Object> body) {
        Map<String, Object> p = Store.PROJECTS.get(pid);
        Map<String, Object> img = Store.IMAGES.get(U.str(body, "image"));
        if (p == null || img == null) return Resp.err(404, "No such project or picture.");
        try {
            Map<String, Object> before = Json.copy(p);   // its existing videos keep the template they had
            Map<String, Object> tpl = U.map(p.get("yt_thumb"));
            String saved = Images.save(Config.UD.resolve(U.str(img, "file")), U.str(img, "file"), "thumbs", U.str(p, "name") + " template", 1920);
            if (!Model.hasVideos(p)) Images.delete(U.str(tpl, "image"));
            tpl.put("image", saved);
            if (!tpl.containsKey("auto")) tpl.put("auto", true);
            p.put("yt_thumb", tpl);
            StoreSaves.saveProject(p);
            Model.freezeForVideos(before, p);
            return Resp.ok(p);
        } catch (IOException e) { return Resp.err(500, "Couldn't use that picture: " + e.getMessage()); }
    }

    @Override public Resp thumbnail(Req q, String pid) {
        Map<String, Object> p = Store.PROJECTS.get(pid);
        if (p == null) return Resp.err(404, "No such project.");
        try { return Extras.projectThumb(q, p); } catch (IOException e) { return Resp.err(500, "Couldn't save the picture: " + e.getMessage()); }
    }

    @Override public Resp setPicture(String pid, Path upload, String filename) {
        Resp none = missing(pid);
        if (none != null) return none;
        Map<String, Object> p = Store.PROJECTS.get(pid);
        if (upload == null) return Resp.err(400, "Send the picture's bytes.");
        String saved;
        try {
            saved = Images.save(upload, filename, "projects", U.str(p, "id"), 320);
        } catch (IllegalArgumentException | IOException e) {
            return Resp.err(400, e.getMessage());
        }
        Images.delete(U.str(p, "picture"));
        p.put("picture", saved);
        StoreSaves.saveProject(p);
        return Resp.ok(p);
    }

    @Override public Resp removePicture(String pid) {
        Resp none = missing(pid);
        if (none != null) return none;
        Map<String, Object> p = Store.PROJECTS.get(pid);
        Images.delete(U.str(p, "picture"));
        p.remove("picture");
        StoreSaves.saveProject(p);
        return Resp.ok(p);
    }

    @Override public Resp missing(String pid) {
        return Store.PROJECTS.get(pid) == null ? Resp.err(404, "Project not found") : null;
    }
}
