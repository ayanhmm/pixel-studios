package pixelstudios.addons.semantic.dao;

import pixelstudios.store.StoreFiles;
import pixelstudios.util.Json;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.zip.CRC32;

/**
 * The index's files on disk (2026-12-29, the owner): a folder per embedder, user-data/semantic-index/&lt;embedder&gt;/,
 * holding info.json (small and readable: which set of files is in use, how many files, how many numbers each item has,
 * the last change) and that set, a folder {@code set-<files>-<6 hex>/} of files {@code 0000.bin} … one for each part of
 * the index. An item's part is chosen by its key ({@link #part}).
 *
 * <p>A part's file, little-endian: "PSIX", the format (2 bytes, 1), how many numbers each item has (4 bytes), how many
 * items (4 bytes); then each item: its key, its source, its kind of thing and its fingerprint (each a 2-byte length and
 * that many bytes of UTF-8), then its numbers as raw 32-bit floats; last, a CRC-32 of everything before it (4 bytes). A
 * file that doesn't read so is damaged: only its own items are lost (and read again).
 */
public final class IndexFiles {
    private IndexFiles() {}

    /** The format of the part files and of info.json. */
    public static final int FORMAT = 1;
    private static final byte[] MAGIC = {'P', 'S', 'I', 'X'};

    /** One item as kept: its key ("source/id"), its source, its kind of thing, the fingerprint of the text read, its numbers. */
    public record Stored(String key, String kind, String type, String fp, float[] vec) {}

    /** The embedder's folder. */
    public static Path folder(Path dir, String provider) { return dir.resolve(safe(provider)); }

    /** The old single file of an embedder's index (before 2026-12-29): index-&lt;embedder&gt;.json. */
    public static Path legacy(Path dir, String provider) { return dir.resolve("index-" + safe(provider) + ".json"); }

    private static String safe(String provider) { return provider.replaceAll("[^A-Za-z0-9_-]", "_"); }

    /** Which of {@code files} parts holds this key: a stable hash of it (FNV-1a over its UTF-8), so it never moves unless
     *  the number of files changes. {@code files} is a power of two. */
    public static int part(String key, int files) {
        int h = 0x811c9dc5;
        for (byte b : key.getBytes(StandardCharsets.UTF_8)) { h ^= b & 0xff; h *= 0x01000193; }
        return h & (files - 1);
    }

    /** info.json, or null when there is none (or it can't be read). */
    public static Map<String, Object> info(Path folder) {
        Path f = folder.resolve("info.json");
        if (!Files.isRegularFile(f)) return null;
        try { return Util.map(Json.parse(Files.readString(f))); } catch (IOException | RuntimeException e) { return null; }
    }

    /** Writes info.json at once (a .tmp beside it, then moved over it): the switch to a new set is this one move. */
    public static void writeInfo(Path folder, Map<String, Object> info) throws IOException { StoreFiles.writeFileNow(folder.resolve("info.json"), Json.pretty(info)); }

    /** A new, empty set folder for this many files, beside the one in use. */
    public static Path newSet(Path folder, int files) throws IOException {
        Path p = folder.resolve("set-" + files + "-" + HexFormat.of().formatHex(new byte[] {(byte) ThreadLocalRandom.current().nextInt(), (byte) ThreadLocalRandom.current().nextInt(), (byte) ThreadLocalRandom.current().nextInt()}));
        Files.createDirectories(p);
        return p;
    }

    /** The file of part {@code n} in a set. */
    public static Path partFile(Path set, int n) { return set.resolve(String.format("%04d.bin", n)); }

