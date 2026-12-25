package pl.cwnews;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * You are the DX: a park or summit activator, or a rare call, and a pile of stations calls you on your frequency,
 * on top of each other, with their own strengths, speeds and small offsets. You pick one out with their call (or a
 * part of it with a question mark, such as SP? or ?ZN), give a report, get theirs, and send TU; the next ones call.
 * Send QRT to end. Each finished contact goes to the log. Pure Java.
 */
final class Pileup implements Crowd {
    static final int PARK = 0, SUMMIT = 1, DX = 2;
    static final String[] KIND = {"park", "summit", "dx"};
    private static final Pattern REPORT = Pattern.compile("[1-5][1-9N][1-9N]");
    private static final Pattern CALLISH = Pattern.compile("[A-Z0-9/]*[0-9][A-Z0-9/]*");
    /** Seconds of quiet after the callers stop before some of them call again, and how often they do. */
    static final double AGAIN_S = 3.5;
    static final int AGAIN_MAX = 4;

    private static final int WAITING = 0, WORKING = 1, NEED_RPT = 2, CORRECTED = 3, DONE = 4;

    private final class Caller {
        final int id;
        final Qso.Op op;
        final double offKhz, speed;
        final String rpt;
        int state = WAITING, overs, misses;
        boolean active = true, logged;
        String fromMe = "", last = "";
        Caller(int id, Qso.Op op, double offKhz, double speed, String rpt) { this.id = id; this.op = op; this.offKhz = offKhz; this.speed = speed; this.rpt = rpt; }
    }

    private static final class Ev {
        final double at; final int who; final String text;
        Ev(double at, int who, String text) { this.at = at; this.who = who; this.text = text; }
    }

    final int kind;
    private final Dsp.Rng r;
    private final Qso.Gen g;
    private final Profile me;
    private final double base;
    private final List<Qso.Op> ops = new ArrayList<>();
    private final List<Caller> callers = new ArrayList<>();
    private final List<Ev> evs = new ArrayList<>();
    private final List<Partner.Contact> logged = new ArrayList<>();
    private double t, lastActivity;
    private int sending, again, worked, userOvers, joined;
    private Caller cur;
    private boolean closed, started;
    private final int maxCallers;
    /** The calls heard in the last round, loudest first, for the suggestion. */
    private final List<Caller> heard = new ArrayList<>();

    /** A pile-up on baseKhz, the user's frequency, for the user's CQ as a park or summit activator or a rare call. */
    Pileup(Dsp.Rng r, Qso.Scene scene, Profile me, int kind, double baseKhz) {
        this.r = r; this.me = me; this.kind = Math.max(PARK, Math.min(DX, kind)); this.base = baseKhz;
        g = new Qso.Gen(r, scene, null, new ArrayList<Qso.Tx>());
        maxCallers = this.kind == DX ? 40 : this.kind == PARK ? 24 : 14;
        int n = this.kind == DX ? 6 + r.nextInt(5) : this.kind == PARK ? 3 + r.nextInt(4) : 2 + r.nextInt(3);
        for (int i = 0; i < n; i++) join();
    }

    /** The user's CQ, as the app keys it to start the pile-up. */
    String cqText() {
        String c = me.call;
        if (kind == PARK) return "CQ POTA CQ POTA DE " + c + " " + c + " K";
        if (kind == SUMMIT) return "CQ SOTA CQ SOTA DE " + c + " " + c + " K";
        return "CQ CQ DE " + c + " " + c + " K";
    }

    /** The callers start after the user's CQ, which takes afterS seconds; with afterS below 0 they wait for the user to send it. */
    void start(double afterS) { if (afterS < 0) return; started = true; lastActivity = t; round(t + afterS + 0.3, 1.0); }   // after a CQ everyone calls at once
    /** Whether the user has still to send their CQ. */
    boolean waitingCq() { return !started && !closed; }

    private Caller join() {
        if (callers.size() >= maxCallers) return null;
        Qso.Op o;
        // In a park pile-up some callers are in parks themselves (park to park); on a summit some are on summits.
        if (kind != DX && r.chance(0.12)) {
            o = g.op(Qso.OUTDOOR);
            if (o.site == null || o.site.equals("FIELD") || (kind == PARK) != o.site.equals("POTA")) { o.site = null; o.ref = null; }
        } else {
            int st = g.style();
            if (st == Qso.OUTDOOR || st == Qso.NOVICE) st = Qso.CASUAL;
            o = g.op(st);
            o.site = null; o.ref = null;
        }
        o.lossDb = Math.max(3, Math.min(32, o.lossDb));
        double off = Math.max(-0.4, Math.min(0.4, r.gauss() * 0.13));
        double sp = kind == DX ? 1.0 + 0.35 * r.uniform() : 0.85 + 0.4 * r.uniform();
        String rpt = kind == DX || r.chance(0.6) ? "5NN" : r.chance(0.5) ? "579" : r.chance(0.5) ? "559" : "599";
        Caller c = new Caller(ops.size(), o, off, sp, rpt);
        ops.add(o);
        callers.add(c);
        joined++;
        return c;
    }

