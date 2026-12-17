package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.projects.api.ProjectService;
import java.util.Map;

/** Projects: new and edit. */
public final class ProjectRoutes {
    private static ProjectService service;

    /** app.Main calls this before anything runs. */
    public static void use(ProjectService service) {
        ProjectRoutes.service = service;
    }

    public static Response projects(Request q) {
        Map<String, Object> body = q.body();
        // ---- the left menu's layout: {folders: [names in order], items: [{id, folder}] in order}
        if (q.is("POST", "projects", "layout")) return service.saveLayout(body);
        Response pimp = ImportRoutes.newProject(q);   // a whole new project from JSON (New project → Import from JSON)
        if (pimp != null) return pimp;
        Response vimp = ImportRoutes.newVideo(q);   // a whole new video from JSON (New video → Import from JSON)
        if (vimp != null) return vimp;
        if (q.is("POST", "projects")) return service.save(body);   // New project, Edit project
        if (q.method().equals("DELETE") && q.parts().size() == 2 && q.parts().get(0).equals("projects"))
            return service.delete(q.parts().get(1));
        // ---- a project's picture: POST raw image bytes (header X-Filename), DELETE to remove
        // ---- the template from a picture in Catalog → Images: POST {image}
        if (q.parts().size() == 3 && q.parts().get(0).equals("projects") && q.parts().get(2).equals("thumbnail-from") && q.method().equals("POST"))
            return service.thumbnailFrom(q.parts().get(1), body);
        // ---- a project's YouTube thumbnail template (the video's title is written over it): POST raw picture, DELETE
        if (q.parts().size() == 3 && q.parts().get(0).equals("projects") && q.parts().get(2).equals("thumbnail"))
            return service.thumbnail(q, q.parts().get(1));
        if (q.parts().size() == 3 && q.parts().get(0).equals("projects") && q.parts().get(2).equals("picture")) {
            String pid = q.parts().get(1);
            if (q.method().equals("POST")) return service.setPicture(pid, q.upload(), q.filename());
            if (q.method().equals("DELETE")) return service.removePicture(pid);
            return service.missing(pid);   // any other method: only an unknown project is answered here
        }
        return null;
    }
}