    /** Removes every set folder but this one, and any file half written (a stop while saving): what start-up does. */
    public static void cleanUp(Path folder, String keep) {
        if (!Files.isDirectory(folder)) return;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(folder)) {
            for (Path p : ds) {
                String n = p.getFileName().toString();
                if (n.startsWith("set-") && Files.isDirectory(p) && !n.equals(keep)) StoreFiles.deleteTree(p);
                else if (n.endsWith(".tmp")) Util.deleteQuietly(p);
            }
        } catch (IOException e) { Log.warn("Couldn't tidy the semantic index's folder: " + e.getMessage()); }
        if (keep == null || keep.isEmpty()) return;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(folder.resolve(keep), "*.tmp")) { for (Path p : ds) Util.deleteQuietly(p); }
        catch (IOException ignored) { /* no set yet */ }
    }

    /** The bytes of a part with these items. */
    public static byte[] encode(int dims, List<Stored> items) {
        int size = 4 + 2 + 4 + 4 + 4;
        List<byte[][]> texts = new ArrayList<>(items.size());
        for (Stored s : items) {
            byte[][] t = {utf8(s.key()), utf8(s.kind()), utf8(s.type()), utf8(s.fp())};
            texts.add(t);
            for (byte[] b : t) size += 2 + b.length;
            size += 4 * dims;
        }
        ByteBuffer b = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        b.put(MAGIC).putShort((short) FORMAT).putInt(dims).putInt(items.size());
        for (int i = 0; i < items.size(); i++) {
            for (byte[] t : texts.get(i)) b.putShort((short) t.length).put(t);
            float[] v = items.get(i).vec();
            if (v.length != dims) throw new IllegalArgumentException("an item with " + v.length + " numbers in an index of " + dims);
            for (float x : v) b.putFloat(x);
        }
        CRC32 crc = new CRC32();
        crc.update(b.array(), 0, size - 4);
        b.putInt((int) crc.getValue());
        return b.array();
    }

    /** How many bytes an item takes in a part (to know when the files should be split). */
    public static long size(Stored s, int dims) { return 8 + utf8(s.key()).length + utf8(s.kind()).length + utf8(s.type()).length + utf8(s.fp()).length + 4L * dims; }

    /** The items of a part's bytes, or null when they are damaged (or of another format or length). */
    public static List<Stored> decode(byte[] raw, int dims) {
        try {
            if (raw.length < 18) return null;
            for (int k = 0; k < 4; k++) if (raw[k] != MAGIC[k]) return null;
            CRC32 crc = new CRC32();
            crc.update(raw, 0, raw.length - 4);
            ByteBuffer b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
            if (b.getInt(raw.length - 4) != (int) crc.getValue()) return null;
            b.position(4);
            if (b.getShort() != FORMAT || b.getInt() != dims) return null;
            int n = b.getInt();
            if (n < 0) return null;
            List<Stored> out = new ArrayList<>(Math.min(n, 100_000));
            for (int i = 0; i < n; i++) {
                String key = text(b), kind = text(b), type = text(b), fp = text(b);
                float[] v = new float[dims];
                for (int k = 0; k < dims; k++) v[k] = b.getFloat();
                out.add(new Stored(key, kind, type, fp, v));
            }
            return b.position() == raw.length - 4 ? out : null;
        } catch (RuntimeException e) { return null; }
    }

    /** Writes a part at once: to a .tmp beside it, on the disk, then moved over it. */
    public static void write(Path file, byte[] bytes) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (FileChannel ch = FileChannel.open(tmp, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            ByteBuffer bb = ByteBuffer.wrap(bytes);
            while (bb.hasRemaining()) ch.write(bb);
            ch.force(true);
        }
        try { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (java.nio.file.AtomicMoveNotSupportedException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
    }

    private static byte[] utf8(String s) {
        byte[] b = (s == null ? "" : s).getBytes(StandardCharsets.UTF_8);
        if (b.length > 0xffff) throw new IllegalArgumentException("a key longer than 65535 bytes");
        return b;
    }

    private static String text(ByteBuffer b) {
        int n = b.getShort() & 0xffff;
        byte[] t = new byte[n];
        b.get(t);
        return new String(t, StandardCharsets.UTF_8);
    }
}
