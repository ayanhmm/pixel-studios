package pixelstudios.videos.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** The caption and hashtag library. */
public interface CaptionLibraryService {
    /** Adds an entry, or changes the one whose id is sent. */
    Response save(Map<String, Object> body) throws IOException;

    /** Deletes an entry into Recently deleted. */
    Response remove(String id) throws IOException;
}
