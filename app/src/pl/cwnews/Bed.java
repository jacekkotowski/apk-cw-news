package pl.cwnews;

/** Synthesized background sounds, scaled to an RMS level near 1 so the level setting means the same for each. */
abstract class Bed {
    static final int OFF = 0, BAND = 1, COSMIC = 2;

    abstract void fill(double[] lr, int frames);
    /** Called with the CW pitch before each block; backgrounds that sit at the pitch retune here. */
    void setTone(double hz) { }
    /** Whether the engine should cut a gap around the CW pitch so this background cannot mask it. */
    boolean notch() { return true; }

    static Bed create(int type, int rate, long seed) {
        if (type == BAND) return new Receiver(rate, seed);
        if (type == COSMIC) return new Cosmic(rate, seed);
        return null;
    }

    /**
     * What a CW receiver plays on an empty band: noise through a narrow filter centred on the pitch, short static ticks
     * that ring at that pitch, now and then a crackle of them, and an AGC that ducks after each one and recovers.
     * Follows the receiver model of WebMorseRunner (Unlicense), written again here.
     */
    static final class Receiver extends Bed {
        private static final double BANDWIDTH_HZ = 450, TICKS_PER_SECOND = 2.5, TICK_MIN = 6, TICK_SPREAD = 22;
        private static final double CRACKLE_EVERY_S = 45, CRACKLE_MIN_S = 0.15, CRACKLE_SPREAD_S = 0.4, CRACKLE_DENSITY_HZ = 220;
        private static final double AGC_REF = 3.2, AGC_POWER = 0.6, AGC_RELEASE_S = 0.35, DRIFT_EVERY_S = 2.5, DRIFT_DB = 1.5;
        private static final double SCALE = 8.2;
        private final int rate;
        private final Dsp.Rng rng;
        private final Dsp.Biquad[][] bp = new Dsp.Biquad[2][2];
        private final double[] env = new double[2];
        private final double releaseKeep, driftSmooth;
        private double tone = -1, crackleLeft, driftTarget = 1, drift = 1, nextDrift;
        private int driftTick;

        Receiver(int rate, long seed) {
            this.rate = rate; rng = new Dsp.Rng(seed);
            for (int c = 0; c < 2; c++) for (int k = 0; k < 2; k++) bp[c][k] = new Dsp.Biquad();
            releaseKeep = Math.exp(-1 / (AGC_RELEASE_S * rate));
            driftSmooth = 1 - Math.exp(-1 / (1.0 * rate));
            setTone(600);
        }

        @Override boolean notch() { return false; }

        @Override void setTone(double hz) {
            if (hz == tone) return;
            tone = hz;
            for (int c = 0; c < 2; c++) for (int k = 0; k < 2; k++) bp[c][k].bandpass(hz, hz / BANDWIDTH_HZ, rate);
        }

        @Override void fill(double[] lr, int frames) {
            double tickChance = TICKS_PER_SECOND / rate, crackleChance = 1.0 / (CRACKLE_EVERY_S * rate), denseChance = CRACKLE_DENSITY_HZ / rate;
            for (int i = 0; i < frames; i++) {
                if (driftTick++ >= DRIFT_EVERY_S * rate) {
                    driftTick = 0;
                    driftTarget = Math.pow(10, DRIFT_DB * (2 * rng.uniform() - 1) / 20);
                }
                drift += driftSmooth * 0.3 * (driftTarget - drift);
                double spark = 0;
                if (rng.uniform() < tickChance) spark = (TICK_MIN + TICK_SPREAD * rng.uniform() * rng.uniform()) * (rng.uniform() < 0.5 ? -1 : 1);
                if (crackleLeft <= 0 && rng.uniform() < crackleChance) crackleLeft = (CRACKLE_MIN_S + CRACKLE_SPREAD_S * rng.uniform()) * rate;
                if (crackleLeft > 0) {
                    crackleLeft--;
                    if (rng.uniform() < denseChance) spark += (3 + 8 * rng.uniform()) * (rng.uniform() < 0.5 ? -1 : 1);
                }
                for (int c = 0; c < 2; c++) {
                    double x = rng.gauss() * drift + (c == 0 ? spark : spark * (0.5 + 0.5 * rng.uniform()));
                    double y = bp[c][1].step(bp[c][0].step(x));
                    env[c] = Math.max(Math.abs(y), env[c] * releaseKeep);
                    double g = env[c] > AGC_REF ? Math.pow(AGC_REF / env[c], AGC_POWER) : 1;
                    lr[2 * i + c] = SCALE * y * g;
                }
            }
        }
    }