    // ---- Crowd ----

    public List<Qso.Op> ops() { return ops; }
    public double khz(int who) { return base + callers.get(who).offKhz; }
    public double baseKhz() { return base; }
    public boolean gone() { return closed && evs.isEmpty() && sending == 0; }

    public List<Burst> advance(double seconds) {
        t += seconds;
        List<Burst> out = new ArrayList<>();
        for (int i = 0; i < evs.size(); i++) {
            Ev e = evs.get(i);
            if (e.at > t) continue;
            evs.remove(i--);
            Caller c = callers.get(e.who);
            c.last = e.text;
            out.add(new Burst(e.who, e.text, c.speed));
            sending++;
        }
        if (!started || closed || sending > 0 || !evs.isEmpty()) return out;
        double quiet = t - lastActivity;
        // Nobody picked yet: some call again after a few seconds, a few times.
        if ((cur == null || cur.state == DONE) && again < AGAIN_MAX && quiet > AGAIN_S + again) {
            again++;
            round(t + 0.2, 0.55);
        } else if (cur != null && cur.state != DONE && quiet > 9 && cur.misses == 0) {
            // The station being worked sends its last over again once, then waits.
            cur.misses++;
            if (!cur.last.isEmpty()) say(cur, t + 0.3, cur.last);
        } else if (cur != null && cur.state != DONE && quiet > 20 && again < AGAIN_MAX) {
            again++;
            round(t + 0.2, 0.5);
        }
        return out;
    }

    public void sent(int who) { sending = Math.max(0, sending - 1); lastActivity = t; }

    /** Everyone still waiting may call, each with chance p, staggered after at. A newcomer or two may join. */
    private void round(double at, double p) {
        heard.clear();
        if (closed) return;
        // The spot brings new callers, more when the pile has thinned out.
        if (r.chance(kind == DX ? 0.6 : 0.35) || waiting() < 2 && r.chance(0.7)) join();
        if (kind == DX && r.chance(0.3)) join();
        for (Caller c : callers) {
            if (!c.active || c.state == DONE || c == cur && cur.state != DONE) continue;
            if (!r.chance(p)) continue;
            String txt = r.chance(0.65) ? c.op.call : c.op.call + " " + c.op.call;
            say(c, at + 1.2 * r.uniform() * r.uniform() + 0.1 * r.uniform(), txt);
            heard.add(c);
        }
        heard.sort((a, b) -> Double.compare(a.op.lossDb, b.op.lossDb));
    }

    private void say(Caller c, double at, String text) { evs.add(new Ev(at, c.id, text)); }

