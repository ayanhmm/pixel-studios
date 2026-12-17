package pixelstudios.projects.service;

import pixelstudios.projects.api.ProjectKeys;
import pixelstudios.util.Keys;
import pixelstudios.config.Config;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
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
import pixelstudios.util.Util;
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
    @Override public Response saveLayout(Map<String, Object> body) {
        List<Object> names = new ArrayList<>();
        String badFolder = ProjectLayoutValidator.cleanFolders(Util.list(body.get(Keys.FOLDERS)), names);
        if (badFolder != null) return Response.err(400, badFolder);
        List<Object> order = new ArrayList<>();
        String badItem = ProjectLayoutValidator.itemsError(Util.list(body.get(Keys.ITEMS)));
        if (badItem != null) return Response.err(400, badItem);
        for (Object o : Util.list(body.get(Keys.ITEMS))) {
            Map<String, Object> it = Util.map(o);
            Map<String, Object> p = Store.PROJECTS.get(Util.str(it, Keys.ID));
            String f = Util.str(it, Keys.FOLDER).trim();
            if (!f.isEmpty() && !names.contains(f)) names.add(f);
            if (!f.equals(Util.str(p, Keys.FOLDER).trim())) { p.put(Keys.FOLDER, f); StoreSaves.saveProject(p); }
            if (!order.contains(Util.str(p, Keys.ID))) order.add(Util.str(p, Keys.ID));
        }
        for (String id : Store.PROJECTS.keySet()) if (!order.contains(id)) order.add(id);
        Store.putLayout(Keys.FOLDERS, names);
        Store.putLayout(Keys.ORDER, order);
        Store.saveLayout();
        return Response.ok(Util.obj(Keys.FOLDERS, ProjectFolders.all(), Keys.ORDER, order));
    }

    // ---- New project and Edit project: POST /projects {id?, settings…}

    /** New project (no id, or one there's no project with) or Edit project: the body checked (the first problem is
     *  the 400), a new project made from its site's catalog marks, the settings sent put in, and the project saved.
     *  Its existing videos keep the settings they had (Model.freezeForVideos); new ones get the new defaults. */
    @Override public Response save(Map<String, Object> body) {
        String bad = ProjectBodyValidator.error(body);
        if (bad != null) return Response.err(400, bad);
        String pid = Util.str(body, Keys.ID);
        Map<String, Object> p = pid.isEmpty() ? null : Store.PROJECTS.get(pid);
        if (p == null) {
            if (!Util.truthy(body, Keys.SITE)) return Response.err(400, "Pick a site.");
            p = ProjectSettings.newProject(body, pid);
            pid = Util.str(p, Keys.ID);
        }
        Map<String, Object> before = Json.copy(p);   // what its existing videos have been using
        ProjectSettings.apply(p, body);
        Store.putProject(pid, p);
        StoreSaves.saveProject(p);
        int kept = before.containsKey(Keys.ID) ? Model.freezeForVideos(before, p) : 0;   // existing videos keep their settings; new ones get the new defaults
        return Response.ok(answer(p, kept));
    }

    /** The saved project as the page gets it back, with how many of its videos kept their old settings. */
    private static Map<String, Object> answer(Map<String, Object> p, int kept) {
        Map<String, Object> out = new LinkedHashMap<>(p);
        out.put(ProjectKeys.RECROPPING, false);
        out.put(ProjectKeys.VIDEOS_KEPT, kept);
        return out;
    }

    @Override public Response delete(String pid) {
        for (Map<String, Object> r : Store.REELS.values())
            if (Util.str(r, Keys.PROJECT).equals(pid)) return Response.err(400, "Delete this project's reels first.");
        Map<String, Object> gone = Store.removeProject(pid);
        if (gone != null) {
            List<Path> files = new ArrayList<>(java.util.Arrays.asList(ProjectDao.file(pid), Images.picture(Util.str(gone, Keys.PICTURE))));   // into Recently deleted
            for (Map<String, Object> x : Util.maps(gone.get(Keys.IMAGES))) files.add(Images.picture(Util.str(x, Keys.IMAGE)));
            Bin.put(Keys.PROJECT, Util.str(gone, Keys.NAME), files, Util.obj(Keys.ID, pid));
        }
        return Response.ok(Util.obj(Keys.OK, true));
    }

    @Override public Response thumbnailFrom(String pid, Map<String, Object> body) {
        Map<String, Object> p = Store.PROJECTS.get(pid);
        Map<String, Object> img = Store.IMAGES.get(Util.str(body, Keys.IMAGE));
        if (p == null || img == null) return Response.err(404, "No such project or picture.");
        try {
            Map<String, Object> before = Json.copy(p);   // its existing videos keep the template they had
            Map<String, Object> tpl = Util.map(p.get(Keys.YT_THUMB));
            String saved = Images.save(Config.ud().resolve(Util.str(img, Keys.FILE)), Util.str(img, Keys.FILE), "thumbs", Util.str(p, Keys.NAME) + " template", 1920);
            if (!Model.hasVideos(p)) Images.delete(Util.str(tpl, Keys.IMAGE));
            tpl.put(Keys.IMAGE, saved);
            if (!tpl.containsKey(Keys.AUTO)) tpl.put(Keys.AUTO, true);
            p.put(Keys.YT_THUMB, tpl);
            StoreSaves.saveProject(p);
            Model.freezeForVideos(before, p);
            return Response.ok(p);
        } catch (IOException e) { return Response.err(500, "Couldn't use that picture: " + e.getMessage()); }
    }

    @Override public Response thumbnail(Request q, String pid) {
        Map<String, Object> p = Store.PROJECTS.get(pid);
        if (p == null) return Response.err(404, "No such project.");
        try { return Extras.projectThumb(q, p); } catch (IOException e) { return Response.err(500, "Couldn't save the picture: " + e.getMessage()); }
    }

    @Override public Response setPicture(String pid, Path upload, String filename) {
        Response none = missing(pid);
        if (none != null) return none;
        Map<String, Object> p = Store.PROJECTS.get(pid);
        if (upload == null) return Response.err(400, "Send the picture's bytes.");
        String saved;
        try {
            saved = Images.save(upload, filename, "projects", Util.str(p, Keys.ID), 320);
        } catch (IllegalArgumentException | IOException e) {
            return Response.err(400, e.getMessage());
        }
        Images.delete(Util.str(p, Keys.PICTURE));
        p.put(Keys.PICTURE, saved);
        StoreSaves.saveProject(p);
        return Response.ok(p);
    }

    @Override public Response removePicture(String pid) {
        Response none = missing(pid);
        if (none != null) return none;
        Map<String, Object> p = Store.PROJECTS.get(pid);
        Images.delete(Util.str(p, Keys.PICTURE));
        p.remove(Keys.PICTURE);
        StoreSaves.saveProject(p);
        return Response.ok(p);
    }

    @Override public Response missing(String pid) {
        return Store.PROJECTS.get(pid) == null ? Response.err(404, "Project not found") : null;
    }
}
