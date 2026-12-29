package pixelstudios.addons.semantic.service;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Base64;

/** A vector kept as text (base64 of its float32 numbers), and made one long so that how alike two are is their product. */
public final class Vectors {
    private Vectors() {}

    public static float[] unit(float[] v) {
        double n = 0;
        for (float x : v) n += x * x;
        n = Math.sqrt(n);
        float[] out = new float[v.length];
        if (n == 0) return out;
        for (int k = 0; k < v.length; k++) out[k] = (float) (v[k] / n);
        return out;
    }

    /** How alike two unit vectors are, 0 to 1 (opposite ones count as 0). */
    public static double alike(float[] a, float[] b) {
        if (a.length != b.length) return 0;
        double dot = 0;
        for (int k = 0; k < a.length; k++) dot += a[k] * b[k];
        return Math.max(0, Math.min(1, dot));
    }

    public static String text(float[] v) {
        ByteBuffer b = ByteBuffer.allocate(v.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (float x : v) b.putFloat(x);
        return Base64.getEncoder().encodeToString(b.array());
    }

    /** The vector in that text, or null when it isn't one of that length. */
    public static float[] of(String text, int dims) {
        byte[] raw;
        try { raw = Base64.getDecoder().decode(text); } catch (IllegalArgumentException e) { return null; }
        if (dims <= 0 || raw.length != dims * 4) return null;
        ByteBuffer b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        float[] v = new float[dims];
        for (int k = 0; k < dims; k++) { v[k] = b.getFloat(); if (!Float.isFinite(v[k])) return null; }
        return v;
    }
}
