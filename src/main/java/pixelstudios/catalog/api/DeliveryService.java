package pixelstudios.catalog.api;

import pixelstudios.http.Response;
import java.util.Map;

/** Catalog → Audio → Dialogue delivery: listing, saving and deleting the ways of saying a line. */
public interface DeliveryService {
    Response list();
    Response save(Map<String, Object> body);
    Response delete(String id);
}
