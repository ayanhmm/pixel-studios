package pixelstudios.ai.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** The Idea Board. Called under Store.LOCK; ask for what is missing before changing it. */
public interface IdeaService {
    /** The 404 when there is no such idea, or null. */
    Response missing(String id);

    /** The 404 when the idea has no such picture, or null. */
    Response missingPicture(String id, String pictureId);

    Response create(Map<String, Object> body) throws IOException;

    Response edit(String id, Map<String, Object> body) throws IOException;

    /** Into Recently deleted, with its pictures. */
    Response delete(String id) throws IOException;

    /** Adds a picture. upload: the file sent, or null. */
    Response addPicture(String id, Path upload, String filename) throws IOException;

    /** Changes a picture's caption. */
    Response changePicture(String id, String pictureId, Map<String, Object> body) throws IOException;

    /** A picture into Recently deleted. */
    Response removePicture(String id, String pictureId) throws IOException;

    /** A script-only video in a project, from this idea. */
    Response toVideo(String id, Map<String, Object> body) throws IOException;
}
