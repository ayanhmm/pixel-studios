package pixelstudios.web.backup;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Looking inside a zip the studio made, and making one to give it. */
public final class ZipFiles {
    private final Map<String, byte[]> entries = new LinkedHashMap<>();

    private ZipFiles() {}

    /** Every file in the zip, read through its central directory. */
    public static ZipFiles open(Path file) {
        ZipFiles z = new ZipFiles();
        try (ZipFile f = new ZipFile(file.toFile())) {
            for (ZipEntry e : java.util.Collections.list(f.entries()))
                z.entries.put(e.getName(), f.getInputStream(e).readAllBytes());
        } catch (IOException e) {
            throw new AssertionError("not a zip: " + file + ": " + e);
        }
        return z;
    }

    public static ZipFiles open(byte[] data) {
        try {
            Path f = Files.createTempFile("ps-zip-", ".zip");
            try {
                Files.write(f, data);
                return open(f);
            } finally {
                Files.deleteIfExists(f);
            }
        } catch (IOException e) {
            throw new AssertionError("no temporary file: " + e);
        }
    }

    public List<String> names() { return List.copyOf(entries.keySet()); }

    public byte[] read(String name) {
        byte[] b = entries.get(name);
        if (b == null) throw new AssertionError("no " + name + " in the zip: " + names());
        return b;
    }

    public String text(String name) { return new String(read(name), StandardCharsets.UTF_8); }

    /** A zip of these names and texts, in order (any name, even one that points outside). */
    public static byte[] make(Map<String, String> files) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            for (var e : files.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        } catch (IOException e) {
            throw new AssertionError("could not make a zip: " + e);
        }
        return out.toByteArray();
    }
}
