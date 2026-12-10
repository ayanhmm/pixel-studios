package pixelstudios.ai.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** The Idea Board. Called under Store.LOCK; ask for what is missing before changing it. */
public interface IdeaService {
    /** The 404 when there is no such idea, or null. */
    Resp missing(String id);

    /** The 404 when the idea has no such picture, or null. */
    Resp missingPicture(String id, String pictureId);

    Resp create(Map<String, Object> body) throws IOException;

    Resp edit(String id, Map<String, Object> body) throws IOException;

    /** Into Recently deleted, with its pictures. */
    Resp delete(String id) throws IOException;

    /** Adds a picture. upload: the file sent, or null. */
    Resp addPicture(String id, Path upload, String filename) throws IOException;

    /** Changes a picture's caption. */
    Resp changePicture(String id, String pictureId, Map<String, Object> body) throws IOException;

    /** A picture into Recently deleted. */
    Resp removePicture(String id, String pictureId) throws IOException;

    /** A script-only video in a project, from this idea. */
    Resp toVideo(String id, Map<String, Object> body) throws IOException;
}
