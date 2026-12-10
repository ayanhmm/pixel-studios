package pixelstudios.catalog.service;

import pixelstudios.util.Keys;
import pixelstudios.catalog.LibraryRigs;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.api.LibraryTab;
import pixelstudios.catalog.api.LibraryTabsService;
import pixelstudios.catalog.validation.LibraryTabsValidator;
import pixelstudios.http.Resp;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** The owner's Catalog tabs, kept in a file for each part of the Catalog. */
public final class LibraryTabsServiceImpl implements LibraryTabsService {
    @Override public boolean hasTabs(String media) { return LibraryRigs.TAB_FILES.containsKey(media); }

    @Override public Resp save(String media, Object tabs) throws IOException {
        String bad = LibraryTabsValidator.error(tabs, media);
        if (bad != null) return Resp.err(400, bad);
        List<Object> out = new ArrayList<>();
        for (Object o : U.list(tabs)) out.add(LibraryTab.of(U.map(o)).saved());
        StoreFiles.writeJson(MediaDetails.tabsPath(media), U.obj(Keys.TABS, out));
        return Resp.ok(U.obj(Keys.TABS, out));
    }
}
