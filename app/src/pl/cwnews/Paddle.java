package pl.cwnews;

/**
 * An iambic keyer for two paddles on the screen, with its own sidetone. No Android imports, so it is tested on a PC.
 *
 * The keyer is clocked by the samples it renders, never by a timer, so dits and dahs are exact whatever the phone's
 * threads do; touch latency only delays the start of an element. The rules follow the usual description of the two
 * modes (morsecode.world, "Keyers: Iambic and Ultimatic"; written from that description, no code copied):
 * <ul>
 * <li>Both modes alternate while both paddles are held, and remember a press of the other paddle during an element
 *   (dot and dash memory), so a dit tapped during a dah follows it.</li>
 * <li>Mode A remembers only a fresh press made during the element. Releasing a squeeze ends after the element.</li>
 * <li>Mode B also remembers the other paddle when it was already held during the element. Releasing a squeeze
 *   therefore sends one more element, the opposite of the last. As in hardware keyers (the "paddle switchpoint"),
 *   a paddle held from before counts only once one dot of the element has passed, so a finger lifted a little late
 *   from the last pad, which is common on glass, does not add an element.</li>
 * </ul>
 * Letter and word spacing are the operator's: there is no autospace.
 */
final class Paddle {
    static final int IAMBIC_B = 0, IAMBIC_A = 1;
    static final int DIT = 1, DAH = 2;
    /** Rising and falling edge of the tone, a raised cosine over 5 ms, so keying does not click. */
    static final double EDGE_S = 0.005;

    /** Gets each key-down and key-up, at the sample (counted from the start) where it happens. */
    interface Listener { void key(boolean down, long sample); }

    private final int rate;
    private volatile int mode = IAMBIC_B, dotSamples;
    private volatile boolean swap;

    // Input, written by the touch thread. A press is also counted, so a tap shorter than one audio block is not lost.
    private volatile boolean leftIn, rightIn;
    private volatile int leftPresses, rightPresses;
    private int leftSeen, rightSeen;

    private static final int IDLE = 0, MARK = 1, SPACE = 2;
    private int state = IDLE, left, last, first, elem;
    private boolean ditMem, dahMem, prevDit, prevDah;
    private long sample;
    private boolean down;

    // Sidetone.
    private double phase, ramp;

    Paddle(int rate, int wpm) { this.rate = rate; setWpm(wpm); }

    /** Element speed in words per minute (PARIS): a dit is 1.2 / wpm seconds. */
    void setWpm(int wpm) { dotSamples = (int) Math.round(1.2 / Math.max(5, Math.min(40, wpm)) * rate); }
    int dotSamples() { return dotSamples; }
    void setMode(int m) { mode = m == IAMBIC_A ? IAMBIC_A : IAMBIC_B; }
    int mode() { return mode; }
    /** Left-handed: the right paddle sends dits. */
    void setSwap(boolean s) { swap = s; }

    /** A paddle on the screen goes down or up: left (normally dits) or right (normally dahs). Any thread. */
    void press(boolean leftSide, boolean isDown) {
        if (leftSide) { if (isDown && !leftIn) leftPresses++; leftIn = isDown; }
        else { if (isDown && !rightIn) rightPresses++; rightIn = isDown; }
    }
    /** Both paddles up and nothing remembered, for when the screen goes away mid-element. */
    void releaseAll() { leftIn = rightIn = false; }

    boolean keyDown() { return down; }
    boolean idle() { return state == IDLE; }
    long sample() { return sample; }

