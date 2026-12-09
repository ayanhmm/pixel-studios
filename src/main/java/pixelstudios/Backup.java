package pixelstudios;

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
 *   connections.enc    only when asked: accounts/** and youtube-client.json, zipped and sealed with AES-256-GCM
 *                      (key from the owner's passphrase, PBKDF2-HMAC-SHA256). Their bytes are copied, never read.
 * </pre>
 */
final class Backup {
    private Backup() {}

    static final int ITERATIONS = 210_000;
    private static final byte[] AAD = "Pixel Studios connections v1".getBytes(StandardCharsets.UTF_8);
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm");
    /** Top-level names a backup may hold (anything else, or any "..", refuses the whole backup). */
    private static final Set<String> ROOTS = Set.of("projects", "reels", "downloads", "images", "watermarks", "watermark-folders.json",
            "sites", "site-marks", "site-settings", "site-icons", "library", "templates", "project-layout.json", "settings.json",
            "audio", "videos", "image-library");   // (code review 2026-12-08 #1) the Catalog entries a project uses
    /** Where files a project or video points at may live (its picture, story pictures, thumbnails, clip originals). */
    private static final Set<String> REF_ROOTS = Set.of("images", "downloads", "reels", "watermarks", "site-icons", "audio", "videos", "image-library");
    /** Never written back: the owner's own choices stay as they are. */
    private static final Set<String> NEVER_RESTORE = Set.of("settings.json", "project-layout.json", "watermark-folders.json");

    static Path exportsDir() { return Layout.dir("exports"); }

    static Path incomingDir() { return exportsDir().resolve(".incoming"); }

    static Api.Resp route(Api.Req q) throws IOException {
        List<String> p = q.parts();
        if (p.size() != 2 || !p.get(0).equals("backup") || !q.method().equals("POST")) return null;
        cleanIncoming();
        return switch (p.get(1)) {
            case "export" -> export(q.body());
            case "inspect" -> inspect(q);
            case "import" -> restore(q.body());
            default -> null;
        };
    }

