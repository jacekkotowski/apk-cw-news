package pl.cwnews;

/**
 * Relay clicks under the tone, for fun: a sharp clack when the key closes (the armature strikes the anvil) and a
 * lighter, higher clack when it opens (it flies back to its stop). The tone still plays, so lengths are heard; the
 * clicks are mixed in at MIX of its level. Each clack is a short
 * burst of noise that rings through a few resonances, synthesised here like the backgrounds in Bed, so there are no
 * audio files. Mono; the down clack peaks near DOWN_PEAK and the up clack near UP_PEAK. No Android imports.
 */
final class Sounder {
    static final double DOWN_PEAK = 0.9, UP_PEAK = 0.45;
    /** The clicks' level against the tone they go with. */
    static final double MIX = 0.3;
    /** Resonances in Hz, their Q and their share of the sound: the strike has a low knock under it, the return is thinner. */
    private static final double[] DOWN_HZ = {150, 850, 2000}, DOWN_Q = {2, 4.5, 7}, DOWN_MIX = {0.55, 1, 0.7};
    private static final double[] UP_HZ = {2600, 5200}, UP_Q = {5, 8}, UP_MIX = {0.8, 0.55};
    /**
     * What sets them ringing: an impulse (the strike), so each clack is as loud as the last, and a burst of noise under
     * it that dies away this fast, in seconds, so no two are quite the same.
     */
    private static final double DOWN_TAU_S = 0.0012, UP_TAU_S = 0.0008, NOISE = 0.08;
    /** Each clack is a little different: resonances within this share, level within this share. */
    private static final double VARY_HZ = 0.03, VARY_LEVEL = 0.1;

    private final int rate;
    private Dsp.Rng rng;
    private final Dsp.Biquad[] down = new Dsp.Biquad[DOWN_HZ.length], up = new Dsp.Biquad[UP_HZ.length];
    private final double downKeep, upKeep;
    private final int downLen, upLen;
    private double downScale = 1, upScale = 1, downLevel, upLevel, downEnv, upEnv, bright = 1;
    private int downLeft, upLeft, quiet;
    private boolean last;

    Sounder(int rate, long seed) {
        this.rate = rate;
        for (int i = 0; i < down.length; i++) down[i] = new Dsp.Biquad();
        for (int i = 0; i < up.length; i++) up[i] = new Dsp.Biquad();
        downKeep = Math.exp(-1 / (DOWN_TAU_S * rate)); upKeep = Math.exp(-1 / (UP_TAU_S * rate));
        downLen = (int) (8 * DOWN_TAU_S * rate) + 1; upLen = (int) (8 * UP_TAU_S * rate) + 1;
        // Measure one clack of each kind and scale them to their peaks, so the level does not depend on the sample rate.
        rng = new Dsp.Rng(0x50C0DE);
        downScale = DOWN_PEAK / peak(true); upScale = UP_PEAK / peak(false);
        rng = new Dsp.Rng(seed);
        reset();
    }

    /** The peak of one clack: a key going down, or (from a key that was down) going up. */
    private double peak(boolean d) {
        reset();
        last = !d;
        double p = 0;
        for (int i = 0; i < rate / 20; i++) p = Math.max(p, Math.abs(step(d, true)));
        return p;
    }

    private void reset() {
        for (Dsp.Biquad b : down) b.reset();
        for (Dsp.Biquad b : up) b.reset();
        downLeft = upLeft = 0; downEnv = upEnv = 0; quiet = rate; last = false;
    }

    /** Different sounders on one line sound a little different: 1 is the usual sounder; 0.8 duller, 1.25 brighter. */
    void setBright(double b) { bright = Math.max(0.6, Math.min(1.6, b)); }

    /** Whether a clack is still ringing. */
    boolean ringing() { return quiet < rate / 20; }

    /** One sample, given whether the key is down now. A change of the key makes a clack. */
    double step(boolean keyDown) { return step(keyDown, false); }

    private double step(boolean keyDown, boolean measuring) {
        if (keyDown != last) {
            last = keyDown;
            double v = measuring ? 1 : 1 + VARY_LEVEL * (2 * rng.uniform() - 1), f = bright * (measuring ? 1 : 1 + VARY_HZ * (2 * rng.uniform() - 1));
            if (keyDown) { downLeft = downLen; downEnv = 1; downLevel = v; for (int i = 0; i < down.length; i++) down[i].bandpass(Math.min(0.45 * rate, DOWN_HZ[i] * f), DOWN_Q[i], rate); }
            else { upLeft = upLen; upEnv = 1; upLevel = v; for (int i = 0; i < up.length; i++) up[i].bandpass(Math.min(0.45 * rate, UP_HZ[i] * f), UP_Q[i], rate); }
            quiet = 0;
        }
        if (quiet >= rate / 20) return 0;   // nothing ringing: silence, and no work
        quiet++;
        double xd = 0, xu = 0;
        if (downLeft > 0) { xd = (downLeft == downLen ? 1 : 0) + NOISE * downEnv * (2 * rng.uniform() - 1); downEnv *= downKeep; downLeft--; }
        if (upLeft > 0) { xu = (upLeft == upLen ? 1 : 0) + NOISE * upEnv * (2 * rng.uniform() - 1); upEnv *= upKeep; upLeft--; }
        double d = 0, u = 0;
        for (int i = 0; i < down.length; i++) d += DOWN_MIX[i] * down[i].step(xd);
        for (int i = 0; i < up.length; i++) u += UP_MIX[i] * up[i].step(xu);
        return downScale * downLevel * d + upScale * upLevel * u;
    }
}