    public void userOver(Heard h, double afterS, double txKhz) {
        if (closed) return;
        userOvers++;
        if (!started) {
            // The user's own CQ (or a QRZ?) opens the pile-up; before it nobody calls.
            String up = " " + (h == null ? "" : h.text).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9/? ]", " ") + " ";
            if (up.contains(" CQ ") || up.contains(" QRZ")) start(Math.max(0, afterS));
            return;
        }
        again = 0;
        lastActivity = t + afterS;
        double at = t + afterS + 0.3 + 0.5 * r.uniform();
        // Callers that have not started yet hold back while the user sends.
        evs.clear();
        String text = (h == null ? "" : h.text).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9/? ]", " ").trim();
        String[] tok = text.isEmpty() ? new String[0] : text.split("\\s+");
        String report = null;
        boolean tu = false, agn = false, qrt = false;
        List<String> partials = new ArrayList<>(), calls = new ArrayList<>();
        for (String w : tok) {
            if (w.equals("QRT")) qrt = true;
            else if (REPORT.matcher(w).matches()) report = w;
            else if (w.equals("TU") || w.equals("73") || w.equals("QRZ") || w.equals("QRZ?") || w.equals("CQ") || w.equals("TNX") || w.equals("GL")) tu = true;
            else if (w.equals("?") || w.equals("AGN") || w.equals("AGN?") || w.equals("RPT")) agn = true;
            else if (w.indexOf('?') >= 0 && w.length() >= 3) partials.add(w);
            else if (w.length() >= 3 && CALLISH.matcher(w).matches() && !w.equals(me.call)) calls.add(w);
        }
        if (qrt) { qrtNow(at); return; }
        Caller exact = null, near = null;
        double bestNear = 9;
        for (String w : calls) {
            for (Caller c : callers) {
                if (!c.active || c.state == DONE) continue;
                if (c.op.call.equals(w)) { exact = c; break; }
                double d = Heard.cost(w, c.op.call);
                if (w.length() >= 4 && d <= 1 && d < bestNear) { bestNear = d; near = c; }
            }
            if (exact != null) break;
        }
        if (exact != null) {
            work(exact, report, at);
            return;
        }
        if (near != null) {
            switchTo(near);
            near.state = CORRECTED;
            if (report != null) near.fromMe = report;
            say(near, at, r.chance(0.5) ? near.op.call + " " + near.op.call : "DE " + near.op.call + " " + near.op.call);
            return;
        }
        if (!partials.isEmpty()) {
            List<Caller> m = new ArrayList<>();
            for (String p : partials) for (Caller c : callers) if (c.active && c.state != DONE && matches(c.op.call, p) && !m.contains(c)) m.add(c);
            closeIfDone();
            heard.clear();
            for (Caller c : m) { say(c, at + 0.6 * r.uniform(), c.op.call + " " + c.op.call); heard.add(c); }
            // Now and then someone who does not match calls anyway.
            if (r.chance(0.12)) for (Caller c : callers) if (c.active && c.state != DONE && !m.contains(c)) { say(c, at + 0.4 * r.uniform(), c.op.call); break; }
            return;
        }
        if (cur != null && cur.state != DONE) {
            Caller c = cur;
            if (report != null && (c.state == NEED_RPT || c.state == CORRECTED || c.state == WORKING)) {
                c.fromMe = report;
                c.overs++;
                if (c.state == NEED_RPT) finish(c, at, g.pick("TU", "TU 73", "R TU 73", "TNX 73"));
                else finish(c, at, withReport(c));
                return;
            }
            if (agn) { c.overs++; say(c, at, c.last.isEmpty() ? c.op.call : c.last); return; }
            if (tu) { cur = null; round(at, 0.9); return; }
            c.overs++;
            say(c, at, "AGN?");
            return;
        }
        cur = null;
        round(at, agn ? 0.8 : 0.9);
    }

    /** A partial call: SP? matches the start, ?ZN the end, and S?2 or a bare piece anywhere. */
    static boolean matches(String call, String p) {
        boolean pre = p.endsWith("?") && !p.startsWith("?"), suf = p.startsWith("?") && !p.endsWith("?");
        String core = p.replaceAll("^\\?+|\\?+$", "");
        if (core.isEmpty() || !core.matches("[A-Z0-9/?]+")) return false;
        String rx = core.replace("?", ".");
        return call.matches(pre ? rx + ".*" : suf ? ".*" + rx : ".*" + rx + ".*");
    }

    private void switchTo(Caller c) {
        if (cur != null && cur != c && cur.state != DONE) cur.state = WAITING;
        cur = c;
        c.overs++;
        c.misses = 0;
        heard.clear();
    }

    private void closeIfDone() { if (cur != null && cur.state == DONE) cur = null; }

    private void work(Caller c, String report, double at) {
        switchTo(c);
        if (report != null) { c.fromMe = report; finish(c, at, withReport(c)); }
        else if (c.state == CORRECTED && !c.fromMe.isEmpty()) finish(c, at, withReport(c));
        else { c.state = NEED_RPT; say(c, at, r.chance(0.5) ? "R " + c.rpt + " " + c.rpt : c.rpt + " " + c.rpt); }
    }

    /** Their answer to a report: theirs back and thanks, the way each kind of pile-up does it. */
    private String withReport(Caller c) {
        String p = c.rpt;
        if (c.op.ref != null) return "R " + p + " " + (kind == PARK ? "P2P " : "S2S ") + c.op.ref + " TU";
        if (kind == DX) return g.pick("TU " + p, p + " TU", "R " + p + " TU");
        if (kind == SUMMIT) return g.pick("R " + p + " TU 73", "TU " + p + " " + p + " 73", "R " + p + " TNX SOTA 73");
        return g.pick("R " + p + " TU", "TU " + p + " " + p + " 73", "R " + p + " " + p + " TNX POTA 73");
    }

    private void finish(Caller c, double at, String reply) {
        c.state = DONE;
        c.active = false;
        worked++;
        say(c, at, reply);
        log(c);
    }

    private void log(Caller c) {
        if (c.logged || c.overs == 0) return;
        c.logged = true;
        Partner.Contact k = new Partner.Contact();
        k.call = c.op.call; k.rstSent = c.fromMe; k.rstRcvd = c.state == DONE || c.state == NEED_RPT ? c.rpt : "";
        k.complete = c.state == DONE && !c.fromMe.isEmpty(); k.overs = c.overs; k.power = c.op.power;
        if (c.op.ref != null) { k.site = kind == PARK ? "POTA" : "SOTA"; k.ref = c.op.ref; }
        logged.add(k);
    }

    private void qrtNow(double at) {
        closeIfDone();
        closed = true;
        evs.clear();
        int n = 0;
        for (Caller c : callers) if (c.active && c.state != DONE && n < 2 && r.chance(0.5)) { say(c, at + 0.5 * n + 0.3 * r.uniform(), g.pick("TU 73", "73 TU", "TNX 73")); n++; }
    }

    /** The contacts finished since the last call. At the end (all true) the started, unfinished ones too. */
    List<Partner.Contact> takeLogged(boolean all) {
        if (all) for (Caller c : callers) log(c);
        List<Partner.Contact> l = new ArrayList<>(logged);
        logged.clear();
        return l;
    }

    int worked() { return worked; }
    int waiting() { int n = 0; for (Caller c : callers) if (c.active && c.state != DONE && c != cur) n++; return n; }
    /** For the tests: the callers' calls and their state. */
    List<String> calls() { List<String> l = new ArrayList<>(); for (Caller c : callers) l.add(c.op.call); return l; }
    String current() { return cur == null ? "" : cur.op.call; }
    boolean currentDone() { return cur != null && cur.state == DONE; }

    // ---- Live ----

    public String call() { return cur == null ? "" : cur.op.call; }
    public int stage() { return closed ? Partner.DONE : cur == null || cur.state == DONE ? Partner.CALL : Partner.EXCHANGE; }
    public boolean done() { return gone(); }
    public Qso.Tx hear(Heard h, double seconds, double offsetHz, double userWpm) { userOver(h, 0, base); return null; }
    public Qso.Tx silence(double seconds) { return null; }

    public String suggest() {
        if (closed) return "";
        if (cur != null && cur.state != DONE) {
            if (cur.state == NEED_RPT) return "5NN TU";
            return cur.op.call + " 5NN";
        }
        if (cur != null) return worked > 0 && waiting() == 0 ? "QRZ?" : "TU QRZ?";
        if (!heard.isEmpty()) return heard.get(0).op.call + " 5NN";
        return !started || worked == 0 && userOvers == 0 ? cqText() : "QRZ?";
    }

    public String hint() {
        if (closed) return "QRT. " + worked + (worked == 1 ? " contact" : " contacts") + " in the log.";
        if (!started) return "Send your CQ when you are ready, such as " + cqText() + ". The callers come after it.";
        String n = worked == 0 ? "" : " Worked so far: " + worked + ".";
        if (cur != null && cur.state == NEED_RPT) return cur.op.call + " gave you a report. Send yours, and TU." + n;
        if (cur != null && cur.state == CORRECTED) return "Not quite: they sent their call again. Send it as you hear it now, with a report." + n;
        if (cur != null && cur.state == WORKING) return "Send " + cur.op.call + " a report." + n;
        if (cur != null && cur.state == DONE) return "In the log. Send TU or QRZ? for the next one, or QRT to end." + n;
        if (heard.size() > 1) return heard.size() + " stations are calling. Pick one: send the call, or part of it with a ?, such as " + part(heard.get(heard.size() - 1).op.call) + ", and a report." + n;
        if (heard.size() == 1) return "One station is calling. Send the call and a report." + n;
        return "Nobody is calling. Send QRZ? or CQ, or QRT to end." + n;
    }

    private static String part(String call) { return call.substring(0, Math.min(2, call.length())) + "?"; }

    public Heard.Expect expect() {
        Heard.Expect e = Heard.Expect.of("", "", "", me);
        for (Caller c : callers) if (c.active) e.names.add(c.op.call);
        e.words.add("QRT"); e.words.add("QRZ");
        return e;
    }

    /** Each contact of the pile-up is logged by itself (takeLogged); this summary is not logged. */
    public Partner.Contact result() { Partner.Contact k = new Partner.Contact(); k.call = me.call; k.overs = 0; return k; }
}
