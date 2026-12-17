package pixelstudios.projects.api;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.nio.file.Path;
import java.util.Map;

/** Projects: new, edit, delete, the left menu's layout, and their pictures. Each answers the request's reply. */
public interface ProjectService {
    /** The left menu's layout: {folders: [names in order], items: [{id, folder}] in order}. */
    Response saveLayout(Map<String, Object> body);

    /** New project or Edit project: {id?, settings…}. */
    Response save(Map<String, Object> body);

    /** Deletes a project that has no videos (into Recently deleted). */
    Response delete(String pid);

    /** The project's thumbnail template taken from a picture in Catalog → Images: {image}. */
    Response thumbnailFrom(String pid, Map<String, Object> body);

    /** The project's YouTube thumbnail template: the request carries the raw picture, or removes it. */
    Response thumbnail(Request q, String pid);

    /** The project's own picture, from the uploaded bytes (upload is null when none were sent). */
    Response setPicture(String pid, Path upload, String filename);

    Response removePicture(String pid);

    /** The 404 when there's no such project, else null. */
    Response missing(String pid);
}
