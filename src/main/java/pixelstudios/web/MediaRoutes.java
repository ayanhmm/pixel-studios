package pixelstudios.web;

import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.LibraryRigs;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.SavedAnimations;
import pixelstudios.catalog.Variants;
import pixelstudios.util.Probe;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Transparency;
import pixelstudios.store.Bin;
import pixelstudios.store.Layout;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The /api/audio and /api/images routes. */
public final class MediaRoutes {
    // ------------------------------------------------------------ /api/audio, /api/images
    public static Resp route(Req q) throws IOException {
        List<String> parts = q.parts();
        if (parts.isEmpty()) return null;
        Map<String, Object> body = q.body();
        if (parts.size() == 2 && parts.get(1).equals("tabs") && q.method().equals("POST") && LibraryRigs.TAB_FILES.containsKey(parts.get(0))) {   // the owner's tabs beside "All …"
            String media = parts.get(0), bad = MediaDetails.tabsError(body.get("tabs"), media);
            if (bad != null) return Resp.err(400, bad);
            List<Object> out = new ArrayList<>();
            for (Object o : U.list(body.get("tabs"))) {
                Map<String, Object> t = U.map(o), c = U.obj("id", U.truthy(t, "id") ? U.str(t, "id") : U.newId("it"), "name", U.str(t, "name").strip());
                List<Object> tg = new ArrayList<>();
                for (Object x : U.list(t.get("tags"))) if (!String.valueOf(x).isBlank()) tg.add(String.valueOf(x).strip().toLowerCase(Locale.ROOT));
                if (!tg.isEmpty()) c.put("tags", tg);
                if (U.truthy(t, "any")) c.put("any", true);
                if (!U.str(t, "q").isBlank()) c.put("q", U.str(t, "q").strip());
                if (!U.str(t, "kind").isEmpty()) c.put("kind", U.str(t, "kind"));
                out.add(c);
            }
            StoreFiles.writeJson(MediaDetails.tabsPath(media), U.obj("tabs", out));
            return Resp.ok(U.obj("tabs", out));
        }
        if (parts.get(0).equals("audio")) {
            if (q.is("POST", "audio", "upload")) {   // raw file, header X-Filename; ?name=&kind=music|voice
                Path name = Path.of(q.filename()).getFileName();
                String ext = FileTypes.ext(name);
                if (q.upload() == null || !Library.AUDIO_EXT.contains(ext)) return Resp.err(400, "Choose an audio file (MP3, M4A, WAV, AAC, OGG or FLAC).");
                String title = q.query().getOrDefault("name", "").strip();
                if (title.isEmpty()) title = U.stem(name.toString());
                String kind = List.of("voice", "effect").contains(q.query().getOrDefault("kind", "")) ? q.query().get("kind") : "music";
                Path dst = MediaStore.freeFile(Library.audioDir().resolve("files"), title, ext);
                Files.move(q.upload(), dst, StandardCopyOption.REPLACE_EXISTING);
                double d = Probe.duration(dst);
                if (d <= 0) { Files.deleteIfExists(dst); return Resp.err(400, "That file couldn't be read as audio."); }
                Map<String, Object> a = U.obj("id", U.newId("aud"), "name", title, "kind", kind, "file", Store.udRel(dst), "duration", d,
                        "created", U.stamp(), "note", "");
                List<Object> tg = MediaDetails.tags(List.of(q.query().getOrDefault("tags", "").split(",")).stream().map(String::strip).filter(x -> !x.isEmpty()).map(x -> (Object) x).toList());
                if (tg != null && !tg.isEmpty()) a.put("tags", tg);   // (2026-12-02) e.g. "uploaded voice"
                Store.AUDIO.put(U.str(a, "id"), a);
                MediaStore.saveAudio(a);
                return Resp.ok(Library.audioOut(a));
            }
            if (parts.size() != 2) return null;
            Map<String, Object> a = Store.AUDIO.get(parts.get(1));
            if (a == null) return Resp.err(404, "No such audio.");
            if (q.method().equals("POST")) {   // rename, kind, a note (for example its licence), details
                String bad = MediaDetails.editError(body);
                if (bad != null) return Resp.err(400, bad);
                MediaDetails.applyEdit(a, body, true);
                if (List.of("music", "voice", "effect").contains(U.str(body, "kind"))) a.put("kind", U.str(body, "kind"));
                if (body.containsKey("note")) a.put("note", U.str(body, "note").strip());
                MediaStore.saveAudio(a);
                return Resp.ok(Library.audioOut(a));
            }
            if (q.method().equals("DELETE")) {
                // (code review 2026-12-08 #10) not while a template, scene, project, video, picture or movement uses it (their
                // saves would be refused after). A scene's own voice isn't counted: a missing voice is shown and made again.
                List<String> users = MediaStore.usesOf(U.str(a, "id"), "", true);
                if (!users.isEmpty()) return Resp.err(400, MediaStore.inUse(users));
                MediaDetails.toBin(Store.AUDIO, "audio", a, Library.audioDir().resolve(U.str(a, "id") + ".json"), Bin.ud(U.str(a, "file")));
                return Resp.ok(U.obj("ok", true));
            }
            return null;
        }
        if (parts.get(0).equals("images")) {
            if (q.is("POST", "images", "upload")) {
                if (q.upload() == null || !Images.EXT.contains(FileTypes.ext(Path.of(q.filename())))) return Resp.err(400, "Choose a picture.");
                String title = q.query().getOrDefault("name", "").strip();
                if (title.isEmpty()) title = U.stem(Path.of(q.filename()).getFileName().toString());
                List<Object> tags = MediaDetails.tags(q.query().get("tags"));
                if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
                String saved;
                try { saved = Images.save(q.upload(), q.filename(), "library", title, 2048); }
                catch (IllegalArgumentException x) { return Resp.err(400, x.getMessage()); }
                return Resp.ok(Library.imageOut(MediaStore.addImage(title, saved, "upload", tags)));
            }
            if (q.is("POST", "images", "code")) {   // SVG drawn in code, pasted: {name, svg, tags?}
                String title = U.str(body, "name").strip();
                if (title.isEmpty() || title.length() > 80) return Resp.err(400, "Give it a name of at most 80 characters.");
                List<Object> tags = MediaDetails.tags(body.get("tags"));
                if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
                String saved;
                try { saved = Images.saveSvg(Layout.dir("images").resolve("library"), U.str(body, "svg"), title); }
                catch (IllegalArgumentException x) { return Resp.err(400, x.getMessage()); }
                return Resp.ok(Library.imageOut(MediaStore.addImage(title, saved, "code", tags)));
            }
            if (parts.size() == 3 && parts.get(2).equals("svg") && q.method().equals("POST")) {   // its drawing changed (the drawing desk, 2026-12-01)
                Map<String, Object> e = Store.IMAGES.get(parts.get(1));
                if (e == null) return Resp.err(404, "No such picture.");
                if (!U.str(e, "file").startsWith("media/images/library/") || !U.str(e, "file").toLowerCase(java.util.Locale.ROOT).endsWith(".svg") || U.truthy(e, "lottie"))
                    return Resp.err(400, "Only an SVG in Catalog → Images can be changed on the drawing desk.");
                String svg;
                if (Boolean.TRUE.equals(body.get("undo"))) {   // back to the drawing before the last change
                    String prev = U.str(U.map(e.get("edited")), "previous");
                    if (prev.isEmpty() || !Files.exists(Config.UD.resolve(prev))) return Resp.err(400, "There's no earlier drawing to go back to.");
                    svg = Files.readString(Config.UD.resolve(prev));
                } else svg = U.str(body, "svg");
                try { Images.replaceSvg(e, svg); }
                catch (IllegalArgumentException x) { return Resp.err(400, x.getMessage()); }
                Images.noteRig(e, Config.UD.resolve(U.str(e, "file")));
                LibraryRigs.syncRig(e);
                Transparency.note(e, Config.UD.resolve(U.str(e, "file")));
                e.put("updated", U.stamp());
                MediaStore.saveImageAndIndex(e);
                return Resp.ok(Library.imageOut(e));
            }
            if (parts.size() == 3 && parts.get(2).equals("crop") && q.method().equals("POST")) {   // cut a see-through picture's empty margins (2026-12-01)
                Map<String, Object> e = Store.IMAGES.get(parts.get(1));
                if (e == null) return Resp.err(404, "No such picture.");
                String bad = LibraryRigs.cropError(e, body);
                if (bad != null) return Resp.err(400, bad);
                try { Images.crop(e, U.num(body, "x"), U.num(body, "y"), U.num(body, "w"), U.num(body, "h")); }
                catch (IOException | RuntimeException x) { return Resp.err(400, "It couldn't be cropped: " + x.getMessage()); }
                MediaStore.saveImageAndIndex(e);
                return Resp.ok(Library.imageOut(e));
            }
            if (parts.size() != 2) return null;
            Map<String, Object> e = Store.IMAGES.get(parts.get(1));
            if (e == null) return Resp.err(404, "No such picture.");
            if (q.method().equals("POST")) {
                String bad0 = MediaDetails.editError(body);
                if (bad0 != null) return Resp.err(400, bad0);
                MediaDetails.applyEdit(e, body, false);   // its tags below (marking it rigged reads its drawing)
                if (body.containsKey("fit")) {   // where the drawing really is in the picture (measured by the page), so scenes ignore its empty margins
                    Map<String, Object> f = U.map(body.get("fit"));
                    double x = U.num(f, "x"), y = U.num(f, "y"), w = U.num(f, "w"), h = U.num(f, "h"), ar = U.num(f, "ar");
                    if (body.get("fit") == null) e.remove("fit");
                    else if (x < 0 || y < 0 || w <= 0 || h <= 0 || x + w > 1.0001 || y + h > 1.0001 || ar <= 0 || ar > 20) return Resp.err(400, "fit is {x, y, w, h} (parts of 1) and ar (width / height)");
                    else {
                        Map<String, Object> fit = U.obj("x", Library.r4(x), "y", Library.r4(y), "w", Library.r4(w), "h", Library.r4(h), "ar", Library.r4(ar), "v", (long) U.num(f, "v"));
                        // an animation's: how much of its loop is blank, its fullest moment, its steady part [from, to] (parts
                        // of its loop). Kept since 2026-12-01; before, they were dropped, so a blank loop was never flagged.
                        for (String k : List.of("blank", "best")) if (f.get(k) instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 1) fit.put(k, Library.r4(n.doubleValue()));
                        // a rigged picture's reach (2026-12-01): the box round everything it covers while its parts
                        // move (a sword swung up), in parts of the picture; it may go past the picture's own box
                        Map<String, Object> rc = U.map(f.get("reach"));
                        if (!rc.isEmpty()) {
                            double rx = U.num(rc, "x"), ry = U.num(rc, "y"), rw = U.num(rc, "w"), rh = U.num(rc, "h");
                            if (rw > 0 && rh > 0 && rw <= 6 && rh <= 6 && rx >= -3 && ry >= -3 && rx + rw <= 4 && ry + rh <= 4)
                                fit.put("reach", U.obj("x", Library.r4(rx), "y", Library.r4(ry), "w", Library.r4(rw), "h", Library.r4(rh)));
                        }
                        List<Object> seg = U.list(f.get("seg"));
                        if (seg.size() == 2 && seg.get(0) instanceof Number a && seg.get(1) instanceof Number b && a.doubleValue() >= 0 && b.doubleValue() <= 1 && a.doubleValue() < b.doubleValue())
                            fit.put("seg", new java.util.ArrayList<Object>(List.of(Library.r4(a.doubleValue()), Library.r4(b.doubleValue()))));
                        e.put("fit", fit);
                    }
                }
                if (body.containsKey("tags")) {
                    List<Object> tags = MediaDetails.tags(body.get("tags"));   // checked by editError
                    if (tags.contains("rigged") && !U.list(e.get("tags")).contains("rigged")) {   // marked rigged by hand: its drawing is read again for named parts
                        List<String> rig = List.of();
                        if (U.str(e, "file").toLowerCase(Locale.ROOT).endsWith(".svg") && U.str(e, "lottie").isEmpty())
                            try { rig = Images.rigParts(Files.readString(Config.UD.resolve(U.str(e, "file")))); } catch (IOException | RuntimeException x) { rig = List.of(); }
                        if (rig.isEmpty()) return Resp.err(400, "“" + U.str(e, "name") + "” can't be marked rigged: its drawing has no named parts (ps-head, ps-arm-l, ps-tail…), so nothing in it can move. Rig it first (✎ Edit → or Make an SVG → Paste SVG code → 🦴 Make it move), then add the tag.");
                        e.put("rig", new ArrayList<Object>(rig));
                    }
                    e.put("tags", tags);
                }
                if (body.containsKey("moves")) {   // a rigged picture's Movements (✎ Edit → Movements)
                    String bad = LibraryRigs.movesError(body.get("moves"), Movements.pictureType(e));
                    if (bad != null) return Resp.err(400, bad);
                    if (body.get("moves") == null || (U.map(U.map(body.get("moves")).get("moves")).isEmpty() && U.list(U.map(body.get("moves")).get("custom")).isEmpty() && U.map(body.get("moves")).get("pose") == null)) e.remove("moves");   // (a pose alone is kept, 2026-12-09)
                    else e.put("moves", U.clean(U.map(body.get("moves"))));
                }
                MediaStore.saveImageAndIndex(e);
                return Resp.ok(Library.imageOut(e));
            }
            if (q.method().equals("DELETE")) {
                List<String> users = MediaStore.usesOf(U.str(e, "id"), U.str(e, "id"), false);   // (code review 2026-12-08 #10)
                for (Map<String, Object> v : Variants.list(e)) for (String u : MediaStore.usesOf(U.str(v, "id"), U.str(e, "id"), false)) if (!users.contains(u)) users.add(u);
                if (!users.isEmpty()) return Resp.err(400, MediaStore.inUse(users));
                List<Path> files = new ArrayList<>(java.util.Arrays.asList(Images.picture(U.str(e, "file")), SavedAnimations.owned(U.str(e, "lottie"))));
                for (Map<String, Object> v : Variants.list(e)) { files.add(Images.picture(U.str(v, "file"))); files.add(Bin.ud(U.str(v, "model"))); }   // its variants go with it
                files.add(Bin.ud(U.str(e, "model")));   // (2026-12-03) a 3D model's .glb goes with its poster (and comes back with it)
                MediaDetails.toBin(Store.IMAGES, "image", e, Library.imageDir().resolve(U.str(e, "id") + ".json"), files.toArray(new Path[0]));
                MediaStore.writeIndex();
                return Resp.ok(U.obj("ok", true));
            }
        }
        return null;
    }
}
