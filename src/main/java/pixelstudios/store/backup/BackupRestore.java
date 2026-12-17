package pixelstudios.store.backup;

import pixelstudios.store.dao.VideoDao;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOnData;
import pixelstudios.http.Response;
import pixelstudios.store.Accounts;
import pixelstudios.store.Layout;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;

/**
 * Backups: projects (with their videos, pictures and, if wanted, the extras and the sign-ins) as one zip in
 * user-data/work/exports/, and bringing such a zip back without ever replacing what is already here.
 *
 * <pre>
 *   backup.json        the manifest: what is inside and which project / video / extra each file belongs to
 *   projects/…, reels/…, downloads/…, images/…, watermarks/…, sites/…   the files at their own paths in user-data/
 *   connections.enc    only when asked: accounts

/** Importing a backup. */
public final class BackupRestore {
    // ------------------------------------------------------------ import: add what isn't here, never replace anything
    public static Response restore(Map<String, Object> body) throws IOException {
        String token = Util.str(body, Keys.TOKEN);
        Path kept = Backup.incomingDir().resolve(token + ".zip");
        if (!token.matches("[0-9a-f]{16}") || !Files.isRegularFile(kept))
            return Response.err(400, "That backup isn't waiting any more: choose the file again.");
        StoreChanges.flush();
        try (ZipFile zip = new ZipFile(kept.toFile())) {
            Map<String, Object> man = BackupInspect.manifest(zip);
            if (man == null) return Response.err(400, "That isn't a Pixel Studios backup.");
            for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                if (n.equals("backup.json") || n.equals("connections.enc") || n.endsWith("/")) continue;
                boolean videoAddOnFile = String.valueOf(Util.map(man.get(Keys.FILES)).get(n)).startsWith("reel:") || "addon-extra".equals(String.valueOf(Util.map(man.get(Keys.FILES)).get(n)));   // (2026-12-08) an add-on's file of a video: written back only where that add-on is installed
                if (!BackupZip.safe(n) || !(Backup.ROOTS.contains(Layout.oldRel(Layout.newRel(n)).split("/")[0]) || videoAddOnFile))   // backups from either layout
                    return Response.err(400, "This backup holds a file outside the studio's folders (" + n + "), so nothing was brought back.");
            }
            List<String> inBackup = new ArrayList<>();
            for (Object o : Util.list(man.get(Keys.PROJECTS))) {
                if (!Store.okId(String.valueOf(o))) return Response.err(400, "This backup names a project with an id that can't be a file name, so nothing was brought back.");   // (2026-12-02)
                inBackup.add(String.valueOf(o));
            }
            Set<String> chosen = new LinkedHashSet<>();
            if (body.get(Keys.PROJECTS) instanceof List<?> l) {
                for (Object o : l) {
                    if (!inBackup.contains(String.valueOf(o))) return Response.err(400, "The backup has no project '" + o + "'.");
                    chosen.add(String.valueOf(o));
                }
            } else chosen.addAll(inBackup);

            // the sign-ins are opened first, so a wrong passphrase changes nothing
            Map<String, byte[]> signins = null;
            if (Boolean.TRUE.equals(body.get(Keys.CONNECTIONS))) {
                ZipEntry enc = zip.getEntry("connections.enc");
                Map<String, Object> cr = Util.map(man.get(Keys.CONNECTIONS_CRYPTO));
                if (enc == null || cr.isEmpty()) return Response.err(400, "This backup has no sign-ins in it.");
                String pass = Util.str(body, Keys.PASSPHRASE);
                if (pass.isEmpty()) return Response.err(400, "Type the passphrase the sign-ins were backed up with.");
                long iter = (long) Util.num(cr, Keys.ITERATIONS);
                if (iter < 10_000 || iter > 10_000_000) return Response.err(400, "This backup's sign-ins can't be read.");
                byte[] sealed;
                try (InputStream in = zip.getInputStream(enc)) { sealed = in.readAllBytes(); }
                try {
                    byte[] plain = BackupZip.crypt(Cipher.DECRYPT_MODE, sealed, pass, Base64.getDecoder().decode(Util.str(cr, Keys.SALT)),
                            Base64.getDecoder().decode(Util.str(cr, Keys.IV)), (int) iter);
                    signins = BackupZip.unzip(plain);
                    Arrays.fill(plain, (byte) 0);
                } catch (AEADBadTagException e) {
                    return Response.err(400, "That passphrase doesn't open the sign-ins.");
                } catch (GeneralSecurityException | IllegalArgumentException e) {
                    return Response.err(400, "This backup's sign-ins can't be read.");
                }
            }

            Map<String, Object> videoProjects = Util.map(man.get(Keys.VIDEO_PROJECTS)), videoFolders = Util.map(man.get(Keys.VIDEO_FOLDERS));
            Map<String, Object> names = Util.map(man.get(Keys.NAMES));
            Set<String> newProjects = new LinkedHashSet<>(), newReels = new LinkedHashSet<>(), newMarks = new LinkedHashSet<>(),
                    newSites = new LinkedHashSet<>(), newLib = new LinkedHashSet<>(), newCatalog = new LinkedHashSet<>();
            Map<String, Object> catalogUsers = Util.map(man.get(Keys.CATALOG_USERS));
            List<Object> skipped = new ArrayList<>();
            for (String pid : chosen) {
                if (Store.PROJECTS.containsKey(pid)) skipped.add(Util.obj(Keys.KIND, "project", Keys.ID, pid, Keys.NAME, Util.str(names, pid)));
                else newProjects.add(pid);
            }
            for (Object o : Util.list(man.get(Keys.VIDEOS))) {
                String rid = String.valueOf(o), folder = Util.str(videoFolders, rid);
                if (!chosen.contains(Util.str(videoProjects, rid))) continue;
                if (Store.REELS.containsKey(rid) || folder.isEmpty() || !BackupZip.safe(folder) || folder.contains("/")
                        || Files.exists(Layout.dir("reels").resolve(folder))) skipped.add(Util.obj(Keys.KIND, "video", Keys.ID, rid));
                else newReels.add(rid);
            }
            boolean extras = !Boolean.FALSE.equals(body.get(Keys.EXTRAS));
            Map<String, String> files = new TreeMap<>();
            for (var e : Util.map(man.get(Keys.FILES)).entrySet()) files.put(e.getKey(), String.valueOf(e.getValue()));
            boolean importedTemplates = false;
            java.util.Set<String> addOnRoots = AddOnData.dataRoots();   // (2026-12-08) a video's add-on files (film-editor/video-<id>/…), when that add-on is here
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
                    case "addon-extra" -> extras && AddOnData.backupRels().stream().anyMatch(rel::startsWith);   // (2026-12-09) only where that add-on is installed
                    // (code review 2026-12-08 #1) a voice, sound, Catalog video or picture a chosen project uses, only when missing
                    case "audio" -> !Store.AUDIO.containsKey(id) && usedByChosen(catalogUsers, id, chosen) && rel.startsWith("audio/");
                    case "video" -> !Store.VIDEOS.containsKey(id) && usedByChosen(catalogUsers, id, chosen) && rel.startsWith("videos/");
                    case "image" -> !Store.IMAGES.containsKey(id) && usedByChosen(catalogUsers, id, chosen) && rel.startsWith("image-library/");
                    default -> false;
                };
                if (!want || !BackupZip.safe(rel) || !(Backup.ROOTS.contains(rel.split("/")[0]) || ("reel".equals(kind) && addOnRoots.contains(rel.split("/")[0])) || "addon-extra".equals(kind))) continue;
                ZipEntry ze = zip.getEntry(zrel);
                Path dst = Config.ud().resolve(Layout.newRel(rel)).normalize();
                if (ze == null || Files.exists(dst) || !dst.startsWith(Config.ud().normalize())) continue;   // never replace the owner's files
                Files.createDirectories(dst.getParent());
                // (code review 2026-12-02 #15) copied beside it, then moved into place: a restore that fails part-way leaves no
                // half-copied file (which a later restore would never replace)
                Path part = dst.resolveSibling("." + dst.getFileName() + "." + Util.hex(4) + ".part");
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
                    if (x != null && Util.truthy(x, Keys.SITE)) Store.addSiteSettings(Util.str(x, Keys.SITE), Util.clean(x));
                }
            }

            if (importedTemplates) BackupHooks.templatesChanged();   // your own blocks and templates from the backup (ones with the same file are skipped)
            // into memory, the way startup reads them
            List<Object> unreadable = new ArrayList<>();   // (review 2026-12-11 #9) a project whose file couldn't be read isn't added
            for (String pid : List.copyOf(newProjects)) {
                Map<String, Object> pj = StoreFiles.readJson(Store.projectPath(pid));
                if (pj == null) {
                    // (review 2026-12-15) left out whole: its videos too, and the files this import just wrote for it (nothing was
                    // replaced, so they are all new), so a good copy can still be brought back later
                    newProjects.remove(pid);
                    unreadable.add(Util.obj(Keys.ID, pid, Keys.NAME, Util.str(names, pid)));
                    Util.deleteQuietly(Store.projectPath(pid));
                    for (String rid : List.copyOf(newReels)) if (pid.equals(Util.str(videoProjects, rid))) { newReels.remove(rid); StoreFiles.deleteTree(Layout.dir("reels").resolve(Util.str(videoFolders, rid))); }
                    continue;
                }
                Store.putProject(pid, Util.clean(pj));
                StoreChanges.touch(Store.projectPath(pid));
            }
            addToLayout(newProjects);
            for (String rid : newReels) {
                Map<String, Object> r = StoreLoader.readReel(Layout.dir("reels").resolve(Util.str(videoFolders, rid)));
                if (r == null) continue;
                Store.putReel(rid, r);
                StoreChanges.touchReel(r);
            }
            for (String wid : newMarks) {
                Map<String, Object> w = StoreFiles.readJson(CatalogDao.watermarkFile(wid));
                if (w != null) Store.putWatermark(wid, Util.clean(w));
            }
            if (extras) mergeWatermarkFolders(zip);
            for (String sid : newSites) {
                Map<String, Object> s = StoreFiles.readJson(Store.customSitePath(sid));
                if (s == null) continue;
                Map<String, Object> site = Util.clean(s);
                site.put(Keys.CUSTOM, true);
                Store.putCustomSite(sid, site);
                StoreChanges.touch(Store.customSitePath(sid));
            }
            for (String lid : newLib) {
                Map<String, Object> x = StoreFiles.readJson(VideoDao.captionsDir().resolve(lid + ".json"));
                if (x != null) Store.putCaptionCard(lid, Util.clean(x));
            }
            for (String kid : newCatalog) {   // (code review 2026-12-08 #1) into the Catalog, the way startup reads it
                String kind = kid.substring(0, kid.indexOf(':')), id = kid.substring(kid.indexOf(':') + 1);
                Path f = catalogPathFor(kind, id);
                Map<String, Object> x = StoreFiles.readJson(f);
                if (x == null || !id.equals(Util.str(x, Keys.ID))) continue;
                if (kind.equals("audio")) Store.addAudio(id, Util.clean(x));
                else if (kind.equals("video")) Store.addVideo(id, Util.clean(x));
                else Store.addImage(id, Util.clean(x));
                StoreChanges.touch(f);
            }
            if (newCatalog.stream().anyMatch(k -> k.startsWith("image:"))) BackupHooks.imagesAdded();

            long conns = 0;
            if (signins != null) {
                for (var e : signins.entrySet()) {
                    String rel = e.getKey();
                    boolean account = rel.matches("accounts/(instagram|youtube)/[^/]+\\.json") && Accounts.validId(rel.replaceAll(".*/|\\.json$", ""));
                    if (!account && !rel.equals("youtube-client.json")) continue;
                    Path dst = Config.ud().resolve(rel);
                    if (Files.exists(dst)) { skipped.add(Util.obj(Keys.KIND, account ? "account" : "google_app", Keys.ID, account ? BackupZip.stem(dst) : "")); continue; }
                    Files.createDirectories(dst.getParent());
                    // (review 2026-12-15) owner-only from the moment it exists: made with rw------- (as StoreFiles' private writes), not chmod-ed once written
                    try (java.nio.channels.FileChannel ch = java.nio.channels.FileChannel.open(dst, java.util.Set.of(java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE),
                            PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))) { ch.write(java.nio.ByteBuffer.wrap(e.getValue())); }
                    StoreChanges.touch(dst);
                    conns++;
                }
                for (byte[] b : signins.values()) Arrays.fill(b, (byte) 0);
            }
            return Response.ok(Util.obj(Keys.ADDED, Util.obj(Keys.PROJECTS, (long) newProjects.size(), Keys.VIDEOS, (long) newReels.size(),
                    Keys.WATERMARKS, (long) newMarks.size(), Keys.SITES, (long) newSites.size(), Keys.LIBRARY, (long) newLib.size(), Keys.CATALOG, (long) newCatalog.size(), Keys.CONNECTIONS, conns),
                    Keys.SKIPPED, skipped, Keys.UNREADABLE, unreadable));
        } catch (java.util.zip.ZipException e) {
            return Response.err(400, "That backup file is damaged.");
        }
    }

    private static boolean usedByChosen(Map<String, Object> users, String id, Set<String> chosen) {
        for (Object o : Util.list(users.get(id))) if (chosen.contains(String.valueOf(o))) return true;
        return false;
    }

    private static Path catalogPathFor(String kind, String id) {
        return (kind.equals("audio") ? CatalogDao.audioDir() : kind.equals("video") ? CatalogDao.videosDir() : CatalogDao.imageEntriesDir()).resolve(id + ".json");
    }

    /** Imported projects go last in the left menu, and a folder they sit in appears there. */
    private static void addToLayout(Set<String> pids) {
        if (pids.isEmpty()) return;
        List<Object> order = new ArrayList<>(Util.list(Store.LAYOUT.get(Keys.ORDER)));
        List<Object> folders = new ArrayList<>(Util.list(Store.LAYOUT.get(Keys.FOLDERS)));
        for (String pid : pids) {
            Map<String, Object> project = Store.PROJECTS.get(pid);
            if (project == null) continue;   // (review 2026-12-11 #9) its JSON couldn't be read, so it wasn't loaded: no place in the list
            if (!order.isEmpty() && !order.contains(pid)) order.add(pid);
            if (project.get(Keys.FOLDER) instanceof String f && !f.isBlank() && !folders.contains(f.trim())) folders.add(f.trim());
        }
        if (!order.isEmpty()) Store.putLayout(Keys.ORDER, order);
        Store.putLayout(Keys.FOLDERS, folders);
        Store.saveLayout();
    }

    private static void mergeWatermarkFolders(ZipFile zip) throws IOException {
        ZipEntry e = zip.getEntry("watermark-folders.json");
        if (e == null) return;
        Object v;
        try (InputStream in = zip.getInputStream(e)) { v = Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)); }
        catch (IllegalArgumentException bad) { return; }
        boolean changed = false;
        for (Object f : Util.list(Util.map(v).get(Keys.FOLDERS)))
            if (f instanceof String s && !s.isBlank() && !Store.WM_FOLDERS.contains(s)) { Store.addWatermarkFolder(s); changed = true; }
        if (changed) StoreFiles.writeJson(CatalogDao.watermarkFoldersFile(), Util.obj(Keys.FOLDERS, new ArrayList<Object>(Store.WM_FOLDERS)));
    }

    /** One site's watermark marks (as Store.loadAll reads them). */
    private static void loadSiteMarks(Map<String, Object> m) {
        if (m == null || !Util.truthy(m, Keys.SITE)) return;
        String sid = Util.str(m, Keys.SITE);
        if (m.containsKey(Keys.AREAS)) Store.addSiteMarks(sid, Util.list(m.get(Keys.AREAS)));
        if (m.get(Keys.BY_SHAPE) instanceof Map<?, ?> by && !by.isEmpty()) Store.addSiteShapeMarks(sid, Util.map(by));
        if (m.containsKey(Keys.TIMES)) Store.addSiteTrim(sid, Util.obj(Keys.TIMES, Util.list(m.get(Keys.TIMES))));
        else if (m.containsKey(Keys.TRIM_START) || m.containsKey(Keys.TRIM_END))
            Store.addSiteTrim(sid, Util.obj(Keys.START, Util.num(m, Keys.TRIM_START), Keys.END, Util.num(m, Keys.TRIM_END)));
    }
}
