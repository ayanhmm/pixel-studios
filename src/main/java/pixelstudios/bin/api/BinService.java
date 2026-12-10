package pixelstudios.bin.api;

import pixelstudios.http.Resp;
import java.util.List;

/** Recently deleted: what is in it, bringing items back, and deleting them for good. */
public interface BinService {
    Resp list();

    Resp restore(List<Object> ids);

    Resp delete(List<Object> ids);
}
