package pl.cwnews;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A rare DX station working split: it sends on its own frequency and listens up 1 to 2 kHz, where its callers are.
 * It listens near the station it worked last and moves a little after each contact. To work it, the user listens up,
 * finds where it worked its last station, puts their transmit frequency there (split), and calls. On its own
 * frequency it hears nobody, and someone sends UP. Operator 0 is the DX; the rest are its callers. Pure Java.
 */
final class Dx implements Crowd {
    static final double UP_LO = 1.0, UP_HI = 2.0;
    /** How near the DX's listening frequency the user must call (kHz), and how near its own a call counts as on its frequency. */
    static final double PICK_KHZ = 0.12, OWN_KHZ = 0.3;
    private static final Pattern REPORT = Pattern.compile("[1-5][1-9N][1-9N]");
    // Rare places: a prefix, and how to read it.
    private static final String[] PREFIX = {"3B8", "VP8", "ZD7", "FO", "T32", "A35", "5R8", "VK9N", "ZL7", "KH8", "3D2", "J5", "TJ", "FT5", "VP6", "E51", "XX9", "S79"};

    private static final int CALLING = 0, PICKED = 1, REPLY = 2, THANKS = 3, PARTIAL = 4, USER = 5, USER_PARTIAL = 6, GONE = 7;

    private static final class Ev {
        final double at; final int who; final String text; final double khz;
        Ev(double at, int who, String text, double khz) { this.at = at; this.who = who; this.text = text; this.khz = khz; }
    }

    private final Dsp.Rng r;
    private final Qso.Gen g;
    private final double base;
    final String dxCall;
    private final List<Qso.Op> ops = new ArrayList<>();
    private final List<Double> at = new ArrayList<>();      // where each caller calls now
    private final List<Boolean> done = new ArrayList<>();   // worked already
    private final List<Double> speed = new ArrayList<>();
    private final List<Ev> evs = new ArrayList<>();
    private double t, listen, lastWorked, endAt, lastUserCall = -99, waitSince, roundT;
    private int phase = CALLING, sending, picked = -1, contacts, step = 1;
    private final List<Integer> calledThisRound = new ArrayList<>(), pending = new ArrayList<>();
    // The user.
    private Profile me;
    private double userTx = Double.NaN;
    private int tries, userOvers, repeats;
    private boolean worked, gaveUp, police, userDone, cameBack;
    private String fromMe = "";
    private int onOwn, outside;

    /** A DX on baseKhz with a pile of callers, on the air for lifeS seconds. */
    Dx(Dsp.Rng r, Qso.Scene scene, double baseKhz, double lifeS) {
        this.r = r; this.base = baseKhz; this.endAt = lifeS;
        g = new Qso.Gen(r, scene, null, new ArrayList<Qso.Tx>());
        String p = PREFIX[r.nextInt(PREFIX.length)];
        String suf = "" + (char) ('A' + r.nextInt(26)) + (r.chance(0.6) ? "" + (char) ('A' + r.nextInt(26)) : "");
        dxCall = Character.isDigit(p.charAt(p.length() - 1)) ? p + suf : p + (1 + r.nextInt(9)) + suf;
        Qso.Op d = g.op(Qso.TERSE);
        d.call = dxCall; d.name = "OP"; d.lossDb = 8 + 14 * r.uniform(); d.qsbDb = 4 + 5 * r.uniform(); d.key = "PADDLE"; d.chirp = false; d.rough = false; d.drift = false;
        add(d, 1.15 + 0.2 * r.uniform(), baseKhz);
        listen = base + UP_LO + 0.2 + (UP_HI - UP_LO - 0.4) * r.uniform();
        lastWorked = listen;
        int n = 8 + r.nextInt(6);
        for (int i = 0; i < n; i++) caller();
        say(0, 1.0, "CQ DE " + dxCall + " " + dxCall + " UP");
        phase = THANKS;   // after the CQ, the callers call
    }

    private int add(Qso.Op o, double sp, double khz) { ops.add(o); at.add(khz); done.add(false); speed.add(sp); return ops.size() - 1; }

