package pl.cwnews;

/**
 * Ionospheric sounders: a transmitter somewhere sweeps a carrier up through the short-wave bands to measure the
 * ionosphere, and on the way it crosses this band in under a second. In the receiver it is a quick "zip": a tone that
 * glides through the filter in a few to a few tens of milliseconds. Most chirp sounders sweep at 100 kHz a second;
 * some slower or faster. Its own random source; no Android imports.
 */
final class Ionosonde {
    /** Mean seconds between sweeps for Off, Sometimes and Often. */
    private static final double[] EVERY_S = {0, 150, 40};
    private static final double[] RATE_KHZ_S = {100, 100, 100, 50, 25, 200};
    /** Strength in dB against a full-strength station: median and spread. */
    private static final double LEVEL_DB = -10, LEVEL_SIGMA_DB = 5;
    /** Where a sweep starts and ends, around the band (40 m unless set). */
    private double fromKhz = Band.LOW - 8, toKhz = Band.HIGH + 8;

    /** The band the sweeps cross; a sweep under way goes on in its own place. */
    void setRange(double lo, double hi) {
        if (khz == khz) khz = lo - 8 + (khz - fromKhz) / (toKhz - fromKhz) * (hi - lo + 16);
        fromKhz = lo - 8; toKhz = hi + 8;
    }

    private final Dsp.Rng r;
    private final int rate;
    private final double peak;
    private int mode;
    private double wait, khz = Double.NaN, khzPerS, amp, phase;
    long sweeps;
    // Binaural (off by default): the sweep is placed by its pitch as the stations are, so it travels from the left
    // ear to the right one as it climbs through the passband. The far ear hears it later and quieter.
    private boolean binaural;
    private double[] ring;
    private int ringAt;
    /** The pan of the last sample, -1 left to 1 right (for the tests). */
    double pan;

    /** @param peak a full-strength station's amplitude in the band's mix */
    Ionosonde(int rate, long seed, double peak) { this.rate = rate; this.peak = peak; r = new Dsp.Rng(seed); }

    /** Binaural: off by default. */
    void setBinaural(boolean on) {
        binaural = on;
        if (on && ring == null) ring = new double[(int) (Band.BIN_ITD_S * rate) + 3];
    }

    void setMode(int m) {
        int n = Math.max(0, Math.min(2, m));
        if (n == mode) return;
        mode = n;
        wait = n == 0 ? 0 : EVERY_S[n] * r.uniform();
    }

    /** Whether a sweep is crossing the band now, and where it is. */
    boolean on() { return !Double.isNaN(khz); }
    double khz() { return khz; }
    double level() { return on() ? amp / peak : 0; }

    /** Starts a sweep now, at this many kHz a second, for the tests. */
    void startNow(double kHzPerS) { start(); khzPerS = kHzPerS; }

    private void start() {
        khz = fromKhz;
        khzPerS = RATE_KHZ_S[r.nextInt(RATE_KHZ_S.length)];
        amp = peak * Math.pow(10, Math.min(0, LEVEL_DB + LEVEL_SIGMA_DB * r.gauss()) / 20);
        sweeps++;
    }

    /** Adds the sweep as heard at dialKhz (pitch toneHz, sideband sign) to lr (interleaved stereo). */
    void render(double[] lr, int frames, double dialKhz, double toneHz, int sign) {
        double dt = frames / (double) rate;
        if (!on()) {
            if (mode == 0) return;
            wait -= dt;
            if (wait > 0) return;
            start();
        }
        double step = khzPerS / rate;
        for (int i = 0; i < frames; i++) {
            double hz = toneHz + sign * (khz - dialKhz) * 1000;
            // Only the sideband the receiver listens on is heard; a soft edge at the bottom avoids a click.
            if (hz > 30 && hz < 6000) {
                phase += 2 * Math.PI * hz / rate;
                if (phase > 2 * Math.PI) phase -= 2 * Math.PI;
                double v = amp * Math.min(1, (hz - 30) / 100) * Math.sin(phase);
                if (!binaural) { lr[2 * i] += v; lr[2 * i + 1] += v; }
                else {
                    double p = Math.max(-1, Math.min(1, (hz - toneHz) / Band.BIN_HZ)), ap = Math.abs(p);
                    pan = p;
                    int n = ring.length;
                    ring[ringAt] = v;
                    double at = ringAt - ap * Band.BIN_ITD_S * rate;
                    while (at < 0) at += n;
                    int i0 = (int) at; double f = at - i0, lt = ring[i0 % n] * (1 - f) + ring[(i0 + 1) % n] * f;
                    if (++ringAt >= n) ringAt = 0;
                    double far = 1 - Band.BIN_FAR * ap;
                    if (p >= 0) { lr[2 * i] += lt * far; lr[2 * i + 1] += v; } else { lr[2 * i] += v; lr[2 * i + 1] += lt * far; }
                }
            } else if (binaural) { ring[ringAt] = 0; if (++ringAt >= ring.length) ringAt = 0; }
            khz += step;
        }
        if (khz > toKhz) { khz = Double.NaN; wait = -EVERY_S[Math.max(1, mode)] * Math.log(1 - r.uniform()); if (mode == 0) wait = 0; }
    }
}
