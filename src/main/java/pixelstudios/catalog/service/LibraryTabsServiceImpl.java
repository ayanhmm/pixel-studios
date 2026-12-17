package pixelstudios.catalog.service;

import pixelstudios.util.Keys;
import pixelstudios.catalog.LibraryRigs;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.api.LibraryTab;
import pixelstudios.catalog.api.LibraryTabsService;
import pixelstudios.catalog.validation.LibraryTabsValidator;
import pixelstudios.http.Response;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** The owner's Catalog tabs, kept in a file for each part of the Catalog. */
public final class LibraryTabsServiceImpl implements LibraryTabsService {
    @Override public boolean hasTabs(String media) { return LibraryRigs.TAB_FILES.containsKey(media); }

    @Override public Response save(String media, Object tabs) throws IOException {
        String bad = LibraryTabsValidator.error(tabs, media);
        if (bad != null) return Response.err(400, bad);
        List<Object> out = new ArrayList<>();
        for (Object o : Util.list(tabs)) out.add(LibraryTab.of(Util.map(o)).saved());
        StoreFiles.writeJson(MediaDetails.tabsPath(media), Util.obj(Keys.TABS, out));
        return Response.ok(Util.obj(Keys.TABS, out));
    }
}
