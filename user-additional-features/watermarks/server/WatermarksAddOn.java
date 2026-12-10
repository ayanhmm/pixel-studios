package pixelstudios.addons.watermarks;

import pixelstudios.util.Keys;
import pixelstudios.store.SiteData;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Brand;
import pixelstudios.catalog.Images;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.config.Config;
import pixelstudios.util.Fonts;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The watermarks add-on: the owner's own watermarks (a picture, or a line of text such as "@pixel.studios"), made once in
 * Resources → Branding → Watermarks and stamped on at Build ({@link Stamp}). The studio keeps the saved files and the
 * settings that name them ({@link Brand}).
 */
public final class WatermarksAddOn implements AddOns.Server, AddOns.Watermarks {
    public WatermarksAddOn() {}

    @Override public Resp route(Req q) throws IOException {
        if (q.parts().isEmpty() || !q.parts().get(0).equals("watermarks")) return null;
        synchronized (Store.LOCK) { return locked(q); }
    }

    @Override public String filter(List<Map<String, Object>> items, int[] wh, String in, String out, List<String> inputs, int next, List<Path> temp) throws IOException {
        return Stamp.filter(items, wh, in, out, inputs, next, temp);
    }

    // ------------------------------------------------------------ folders
    @Override public List<String> folders() {
        List<String> out = new ArrayList<>();
        for (Object o : Store.WM_FOLDERS) if (!String.valueOf(o).isBlank() && !out.contains(String.valueOf(o))) out.add(String.valueOf(o));
        for (Object w : Brand.all()) { String f = U.str(U.map(w), Keys.FOLDER); if (!f.isEmpty() && !out.contains(f)) out.add(f); }
        return out;
    }
    private static void saveFolders(List<String> list) {
        Store.WM_FOLDERS.clear();
        Store.WM_FOLDERS.addAll(list);
        StoreFiles.writeJson(Brand.foldersPath(), U.obj(Keys.FOLDERS, new ArrayList<Object>(list)));
    }

