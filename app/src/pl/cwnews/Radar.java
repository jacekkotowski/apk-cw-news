package pl.cwnews;

/**
 * Over-the-horizon radar, the "woodpecker": a rapid train of pulses, usually 10 a second, over a block of the band
 * 10 to 25 kHz wide, for a few minutes, now and then hopping to another block. Each pulse is a short cluster of
 * impulses added on the antenna side, so the receiver's filter turns it into a hard "tak" and its AGC ducks after
 * each one; the noise blanker takes it out, as the first blankers were made to. Its own random source; no Android
 * imports.
 */
final class Radar {
    static final int OFF = 0, SOMETIMES = 1, OFTEN = 2;
    /** Pulses per second: mostly the classic 10, sometimes faster, rarely a 50 Hz buzz. */
    private static final double[] PRF = {10, 10, 10, 10, 12.5, 16.7, 20, 50};
    /** Mean minutes between sessions, and the length of a session in minutes. */
    private static final double[] EVERY_MIN = {0, 90, 20};
    private static final double LEN_MIN = 2, LEN_SPREAD_MIN = 6, HOP_MIN_S = 60, HOP_SPREAD_S = 180;
    /** Strength through the normal filter, in dB against a full-strength (S9) station: median, spread and the loudest it gets. */
    private static final double LEVEL_DB = -11, LEVEL_SIGMA_DB = 3, LEVEL_MAX_DB = -4;
    /** Impulses in a pulse and how long the pulse lasts. */
    private static final int IMPULSES = 6;
    private static final double PULSE_S = 0.0015, EDGE_KHZ = 0.5;
    /** Brings the peak of a pulse through the normal filter (400 Hz) to the intended level; measured by the tests. */
    static final double CAL = 0.78;

    private final Dsp.Rng r;
    private final int rate;
    private final double peak;
    private int mode;
    private double wait, left, hop, center, width, prf, level, fade, fadePhase, fadeW;
    private double period, sinceSec;
    private int pulseLeft, impulsesLeft;
    private double amp;
    long pulses;
    // Binaural (off by default): from a fixed direction a little right of centre, far away and wide. The left ear
    // hears each impulse LATE samples later, quieter, and with a level of its own (a source that wide is not a point).
    private boolean binaural;
    private Dsp.Rng wr;
    private double[] late;
    private int lateAt, LATE;
    static final double PAN = 0.3;

    /** @param peak a full-strength station's amplitude in the band's mix */
    Radar(int rate, long seed, double peak) { this.rate = rate; this.peak = peak; r = new Dsp.Rng(seed); }

    /** Binaural: off by default. Its own random source, so the pulses are the same either way. */
    void setBinaural(boolean on) {
        binaural = on;
        if (on && late == null) {
            wr = new Dsp.Rng(0x4AD4L);
            LATE = (int) Math.round(PAN * Band.BIN_ITD_S * rate);
            late = new double[LATE + 2];
        }
    }
    private double wide() { return wr.uniform(); }

    /** Off, Sometimes (a session of a few minutes every hour and a half or so) or Often (every 20 minutes). */
    void setMode(int m) {
        int n = Math.max(OFF, Math.min(OFTEN, m));
        if (n == mode) return;
        mode = n;
        left = 0;
        wait = n == OFF ? 0 : EVERY_MIN[n] * 60 * r.uniform();
    }

    boolean on() { return left > 0; }
    double centerKhz() { return center; }

    // The band it sweeps over (40 m unless set).
    private double bandLo = Band.LOW, bandHi = Band.HIGH;

    /** Moves the radar to another band: where it sits keeps its place in the band, without a random draw. */
    void setRange(double lo, double hi) {
        center = lo + (center - bandLo) / (bandHi - bandLo) * (hi - lo);
        bandLo = lo; bandHi = hi;
    }
    double widthKhz() { return width; }
    /** The strength now against a full-strength station, for the waterfall. */
    double level() { return on() ? level * fade : 0; }

    /** Starts a session now, for the tests. */
    void startNow() { start(); }

    private void start() {
        left = (LEN_MIN + LEN_SPREAD_MIN * r.uniform()) * 60;
        prf = PRF[r.nextInt(PRF.length)];
        period = rate / prf;
        level = Math.pow(10, Math.min(LEVEL_MAX_DB, LEVEL_DB + LEVEL_SIGMA_DB * r.gauss()) / 20);
        fadeW = 2 * Math.PI / (20 + 40 * r.uniform());
        hopNow();
    }

    private void hopNow() {
        width = 10 + 15 * r.uniform();
        center = bandLo - 5 + (bandHi - bandLo + 10) * r.uniform();
        hop = HOP_MIN_S + HOP_SPREAD_S * r.uniform();
    }

    /** How much of the radar a receiver at dialKhz hears: all of it inside its block, fading out over half a kHz. */
    double reach(double dialKhz) {
        if (!on()) return 0;
        double out = Math.abs(dialKhz - center) - width / 2;
        return out <= 0 ? 1 : Math.max(0, 1 - out / EDGE_KHZ);
    }

    /** Adds the pulses heard at dialKhz to lr (interleaved stereo). */
    void render(double[] lr, int frames, double dialKhz) {
        if (mode == OFF && left <= 0) return;
        double dt = frames / (double) rate;
        if (left <= 0) {
            if (mode == OFF) return;
            wait -= dt;
            if (wait > 0) return;
            start();
        }
        left -= dt; hop -= dt;
        if (left <= 0) { wait = -EVERY_MIN[mode] * 60 * Math.log(1 - r.uniform()); return; }
        if (hop <= 0) hopNow();
        fadePhase += fadeW * dt;
        fade = 0.55 + 0.45 * Math.cos(fadePhase);
        double g = reach(dialKhz);
        // The filtered peak of an impulse scales with the bandwidth over the sample rate, so the amplitude scales with the rate.
        double a = CAL * peak * level * fade * g * rate / 800.0 / Math.sqrt(IMPULSES);
        int len = (int) Math.max(1, PULSE_S * rate);
        for (int i = 0; i < frames; i++) {
            if ((sinceSec += 1) >= period) {
                sinceSec -= period;
                pulseLeft = len; impulsesLeft = IMPULSES; amp = a; pulses++;
            }
            if (binaural) { lr[2 * i] += late[lateAt]; late[lateAt] = 0; if (++lateAt >= late.length) lateAt = 0; }
            if (pulseLeft > 0) {
                if (impulsesLeft > 0 && r.uniform() * pulseLeft < impulsesLeft) {
                    impulsesLeft--;
                    double v = amp * (0.6 + 0.8 * r.uniform()) * (r.uniform() < 0.5 ? -1 : 1);
                    if (!binaural) { lr[2 * i] += v; lr[2 * i + 1] += v; }
                    else {
                        // From one fixed direction, a little to the right, and wide: the left ear later, quieter, and a little different each pulse.
                        int n = late.length;
                        late[(lateAt + LATE) % n] += v * (1 - Band.BIN_FAR * PAN) * (0.8 + 0.4 * wide());
                        lr[2 * i + 1] += v;
                    }
                }
                pulseLeft--;
            }
        }
    }
}
