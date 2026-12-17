package pixelstudios.addons.watermarks.api;

import pixelstudios.http.Response;
import java.util.List;
import java.util.Map;

/** The folders watermarks are sorted into. All under the lock. */
public interface WatermarkFolderService {
    /** The folders in order, empty ones too. */
    List<String> folders();

    /** {name, from?}: adds a folder, or renames `from`. */
    Response save(Map<String, Object> body);

    /** Removes a folder; its watermarks stay, outside any folder. */
    Response delete(String name);
}
