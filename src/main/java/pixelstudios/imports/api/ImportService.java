package pixelstudios.imports.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** A video or a whole project as one JSON document: out, and in. Called under Store.LOCK. */
public interface ImportService {
    /** The video as one document. */
    Response export(Map<String, Object> reel);

    /** {doc, apply?, choices?, mode?, remove_extra?}: a document checked, and (apply) put into the video. */
    Response intoVideo(Map<String, Object> reel, Map<String, Object> body) throws IOException;

    /** {project_id, doc, apply?, choices?}: a new video in a project from one video document (the video format),
     *  checked against that project first (every problem an issue with a fix), then made with its scenes.
     *  {stage: "script"} in the document parks it as a script. */
    Response newVideo(Map<String, Object> body);

    /** {doc, apply?, choices?}: a whole new project from one document, checked, or made. */
    Response newProject(Map<String, Object> body);
}
