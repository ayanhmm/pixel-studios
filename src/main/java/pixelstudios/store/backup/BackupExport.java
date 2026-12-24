package pixelstudios.store.backup;

import pixelstudios.util.Desktop;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOnData;
import pixelstudios.http.Response;
import pixelstudios.store.Accounts;
import pixelstudios.store.Layout;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.crypto.Cipher;

/**
 * Backups: projects (with their videos, pictures and, if wanted, the extras and the sign-ins) as one zip in
 * user-data/work/exports/, and bringing such a zip back without ever replacing what is already here.
 *
 * <pre>
 *   backup.json        the manifest: what is inside and which project / video / extra each file belongs to
 *   projects/…, reels/…, downloads/…, images/…, watermarks/…, sites/…   the files at their own paths in user-data/
 *   connections.enc    only when asked: accounts

/** Writing a backup zip. */
public final class BackupExport {
    // ------------------------------------------------------------ export
    public static Response export(Map<String, Object> body) throws IOException {
        boolean media = !Boolean.FALSE.equals(body.get(Keys.MEDIA)), extras = !Boolean.FALSE.equals(body.get(Keys.EXTRAS));
        boolean conns = Boolean.TRUE.equals(body.get(Keys.CONNECTIONS));
        String pass = Util.str(body, Keys.PASSPHRASE);
        if (conns && pass.length() < 8)
            return Response.err(400, "Backing up the sign-ins needs a passphrase of at least 8 characters (you'll need it to bring them back).");
        // (code review 2026-12-02 #7) what goes in is gathered under the lock; sealing the sign-ins (210,000 rounds) and
        // copying the files into the zip happen outside it, so the studio isn't frozen while a big backup is written
        List<String> pids = new ArrayList<>();
        Map<String, String> files = new TreeMap<>();
        List<Object> rids = new ArrayList<>();
        Map<String, Object> manifest;
        byte[] plain = null;
        synchronized (Store.LOCK) {
        StoreChanges.flush();   // held-back page edits belong in the backup too
        // (2026-12-09, owner: Export as one file) videos: [ids] backs up only those videos, each with its project's own
        // settings and pictures (so the other Mac can make the project if it hasn't got it), never the project's other videos
        Set<String> onlyVideos = null;
        if (body.get(Keys.VIDEOS) != null) {
            if (!(body.get(Keys.VIDEOS) instanceof List<?> vl) || vl.isEmpty()) return Response.err(400, "videos is a list of video ids.");
            if (body.get(Keys.PROJECTS) != null) return Response.err(400, "Say projects or videos, not both.");
            if (conns) return Response.err(400, "A video's own file never holds the sign-ins.");
            onlyVideos = new LinkedHashSet<>();
            for (Object o : vl) {
                Map<String, Object> r = Store.REELS.get(String.valueOf(o));
                if (r == null) return Response.err(400, "There's no video '" + o + "'.");
                if (!Store.PROJECTS.containsKey(Util.str(r, Keys.PROJECT))) return Response.err(400, "The video “" + Util.str(r, Keys.TITLE) + "” has no project.");
                onlyVideos.add(String.valueOf(o));
                if (!pids.contains(Util.str(r, Keys.PROJECT))) pids.add(Util.str(r, Keys.PROJECT));
            }
        } else if ("all".equals(body.get(Keys.PROJECTS))) pids.addAll(Store.PROJECTS.keySet());
        else if (body.get(Keys.PROJECTS) instanceof List<?> l) {
            for (Object o : l) {
                String id = String.valueOf(o);
                if (!Store.PROJECTS.containsKey(id)) return Response.err(400, "There's no project '" + id + "'.");
                if (!pids.contains(id)) pids.add(id);
            }
        } else return Response.err(400, "Say which projects to back up: a list of project ids, or \"all\".");
        if (pids.isEmpty()) return Response.err(400, "There are no projects to back up.");

        // what belongs to whom: published path -> "project:<id>", "reel:<id>", "watermark:<id>", "site:<id>", "library:<id>" or "extra"
        Map<String, Object> names = new LinkedHashMap<>(), videoProjects = new LinkedHashMap<>(), videoFolders = new LinkedHashMap<>();
        Set<String> marks = new LinkedHashSet<>();
        Map<String, Object> catalogUsers = new LinkedHashMap<>();   // (code review 2026-12-08 #1) Catalog id -> the projects using it
        for (String pid : pids) {
            Map<String, Object> proj = Store.PROJECTS.get(pid);
            names.put(pid, Util.str(proj, Keys.NAME));
            String own = "project:" + pid;
            add(files, Store.projectPath(pid), own, media);
            refs(proj, own, files, media);
            addTree(files, Layout.dir("images").resolve("project-images").resolve(pid), own, media);
            watermarkIds(proj, marks);
            Set<String> used = new LinkedHashSet<>();
            catalogIds(proj, used);
            for (Map<String, Object> r : Store.REELS.values()) {
                if (!Util.str(r, Keys.PROJECT).equals(pid) || (onlyVideos != null && !onlyVideos.contains(Util.str(r, Keys.ID)))) continue;
                String rid = Util.str(r, Keys.ID), ro = "reel:" + rid;
                rids.add(rid);
                videoProjects.put(rid, pid);
                videoFolders.put(rid, Util.str(r, Keys.FOLDER));
                addTree(files, Store.reelDir(r), ro, media);
                try (Stream<Path> sites = Files.list(Config.ud().resolve("downloads"))) {   // its originals, under whichever site
                    for (Path siteDir : sites.toList()) addTree(files, siteDir.resolve(Util.str(r, Keys.FOLDER)), ro, media);
                } catch (IOException ignored) { /* nothing downloaded */ }
                for (Path addOnDir : AddOnData.reelFiles(r)) addTree(files, addOnDir, ro, media);   // (2026-12-08) add-ons' own files of it (the film editor's uploads and stills)
                refs(r, ro, files, media);
                watermarkIds(r, marks);
                catalogIds(r, used);
            }
            // (code review 2026-12-08 #1) the voices, sounds, music, Catalog videos and pictures it uses (a scene's voice and
            // voice pieces, sound effects, music, video cards…): their entries and files, and what those point at in turn
            List<String> todo = new ArrayList<>(used);
            for (int i = 0; i < todo.size(); i++) {
                String id = todo.get(i);
                Map<String, Object> e = catalogEntry(id);
                if (e == null) continue;
                List<Object> users = new ArrayList<>(Util.list(catalogUsers.get(id)));
                if (!users.contains(pid)) users.add(pid);
                catalogUsers.put(id, users);
                String co = catalogKind(id) + ":" + id;
                add(files, catalogPath(id), co, media);
                refs(e, co, files, media);
                Set<String> more = new LinkedHashSet<>();
                catalogIds(e, more);
                for (String m : more) if (!todo.contains(m)) todo.add(m);
            }
        }
        if (extras) {
            for (String wid : marks) {
                Map<String, Object> w = Store.WATERMARKS.get(wid);
                add(files, CatalogDao.watermarkFile(wid), "watermark:" + wid, media);
                refs(w, "watermark:" + wid, files, media);
            }
            add(files, CatalogDao.watermarkFoldersFile(), "extra", media);
            for (Path f : BackupZip.listFiles(Layout.dir("sites"))) add(files, f, "site:" + BackupZip.stem(f), media);
            for (Path f : BackupZip.listFiles(Layout.dir("library"))) add(files, f, "library:" + BackupZip.stem(f), media);
            for (String d : List.of("site-marks", "site-settings", "site-icons", "templates")) addTree(files, Layout.dir(d), "extra", media);   // templates: your own blocks and templates
            for (Path d : AddOnData.backupDirs()) addTree(files, d, "addon-extra", media);   // (2026-12-09) an add-on's own catalog (the cover maker's templates)
            add(files, Store.layoutPath(), "extra", media);
            add(files, Store.settingsPath(), "extra", media);
        }

        manifest = Util.obj(Keys._V, 1L, Keys.MADE, Util.stamp(), Keys.APP, "Pixel Studios", Keys.PROJECTS, new ArrayList<Object>(pids),
                Keys.NAMES, names, Keys.VIDEOS, rids, Keys.VIDEO_PROJECTS, videoProjects, Keys.VIDEO_FOLDERS, videoFolders, Keys.CATALOG_USERS, catalogUsers,
                Keys.MEDIA, media, Keys.EXTRAS, extras, Keys.CONNECTIONS, conns);
        if (onlyVideos != null) manifest.put(Keys.SCOPE, "videos");
        if (conns) {
            Map<String, Object> count = new LinkedHashMap<>();
            plain = connectionsZip(count);
            manifest.put(Keys.CONNECTIONS_COUNT, count);
        }
        }
        byte[] sealed = null;
        if (conns) {
            byte[] salt = new byte[16], iv = new byte[12];
            Util.RANDOM.nextBytes(salt);
            Util.RANDOM.nextBytes(iv);
            try {
                sealed = BackupZip.crypt(Cipher.ENCRYPT_MODE, plain, pass, salt, iv, Backup.ITERATIONS);
            } catch (GeneralSecurityException e) {
                return Response.err(500, "Couldn't seal the sign-ins: " + e.getMessage());
            } finally {
                Arrays.fill(plain, (byte) 0);
            }
            manifest.put(Keys.CONNECTIONS_CRYPTO, Util.obj(Keys.CIPHER, "AES-256-GCM", Keys.KDF, "PBKDF2WithHmacSHA256", Keys.ITERATIONS, (long) Backup.ITERATIONS,
                    Keys.SALT, Base64.getEncoder().encodeToString(salt), Keys.IV, Base64.getEncoder().encodeToString(iv)));
        }
        manifest.put(Keys.FILES, new LinkedHashMap<String, Object>(files));

        Files.createDirectories(Backup.exportsDir());
        // (2026-12-09) Export as one file names it after the project or video
        String label = Util.str(body, Keys.LABEL).replaceAll("[^\\p{L}\\p{N} ._()'-]", " ").replaceAll("\\s+", " ").strip();
        if (label.length() > 60) label = label.substring(0, 60).strip();
        String base = (label.isEmpty() ? "Pixel Studios backup " : "Pixel Studios – " + label + " ") + LocalDateTime.now().format(Backup.NAME);
        Path dst = Backup.exportsDir().resolve(base + ".zip");
        for (int n = 2; Files.exists(dst); n++) dst = Backup.exportsDir().resolve(base + " (" + n + ").zip");
        Path part = Backup.exportsDir().resolve("." + Util.hex(6) + ".zip.part");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(part))) {
            zip.putNextEntry(new ZipEntry("backup.json"));
            zip.write(Json.pretty(manifest).getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            if (sealed != null) {
                zip.setLevel(Deflater.NO_COMPRESSION);
                zip.putNextEntry(new ZipEntry("connections.enc"));
                zip.write(sealed);
                zip.closeEntry();
            }
            for (String rel : files.keySet()) {
                zip.setLevel(BackupZip.isMedia(rel) ? Deflater.NO_COMPRESSION : Deflater.DEFAULT_COMPRESSION);   // videos don't shrink: don't try
                byte[] small = null;
                Path f = Config.ud().resolve(rel);
                if (!Files.isRegularFile(f)) continue;   // removed since it was listed (the studio kept working meanwhile)
                if (!BackupZip.isMedia(rel)) try { small = Files.readAllBytes(f); } catch (java.nio.file.NoSuchFileException gone) { continue; }
                zip.putNextEntry(new ZipEntry(rel));
                if (small != null) zip.write(small);
                else Files.copy(f, zip);
                zip.closeEntry();
            }
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(part);
            throw e;
        }
        Files.move(part, dst);
        if (Boolean.TRUE.equals(body.get(Keys.REVEAL))) Desktop.show(dst);
        Map<String, Object> count = Util.map(manifest.get(Keys.CONNECTIONS_COUNT));
        long nConn = (long) (Util.num(count, Keys.INSTAGRAM) + Util.num(count, Keys.YOUTUBE));
        return Response.ok(Util.obj(Keys.FILE, Store.udRel(dst), Keys.NAME, dst.getFileName().toString(), Keys.SIZE, Files.size(dst),
                Keys.PROJECTS, (long) pids.size(), Keys.VIDEOS, (long) rids.size(), Keys.CONNECTIONS, nConn));
    }

    /** accounts/** and youtube-client.json as a small zip in memory, their bytes copied as they are (never parsed). */
    private static byte[] connectionsZip(Map<String, Object> count) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        long ig = 0, yt = 0;
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            Path acc = Config.ud().resolve("accounts");
            List<Path> all = new ArrayList<>();
            if (Files.isDirectory(acc)) try (Stream<Path> s = Files.walk(acc)) { all.addAll(s.filter(Files::isRegularFile).sorted().toList()); }
            if (Files.isRegularFile(Accounts.clientPath())) all.add(Accounts.clientPath());
            for (Path f : all) {
                if (BackupZip.skip(f)) continue;
                String rel = Store.udRel(f);
                if (rel.startsWith("accounts/instagram/")) ig++;
                if (rel.startsWith("accounts/youtube/")) yt++;
                zip.putNextEntry(new ZipEntry(rel));
                Files.copy(f, zip);
                zip.closeEntry();
            }
        }
        count.put(Keys.INSTAGRAM, ig);
        count.put(Keys.YOUTUBE, yt);
        count.put(Keys.GOOGLE_APP, Files.isRegularFile(Accounts.clientPath()));
        return out.toByteArray();
    }

    private static void add(Map<String, String> files, Path f, String owner, boolean media) {
        if (!Files.isRegularFile(f) || BackupZip.skip(f)) return;
        String rel = Store.udRel(f);
        if (!media && BackupZip.isMedia(rel)) return;
        files.putIfAbsent(rel, owner);
    }

    private static void addTree(Map<String, String> files, Path dir, String owner, boolean media) throws IOException {
        if (!Files.isDirectory(dir)) return;
        try (Stream<Path> s = Files.walk(dir)) { for (Path f : s.filter(Files::isRegularFile).sorted().toList()) add(files, f, owner, media); }
    }

    /** Every file inside user-data that a project, video or watermark points at (its picture, thumbnail, story pictures…). */
    private static void refs(Object o, String owner, Map<String, String> files, boolean media) {
        if (o instanceof Map<?, ?> m) for (Object v : m.values()) refs(v, owner, files, media);
        else if (o instanceof List<?> l) for (Object v : l) refs(v, owner, files, media);
        else if (o instanceof String s && s.indexOf('/') > 0 && s.length() < 500 && !s.contains("\n")) {
            String rel = s.startsWith("user-data/") ? s.substring("user-data/".length()) : s;
            if (!BackupZip.safe(rel) || !Backup.REF_ROOTS.contains(Layout.oldRel(Layout.newRel(rel)).split("/")[0])) return;
            add(files, Config.ud().resolve(Layout.newRel(rel)), owner, media);
        }
    }

    /** The owner's watermarks a project or video uses ({mark: id} anywhere in its settings). */
    private static void watermarkIds(Object o, Set<String> out) {
        if (o instanceof Map<?, ?> m) for (Object v : m.values()) watermarkIds(v, out);
        else if (o instanceof List<?> l) for (Object v : l) watermarkIds(v, out);
        else if (o instanceof String s && Store.WATERMARKS.containsKey(s)) out.add(s);
    }

    /** (code review 2026-12-08 #1) Catalog ids (audio, videos, pictures) anywhere in a project, video or entry. */
    private static void catalogIds(Object o, Set<String> out) {
        if (o instanceof Map<?, ?> m) for (Object v : m.values()) catalogIds(v, out);
        else if (o instanceof List<?> l) for (Object v : l) catalogIds(v, out);
        else if (o instanceof String s && s.length() < 64 && catalogEntry(s) != null) out.add(s);
    }

    private static Map<String, Object> catalogEntry(String id) {
        Map<String, Object> e = Store.AUDIO.get(id);
        if (e == null) e = Store.VIDEOS.get(id);
        if (e == null) e = Store.IMAGES.get(id);
        return e;
    }

    /** "audio", "video" or "image": the owner kind its files are listed under in a backup. */
    private static String catalogKind(String id) {
        return Store.AUDIO.containsKey(id) ? "audio" : Store.VIDEOS.containsKey(id) ? "video" : "image";
    }

    private static Path catalogPath(String id) {
        Path dir = Store.AUDIO.containsKey(id) ? CatalogDao.audioDir() : Store.VIDEOS.containsKey(id) ? CatalogDao.videosDir() : CatalogDao.imageEntriesDir();
        return dir.resolve(id + ".json");
    }
}
