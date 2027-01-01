package pixelstudios.addons.onlinemodels;

import pixelstudios.util.Util;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** A multipart/form-data body (the way a file is sent to /audio/transcriptions), built in memory. */
final class Multipart {
    private final String edge = "----pixelstudios" + Util.hex(8);
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    String type() { return "multipart/form-data; boundary=" + edge; }

    Multipart field(String name, String value) {
        write("--" + edge + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n");
        return this;
    }

    Multipart file(String name, String fileName, String type, byte[] data) {
        write("--" + edge + "\r\nContent-Disposition: form-data; name=\"" + name + "\"; filename=\"" + fileName + "\"\r\nContent-Type: " + type + "\r\n\r\n");
        out.writeBytes(data);
        write("\r\n");
        return this;
    }

    byte[] bytes() {
        write("--" + edge + "--\r\n");
        return out.toByteArray();
    }

    private void write(String s) { out.writeBytes(s.getBytes(StandardCharsets.UTF_8)); }
}
