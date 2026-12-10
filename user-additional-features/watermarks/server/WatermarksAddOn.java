package pixelstudios.addons.watermarks;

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
        for (Object w : Brand.all()) { String f = U.str(U.map(w), "folder"); if (!f.isEmpty() && !out.contains(f)) out.add(f); }
        return out;
    }
    private static void saveFolders(List<String> list) {
        Store.WM_FOLDERS.clear();
        Store.WM_FOLDERS.addAll(list);
        StoreFiles.writeJson(Brand.foldersPath(), U.obj("folders", new ArrayList<Object>(list)));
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
            String id = U.str(body, "id");
            Map<String, Object> w = id.isEmpty() ? null : Store.WATERMARKS.get(id);
            if (!id.isEmpty() && w == null) return Resp.err(404, "No such watermark.");
            String name = U.str(body, "name").strip();
            if (w == null && name.isEmpty()) return Resp.err(400, "A watermark needs a name.");
            if (name.length() > 40) return Resp.err(400, "Names are at most 40 characters.");
            String kind = body.containsKey("kind") ? U.str(body, "kind") : w == null ? "picture" : U.str(w, "kind");
            if (!List.of("picture", "text").contains(kind)) return Resp.err(400, "kind must be 'picture' or 'text'.");
            Map<String, Object> next = w == null
                    ? U.obj("id", U.newId("wm"), "created", U.stamp(), "kind", kind, "name", name, "image", "", "text", "", "color", "#ffffff", "font", "arial-bold", "style", "shadow", "folder", "")
                    : new LinkedHashMap<>(w);
            if (!name.isEmpty()) next.put("name", name);
            next.put("kind", kind);
            if (body.containsKey("text")) {
                String t = U.str(body, "text").strip();
                if (t.length() > 60) return Resp.err(400, "Text watermarks are at most 60 characters.");
                next.put("text", t);
            }
            if (body.containsKey("color")) {
                if (!U.str(body, "color").matches("#[0-9a-fA-F]{6}")) return Resp.err(400, "color must look like #ffffff");
                next.put("color", U.str(body, "color"));
            }
            if (body.containsKey("font")) {
                if (Fonts.ALL.stream().noneMatch(f -> f[0].equals(U.str(body, "font")))) return Resp.err(400, "Unknown font '" + U.str(body, "font") + "'.");
                next.put("font", U.str(body, "font"));
            }
            if (body.containsKey("style")) {
                if (!Stamp.STYLES.contains(U.str(body, "style"))) return Resp.err(400, "style must be one of " + Stamp.STYLES + ".");
                next.put("style", U.str(body, "style"));
            }
            if (body.containsKey("folder")) {
                String f = U.str(body, "folder").strip();
                if (f.length() > 40) return Resp.err(400, "Folder names are at most 40 characters.");
                next.put("folder", f);
            }
            if (body.containsKey("place")) {
                if (!(body.get("place") instanceof Map)) return Resp.err(400, "place must be {x, y, size, opacity}.");
                String bad = Brand.placeError(U.map(body.get("place")));
                if (bad != null) return Resp.err(400, "Place: " + bad);
                next.put("place", body.get("place"));
            }
            if (body.containsKey("places")) {
                if (body.get("places") != null && !(body.get("places") instanceof Map)) return Resp.err(400, "places must be {shape: {x, y, size, opacity}}.");
                for (Map.Entry<String, Object> e : U.map(body.get("places")).entrySet()) {
                    if (!Stamp.SHAPES.containsKey(e.getKey())) return Resp.err(400, "Unknown shape '" + e.getKey() + "' (use " + Stamp.SHAPES.keySet() + ").");
                    if (!(e.getValue() instanceof Map)) return Resp.err(400, "Each place must be {x, y, size, opacity}.");
                    String bad = Brand.placeError(U.map(e.getValue()));
                    if (bad != null) return Resp.err(400, "Place for " + e.getKey() + ": " + bad);
                }
                next.put("places", body.get("places") == null ? U.obj() : body.get("places"));
            }
            if (kind.equals("text") && U.str(next, "text").isEmpty()) return Resp.err(400, "Write the watermark's text.");
            Store.WATERMARKS.put(U.str(next, "id"), next);
            StoreFiles.writeJson(Brand.path(U.str(next, "id")), next);
            return Resp.ok(Brand.out(next));
        }
        if (parts.size() < 2) return null;
        Map<String, Object> w = Store.WATERMARKS.get(parts.get(1));
        if (w == null) return Resp.err(404, "No such watermark.");
        if (q.method().equals("POST") && parts.size() == 3 && parts.get(2).equals("image")) {
            if (q.upload() == null || !Images.EXT.contains(FileTypes.ext(Path.of(q.filename())))) return Resp.err(400, "Choose a picture (a PNG with a see-through background works best).");
            String saved = Images.saveTo(Brand.picturesDir(), q.upload(), q.filename(), U.str(w, "name"), 1080);
            Images.toBin(U.str(w, "image"), "Earlier picture of the watermark “" + U.str(w, "name") + "”");   // a new picture replaces the old one (a new file; the old one to Recently deleted: code review 2026-12-08 #7)
            w.put("image", saved);
            w.put("kind", "picture");
            StoreFiles.writeJson(Brand.path(U.str(w, "id")), w);
            return Resp.ok(Brand.out(w));
        }
        if (q.method().equals("POST") && parts.size() == 3 && parts.get(2).equals("await")) {   // made on an image site: the next picture from it
            String site = U.str(body, "site");
            if (!"images".equals(Config.siteKind(SiteData.allSites().get(site)))) return Resp.err(400, "Pick an image site from Connections.");
            w.put("waiting", U.obj("site", site, "since", U.now(), "see_through", U.truthy(body, "see_through")));
            w.put("kind", "picture");
            StoreFiles.writeJson(Brand.path(U.str(w, "id")), w);
            return Resp.ok(Brand.out(w));
        }
        if (q.method().equals("POST") && parts.size() == 3 && parts.get(2).equals("cancel")) {
            w.remove("waiting");
            StoreFiles.writeJson(Brand.path(U.str(w, "id")), w);
            return Resp.ok(Brand.out(w));
        }
        if (q.method().equals("DELETE") && parts.size() == 2) {
            Store.WATERMARKS.remove(U.str(w, "id"));   // into Recently deleted
            Bin.put("watermark", U.str(w, "name"), java.util.Arrays.asList(Brand.path(U.str(w, "id")), Images.picture(U.str(w, "image"))), U.obj("id", U.str(w, "id")));
            StoreChanges.touch(Brand.path(U.str(w, "id")));
            return Resp.ok(U.obj("ok", true));
        }
        return null;
    }

    private Resp folderRoute(Req q, List<String> parts, Map<String, Object> body) {
        List<String> list = folders();
        if (q.method().equals("POST") && parts.size() == 2) {
            String name = U.str(body, "name").strip(), from = U.str(body, "from").strip();
            if (name.isEmpty()) return Resp.err(400, "A folder needs a name.");
            if (name.length() > 40) return Resp.err(400, "Folder names are at most 40 characters.");
            if (!from.isEmpty()) {   // rename: the folder keeps its place, its watermarks move with it
                int i = list.indexOf(from);
                if (i < 0) return Resp.err(404, "No such folder.");
                if (!name.equals(from) && list.contains(name)) return Resp.err(400, "There's already a folder called that.");
                list.set(i, name);
                for (Map<String, Object> w : Store.WATERMARKS.values()) if (U.str(w, "folder").equals(from)) { w.put("folder", name); StoreFiles.writeJson(Brand.path(U.str(w, "id")), w); }
            } else if (list.contains(name)) return Resp.err(400, "There's already a folder called that.");
            else list.add(name);
            saveFolders(list);
            return Resp.ok(U.obj("folders", new ArrayList<Object>(list)));
        }
        if (q.method().equals("DELETE") && parts.size() == 3) {   // its watermarks stay, outside any folder
            String name = parts.get(2);
            list.remove(name);
            for (Map<String, Object> w : Store.WATERMARKS.values()) if (U.str(w, "folder").equals(name)) { w.put("folder", ""); StoreFiles.writeJson(Brand.path(U.str(w, "id")), w); }
            saveFolders(list);
            return Resp.ok(U.obj("folders", new ArrayList<Object>(list)));
        }
        return null;
    }

    /** A picture picked up from downloads for a watermark that was waiting for one. With see_through, white becomes
     *  see-through (most image sites can't make a transparent background). */
    @Override public void attachPicture(Map<String, Object> w, Path src) throws IOException {
        Path use = src;
        Path tmp = null;
        if (U.truthy(U.map(w.get("waiting")), "see_through")) {
            tmp = Files.createTempFile("pixelstudios-wm", ".png");
            U.Run r = U.run(List.of("ffmpeg", "-y", "-v", "error", "-i", src.toString(), "-vf", "format=rgba,colorkey=0xFFFFFF:0.12:0.08", "-frames:v", "1", tmp.toString()), null);
            if (r.code() == 0 && Files.size(tmp) > 0) use = tmp;
        }
        try {
            String saved = Images.saveTo(Brand.picturesDir(), use, use == tmp ? "mark.png" : src.getFileName().toString(), U.str(w, "name"), 1080);
            Images.toBin(U.str(w, "image"), "Earlier picture of the watermark “" + U.str(w, "name") + "”");   // (code review 2026-12-08 #7)
            w.put("image", saved);
            w.put("kind", "picture");
            w.remove("waiting");
            StoreFiles.writeJson(Brand.path(U.str(w, "id")), w);
        } finally {
            if (tmp != null) Files.deleteIfExists(tmp);
        }
    }
}
