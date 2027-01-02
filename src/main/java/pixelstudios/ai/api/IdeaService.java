package pixelstudios.ai.api;

import pixelstudios.http.Response;
import pixelstudios.util.Who;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** The Idea Board. Called under Store.LOCK; ask for what is missing before changing it. who: who is asking (since
 *  2027-01-02; always Who.OWNER for now). An edit that is refused changes nothing. */
public interface IdeaService {
    /** The 404 when there is no such idea, or null. */
    Response missing(Who who, String id);

    /** The 404 when the idea has no such picture, or null. */
    Response missingPicture(Who who, String id, String pictureId);

    Response create(Who who, Map<String, Object> body) throws IOException;

    Response edit(Who who, String id, Map<String, Object> body) throws IOException;

    /** Into Recently deleted, with its pictures. */
    Response delete(Who who, String id) throws IOException;

    /** Adds a picture. upload: the file sent, or null. */
    Response addPicture(Who who, String id, Path upload, String filename) throws IOException;

    /** Changes a picture's caption. */
    Response changePicture(Who who, String id, String pictureId, Map<String, Object> body) throws IOException;

    /** A picture into Recently deleted. */
    Response removePicture(Who who, String id, String pictureId) throws IOException;

    /** A script-only video in a project, from this idea. */
    Response toVideo(Who who, String id, Map<String, Object> body) throws IOException;
}
