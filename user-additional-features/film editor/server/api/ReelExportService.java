package pixelstudios.addons.filmeditor.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.util.Map;

/** Videos made from a studio video's edit: the Final video, and the saved versions. */
public interface ReelExportService {
    /** The edited video becomes the video's Final video; the compiled one is kept. */
    Resp export(String rid) throws IOException;

    /** Switches the Final video between the edited one and the compiled one. */
    Resp use(String rid, boolean edited);

    /** The edit made into a saved version, under the name sent as {name?}. */
    Resp saveVersion(String rid, Map<String, Object> body) throws IOException;

    /** A saved version into Recently deleted. */
    Resp deleteVersion(String rid, String id);

    /** A saved version shown in Finder. */
    Resp revealVersion(String rid, String id);
}
