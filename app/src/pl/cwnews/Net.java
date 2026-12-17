package pl.cwnews;

import java.util.ArrayList;
import java.util.List;

/**
 * The weekly QRS net at 12 WPM. The net control (regular 1) opens it, takes check-ins (QNI) from a few regulars and,
 * if they send their call, from the user; then calls each station in turn for comments, and closes with SK. It runs
 * by itself when nobody joins; the band asks it for the next over whenever the frequency has been quiet. Pure Java.
 */
final class Net implements Live {
    static final double KHZ = 7036.0;
    /** Wednesday, 19:00 local time of the listener; the net runs about half an hour. */
    static final int DOW = 3, HOUR = 19, WPM = 12;
    static final int OPEN = 0, QNI = 1, COMMENTS = 2, CLOSE = 3, OVER = 4;
    /** Seconds the net control waits for more check-ins, and for the user's comments before going on. */
    static final double QNI_WAIT_S = 9, TURN_WAIT_S = 40;

    private final Dsp.Rng r;
    private final Qso.Gen g;
    private final List<Qso.Tx> sink = new ArrayList<>();
    /** Operator 0 is the net control, then the stations that check in. */
    final List<Qso.Op> ops = new ArrayList<>();
    private final List<Qso.Tx> plan = new ArrayList<>();
    /** The order of check-ins: an operator index, or -1 for the user. */
    private final List<Integer> roster = new ArrayList<>();
    private int phase = OPEN, nextIn = 1, turn = -1;
    private boolean waitingUser, closed;
    /** The planned over that hands the turn to the user: the wait for them starts once it has been sent. */
    private Qso.Tx gaTx;
    private boolean userNext;
    // The user, once they join from the contact card.
    private Profile me;
    private boolean checkedIn, commented;
    private int userOvers;
    private String userName = "OM";

    /** A net with the net control and the regulars that will check in, all made for this scene. */
    Net(Dsp.Rng r, Qso.Scene scene, Qso.Op control, List<Qso.Op> checkers) {
        this.r = r;
        g = new Qso.Gen(r, scene, null, sink);
        g.clean = true;
        ops.add(g.materialize(control));
        for (Qso.Op o : checkers) ops.add(g.materialize(o));
    }

    Qso.Op control() { return ops.get(0); }
    String[] calls() { String[] c = new String[ops.size()]; for (int i = 0; i < c.length; i++) c[i] = ops.get(i).call; return c; }
    int phase() { return phase; }
    /** Whether the user may check in now: the net is open and still taking check-ins, and they have not yet. */
    boolean takingCheckIns() { return (phase == OPEN || phase == QNI || phase == COMMENTS && turn < 0) && !checkedIn && !closed; }
    boolean checkedIn() { return checkedIn; }
    /** The user joins from the contact card: their overs come here from now on. */
    void join(Profile p) { me = p; }
    boolean joined() { return me != null; }
    void leave() { me = null; }

    private Qso.Tx tx(int who, String text, double pause) { return new Qso.Tx(who, text.replaceAll("\\s+", " ").trim(), 1, pause); }
    private String nc() { return control().call; }

    /** Fills the plan with the next step of the net. */
    private void step() {
        Qso.Op c = control();
        String C = c.call;
        if (phase == OPEN) {
            plan.add(tx(0, "QST QST QST DE " + C + " " + C + " <BT> " + Qso.greeting(c.hour) + " ALL <BT> THIS IS THE WEEKLY QRS NET AT 12 WPM <BT> ALL ARE WELCOME"
                + " <BT> NCS IS " + c.name + " IN " + c.city + " <BT> QNI PSE DE " + C + " K", 1));
            phase = QNI;
            return;
        }
        if (phase == QNI) {
            if (nextIn < ops.size()) {
                Qso.Op o = ops.get(nextIn);
                String O = o.call;
                plan.add(tx(nextIn, r.chance(0.6) ? "DE " + O : O + " " + O, QNI_WAIT_S * (0.4 + 0.3 * r.uniform())));
                roster.add(nextIn);
                plan.add(tx(0, O + " R " + Qso.greeting(c.hour) + " " + o.name + " UR NR " + roster.size() + " <BT> QNI? K", 1 + r.uniform()));
                nextIn++;
                return;
            }
            phase = COMMENTS;
            plan.add(tx(0, "ANY MORE QNI? K", QNI_WAIT_S * 0.5));
            return;
        }
        if (phase == COMMENTS) {
            if (turn < 0) {
                turn = 0;
                Qso.Tx t = tx(0, "QNC <BT> TNX ALL FER QNI <BT> WE HAVE " + roster.size() + " STATIONS <BT> NW ROUND OF COMMENTS <BT> " + callOf(roster.get(0)) + " PSE GA", QNI_WAIT_S);
                plan.add(t);
                if (roster.get(0) < 0) gaTx = t;
                return;
            }
            int who = roster.get(turn);
            if (who >= 0) {
                Qso.Op o = ops.get(who);
                List<String> seg = new ArrayList<>();
                seg.add(Qso.greeting(o.hour) + " " + c.name + " ES ALL");
                seg.add("WX HR " + o.wx);
                seg.add(r.chance(0.5) ? "RIG " + o.rig + " " + o.power + " W" : "KEY IS " + o.key);
                seg.add(g.pick("TNX FER THE NET", "GUD TO BE HR AGN", "NICE NET TNX"));
                plan.add(tx(who, C + " DE " + o.call + " <BT> " + Qso.Gen.join(seg) + " <BT> " + C + " DE " + o.call + " K", 1.5 + r.uniform()));
                Qso.Tx t = tx(0, "R TNX " + o.name + " FB" + next(), 1 + r.uniform());
                plan.add(t);
                if (userNext) { gaTx = t; userNext = false; }
            }
            return;
        }
        if (phase == CLOSE) {
            plan.add(tx(0, "TNX ALL FER QNI ES COMMENTS <BT> QRS NET IS QRT <BT> CU NXT WEEK SAME TIME <BT> 73 DE " + C + " <SK>", 1.5));
            phase = OVER;
        }
    }