    // ------------------------------------------------------------ /api/watermarks
    /** GET is in /state (`watermarks`, `watermark_folders`, `watermark_fonts`).
     *  POST /watermarks {id?, name, kind: picture|text, text?, color?, font?, style?, folder?, place?, places?};
     *  POST /watermarks/&lt;id&gt;/image (raw picture, header X-Filename); DELETE /watermarks/&lt;id&gt;;
     *  POST /watermarks/folders {name, from?} adds a folder (or renames `from`); DELETE /watermarks/folders/&lt;name&gt;. */
    private Resp locked(Req q) throws IOException {
        List<String> parts = q.parts();
        Map<String, Object> body = q.body();
        if (parts.size() >= 2 && parts.get(1).equals("folders")) return folderRoute(q, parts, body);
        if (q.is("POST", "watermarks")) {
            String id = U.str(body, Keys.ID);
            Map<String, Object> w = id.isEmpty() ? null : Store.WATERMARKS.get(id);
            if (!id.isEmpty() && w == null) return Resp.err(404, "No such watermark.");
            String name = U.str(body, Keys.NAME).strip();
            if (w == null && name.isEmpty()) return Resp.err(400, "A watermark needs a name.");
            if (name.length() > 40) return Resp.err(400, "Names are at most 40 characters.");
            String kind = body.containsKey(Keys.KIND) ? U.str(body, Keys.KIND) : w == null ? "picture" : U.str(w, Keys.KIND);
            if (!List.of("picture", "text").contains(kind)) return Resp.err(400, "kind must be 'picture' or 'text'.");
            Map<String, Object> next = w == null
                    ? U.obj(Keys.ID, U.newId("wm"), Keys.CREATED, U.stamp(), Keys.KIND, kind, Keys.NAME, name, Keys.IMAGE, "", Keys.TEXT, "", Keys.COLOR, "#ffffff", WatermarkKeys.FONT, "arial-bold", Keys.STYLE, "shadow", Keys.FOLDER, "")
                    : new LinkedHashMap<>(w);
            if (!name.isEmpty()) next.put(Keys.NAME, name);
            next.put(Keys.KIND, kind);
            if (body.containsKey(Keys.TEXT)) {
                String t = U.str(body, Keys.TEXT).strip();
                if (t.length() > 60) return Resp.err(400, "Text watermarks are at most 60 characters.");
                next.put(Keys.TEXT, t);
            }
            if (body.containsKey(Keys.COLOR)) {
                if (!U.str(body, Keys.COLOR).matches("#[0-9a-fA-F]{6}")) return Resp.err(400, "color must look like #ffffff");
                next.put(Keys.COLOR, U.str(body, Keys.COLOR));
            }
            if (body.containsKey(WatermarkKeys.FONT)) {
                if (Fonts.ALL.stream().noneMatch(f -> f[0].equals(U.str(body, WatermarkKeys.FONT)))) return Resp.err(400, "Unknown font '" + U.str(body, WatermarkKeys.FONT) + "'.");
                next.put(WatermarkKeys.FONT, U.str(body, WatermarkKeys.FONT));
            }
            if (body.containsKey(Keys.STYLE)) {
                if (!Stamp.STYLES.contains(U.str(body, Keys.STYLE))) return Resp.err(400, "style must be one of " + Stamp.STYLES + ".");
                next.put(Keys.STYLE, U.str(body, Keys.STYLE));
            }
            if (body.containsKey(Keys.FOLDER)) {
                String f = U.str(body, Keys.FOLDER).strip();
                if (f.length() > 40) return Resp.err(400, "Folder names are at most 40 characters.");
                next.put(Keys.FOLDER, f);
            }
            if (body.containsKey(Keys.PLACE)) {
                if (!(body.get(Keys.PLACE) instanceof Map)) return Resp.err(400, "place must be {x, y, size, opacity}.");
                String bad = Brand.placeError(U.map(body.get(Keys.PLACE)));
                if (bad != null) return Resp.err(400, "Place: " + bad);
                next.put(Keys.PLACE, body.get(Keys.PLACE));
            }
            if (body.containsKey(Keys.PLACES)) {
                if (body.get(Keys.PLACES) != null && !(body.get(Keys.PLACES) instanceof Map)) return Resp.err(400, "places must be {shape: {x, y, size, opacity}}.");
                for (Map.Entry<String, Object> e : U.map(body.get(Keys.PLACES)).entrySet()) {
                    if (!Stamp.SHAPES.containsKey(e.getKey())) return Resp.err(400, "Unknown shape '" + e.getKey() + "' (use " + Stamp.SHAPES.keySet() + ").");
                    if (!(e.getValue() instanceof Map)) return Resp.err(400, "Each place must be {x, y, size, opacity}.");
                    String bad = Brand.placeError(U.map(e.getValue()));
                    if (bad != null) return Resp.err(400, "Place for " + e.getKey() + ": " + bad);
                }
                next.put(Keys.PLACES, body.get(Keys.PLACES) == null ? U.obj() : body.get(Keys.PLACES));
            }
            if (kind.equals("text") && U.str(next, Keys.TEXT).isEmpty()) return Resp.err(400, "Write the watermark's text.");
            Store.WATERMARKS.put(U.str(next, Keys.ID), next);
            StoreFiles.writeJson(Brand.path(U.str(next, Keys.ID)), next);
            return Resp.ok(Brand.out(next));
        }
        if (parts.size() < 2) return null;
        Map<String, Object> w = Store.WATERMARKS.get(parts.get(1));
        if (w == null) return Resp.err(404, "No such watermark.");
        if (q.method().equals("POST") && parts.size() == 3 && parts.get(2).equals("image")) {
            if (q.upload() == null || !Images.EXT.contains(FileTypes.ext(Path.of(q.filename())))) return Resp.err(400, "Choose a picture (a PNG with a see-through background works best).");
            String saved = Images.saveTo(Brand.picturesDir(), q.upload(), q.filename(), U.str(w, Keys.NAME), 1080);
            Images.toBin(U.str(w, Keys.IMAGE), "Earlier picture of the watermark “" + U.str(w, Keys.NAME) + "”");   // a new picture replaces the old one (a new file; the old one to Recently deleted: code review 2026-12-08 #7)
            w.put(Keys.IMAGE, saved);
            w.put(Keys.KIND, "picture");
            StoreFiles.writeJson(Brand.path(U.str(w, Keys.ID)), w);
            return Resp.ok(Brand.out(w));
        }
        if (q.method().equals("POST") && parts.size() == 3 && parts.get(2).equals("await")) {   // made on an image site: the next picture from it
            String site = U.str(body, Keys.SITE);
            if (!"images".equals(Config.siteKind(SiteData.allSites().get(site)))) return Resp.err(400, "Pick an image site from Connections.");
            w.put(Keys.WAITING, U.obj(Keys.SITE, site, Keys.SINCE, U.now(), WatermarkKeys.SEE_THROUGH, U.truthy(body, WatermarkKeys.SEE_THROUGH)));
            w.put(Keys.KIND, "picture");
            StoreFiles.writeJson(Brand.path(U.str(w, Keys.ID)), w);
            return Resp.ok(Brand.out(w));
        }
        if (q.method().equals("POST") && parts.size() == 3 && parts.get(2).equals("cancel")) {
            w.remove(Keys.WAITING);
            StoreFiles.writeJson(Brand.path(U.str(w, Keys.ID)), w);
            return Resp.ok(Brand.out(w));
        }
        if (q.method().equals("DELETE") && parts.size() == 2) {
            Store.WATERMARKS.remove(U.str(w, Keys.ID));   // into Recently deleted
            Bin.put(WatermarkKeys.WATERMARK, U.str(w, Keys.NAME), java.util.Arrays.asList(Brand.path(U.str(w, Keys.ID)), Images.picture(U.str(w, Keys.IMAGE))), U.obj(Keys.ID, U.str(w, Keys.ID)));
            StoreChanges.touch(Brand.path(U.str(w, Keys.ID)));
            return Resp.ok(U.obj(Keys.OK, true));
        }
        return null;
    }