    // ------------------------------------------------------------ export
    private static Api.Resp export(Map<String, Object> body) throws IOException {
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
        Store.flush();   // held-back page edits belong in the backup too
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
            for (Path f : listFiles(Layout.dir("sites"))) add(files, f, "site:" + stem(f), media);
            for (Path f : listFiles(Layout.dir("library"))) add(files, f, "library:" + stem(f), media);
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
                sealed = crypt(Cipher.ENCRYPT_MODE, plain, pass, salt, iv, ITERATIONS);
            } catch (GeneralSecurityException e) {
                return Api.Resp.err(500, "Couldn't seal the sign-ins: " + e.getMessage());
            } finally {
                Arrays.fill(plain, (byte) 0);
            }
            manifest.put("connections_crypto", U.obj("cipher", "AES-256-GCM", "kdf", "PBKDF2WithHmacSHA256", "iterations", (long) ITERATIONS,
                    "salt", Base64.getEncoder().encodeToString(salt), "iv", Base64.getEncoder().encodeToString(iv)));
        }
        manifest.put("files", new LinkedHashMap<String, Object>(files));

        Files.createDirectories(exportsDir());
        // (2026-12-09) Export as one file names it after the project or video
        String label = U.str(body, "label").replaceAll("[^\\p{L}\\p{N} ._()'-]", " ").replaceAll("\\s+", " ").strip();
        if (label.length() > 60) label = label.substring(0, 60).strip();
        String base = (label.isEmpty() ? "Pixel Studios backup " : "Pixel Studios – " + label + " ") + LocalDateTime.now().format(NAME);
        Path dst = exportsDir().resolve(base + ".zip");
        for (int n = 2; Files.exists(dst); n++) dst = exportsDir().resolve(base + " (" + n + ").zip");
        Path part = exportsDir().resolve("." + U.hex(6) + ".zip.part");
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
                zip.setLevel(isMedia(rel) ? Deflater.NO_COMPRESSION : Deflater.DEFAULT_COMPRESSION);   // videos don't shrink: don't try
                byte[] small = null;
                Path f = Config.UD.resolve(rel);
                if (!Files.isRegularFile(f)) continue;   // removed since it was listed (the studio kept working meanwhile)
                if (!isMedia(rel)) try { small = Files.readAllBytes(f); } catch (java.nio.file.NoSuchFileException gone) { continue; }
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
                if (skip(f)) continue;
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
        if (!Files.isRegularFile(f) || skip(f)) return;
        String rel = Store.udRel(f);
        if (!media && isMedia(rel)) return;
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
            if (!safe(rel) || !REF_ROOTS.contains(Layout.oldRel(Layout.newRel(rel)).split("/")[0])) return;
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

    // ------------------------------------------------------------ inspect: the zip arrives, nothing changes yet
    private static Api.Resp inspect(Api.Req q) throws IOException {
        if (q.upload() == null) return Api.Resp.err(400, "Send the backup file's bytes.");
        Files.createDirectories(incomingDir());
        String token = U.hex(8);
        Path kept = incomingDir().resolve(token + ".zip");
        Files.move(q.upload(), kept, StandardCopyOption.REPLACE_EXISTING);
        Map<String, Object> man;
        try (ZipFile zip = new ZipFile(kept.toFile())) {
            man = manifest(zip);
            if (man == null) throw new IOException("no manifest");
            List<Object> projects = new ArrayList<>();
            Map<String, Object> names = U.map(man.get("names"));
            synchronized (Store.LOCK) {   // (2026-12-02) inspect runs outside the lock; only this reads the studio
                Map<String, Object> vp = U.map(man.get("video_projects"));
                for (Object id : U.list(man.get("projects"))) {
                    String pid = String.valueOf(id);
                    long nv = 0, fresh = 0;   // (2026-12-09) its videos in the file, and those not here: a project already here takes only those
                    for (Object v : U.list(man.get("videos"))) if (pid.equals(U.str(vp, String.valueOf(v)))) { nv++; if (!Store.REELS.containsKey(String.valueOf(v))) fresh++; }
                    projects.add(U.obj("id", pid, "name", U.str(names, pid), "exists", Store.PROJECTS.containsKey(pid), "videos", nv, "new_videos", fresh));
                }
            }
            return Api.Resp.ok(U.obj("token", token, "made", U.str(man, "made"), "scope", U.truthy(man, "scope") ? U.str(man, "scope") : "projects", "projects", projects, "videos", (long) U.list(man.get("videos")).size(),
                    "media", U.truthy(man, "media"), "extras", U.truthy(man, "extras"), "connections", U.truthy(man, "connections"),
                    "connections_count", U.truthy(man, "connections") ? U.map(man.get("connections_count")) : U.obj()));
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(kept);
            return Api.Resp.err(400, "That isn't a Pixel Studios backup (a .zip made by Back up).");
        }
    }

    private static Map<String, Object> manifest(ZipFile zip) throws IOException {
        ZipEntry e = zip.getEntry("backup.json");
        if (e == null) return null;
        try (InputStream in = zip.getInputStream(e)) {
            Object v = Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            Map<String, Object> m = U.map(v);
            return "Pixel Studios".equals(m.get("app")) && U.num(m, "_v") == 1 ? m : null;
        } catch (IllegalArgumentException bad) {
            return null;
        }
    }

    /** Waiting backups are kept for an hour. */
    private static void cleanIncoming() {
        long old = System.currentTimeMillis() - 3600_000L;
        try (Stream<Path> s = Files.list(incomingDir())) {
            for (Path f : s.toList()) if (Files.getLastModifiedTime(f).toMillis() < old) Files.deleteIfExists(f);
        } catch (IOException ignored) { /* none waiting */ }
    }

    // ------------------------------------------------------------ import: add what isn't here, never replace anything
    private static Api.Resp restore(Map<String, Object> body) throws IOException {
        String token = U.str(body, "token");
        Path kept = incomingDir().resolve(token + ".zip");
        if (!token.matches("[0-9a-f]{16}") || !Files.isRegularFile(kept))
            return Api.Resp.err(400, "That backup isn't waiting any more: choose the file again.");
        Store.flush();
        try (ZipFile zip = new ZipFile(kept.toFile())) {
            Map<String, Object> man = manifest(zip);
            if (man == null) return Api.Resp.err(400, "That isn't a Pixel Studios backup.");
            for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                if (n.equals("backup.json") || n.equals("connections.enc") || n.endsWith("/")) continue;
                boolean videoAddOnFile = String.valueOf(U.map(man.get("files")).get(n)).startsWith("reel:") || "addon-extra".equals(String.valueOf(U.map(man.get("files")).get(n)));   // (2026-12-08) an add-on's file of a video: written back only where that add-on is installed
                if (!safe(n) || !(ROOTS.contains(Layout.oldRel(Layout.newRel(n)).split("/")[0]) || videoAddOnFile))   // backups from either layout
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
                    byte[] plain = crypt(Cipher.DECRYPT_MODE, sealed, pass, Base64.getDecoder().decode(U.str(cr, "salt")),
                            Base64.getDecoder().decode(U.str(cr, "iv")), (int) iter);
                    signins = unzip(plain);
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
                if (Store.REELS.containsKey(rid) || folder.isEmpty() || !safe(folder) || folder.contains("/")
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
                    case "extra" -> extras && !NEVER_RESTORE.contains(rel);
                    case "addon-extra" -> extras && AddOns.backupRels().stream().anyMatch(rel::startsWith);   // (2026-12-09) only where that add-on is installed
                    // (code review 2026-12-08 #1) a voice, sound, Catalog video or picture a chosen project uses, only when missing
                    case "audio" -> !Store.AUDIO.containsKey(id) && usedByChosen(catalogUsers, id, chosen) && rel.startsWith("audio/");
                    case "video" -> !Store.VIDEOS.containsKey(id) && usedByChosen(catalogUsers, id, chosen) && rel.startsWith("videos/");
                    case "image" -> !Store.IMAGES.containsKey(id) && usedByChosen(catalogUsers, id, chosen) && rel.startsWith("image-library/");
                    default -> false;
                };
                if (!want || !safe(rel) || !(ROOTS.contains(rel.split("/")[0]) || ("reel".equals(kind) && addOnRoots.contains(rel.split("/")[0])) || "addon-extra".equals(kind))) continue;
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
                if (rel.startsWith("site-marks/") || rel.startsWith("templates/")) Store.touch(dst);
                if (rel.startsWith("templates/")) importedTemplates = true;
                if (rel.startsWith("site-marks/") && rel.endsWith(".json")) loadSiteMarks(Store.readJson(dst));
                if (rel.startsWith("site-settings/") && rel.endsWith(".json")) {
                    Map<String, Object> x = Store.readJson(dst);
                    if (x != null && U.truthy(x, "site")) Store.SITE_SETTINGS.putIfAbsent(U.str(x, "site"), U.clean(x));
                }
            }

            if (importedTemplates) Templates.reload();   // your own blocks and templates from the backup (ones with the same file are skipped)
            // into memory, the way startup reads them
            for (String pid : newProjects) {
                Map<String, Object> pj = Store.readJson(Store.projectPath(pid));
                if (pj == null) continue;
                Store.PROJECTS.put(pid, U.clean(pj));
                Store.touch(Store.projectPath(pid));
            }
            addToLayout(newProjects);
            for (String rid : newReels) {
                Map<String, Object> r = Store.readReel(Layout.dir("reels").resolve(U.str(videoFolders, rid)));
                if (r == null) continue;
                Store.REELS.put(rid, r);
                Store.touchReel(r);
            }
            for (String wid : newMarks) {
                Map<String, Object> w = Store.readJson(Brand.path(wid));
                if (w != null) Store.WATERMARKS.put(wid, U.clean(w));
            }
            if (extras) mergeWatermarkFolders(zip);
            for (String sid : newSites) {
                Map<String, Object> s = Store.readJson(Store.customSitePath(sid));
                if (s == null) continue;
                Map<String, Object> site = U.clean(s);
                site.put("custom", true);
                Store.CUSTOM_SITES.put(sid, site);
                Store.touch(Store.customSitePath(sid));
            }
            for (String lid : newLib) {
                Map<String, Object> x = Store.readJson(Extras.libDir().resolve(lid + ".json"));
                if (x != null) Store.LIBRARY.put(lid, U.clean(x));
            }
            for (String kid : newCatalog) {   // (code review 2026-12-08 #1) into the Catalog, the way startup reads it
                String kind = kid.substring(0, kid.indexOf(':')), id = kid.substring(kid.indexOf(':') + 1);
                Path f = catalogPathFor(kind, id);
                Map<String, Object> x = Store.readJson(f);
                if (x == null || !id.equals(U.str(x, "id"))) continue;
                (kind.equals("audio") ? Store.AUDIO : kind.equals("video") ? Store.VIDEOS : Store.IMAGES).putIfAbsent(id, U.clean(x));
                Store.touch(f);
            }
            if (newCatalog.stream().anyMatch(k -> k.startsWith("image:"))) Library.writeIndex();

            long conns = 0;
            if (signins != null) {
                for (var e : signins.entrySet()) {
                    String rel = e.getKey();
                    boolean account = rel.matches("accounts/(instagram|youtube)/[^/]+\\.json") && Accounts.validId(rel.replaceAll(".*/|\\.json$", ""));
                    if (!account && !rel.equals("youtube-client.json")) continue;
                    Path dst = Config.UD.resolve(rel);
                    if (Files.exists(dst)) { skipped.add(U.obj("kind", account ? "account" : "google_app", "id", account ? stem(dst) : "")); continue; }
                    Files.createDirectories(dst.getParent());
                    try (OutputStream out = Files.newOutputStream(dst, java.nio.file.StandardOpenOption.CREATE_NEW)) { out.write(e.getValue()); }
                    Files.setPosixFilePermissions(dst, PosixFilePermissions.fromString("rw-------"));
                    Store.touch(dst);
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
        if (changed) Store.writeJson(Brand.foldersPath(), U.obj("folders", new ArrayList<Object>(Store.WM_FOLDERS)));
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

    // ------------------------------------------------------------ small helpers
    /** AES-256-GCM with a key from the passphrase (PBKDF2-HMAC-SHA256). */
    private static byte[] crypt(int mode, byte[] data, String pass, byte[] salt, byte[] iv, int iterations) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(pass.toCharArray(), salt, iterations, 256);
        byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        spec.clearPassword();
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            c.updateAAD(AAD);
            return c.doFinal(data);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    private static Map<String, byte[]> unzip(byte[] data) throws IOException {
        Map<String, byte[]> out = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(data))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) if (!e.isDirectory() && safe(e.getName())) out.put(e.getName(), in.readAllBytes());
        }
        return out;
    }

    /** A plain relative path: no "..", no absolute or Windows-style path, nothing hidden at the top. */
    static boolean safe(String rel) {
        if (rel == null || rel.isEmpty() || rel.startsWith("/") || rel.contains("\\") || rel.contains(":") || rel.contains("\0")) return false;
        for (String bit : rel.split("/")) if (bit.isEmpty() || bit.equals("..") || bit.equals(".")) return false;
        Path p = Config.UD.resolve(rel).normalize();
        return p.startsWith(Config.UD.normalize());
    }

    private static boolean skip(Path f) {
        String n = f.getFileName().toString();
        return n.endsWith(".tmp") || n.endsWith(".part") || n.equals(".DS_Store") || n.startsWith(".incoming");
    }

    private static boolean isMedia(String rel) {
        String e = Main.ext(Path.of(rel));
        return Main.VIDEO_EXT.contains(e) || Library.AUDIO_EXT.contains(e) || Images.EXT.contains(e);
    }

    private static List<Path> listFiles(Path dir) {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.list(dir)) { return s.filter(Files::isRegularFile).filter(f -> !skip(f)).sorted().toList(); }
        catch (IOException e) { return List.of(); }
    }

    private static String stem(Path f) { return f.getFileName().toString().replaceFirst("\\.[^.]+$", ""); }
}
