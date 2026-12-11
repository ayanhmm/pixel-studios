package pixelstudios.web;

import java.util.Arrays;

import static testsupport.helpers.Check.eq;

/** Unit tests: which bytes a Range header gets, and which headers get 416. */
public final class FileServingTest {
    private FileServingTest() {}

    public static void run() {
        eq(span("bytes=0-9", 100), "[0, 9]");
        eq(span("bytes=90-", 100), "[90, 99]");
        eq(span("bytes=90-500", 100), "[90, 99]");
        eq(span("bytes=-5", 100), "[95, 99]");
        eq(span("bytes=-500", 100), "[0, 99]");
        eq(span(" bytes=1-2", 100), "null");
        for (String bad : new String[] {"bytes=100-", "bytes=200-300", "bytes=9-3", "bytes=abc-", "bytes=0-x", "bytes=0-1,5-6", "bytes=-0", "bytes=-", "bytes=5", "items=0-9", "bytes=-1-3"})
            eq(span(bad, 100), "null", bad);
    }

    private static String span(String header, long size) {
        long[] r = FileServing.byteRange(header, size);
        return r == null ? "null" : Arrays.toString(r);
    }
}
