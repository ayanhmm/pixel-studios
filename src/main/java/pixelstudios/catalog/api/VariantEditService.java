package pixelstudios.catalog.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** Changing a variant. */
public interface VariantEditService {
    /** Its name, details, movements, or its drawing. */
    Response edit(String imageId, String variantId, Map<String, Object> body) throws IOException;
}
