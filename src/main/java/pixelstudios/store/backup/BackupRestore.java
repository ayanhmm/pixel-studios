package pixelstudios.store.backup;

import pixelstudios.Accounts;
import pixelstudios.AddOns;
import pixelstudios.Api;
import pixelstudios.Brand;
import pixelstudios.Extras;
import pixelstudios.Layout;
import pixelstudios.Library;
import pixelstudios.MediaStore;
import pixelstudios.Store;
import pixelstudios.StoreChanges;
import pixelstudios.StoreFiles;
import pixelstudios.StoreLoader;
import pixelstudios.Templates;
import pixelstudios.Videos;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Backups: projects (with their videos, pictures and, if wanted, the extras and the sign-ins) as one zip in
 * user-data/work/exports/, and bringing such a zip back without ever replacing what is already here.
 *
 * <pre>
 *   backup.json        the manifest: what is inside and which project / video / extra each file belongs to
 *   projects/…, reels/…, downloads/…, images/…, watermarks/…, sites/…   the files at their own paths in user-data/
 *   connections.enc    only when asked: accounts

/** Importing a backup. */
final class BackupRestore {
    // ------------------------------------------------------------ import: add what isn't here, never replace anything
    static Api.Resp restore(Map<String, Object> body) throws IOException {
        String token = U.str(body, "token");
        Path kept = Backup.incomingDir().resolve(token + ".zip");
        if (!token.matches("[0-9a-f]{16}") || !Files.isRegularFile(kept))
            return Api.Resp.err(400, "That backup isn't waiting any more: choose the file again.");
        StoreChanges.flush();
        try (ZipFile zip = new ZipFile(kept.toFile())) {
            Map<String, Object> man = BackupInspect.manifest(zip);
            if (man == null) return Api.Resp.err(400, "That isn't a Pixel Studios backup.");
            for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                if (n.equals("backup.json") || n.equals("connections.enc") || n.endsWith("/")) continue;
                boolean videoAddOnFile = String.valueOf(U.map(man.get("files")).get(n)).startsWith("reel:") || "addon-extra".equals(String.valueOf(U.map(man.get("files")).get(n)));   // (2026-12-08) an add-on's file of a video: written back only where that add-on is installed
                if (!BackupZip.safe(n) || !(Backup.ROOTS.contains(Layout.oldRel(Layout.newRel(n)).split("/")[0]) || videoAddOnFile))   // backups from either layout
                    return Api.Resp.err(400, "This backup holds a file outside the studio's folders (" + n + "), so nothing was brought back.");
            }
            List<String> inBackup = new ArrayList<>();
            for (Object o : U.list(man.get("projects"))) {
                if (!Store.okId(String.valueOf(o))) return Api.Resp.err(400, "This backup names a project with an id that can't be a file name, so nothing was brought back.");   // (2026-12-02)
                inBackup.add(String.valueOf(o));
            }
            Set<String> chosen = new LinkedHashSet<>();
            if (body.get("projects") instanceof List<?> l) {
                for (Object o : l) {
                    if (!inBackup.contains(String.valueOf(o))) return Api.Resp.err(400, "The backup has no project '" + o + "'.");
                    chosen.add(String.valueOf(o));
                }
            } else chosen.addAll(inBackup);

            // the sign-ins are opened first, so a wrong passphrase changes nothing
            Map<String, byte[]> signins = null;
            if (Boolean.TRUE.equals(body.get("connections"))) {
                ZipEntry enc = zip.getEntry("connections.enc");
                Map<String, Object> cr = U.map(man.get("connections_crypto"));
                if (enc == null || cr.isEmpty()) return Api.Resp.err(400, "This backup has no sign-ins in it.");
                String pass = U.str(body, "passphrase");
                if (pass.isEmpty()) return Api.Resp.err(400, "Type the passphrase the sign-ins were backed up with.");
                long iter = (long) U.num(cr, "iterations");
                if (iter < 10_000 || iter > 10_000_000) return Api.Resp.err(400, "This backup's sign-ins can't be read.");
                byte[] sealed;
                try (InputStream in = zip.getInputStream(enc)) { sealed = in.readAllBytes(); }
                try {
                    byte[] plain = BackupZip.crypt(Cipher.DECRYPT_MODE, sealed, pass, Base64.getDecoder().decode(U.str(cr, "salt")),
                            Base64.getDecoder().decode(U.str(cr, "iv")), (int) iter);
                    signins = BackupZip.unzip(plain);
                    Arrays.fill(plain, (byte) 0);
                } catch (AEADBadTagException e) {
                    return Api.Resp.err(400, "That passphrase doesn't open the sign-ins.");
                } catch (GeneralSecurityException | IllegalArgumentException e) {
                    return Api.Resp.err(400, "This backup's sign-ins can't be read.");
                }
            }

            Map<String, Object> videoProjects = U.map(man.get("video_projects")), videoFolders = U.map(man.get("video_folders"));
            Map<String, Object> names = U.map(man.get("names"));
            Set<String> newProjects = new LinkedHashSet<>(), newReels = new LinkedHashSet<>(), newMarks = new LinkedHashSet<>(),
                    newSites = new LinkedHashSet<>(), newLib = new LinkedHashSet<>(), newCatalog = new LinkedHashSet<>();
            Map<String, Object> catalogUsers = U.map(man.get("catalog_users"));
            List<Object> skipped = new ArrayList<>();
            for (String pid : chosen) {
                if (Store.PROJECTS.containsKey(pid)) skipped.add(U.obj("kind", "project", "id", pid, "name", U.str(names, pid)));
                else newProjects.add(pid);
            }
            for (Object o : U.list(man.get("videos"))) {
                String rid = String.valueOf(o), folder = U.str(videoFolders, rid);
                if (!chosen.contains(U.str(videoProjects, rid))) continue;
                if (Store.REELS.containsKey(rid) || folder.isEmpty() || !BackupZip.safe(folder) || folder.contains("/")
                        || Files.exists(Layout.dir("reels").resolve(folder))) skipped.add(U.obj("kind", "video", "id", rid));
                else newReels.add(rid);
            }
            boolean extras = !Boolean.FALSE.equals(body.get("extras"));
            Map<String, String> files = new TreeMap<>();
            for (var e : U.map(man.get("files")).entrySet()) files.put(e.getKey(), String.valueOf(e.getValue()));
            boolean importedTemplates = false;
            java.util.Set<String> addOnRoots = AddOns.dataRoots();   // (2026-12-08) a video's add-on files (film-editor/video-<id>/…), when that add-on is here
            for (var e : files.entrySet()) {
                // rel in the old layout's names (what the checks below use), whichever layout the backup was made in
                String zrel = e.getKey(), rel = Layout.oldRel(Layout.newRel(zrel)), owner = e.getValue();
                String kind = owner.contains(":") ? owner.substring(0, owner.indexOf(':')) : owner, id = owner.substring(owner.indexOf(':') + 1);
                boolean want = switch (kind) {
                    case "project" -> newProjects.contains(id);
                    case "reel" -> newReels.contains(id);
                    case "watermark" -> extras && !Store.WATERMARKS.containsKey(id) && rel.startsWith("watermarks/");
                    case "site" -> extras && !Store.CUSTOM_SITES.containsKey(id) && !Config.BUILTIN_SITES.containsKey(id) && rel.startsWith("sites/");
                    case "library" -> extras && !Store.LIBRARY.containsKey(id) && rel.startsWith("library/");
                    case "extra" -> extras && !Backup.NEVER_RESTORE.contains(rel);
                    case "addon-extra" -> extras && AddOns.backupRels().stream().anyMatch(rel::startsWith);   // (2026-12-09) only where that add-on is installed
                    // (code review 2026-12-08 #1) a voice, sound, Catalog video or picture a chosen project uses, only when missing
                    case "audio" -> !Store.AUDIO.containsKey(id) && usedByChosen(catalogUsers, id, chosen) && rel.startsWith("audio/");
                    case "video" -> !Store.VIDEOS.containsKey(id) && usedByChosen(catalogUsers, id, chosen) && rel.startsWith("videos/");
                    case "image" -> !Store.IMAGES.containsKey(id) && usedByChosen(catalogUsers, id, chosen) && rel.startsWith("image-library/");
                    default -> false;
                };
                if (!want || !BackupZip.safe(rel) || !(Backup.ROOTS.contains(rel.split("/")[0]) || ("reel".equals(kind) && addOnRoots.contains(rel.split("/")[0])) || "addon-extra".equals(kind))) continue;
                ZipEntry ze = zip.getEntry(zrel);
                Path dst = Config.UD.resolve(Layout.newRel(rel)).normalize();
                if (ze == null || Files.exists(dst) || !dst.startsWith(Config.UD.normalize())) continue;   // never replace the owner's files
                Files.createDirectories(dst.getParent());
                // (code review 2026-12-02 #15) copied beside it, then moved into place: a restore that fails part-way leaves no
                // half-copied file (which a later restore would never replace)
                Path part = dst.resolveSibling("." + dst.getFileName() + "." + U.hex(4) + ".part");
                try (InputStream in = zip.getInputStream(ze)) { Files.copy(in, part); Files.move(part, dst); }
                finally { Files.deleteIfExists(part); }
                if (!zrel.equals(Layout.newRel(zrel)) && rel.endsWith(".json")) Layout.rewrite(dst);   // an old-layout backup: its stored paths too
                if (rel.equals("watermarks/" + id + ".json") && kind.equals("watermark")) newMarks.add(id);
                if (kind.equals("site")) newSites.add(id);
                if (kind.equals("library")) newLib.add(id);
                if (List.of("audio", "video", "image").contains(kind) && rel.equals(Layout.oldRel(Store.udRel(catalogPathFor(kind, id))))) newCatalog.add(kind + ":" + id);
                if (rel.startsWith("site-marks/") || rel.startsWith("templates/")) StoreChanges.touch(dst);
                if (rel.startsWith("templates/")) importedTemplates = true;
                if (rel.startsWith("site-marks/") && rel.endsWith(".json")) loadSiteMarks(StoreFiles.readJson(dst));
                if (rel.startsWith("site-settings/") && rel.endsWith(".json")) {
                    Map<String, Object> x = StoreFiles.readJson(dst);
                    if (x != null && U.truthy(x, "site")) Store.SITE_SETTINGS.putIfAbsent(U.str(x, "site"), U.clean(x));
                }
            }

            if (importedTemplates) Templates.reload();   // your own blocks and templates from the backup (ones with the same file are skipped)
            // into memory, the way startup reads them
            for (String pid : newProjects) {
                Map<String, Object> pj = StoreFiles.readJson(Store.projectPath(pid));
                if (pj == null) continue;
                Store.PROJECTS.put(pid, U.clean(pj));
                StoreChanges.touch(Store.projectPath(pid));
            }
            addToLayout(newProjects);
            for (String rid : newReels) {
                Map<String, Object> r = StoreLoader.readReel(Layout.dir("reels").resolve(U.str(videoFolders, rid)));
                if (r == null) continue;
                Store.REELS.put(rid, r);
                StoreChanges.touchReel(r);
            }
            for (String wid : newMarks) {
                Map<String, Object> w = StoreFiles.readJson(Brand.path(wid));
                if (w != null) Store.WATERMARKS.put(wid, U.clean(w));
            }
            if (extras) mergeWatermarkFolders(zip);
            for (String sid : newSites) {
                Map<String, Object> s = StoreFiles.readJson(Store.customSitePath(sid));
                if (s == null) continue;
                Map<String, Object> site = U.clean(s);
                site.put("custom", true);
                Store.CUSTOM_SITES.put(sid, site);
                StoreChanges.touch(Store.customSitePath(sid));
            }
            for (String lid : newLib) {
                Map<String, Object> x = StoreFiles.readJson(Extras.libDir().resolve(lid + ".json"));
                if (x != null) Store.LIBRARY.put(lid, U.clean(x));
            }
            for (String kid : newCatalog) {   // (code review 2026-12-08 #1) into the Catalog, the way startup reads it
                String kind = kid.substring(0, kid.indexOf(':')), id = kid.substring(kid.indexOf(':') + 1);
                Path f = catalogPathFor(kind, id);
                Map<String, Object> x = StoreFiles.readJson(f);
                if (x == null || !id.equals(U.str(x, "id"))) continue;
                (kind.equals("audio") ? Store.AUDIO : kind.equals("video") ? Store.VIDEOS : Store.IMAGES).putIfAbsent(id, U.clean(x));
                StoreChanges.touch(f);
            }
            if (newCatalog.stream().anyMatch(k -> k.startsWith("image:"))) MediaStore.writeIndex();

            long conns = 0;
            if (signins != null) {
                for (var e : signins.entrySet()) {
                    String rel = e.getKey();
                    boolean account = rel.matches("accounts/(instagram|youtube)/[^/]+\\.json") && Accounts.validId(rel.replaceAll(".*/|\\.json$", ""));
                    if (!account && !rel.equals("youtube-client.json")) continue;
                    Path dst = Config.UD.resolve(rel);
                    if (Files.exists(dst)) { skipped.add(U.obj("kind", account ? "account" : "google_app", "id", account ? BackupZip.stem(dst) : "")); continue; }
                    Files.createDirectories(dst.getParent());
                    try (OutputStream out = Files.newOutputStream(dst, java.nio.file.StandardOpenOption.CREATE_NEW)) { out.write(e.getValue()); }
                    Files.setPosixFilePermissions(dst, PosixFilePermissions.fromString("rw-------"));
                    StoreChanges.touch(dst);
                    conns++;
                }
                for (byte[] b : signins.values()) Arrays.fill(b, (byte) 0);
            }
            return Api.Resp.ok(U.obj("added", U.obj("projects", (long) newProjects.size(), "videos", (long) newReels.size(),
                    "watermarks", (long) newMarks.size(), "sites", (long) newSites.size(), "library", (long) newLib.size(), "catalog", (long) newCatalog.size(), "connections", conns),
                    "skipped", skipped));
        } catch (java.util.zip.ZipException e) {
            return Api.Resp.err(400, "That backup file is damaged.");
        }
    }

    private static boolean usedByChosen(Map<String, Object> users, String id, Set<String> chosen) {
        for (Object o : U.list(users.get(id))) if (chosen.contains(String.valueOf(o))) return true;
        return false;
    }

    private static Path catalogPathFor(String kind, String id) {
        return (kind.equals("audio") ? Library.audioDir() : kind.equals("video") ? Videos.dir() : Library.imageDir()).resolve(id + ".json");
    }

    /** Imported projects go last in the left menu, and a folder they sit in appears there. */
    private static void addToLayout(Set<String> pids) {
        if (pids.isEmpty()) return;
        List<Object> order = new ArrayList<>(U.list(Store.LAYOUT.get("order")));
        List<Object> folders = new ArrayList<>(U.list(Store.LAYOUT.get("folders")));
        for (String pid : pids) {
            if (!order.isEmpty() && !order.contains(pid)) order.add(pid);
            if (Store.PROJECTS.get(pid).get("folder") instanceof String f && !f.isBlank() && !folders.contains(f.trim())) folders.add(f.trim());
        }
        if (!order.isEmpty()) Store.LAYOUT.put("order", order);
        Store.LAYOUT.put("folders", folders);
        Store.saveLayout();
    }

    private static void mergeWatermarkFolders(ZipFile zip) throws IOException {
        ZipEntry e = zip.getEntry("watermark-folders.json");
        if (e == null) return;
        Object v;
        try (InputStream in = zip.getInputStream(e)) { v = Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)); }
        catch (IllegalArgumentException bad) { return; }
        boolean changed = false;
        for (Object f : U.list(U.map(v).get("folders")))
            if (f instanceof String s && !s.isBlank() && !Store.WM_FOLDERS.contains(s)) { Store.WM_FOLDERS.add(s); changed = true; }
        if (changed) StoreFiles.writeJson(Brand.foldersPath(), U.obj("folders", new ArrayList<Object>(Store.WM_FOLDERS)));
    }

    /** One site's watermark marks (as Store.loadAll reads them). */
    private static void loadSiteMarks(Map<String, Object> m) {
        if (m == null || !U.truthy(m, "site")) return;
        String sid = U.str(m, "site");
        if (m.containsKey("areas")) Store.SITE_MARKS.putIfAbsent(sid, U.list(m.get("areas")));
        if (m.get("by_shape") instanceof Map<?, ?> by && !by.isEmpty()) Store.SITE_SHAPE_MARKS.putIfAbsent(sid, U.map(by));
        if (m.containsKey("times")) Store.SITE_TRIMS.putIfAbsent(sid, U.obj("times", U.list(m.get("times"))));
        else if (m.containsKey("trim_start") || m.containsKey("trim_end"))
            Store.SITE_TRIMS.putIfAbsent(sid, U.obj("start", U.num(m, "trim_start"), "end", U.num(m, "trim_end")));
    }
}
