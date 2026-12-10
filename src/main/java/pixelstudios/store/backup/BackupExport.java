package pixelstudios.store.backup;

import pixelstudios.Accounts;
import pixelstudios.AddOns;
import pixelstudios.Api;
import pixelstudios.Brand;
import pixelstudios.Layout;
import pixelstudios.Library;
import pixelstudios.Store;
import pixelstudios.StoreChanges;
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

/** Writing a backup zip. */
final class BackupExport {
    // ------------------------------------------------------------ export
    static Api.Resp export(Map<String, Object> body) throws IOException {
        boolean media = !Boolean.FALSE.equals(body.get("media")), extras = !Boolean.FALSE.equals(body.get("extras"));
        boolean conns = Boolean.TRUE.equals(body.get("connections"));
        String pass = U.str(body, "passphrase");
        if (conns && pass.length() < 8)
            return Api.Resp.err(400, "Backing up the sign-ins needs a passphrase of at least 8 characters (you'll need it to bring them back).");
        // (code review 2026-12-02 #7) what goes in is gathered under the lock; sealing the sign-ins (210,000 rounds) and
        // copying the files into the zip happen outside it, so the studio isn't frozen while a big backup is written
        List<String> pids = new ArrayList<>();
        Map<String, String> files = new TreeMap<>();
        List<Object> rids = new ArrayList<>();
        Map<String, Object> manifest;
        byte[] plain = null;
        synchronized (Store.LOCK) {
        StoreChanges.flush();   // held-back page edits belong in the backup too
        // (2026-12-09, Ayan: Export as one file) videos: [ids] backs up only those videos, each with its project's own
        // settings and pictures (so the other Mac can make the project if it hasn't got it), never the project's other videos
        Set<String> onlyVideos = null;
        if (body.get("videos") != null) {
            if (!(body.get("videos") instanceof List<?> vl) || vl.isEmpty()) return Api.Resp.err(400, "videos is a list of video ids.");
            if (body.get("projects") != null) return Api.Resp.err(400, "Say projects or videos, not both.");
            if (conns) return Api.Resp.err(400, "A video's own file never holds the sign-ins.");
            onlyVideos = new LinkedHashSet<>();
            for (Object o : vl) {
                Map<String, Object> r = Store.REELS.get(String.valueOf(o));
                if (r == null) return Api.Resp.err(400, "There's no video '" + o + "'.");
                if (!Store.PROJECTS.containsKey(U.str(r, "project"))) return Api.Resp.err(400, "The video “" + U.str(r, "title") + "” has no project.");
                onlyVideos.add(String.valueOf(o));
                if (!pids.contains(U.str(r, "project"))) pids.add(U.str(r, "project"));
            }
        } else if ("all".equals(body.get("projects"))) pids.addAll(Store.PROJECTS.keySet());
        else if (body.get("projects") instanceof List<?> l) {
            for (Object o : l) {
                String id = String.valueOf(o);
                if (!Store.PROJECTS.containsKey(id)) return Api.Resp.err(400, "There's no project '" + id + "'.");
                if (!pids.contains(id)) pids.add(id);
            }
        } else return Api.Resp.err(400, "Say which projects to back up: a list of project ids, or \"all\".");
        if (pids.isEmpty()) return Api.Resp.err(400, "There are no projects to back up.");

        // what belongs to whom: published path -> "project:<id>", "reel:<id>", "watermark:<id>", "site:<id>", "library:<id>" or "extra"
        Map<String, Object> names = new LinkedHashMap<>(), videoProjects = new LinkedHashMap<>(), videoFolders = new LinkedHashMap<>();
        Set<String> marks = new LinkedHashSet<>();
        Map<String, Object> catalogUsers = new LinkedHashMap<>();   // (code review 2026-12-08 #1) Catalog id -> the projects using it
        for (String pid : pids) {
            Map<String, Object> proj = Store.PROJECTS.get(pid);
            names.put(pid, U.str(proj, "name"));
            String own = "project:" + pid;
            add(files, Store.projectPath(pid), own, media);
            refs(proj, own, files, media);
            addTree(files, Layout.dir("images").resolve("project-images").resolve(pid), own, media);
            watermarkIds(proj, marks);
            Set<String> used = new LinkedHashSet<>();
            catalogIds(proj, used);
            for (Map<String, Object> r : Store.REELS.values()) {
                if (!U.str(r, "project").equals(pid) || (onlyVideos != null && !onlyVideos.contains(U.str(r, "id")))) continue;
                String rid = U.str(r, "id"), ro = "reel:" + rid;
                rids.add(rid);
                videoProjects.put(rid, pid);
                videoFolders.put(rid, U.str(r, "folder"));
                addTree(files, Store.reelDir(r), ro, media);
                try (Stream<Path> sites = Files.list(Config.UD.resolve("downloads"))) {   // its originals, under whichever site
                    for (Path siteDir : sites.toList()) addTree(files, siteDir.resolve(U.str(r, "folder")), ro, media);
                } catch (IOException ignored) { /* nothing downloaded */ }
                for (Path addOnDir : AddOns.reelFiles(r)) addTree(files, addOnDir, ro, media);   // (2026-12-08) add-ons' own files of it (the film editor's uploads and stills)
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
                List<Object> users = new ArrayList<>(U.list(catalogUsers.get(id)));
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
                add(files, Brand.path(wid), "watermark:" + wid, media);
                refs(w, "watermark:" + wid, files, media);
            }
            add(files, Brand.foldersPath(), "extra", media);
            for (Path f : BackupZip.listFiles(Layout.dir("sites"))) add(files, f, "site:" + BackupZip.stem(f), media);
            for (Path f : BackupZip.listFiles(Layout.dir("library"))) add(files, f, "library:" + BackupZip.stem(f), media);
            for (String d : List.of("site-marks", "site-settings", "site-icons", "templates")) addTree(files, Layout.dir(d), "extra", media);   // templates: your own blocks and templates
            for (Path d : AddOns.backupDirs()) addTree(files, d, "addon-extra", media);   // (2026-12-09) an add-on's own catalog (the cover maker's templates)
            add(files, Store.layoutPath(), "extra", media);
            add(files, Store.settingsPath(), "extra", media);
        }

        manifest = U.obj("_v", 1L, "made", U.stamp(), "app", "Pixel Studios", "projects", new ArrayList<Object>(pids),
                "names", names, "videos", rids, "video_projects", videoProjects, "video_folders", videoFolders, "catalog_users", catalogUsers,
                "media", media, "extras", extras, "connections", conns);
        if (onlyVideos != null) manifest.put("scope", "videos");
        if (conns) {
            Map<String, Object> count = new LinkedHashMap<>();
            plain = connectionsZip(count);
            manifest.put("connections_count", count);
        }
        }
        byte[] sealed = null;
        if (conns) {
            byte[] salt = new byte[16], iv = new byte[12];
            U.RANDOM.nextBytes(salt);
            U.RANDOM.nextBytes(iv);
            try {
                sealed = BackupZip.crypt(Cipher.ENCRYPT_MODE, plain, pass, salt, iv, Backup.ITERATIONS);
            } catch (GeneralSecurityException e) {
                return Api.Resp.err(500, "Couldn't seal the sign-ins: " + e.getMessage());
            } finally {
                Arrays.fill(plain, (byte) 0);
            }
            manifest.put("connections_crypto", U.obj("cipher", "AES-256-GCM", "kdf", "PBKDF2WithHmacSHA256", "iterations", (long) Backup.ITERATIONS,
                    "salt", Base64.getEncoder().encodeToString(salt), "iv", Base64.getEncoder().encodeToString(iv)));
        }
        manifest.put("files", new LinkedHashMap<String, Object>(files));

        Files.createDirectories(Backup.exportsDir());
        // (2026-12-09) Export as one file names it after the project or video
        String label = U.str(body, "label").replaceAll("[^\\p{L}\\p{N} ._()'-]", " ").replaceAll("\\s+", " ").strip();
        if (label.length() > 60) label = label.substring(0, 60).strip();
        String base = (label.isEmpty() ? "Pixel Studios backup " : "Pixel Studios – " + label + " ") + LocalDateTime.now().format(Backup.NAME);
        Path dst = Backup.exportsDir().resolve(base + ".zip");
        for (int n = 2; Files.exists(dst); n++) dst = Backup.exportsDir().resolve(base + " (" + n + ").zip");
        Path part = Backup.exportsDir().resolve("." + U.hex(6) + ".zip.part");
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
                Path f = Config.UD.resolve(rel);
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
        if (Boolean.TRUE.equals(body.get("reveal"))) U.run("open", "-R", dst.toString());
        Map<String, Object> count = U.map(manifest.get("connections_count"));
        long nConn = (long) (U.num(count, "instagram") + U.num(count, "youtube"));
        return Api.Resp.ok(U.obj("file", Store.udRel(dst), "name", dst.getFileName().toString(), "size", Files.size(dst),
                "projects", (long) pids.size(), "videos", (long) rids.size(), "connections", nConn));
    }

    /** accounts/** and youtube-client.json as a small zip in memory, their bytes copied as they are (never parsed). */
    private static byte[] connectionsZip(Map<String, Object> count) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        long ig = 0, yt = 0;
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            Path acc = Config.UD.resolve("accounts");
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
        count.put("instagram", ig);
        count.put("youtube", yt);
        count.put("google_app", Files.isRegularFile(Accounts.clientPath()));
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
            add(files, Config.UD.resolve(Layout.newRel(rel)), owner, media);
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
        Path dir = Store.AUDIO.containsKey(id) ? Library.audioDir() : Store.VIDEOS.containsKey(id) ? Videos.dir() : Library.imageDir();
        return dir.resolve(id + ".json");
    }
}