    private int caller() {
        int st = g.style();
        if (st == Qso.OUTDOOR || st == Qso.NOVICE) st = Qso.CASUAL;
        Qso.Op o = g.op(st);
        o.site = null; o.ref = null;
        o.lossDb = Math.max(4, Math.min(34, o.lossDb));
        return add(o, 1.0 + 0.3 * r.uniform(), spot());
    }

    /** Where a caller calls: most near the station worked last, some anywhere in the window. */
    private double spot() {
        double f = r.chance(0.75) ? lastWorked + 0.18 * r.gauss() : base + UP_LO + (UP_HI - UP_LO) * r.uniform();
        return Math.max(base + UP_LO - 0.1, Math.min(base + UP_HI + 0.1, f));
    }

    private void say(int who, double delay, String text) { say(who, delay, text, at.get(who)); }
    private void say(int who, double delay, String text, double khz) { evs.add(new Ev(t + delay, who, text, khz)); }

    // ---- Crowd ----

    public List<Qso.Op> ops() { return ops; }
    public double khz(int who) { return at.get(who); }
    public double baseKhz() { return base; }
    public boolean gone() { return phase == GONE && evs.isEmpty() && sending == 0; }
    double listenKhz() { return listen; }
    double lastWorkedKhz() { return lastWorked; }
    int contacts() { return contacts; }

    public List<Burst> advance(double seconds) {
        t += seconds;
        List<Burst> out = new ArrayList<>();
        for (int i = 0; i < evs.size(); i++) {
            Ev e = evs.get(i);
            if (e.at > t) continue;
            evs.remove(i--);
            if (e.who < 0) { if (phase == CALLING) pickNow(); continue; }
            at.set(e.who, e.khz);
            out.add(new Burst(e.who, e.text, speed.get(e.who)));
            sending++;
        }
        // Waiting for the user after coming back to them: once more, then the DX goes on.
        if ((phase == USER || phase == USER_PARTIAL) && sending == 0 && evs.isEmpty() && t - waitSince > 6) {
            if (repeats < 1) { repeats++; waitSince = t; say(0, 0.2, phase == USER ? me.call + " 5NN" : part(me.call)); }
            else { gaveUp = true; userDone = true; phase = THANKS; say(0, 0.3, "QRZ UP"); }
        }
        return out;
    }

    public void sent(int who) {
        sending = Math.max(0, sending - 1);
        if (who == 0) dxSent();
        else callerSent(who);
    }

    private void dxSent() {
        if (phase == THANKS) {
            if (t >= endAt) { phase = GONE; say(0, 0.6, "QRT TU ALL 73 DE " + dxCall); return; }
            round();
        } else if (phase == PICKED) {
            phase = REPLY;
            say(picked, 0.25 + 0.3 * r.uniform(), g.pick("TU 5NN", "5NN TU", "R 5NN TU", "TU 599 73", "5NN 5NN TU"));
        } else if (phase == PARTIAL) {
            // Only the stations that match call again; the picked one is among them.
            pending.clear();
            String p = partOf;
            for (int i = 1; i < ops.size(); i++) if (!done.get(i) && Pileup.matches(ops.get(i).call, p) && (i == picked || r.chance(0.5))) { say(i, 0.2 + 0.4 * r.uniform(), ops.get(i).call + " " + ops.get(i).call); pending.add(i); }
            if (pending.isEmpty()) { phase = PICKED; say(0, 0.4, ops.get(picked).call + " 5NN"); }
        } else if (phase == USER || phase == USER_PARTIAL) {
            waitSince = t;
        }
    }

    private String partOf = "";

    private void callerSent(int who) {
        if (phase == REPLY && who == picked) {
            done.set(who, true);
            contacts++;
            thanks();
        } else if ((phase == CALLING || phase == PARTIAL) && pending.remove(Integer.valueOf(who)) && pending.isEmpty()) {
            if (phase == PARTIAL) { phase = PICKED; say(0, 0.4, ops.get(picked).call + " 5NN"); }
            else pickAfter(0.4 + 0.4 * r.uniform());
        }
    }