    /**
     * Space as a radio hears it, calm and soft, nearly all of it where a phone speaker plays:
     * - the galactic hiss, breathing slowly as the Milky Way rises and sets;
     * - Jupiter's L-bursts: soft swells like surf on a far shore, every few seconds;
     * - whistlers: lightning half a world away, its click drawn out along the Earth's magnetic field into a tone that
     *   falls from about 6 kHz to 1 kHz, often with a fainter, slower echo from the other hemisphere;
     * - now and then a dawn chorus: rising chirps like birds at first light;
     * - rarely a solar burst, a hush that sweeps down from high to low;
     * - under it all a low drone that drifts, for headphones.
     */
    static final class Cosmic extends Bed {
        private static final double[] DRONE_HZ = {55, 110.3, 164.6, 220.5};
        private static final double[] DRONE_LEVEL = {0.45, 0.4, 0.22, 0.14};
        private static final double HISS = 0.55, SURF = 2.5, WHISTLER = 0.15, CHIRP = 0.07, SOLAR = 1.6, DRONE = 0.22, SCALE = 5.4, CEIL = 7;
        private final int rate;
        private final Dsp.Rng rng;
        private final Dsp.Biquad[] hissHp = new Dsp.Biquad[2], hissLp = new Dsp.Biquad[2], surfBp = new Dsp.Biquad[2], solarBp = new Dsp.Biquad[2];
        private final double[] phase = new double[DRONE_HZ.length], drift = new double[DRONE_HZ.length], driftPhase = new double[DRONE_HZ.length];
        private double breath, breathStep;
        // Surf: samples left and length of the swell, its pan, its strength and centre.
        private double surfLeft, surfLen, surfWait, surfPan, surfAmp, surfHz;
        // Whistlers: up to four voices (a whistler and its echo, twice); t is the time since it started, in s.
        private final double[] wT = new double[4], wD = new double[4], wT0 = new double[4], wLo = new double[4], wAmp = new double[4], wPan = new double[4], wPh = new double[4];
        private final boolean[] wOn = new boolean[4];
        private double whistlerWait, echoWait = -1, echoD, echoPan;
        // The dawn chorus: an episode of chirps, each a voice rising in pitch.
        private double chorusLeft, chorusLen, chorusWait;
        private final double[] cT = new double[4], cLen = new double[4], cF = new double[4], cRise = new double[4], cPan = new double[4], cPh = new double[4];
        private final boolean[] cOn = new boolean[4];
        // A solar burst: time since it started and its length, in s.
        private double solarT = -1, solarLen, solarWait, solarPan;
        private int tick;

        Cosmic(int rate, long seed) {
            this.rate = rate; rng = new Dsp.Rng(seed);
            for (int c = 0; c < 2; c++) {
                hissHp[c] = new Dsp.Biquad().highpass(250, 0.7, rate);
                hissLp[c] = new Dsp.Biquad().lowpass(Math.min(2000, 0.4 * rate), 0.7, rate);
                surfBp[c] = new Dsp.Biquad().bandpass(700, 1.2, rate);
                solarBp[c] = new Dsp.Biquad().bandpass(2000, 2, rate);
            }
            for (int k = 0; k < phase.length; k++) {
                phase[k] = 2 * Math.PI * rng.uniform();
                driftPhase[k] = 2 * Math.PI * rng.uniform();
                drift[k] = 2 * Math.PI / ((25 + 40 * rng.uniform()) * rate);
            }
            breath = 2 * Math.PI * rng.uniform();
            breathStep = 2 * Math.PI / ((50 + 30 * rng.uniform()) * rate);
            surfWait = (1 + 4 * rng.uniform()) * rate;
            whistlerWait = (4 + 12 * rng.uniform()) * rate;
            chorusWait = (60 + 120 * rng.uniform()) * rate;
            solarWait = (40 + 80 * rng.uniform()) * rate;
        }

