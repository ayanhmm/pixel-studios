package testsupport.runner;

import testsupport.helpers.TestEnvironment;

import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Only while the test map is built: tells its tracer (runner/map/MapTracer.java) which group starts now. */
final class TracerSignal {
    private TracerSignal() {}

    /** "jdwpPort,controlPort", set by the map maker. */
    static final String SPEC = System.getenv("PIXEL_STUDIOS_TEST_TRACE");

    static {
        if (SPEC != null)   // every java the tests start dials in to the map maker's tracer
            // more room for compiled code: under the tracer a studio running every group fills the 48 MB it otherwise gets
            TestEnvironment.EXTRA.put("JDK_JAVA_OPTIONS", "-XX:ReservedCodeCacheSize=160m -agentlib:jdwp=transport=dt_socket,server=n,suspend=y,address=127.0.0.1:" + SPEC.split(",")[0]);
    }

    static boolean on() { return SPEC != null; }

    static void tell(String message) {
        if (SPEC == null) return;
        try (Socket s = new Socket("127.0.0.1", Integer.parseInt(SPEC.split(",")[1]))) {
            s.setSoTimeout(30_000);
            s.getOutputStream().write((message + "\n").getBytes(StandardCharsets.UTF_8));
            s.getInputStream().read(new byte[16]);
        } catch (IOException e) {
            throw new AssertionError("the tracer did not answer: " + e);
        }
    }
}