    private void thanks() {
        phase = THANKS;
        step++;
        String tu = step % 4 == 0 ? "TU " + dxCall + " UP" : step % 3 == 0 ? "TU UP" : r.chance(0.2) ? "TU UP 1-2" : "TU";
        say(0, 0.3 + 0.2 * r.uniform(), tu);
        // It listens a little higher or lower for the next one.
        listen += (r.chance(0.5) ? 1 : -1) * (0.03 + 0.1 * r.uniform());
        listen = Math.max(base + UP_LO + 0.05, Math.min(base + UP_HI - 0.05, listen));
    }

    /** The callers call at once, each at their spot, staggered; then the DX picks one. */
    private void round() {
        phase = CALLING;
        roundT = t;
        calledThisRound.clear();
        pending.clear();
        // Worked stations leave and new ones arrive.
        int left = 0;
        for (int i = 1; i < ops.size(); i++) if (!done.get(i)) left++;
        while (left < 7 + r.nextInt(5)) { caller(); left++; }
        for (int i = 1; i < ops.size(); i++) {
            if (done.get(i) || !r.chance(0.8)) continue;
            double was = at.get(i);
            boolean inWindow = was >= base + UP_LO - 0.1 && was <= base + UP_HI + 0.1;
            double f = !inWindow || r.chance(0.4) ? spot() : was;
            say(i, 0.15 + 1.1 * r.uniform() * r.uniform(), r.chance(0.75) ? ops.get(i).call : ops.get(i).call + " " + ops.get(i).call, f);
            calledThisRound.add(i);
            pending.add(i);
        }
        if (pending.isEmpty()) pickAfter(1.5);
    }

    private void pickAfter(double s) { evs.add(new Ev(t + s, -1, "", 0)); }

    /** The DX picks the station calling nearest where it listens; the user if they called there, by chance. */
    private void pickNow() {
        // The user is still sending their call: the DX listens to the end of it.
        if (me != null && !worked && lastUserCall > t) { pickAfter(lastUserCall - t + 0.3); return; }
        boolean userIn = me != null && !worked && !Double.isNaN(userTx) && lastUserCall >= roundT - 2.5 && Math.abs(userTx - listen) <= PICK_KHZ;
        int near = 0, best = -1;
        double bestD = 9;
        for (int i : calledThisRound) {
            double d = Math.abs(at.get(i) - listen) + 0.04 * r.uniform();
            if (d <= PICK_KHZ) near++;
            if (d < bestD) { bestD = d; best = i; }
        }
        if (userIn) {
            tries++;
            double p = Math.max(0.2, Math.min(0.9, 0.45 + 0.15 * tries - 0.03 * near));
            if (r.chance(p)) {
                lastWorked = userTx; listen = userTx;
                repeats = 0; cameBack = true;
                if (r.chance(0.2)) { phase = USER_PARTIAL; say(0, 0.4, part(me.call)); }
                else { phase = USER; say(0, 0.4, me.call + " " + g.pick("5NN", "5NN", "599")); }
                return;
            }
        }
        if (best < 0) { phase = THANKS; say(0, 0.3, "QRZ UP"); return; }
        picked = best;
        lastWorked = at.get(best);
        listen = lastWorked;
        if (r.chance(0.15)) {
            phase = PARTIAL;
            partOf = part(ops.get(best).call);
            say(0, 0.4, partOf);
        } else {
            phase = PICKED;
            say(0, 0.4, ops.get(best).call + " " + g.pick("5NN", "5NN", "599"));
        }
    }

    private static String part(String call) { return call.substring(0, Math.min(call.length() > 4 ? 3 : 2, call.length())) + "?"; }