        private void startWhistler(double d, double fHi, double amp, double pan) {
            for (int v = 0; v < 4; v++) if (!wOn[v]) {
                wOn[v] = true; wT[v] = 0; wD[v] = d; wT0[v] = d / Math.sqrt(fHi); wLo[v] = 700 + 300 * rng.uniform();
                wAmp[v] = amp; wPan[v] = pan; wPh[v] = 0;
                return;
            }
        }

        private static double gainL(double pan) { return Math.cos((pan + 1) * Math.PI / 4) * Math.sqrt(2); }
        private static double gainR(double pan) { return Math.sin((pan + 1) * Math.PI / 4) * Math.sqrt(2); }

        @Override void fill(double[] lr, int frames) {
            double dt = 1.0 / rate, nyq = 0.42 * rate;
            for (int i = 0; i < frames; i++) {
                // The events start and their filters move every 32 samples.
                if ((tick++ & 31) == 0) {
                    if (surfLeft <= 0 && (surfWait -= 32) <= 0) {
                        surfLen = surfLeft = (3 + 3 * rng.uniform()) * rate; surfPan = 1.2 * rng.uniform() - 0.6;
                        surfAmp = 0.4 + 0.6 * rng.uniform(); surfHz = 600 + 350 * rng.uniform(); surfWait = (4 + 10 * rng.uniform()) * rate;
                    }
                    if (surfLeft > 0) { double f = surfHz * (1 - 0.25 * (1 - surfLeft / surfLen)); for (int c = 0; c < 2; c++) surfBp[c].bandpass(f, 1.2, rate); }
                    if ((whistlerWait -= 32) <= 0) {
                        double dur = 0.9 + 0.9 * rng.uniform(), fHi = Math.min(nyq, 4500 + 2000 * rng.uniform()), fLo = 850;
                        double d = dur / (1 / Math.sqrt(fLo) - 1 / Math.sqrt(fHi)), pan = 1.4 * rng.uniform() - 0.7;
                        startWhistler(d, fHi, 0.6 + 0.4 * rng.uniform(), pan);
                        if (rng.uniform() < 0.6) { echoWait = (0.6 + 0.6 * rng.uniform()) * rate; echoD = 2 * d; echoPan = -0.6 * pan; }
                        whistlerWait = (rng.uniform() < 0.3 ? 1.5 + 2 * rng.uniform() : 15 + 35 * rng.uniform()) * rate;
                    }
                    if (echoWait > 0 && (echoWait -= 32) <= 0) { startWhistler(echoD, Math.min(nyq, 5000), 0.35, echoPan); echoWait = -1; }
                    if (chorusLeft <= 0 && (chorusWait -= 32) <= 0) { chorusLen = chorusLeft = (20 + 20 * rng.uniform()) * rate; chorusWait = (150 + 150 * rng.uniform()) * rate; }
                    if (chorusLeft > 0) {
                        double e = Math.sin(Math.PI * (1 - chorusLeft / chorusLen));
                        if (rng.uniform() < 3.0 * 32 / rate * e) for (int v = 0; v < 4; v++) if (!cOn[v]) {
                            cOn[v] = true; cT[v] = 0; cLen[v] = 0.15 + 0.3 * rng.uniform(); cF[v] = 1300 + 900 * rng.uniform();
                            cRise[v] = 1.3 + 0.5 * rng.uniform(); cPan[v] = 1.6 * rng.uniform() - 0.8; cPh[v] = 0; break;
                        }
                    }
                    if (solarT < 0 && (solarWait -= 32) <= 0) { solarT = 0; solarLen = 1.5 + 1.5 * rng.uniform(); solarPan = rng.uniform() - 0.5; solarWait = (90 + 150 * rng.uniform()) * rate; }
                    if (solarT >= 0) { double f = Math.min(nyq, 3000) * Math.pow(300 / 3000.0, Math.min(1, solarT / solarLen)); for (int c = 0; c < 2; c++) solarBp[c].bandpass(f, 2, rate); }
                }
                double drone = 0;
                for (int k = 0; k < phase.length; k++) {
                    driftPhase[k] += drift[k];
                    if (driftPhase[k] > 2 * Math.PI) driftPhase[k] -= 2 * Math.PI;
                    double hz = DRONE_HZ[k] * (1 + 6 * Math.sin(driftPhase[k]) * 0.000578);
                    phase[k] += 2 * Math.PI * hz / rate;
                    if (phase[k] > 2 * Math.PI) phase[k] -= 2 * Math.PI;
                    drone += DRONE_LEVEL[k] * Math.sin(phase[k]);
                }
                breath += breathStep;
                if (breath > 2 * Math.PI) breath -= 2 * Math.PI;
                double hissLevel = HISS * (0.75 + 0.25 * Math.sin(breath));
                // Surf: a sine-squared swell of band-passed noise.
                double surfEnv = 0;
                if (surfLeft > 0) { double x = Math.sin(Math.PI * (1 - surfLeft / surfLen)); surfEnv = SURF * surfAmp * x * x; surfLeft--; }
                // Tones: the whistlers and the chirps, each panned.
                double tl = 0, tr = 0;
                for (int v = 0; v < 4; v++) if (wOn[v]) {
                    double t = wT[v] += dt, f = wD[v] * wD[v] / ((t + wT0[v]) * (t + wT0[v]));
                    if (f < wLo[v]) { wOn[v] = false; continue; }
                    double fade = Math.min(1, t / 0.03) * Math.min(1, (f - wLo[v]) / (0.5 * wLo[v]));
                    wPh[v] += 2 * Math.PI * f * dt;
                    if (wPh[v] > 2 * Math.PI) wPh[v] -= 2 * Math.PI;
                    double y = WHISTLER * wAmp[v] * fade * Math.sin(wPh[v]);
                    tl += y * gainL(wPan[v]); tr += y * gainR(wPan[v]);
                }
                for (int v = 0; v < 4; v++) if (cOn[v]) {
                    double t = cT[v] += dt;
                    if (t >= cLen[v]) { cOn[v] = false; continue; }
                    double u = t / cLen[v], f = cF[v] * (1 + (cRise[v] - 1) * u), e = Math.sin(Math.PI * u);
                    cPh[v] += 2 * Math.PI * f * dt;
                    if (cPh[v] > 2 * Math.PI) cPh[v] -= 2 * Math.PI;
                    double y = CHIRP * e * e * Math.sin(cPh[v]);
                    tl += y * gainL(cPan[v]); tr += y * gainR(cPan[v]);
                }
                double solarEnv = 0;
                if (solarT >= 0) {
                    double t = solarT += dt;
                    solarEnv = SOLAR * Math.min(1, t / 0.2) * Math.exp(-2.5 * Math.max(0, t - 0.2) / solarLen);
                    if (t > 2 * solarLen) solarT = -1;
                }
                for (int c = 0; c < 2; c++) {
                    double hiss = hissLp[c].step(hissHp[c].step(rng.gauss()));
                    double surf = surfBp[c].step(rng.gauss()) * surfEnv * (c == 0 ? gainL(surfPan) : gainR(surfPan));
                    double solar = solarBp[c].step(rng.gauss()) * solarEnv * (c == 0 ? gainL(solarPan) : gainR(solarPan));
                    // Scaled so that what a phone speaker plays is as loud as the ionosphere's; the rare peak is rounded off.
                    lr[2 * i + c] = CEIL * Math.tanh(SCALE * (hissLevel * hiss + surf + solar + DRONE * drone + (c == 0 ? tl : tr)) / CEIL);
                }
            }
        }
    }
}
