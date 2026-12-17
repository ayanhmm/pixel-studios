package pixelstudios.bin.api;

import pixelstudios.http.Response;
import java.util.List;

/** Recently deleted: what is in it, bringing items back, and deleting them for good. */
public interface BinService {
    Response list();

    Response restore(List<Object> ids);

    Response delete(List<Object> ids);
}