    public void userOver(Heard h, double afterS, double txKhz) {
        if (me == null) return;
        userOvers++;
        String text = (h == null ? "" : h.text).toUpperCase(Locale.ROOT);
        boolean myCall = h != null && h.userCallHeard || (" " + text + " ").contains(" " + me.call + " ");
        String report = null;
        for (String w : text.split("\\s+")) if (REPORT.matcher(w).matches()) report = w;
        userTx = txKhz;
        if (phase == USER || phase == USER_PARTIAL) {
            waitSince = t + afterS;
            if (phase == USER_PARTIAL) {
                if (myCall) { phase = USER; repeats = 0; evs.add(new Ev(t + afterS + 0.4, 0, me.call + " 5NN", base)); }
                return;
            }
            if (report != null) {
                fromMe = report; worked = true; userDone = true; contacts++;
                phase = THANKS; step++;
                evs.removeIf(e -> e.who == 0);   // a repeat of your report that has not started yet
                evs.add(new Ev(t + afterS + 0.4, 0, r.chance(0.5) ? "TU UP" : "TU " + dxCall + " UP", base));
                return;
            }
            if (myCall || text.contains("AGN") || text.contains("?")) { repeats = 0; evs.add(new Ev(t + afterS + 0.4, 0, me.call + " 5NN", base)); }
            return;
        }
        if (!myCall) return;
        if (Math.abs(txKhz - base) <= OWN_KHZ) {
            // On the DX's own frequency: it does not hear you, and someone tells you where to call.
            onOwn++;
            if (!police || r.chance(0.5)) {
                police = true;
                int who = 1 + r.nextInt(ops.size() - 1);
                say(who, afterS + 0.5 + r.uniform(), g.pick("UP", "UP UP", "UP 1", "QSX UP"), base + 0.05 * r.gauss());
            }
            return;
        }
        if (worked) return;
        if (Math.abs(txKhz - listen) > PICK_KHZ) outside++;
        lastUserCall = t + afterS;
    }

    // ---- Live ----

    /** The user starts calling the DX from the contact card. A station worked before stays worked. */
    void join(Profile p) { me = p; tries = 0; if (!worked) cameBack = false; gaveUp = false; userDone = false; repeats = 0; onOwn = 0; outside = 0; if (!worked) fromMe = ""; userOvers = 0; }
    void leave() { me = null; if (phase == USER || phase == USER_PARTIAL) { phase = THANKS; say(0, 0.5, "QRZ UP"); } }
    boolean joined() { return me != null; }
    boolean worked() { return worked; }

    public String call() { return dxCall; }
    public int stage() { return userDone ? Partner.DONE : phase == USER ? Partner.EXCHANGE : Partner.CALL; }
    public boolean done() { return userDone; }
    public Qso.Tx hear(Heard h, double seconds, double offsetHz, double userWpm) { userOver(h, 0, base + offsetHz / 1000); return null; }
    public Qso.Tx silence(double seconds) { return null; }

    public String suggest() {
        if (me == null || userDone) return "";
        if (phase == USER) return "TU 5NN";
        return me.call;
    }

    public String hint() {
        if (me == null) return "";
        if (worked) return dxCall + " is in the log. It goes on with the pile-up.";
        if (gaveUp) return dxCall + " did not hear you finish and went on. Call again when it sends TU or UP.";
        if (phase == USER) return dxCall + " came back to you. Send TU and a report, such as TU 5NN.";
        if (phase == USER_PARTIAL) return dxCall + " heard part of your call. Send your call again.";
        double up = Double.isNaN(userTx) ? 0 : userTx - base;
        if (onOwn > 0 && up < OWN_KHZ) return "You called on the DX's own frequency; it listens up 1 to 2 kHz. Tune up, find the station it works, tap TX here, then come back to the DX.";
        if (outside >= 3) return "Not heard yet. It listens near the last station it worked and moves a little after each contact. Listen up again and move your TX there.";
        return dxCall + " works split, listening up 1 to 2 kHz. Tune up, find where it worked the last station, tap TX here, come back to the DX, and send your call when it sends TU or UP.";
    }

    public Heard.Expect expect() { return Heard.Expect.of(dxCall, "", "", me != null ? me : Profile.defaults()); }

    public Partner.Contact result() {
        Partner.Contact k = new Partner.Contact();
        k.call = dxCall; k.rstSent = fromMe; k.rstRcvd = cameBack ? "5NN" : "";
        k.complete = worked; k.overs = userOvers; k.power = ops.get(0).power;
        return k;
    }
}
