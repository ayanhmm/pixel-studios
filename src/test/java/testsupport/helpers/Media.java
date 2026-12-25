package testsupport.helpers;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/** Test videos and pictures, and looking inside the files the studio makes. */
public final class Media {
    private Media() {}

    /** Whether macOS's own picture and tag tools are here (sips, plutil, xattr); elsewhere Java does their jobs. */
    static final boolean MAC = Files.isExecutable(Path.of("/usr/bin/sips")) && Files.isExecutable(Path.of("/usr/bin/plutil")) && Files.isExecutable(Path.of("/usr/bin/xattr"));

    /** ffmpeg -y -v error …; it must succeed. */
    public static void ffmpeg(Object... args) {
        Programs.must("ffmpeg", "-y", "-v", "error", List.of(args));
    }

    public static String probe(Path p, String entries) {
        return Programs.run("ffprobe", "-v", "error", "-show_entries", entries, "-of", "csv=p=0", p).stdout().strip();
    }

    public static Path makeVideo(Path path, int w, int h) { return makeVideo(path, w, h, 3, true, 30); }
    public static Path makeVideo(Path path, int w, int h, double secs, boolean audio, int rate) {
        List<Object> c = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "testsrc2=size=" + w + "x" + h + ":rate=" + rate));
        if (audio) c.addAll(List.of("-f", "lavfi", "-i", "sine=f=300:sample_rate=48000", "-shortest"));
        c.addAll(List.of("-t", secs == Math.floor(secs) ? String.valueOf((long) secs) : String.valueOf(secs), path.toString()));
        Programs.must(c.toArray());
        return path;
    }

    /** The Reels/YouTube encoding the studio promises: H.264 4:2:0, exact size, 30 fps, AAC, index first, no edit list. */
    public static void checkSpec(Path path, int w, int h) {
        String data = new String(Text.bytes(path), StandardCharsets.ISO_8859_1);
        Check.check(!data.contains("elst"), "edit list present");
        Check.check(data.indexOf("moov") < data.indexOf("mdat"), "moov not at the front");
        List<String> v = probe(path, "stream=codec_name,width,height,pix_fmt,r_frame_rate").lines().toList();
        Check.check(v.get(0).startsWith("h264," + w + "," + h + ",yuv420p,30/1"), v);
        Check.check(v.get(1).startsWith("aac"), v);
    }

    /** A picture's width and height. */
    public static List<Integer> imageSize(Path p) {
        if (!MAC) {   // no sips (Linux): Java reads the picture itself
            try {
                java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(p.toFile());
                if (img == null) throw new AssertionError("not a picture: " + p);
                return List.of(img.getWidth(), img.getHeight());
            } catch (IOException e) {
                throw new AssertionError("could not read " + p + ": " + e);
            }
        }
        return Programs.run("sips", "-g", "pixelWidth", "-g", "pixelHeight", p).stdout().lines().skip(1).limit(2)
                .map(l -> Integer.parseInt(l.split(":")[1].strip())).toList();
    }

    /** The raw pixels of one area of a video's first frame (to tell whether something was stamped there). */
    public static byte[] region(Path p, int x, int y, int w, int h) {
        return Programs.must("ffmpeg", "-v", "error", "-ss", "0.5", "-i", p, "-frames:v", "1", "-vf", "crop=" + w + ":" + h + ":" + x + ":" + y,
                "-f", "rawvideo", "-pix_fmt", "rgb24", "-").stdoutBytes();
    }

    /** Set the macOS "where from" tag a browser puts on a download. */
    public static void tag(Path file, String... urls) {
        if (TestEnvironment.WINDOWS) { zone(file, urls); return; }
        if (!MAC) {   // Linux: the names browsers use there (the file's address, then the page), which the studio reads
            try {
                java.nio.file.attribute.UserDefinedFileAttributeView v = Files.getFileAttributeView(file, java.nio.file.attribute.UserDefinedFileAttributeView.class);
                String[] names = {"xdg.origin.url", "xdg.referrer.url"};
                for (int i = 0; i < urls.length && i < names.length; i++) v.write(names[i], java.nio.ByteBuffer.wrap(urls[i].getBytes(StandardCharsets.UTF_8)));
                return;
            } catch (IOException | RuntimeException e) {
                throw new AssertionError("could not tag " + file + ": " + e);
            }
        }
        StringBuilder x = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><plist version=\"1.0\"><array>");
        for (String u : urls) x.append("<string>").append(u.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")).append("</string>");
        x.append("</array></plist>");
        try {
            Path plist = Files.createTempFile("ps-tag-", ".plist");
            try {
                Files.writeString(plist, x);
                Programs.must("plutil", "-convert", "binary1", plist);
                Programs.must("xattr", "-wx", "com.apple.metadata:kMDItemWhereFroms", HexFormat.of().formatHex(Files.readAllBytes(plist)), file);
            } finally {
                Files.deleteIfExists(plist);
            }
        } catch (IOException e) {
            throw new AssertionError("could not tag " + file + ": " + e);
        }
    }

    /** The note a browser on Windows puts beside a download: the file's address, then the page. For a file a page made itself (blob:) it names the site. */
    private static void zone(Path file, String... urls) {
        StringBuilder z = new StringBuilder("[ZoneTransfer]\r\nZoneId=3\r\n");
        if (urls.length > 1) z.append("ReferrerUrl=").append(urls[1]).append("\r\n");
        if (urls.length > 0) z.append("HostUrl=").append(urls[0].replaceFirst("^blob:(https?://[^/]+/).*", "$1")).append("\r\n");
        try (java.io.OutputStream out = new java.io.FileOutputStream(file + ":Zone.Identifier")) {
            out.write(z.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new AssertionError("could not tag " + file + ": " + e);
        }
    }

    /** A see-through PNG with a red rectangle from (x0, y0) to (x1, y1) in pixels. */
    public static Path rgbaPng(Path path, int w, int h, int x0, int y0, int x1, int y1) {
        ByteArrayOutputStream rows = new ByteArrayOutputStream();
        for (int y = 0; y < h; y++) {
            rows.write(0);
            for (int x = 0; x < w; x++) {
                boolean red = x0 <= x && x < x1 && y0 <= y && y < y1;
                rows.writeBytes(red ? new byte[] {(byte) 255, 0, 0, (byte) 255} : new byte[4]);
            }
        }
        Deflater z = new Deflater();
        z.setInput(rows.toByteArray());
        z.finish();
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        while (!z.finished()) packed.write(buf, 0, z.deflate(buf));
        z.end();
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        png.writeBytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'});
        chunk(png, "IHDR", ByteBuffer.allocate(13).putInt(w).putInt(h).put(new byte[] {8, 6, 0, 0, 0}).array());
        chunk(png, "IDAT", packed.toByteArray());
        chunk(png, "IEND", new byte[0]);
        return Text.write(path, png.toByteArray());
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] data) {
        byte[] t = type.getBytes(StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(t);
        crc.update(data);
        out.writeBytes(ByteBuffer.allocate(4).putInt(data.length).array());
        out.writeBytes(t);
        out.writeBytes(data);
        out.writeBytes(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }

    /** The 3D player's test model (needs python3 with numpy: left out, with a note, when it hasn't got it). */
    public static Path testGlb(TestContext ctx) {
        Path out = ctx.tmp().resolve("box-man.glb");
        if (Programs.run("python3", "-I", "-c", "import numpy").code() != 0) {
            TestEnvironment.skip("its 3D model checks (python3 has no numpy)");
            return null;
        }
        Programs.must("python3", "-I", TestEnvironment.ROOT.resolve("user-additional-features/3d player/tools/make-test-model.py"), out);
        return out;
    }
}
