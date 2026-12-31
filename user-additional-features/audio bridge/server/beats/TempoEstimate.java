package pixelstudios.addons.audiobridge.beats;

/**
 * The tempo of an onset envelope by autocorrelation: how well the envelope matches itself moved by each beat length from
 * 40 to 240 beats a minute, weighted gently towards about 120 (most songs sit near it), as in Ellis (2007). Pure.
 */
public final class TempoEstimate {
    private TempoEstimate() {}

    public static final double SLOWEST = 40, FASTEST = 240, CENTRE = 120, OCTAVES = 1.0;

    /** What it found: the beat length in frames, the tempo, and how strongly the envelope repeats at that length (0 to 1). */
    public record Result(double period, double tempo, double strength) {}

    /** The tempo of {@code env} (already centred on zero), at {@code fps} frames a second. */
    public static Result of(float[] env, double fps) {
        int minLag = (int) Math.floor(60 * fps / FASTEST), maxLag = (int) Math.ceil(60 * fps / SLOWEST);
        double[] ac = new double[maxLag * 2 + 2];
        for (int lag = 0; lag < ac.length && lag < env.length; lag++) {
            double s = 0;
            for (int i = lag; i < env.length; i++) s += (double) env[i] * env[i - lag];
            ac[lag] = s;
        }
        if (ac[0] <= 0) return new Result(0, 0, 0);
        int best = -1;
        double bestScore = 0;
        for (int lag = Math.max(2, minLag); lag <= maxLag && lag + 1 < ac.length; lag++) {
            if (ac[lag] < ac[lag - 1] || ac[lag] < ac[lag + 1]) continue;   // peaks only
            double bpm = 60 * fps / lag, octaves = Math.log(bpm / CENTRE) / Math.log(2) / OCTAVES;
            double score = ac[lag] * Math.exp(-0.5 * octaves * octaves);
            if (score > bestScore) { bestScore = score; best = lag; }
        }
        if (best < 0) return new Result(0, 0, 0);
        double a = ac[best - 1], b = ac[best], c = ac[best + 1], d = a - 2 * b + c;
        double period = best + (d == 0 ? 0 : Math.max(-0.5, Math.min(0.5, 0.5 * (a - c) / d)));
        return new Result(period, 60 * fps / period, Math.max(0, Math.min(1, b / ac[0])));
    }
}