    private String callOf(int who) { return who < 0 ? me != null ? me.call : "" : ops.get(who).call; }

    /** After a station's comments: the next one is called, or the net moves to closing. */
    private String next() {
        turn++;
        if (turn >= roster.size()) { phase = CLOSE; return ""; }
        int who = roster.get(turn);
        userNext = who < 0;
        return " <BT> " + callOf(who) + " PSE GA";
    }

    /** The next over once the frequency has been quiet for that long, or null to keep waiting. */
    public Qso.Tx silence(double seconds) {
        if (closed) return null;
        if (waitingUser) {
            if (seconds < TURN_WAIT_S) return null;
            waitingUser = false;
            return out(tx(0, (me != null ? me.call : "") + " NIL? <BT> OK" + next(), 0));
        }
        if (plan.isEmpty()) step();
        if (plan.isEmpty()) return null;
        if (seconds < plan.get(0).pause) return null;
        Qso.Tx t = plan.remove(0);
        if (t == gaTx) { gaTx = null; waitingUser = true; }
        return out(new Qso.Tx(t.who, t.text, t.speed, 0));
    }

    /** An over sent now; if it calls the user, the wait for them starts. */
    private Qso.Tx out(Qso.Tx t) {
        if (t.text.endsWith("<SK>") && t.who == 0) closed = true;
        if (userNext) { userNext = false; waitingUser = true; }
        return t;
    }

    public Qso.Tx hear(Heard h, double seconds, double offsetHz, double userWpm) {
        if (me == null || closed) return null;
        userOvers++;
        if (h.values.containsKey("NAME")) userName = h.values.get("NAME");
        Qso.Op c = control();
        boolean sentCall = h.userCallHeard || h.fromCall != null || (" " + h.text + " ").contains(" " + me.call + " ");
        if (!checkedIn && sentCall && phase != OVER && phase != CLOSE) {
            checkedIn = true;
            if (phase == COMMENTS && turn >= 0) {
                roster.add(-1);
                return tx(0, me.call + " R LATE QNI NOTED <BT> " + Qso.greeting(c.hour) + " " + userName + " UR NR " + roster.size() + " K", 1.5);
            }
            roster.add(-1);
            // A check-in that comes before the next regular's: the plan goes on after this answer.
            return tx(0, me.call + " R " + Qso.greeting(c.hour) + " " + userName + " UR NR " + roster.size() + " <BT> WELCOME TO THE NET <BT> QNI? K", 1.5);
        }
        if (waitingUser) {
            waitingUser = false; commented = true;
            return out(tx(0, "R TNX " + userName + " FER UR COMMENTS FB" + next(), 1.5));
        }
        return null;
    }

    public String call() { return nc(); }
    public int stage() { return closed ? Partner.DONE : !checkedIn ? Partner.CALL : commented ? Partner.CHAT : Partner.EXCHANGE; }
    public boolean done() { return closed; }

    public String suggest() {
        if (me == null || closed) return "";
        String C = nc(), y = me.call;
        if (!checkedIn && takingCheckIns()) return "DE " + y + " " + y;
        if (waitingUser) return C + " DE " + y + " <BT> " + Qso.greeting(control().hour) + " " + control().name + " ES ALL <BT> NAME " + me.name + " QTH " + me.qth
            + " <BT> RIG " + me.rig + " " + me.power + " W <BT> TNX FER NET <BT> " + C + " DE " + y + " K";
        return "";
    }

    public String hint() {
        if (closed) return "The net has closed. Thank you for checking in.";
        if (!checkedIn) return takingCheckIns() ? "The net is taking check-ins. When the net control asks QNI?, send DE and your call." : "Check-ins are closed. Listen to the round of comments.";
        if (waitingUser) return "Your turn: say hello to the net, give your name, QTH and rig, and end with K.";
        if (commented) return "Thank you for your comments. Listen to the rest of the net; it closes with SK.";
        return "You are checked in. Wait until the net control calls you with PSE GA.";
    }

    public Heard.Expect expect() { Qso.Op c = control(); return Heard.Expect.of(c.call, c.name, c.city, me != null ? me : Profile.defaults()); }

    public Partner.Contact result() {
        Partner.Contact k = new Partner.Contact();
        Qso.Op c = control();
        k.call = c.call; k.name = c.name; k.qth = c.city; k.power = c.power;
        k.complete = checkedIn; k.overs = userOvers;
        if (!userName.equals("OM")) k.yourName = userName;
        return k;
    }
}