    private Resp folderRoute(Req q, List<String> parts, Map<String, Object> body) {
        List<String> list = folders();
        if (q.method().equals("POST") && parts.size() == 2) {
            String name = U.str(body, Keys.NAME).strip(), from = U.str(body, Keys.FROM).strip();
            if (name.isEmpty()) return Resp.err(400, "A folder needs a name.");
            if (name.length() > 40) return Resp.err(400, "Folder names are at most 40 characters.");
            if (!from.isEmpty()) {   // rename: the folder keeps its place, its watermarks move with it
                int i = list.indexOf(from);
                if (i < 0) return Resp.err(404, "No such folder.");
                if (!name.equals(from) && list.contains(name)) return Resp.err(400, "There's already a folder called that.");
                list.set(i, name);
                for (Map<String, Object> w : Store.WATERMARKS.values()) if (U.str(w, Keys.FOLDER).equals(from)) { w.put(Keys.FOLDER, name); StoreFiles.writeJson(Brand.path(U.str(w, Keys.ID)), w); }
            } else if (list.contains(name)) return Resp.err(400, "There's already a folder called that.");
            else list.add(name);
            saveFolders(list);
            return Resp.ok(U.obj(Keys.FOLDERS, new ArrayList<Object>(list)));
        }
        if (q.method().equals("DELETE") && parts.size() == 3) {   // its watermarks stay, outside any folder
            String name = parts.get(2);
            list.remove(name);
            for (Map<String, Object> w : Store.WATERMARKS.values()) if (U.str(w, Keys.FOLDER).equals(name)) { w.put(Keys.FOLDER, ""); StoreFiles.writeJson(Brand.path(U.str(w, Keys.ID)), w); }
            saveFolders(list);
            return Resp.ok(U.obj(Keys.FOLDERS, new ArrayList<Object>(list)));
        }
        return null;
    }

    /** A picture picked up from downloads for a watermark that was waiting for one. With see_through, white becomes
     *  see-through (most image sites can't make a transparent background). */
    @Override public void attachPicture(Map<String, Object> w, Path src) throws IOException {
        Path use = src;
        Path tmp = null;
        if (U.truthy(U.map(w.get(Keys.WAITING)), WatermarkKeys.SEE_THROUGH)) {
            tmp = Files.createTempFile("pixelstudios-wm", ".png");
            U.Run r = U.run(List.of("ffmpeg", "-y", "-v", "error", "-i", src.toString(), "-vf", "format=rgba,colorkey=0xFFFFFF:0.12:0.08", "-frames:v", "1", tmp.toString()), null);
            if (r.code() == 0 && Files.size(tmp) > 0) use = tmp;
        }
        try {
            String saved = Images.saveTo(Brand.picturesDir(), use, use == tmp ? "mark.png" : src.getFileName().toString(), U.str(w, Keys.NAME), 1080);
            Images.toBin(U.str(w, Keys.IMAGE), "Earlier picture of the watermark “" + U.str(w, Keys.NAME) + "”");   // (code review 2026-12-08 #7)
            w.put(Keys.IMAGE, saved);
            w.put(Keys.KIND, "picture");
            w.remove(Keys.WAITING);
            StoreFiles.writeJson(Brand.path(U.str(w, Keys.ID)), w);
        } finally {
            if (tmp != null) Files.deleteIfExists(tmp);
        }
    }
}