    /** Advances one sample. Returns whether the key is down during it. */
    boolean step(Listener l) {
        boolean sw = swap;
        boolean ditIn = sw ? rightIn : leftIn, dahIn = sw ? leftIn : rightIn;
        int lp = leftPresses, rp = rightPresses;
        boolean leftNew = lp != leftSeen, rightNew = rp != rightSeen;
        leftSeen = lp; rightSeen = rp;
        boolean ditNew = sw ? rightNew : leftNew, dahNew = sw ? leftNew : rightNew;
        // A tap that went down and up between two samples still counts as held for this one.
        boolean dit = ditIn || ditNew, dah = dahIn || dahNew;
        if (ditNew && !dahIn) first = DIT; else if (dahNew && !ditIn) first = DAH;

        if (state != IDLE) remember(dit, dah, ditNew, dahNew);
        if (state == IDLE) {
            if (dit || dah || ditMem || dahMem) {
                int e;
                boolean both = (dit || ditMem) && (dah || dahMem);
                if (both) e = first == DAH ? DAH : DIT;
                else e = dit || ditMem ? DIT : DAH;
                start(e, l);
                // Both paddles at the start of a squeeze: the other one is a press during this element.
                if (both) { if (e == DIT) dahMem = true; else ditMem = true; }
            }
        } else if (--left <= 0) {
            if (state == MARK) {
                state = SPACE; left = dotSamples;
                setDown(false, l);
            } else {
                int e = next(dit, dah);
                if (e == 0) state = IDLE; else start(e, l);
            }
        }
        prevDit = dit; prevDah = dah;
        sample++;
        return down;
    }

    /**
     * A press during an element or the space after it is remembered. The other paddle: a fresh press in both modes,
     * and in mode B also one held from before. The same paddle: only a fresh press (released and pressed again), so
     * a quick second dit is not lost when it is let go before the space ends.
     */
    private void remember(boolean dit, boolean dah, boolean ditNew, boolean dahNew) {
        boolean b = mode == IAMBIC_B;
        boolean ditFresh = ditNew || (dit && !prevDit), dahFresh = dahNew || (dah && !prevDah);
        // The switchpoint: a paddle held from before is armed one dot into the element (always in the space after it).
        boolean armed = state == SPACE || elem - left >= dotSamples;
        if (ditFresh || (b && armed && last == DAH && dit)) ditMem = true;
        if (dahFresh || (b && armed && last == DIT && dah)) dahMem = true;
    }

    private int next(boolean dit, boolean dah) {
        int opp = last == DIT ? DAH : DIT;
        boolean oppHeld = opp == DIT ? dit : dah, oppMem = opp == DIT ? ditMem : dahMem;
        boolean sameHeld = last == DIT ? dit : dah, sameMem = last == DIT ? ditMem : dahMem;
        if (oppHeld || oppMem) return opp;
        if (sameHeld || sameMem) return last;
        return 0;
    }

    private void start(int e, Listener l) {
        last = e;
        if (e == DIT) ditMem = false; else dahMem = false;
        // Mode A starts each element with empty memories: only a fresh press during it counts.
        if (mode == IAMBIC_A) { ditMem = false; dahMem = false; }
        state = MARK; left = elem = e == DIT ? dotSamples : 3 * dotSamples;
        setDown(true, l);
    }

    private void setDown(boolean d, Listener l) {
        if (d == down) return;
        down = d;
        if (l != null) l.key(d, sample);
    }

    /**
     * Renders mono sidetone: frames samples at pitch hz and peak gain, with the keyer running inside the loop.
     * The edges are raised cosines of EDGE_S, so the tone starts and stops without a click.
     */
    void render(float[] out, int frames, double hz, double gain, Listener l) { render(out, frames, hz, gain, l, null); }

    /** As above; with a sounder, its relay clicks under the tone. */
    void render(float[] out, int frames, double hz, double gain, Listener l, Sounder snd) {
        double rampStep = 1 / (EDGE_S * rate), ph = 2 * Math.PI * hz / rate;
        for (int i = 0; i < frames; i++) {
            boolean k = step(l);
            ramp = k ? Math.min(1, ramp + rampStep) : Math.max(0, ramp - rampStep);
            double env = 0.5 - 0.5 * Math.cos(Math.PI * ramp);
            out[i] = (float) (gain * (env * Math.sin(phase) + (snd != null ? Sounder.MIX * snd.step(k) : 0)));
            phase += ph;
            if (phase > 2 * Math.PI) phase -= 2 * Math.PI;
        }
    }
}
