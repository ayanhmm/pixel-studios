package pixelstudios.store.backup;

import pixelstudios.Images;
import pixelstudios.Library;
import pixelstudios.Main;
import pixelstudios.config.Config;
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

/** Zip helpers. */
final class BackupZip {
    // ------------------------------------------------------------ small helpers
    /** AES-256-GCM with a key from the passphrase (PBKDF2-HMAC-SHA256). */
    static byte[] crypt(int mode, byte[] data, String pass, byte[] salt, byte[] iv, int iterations) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(pass.toCharArray(), salt, iterations, 256);
        byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        spec.clearPassword();
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            c.updateAAD(Backup.AAD);
            return c.doFinal(data);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    static Map<String, byte[]> unzip(byte[] data) throws IOException {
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

    static boolean skip(Path f) {
        String n = f.getFileName().toString();
        return n.endsWith(".tmp") || n.endsWith(".part") || n.equals(".DS_Store") || n.startsWith(".incoming");
    }

    static boolean isMedia(String rel) {
        String e = Main.ext(Path.of(rel));
        return Main.VIDEO_EXT.contains(e) || Library.AUDIO_EXT.contains(e) || Images.EXT.contains(e);
    }

    static List<Path> listFiles(Path dir) {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.list(dir)) { return s.filter(Files::isRegularFile).filter(f -> !skip(f)).sorted().toList(); }
        catch (IOException e) { return List.of(); }
    }

    static String stem(Path f) { return f.getFileName().toString().replaceFirst("\\.[^.]+$", ""); }
}
