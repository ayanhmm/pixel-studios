package pixelstudios.catalog.api;

import pixelstudios.http.Response;
import java.io.IOException;

/** The owner's tabs beside "All …" in the Catalog. */
public interface LibraryTabsService {
    /** Whether this part of the Catalog (audio, images, videos) has tabs of the owner's. */
    boolean hasTabs(String media);

    /** Keeps the tabs sent, in place of the ones before. */
    Response save(String media, Object tabs) throws IOException;
}
