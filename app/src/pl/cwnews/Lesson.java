package pl.cwnews;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Lessons on the air: a friendly station that practises with the user, step by step, for someone shy of a real contact.
 * Words, then numbers and reports, then everyday expressions: the station sends, the user sends it back. Then about you:
 * the station asks, the user answers with their own name, QTH, report, rig and antenna. The two contact lessons are run
 * by a patient Partner (see kinds); the last one is a relay: one station cannot hear the other, and the user passes a
 * message across and the answer back. Mistakes cost nothing: the station sends the item again, and AGN, RPT, QRS, WA and
 * WB work as on the air. Pure Java.
 */
final class Lesson implements Live {
    static final int WORDS = 0, NUMBERS = 1, PHRASES = 2, ABOUT = 3, CONTACT = 4, CHAT = 5, RELAY = 6, COUNT = 7;
    static final String[] TITLE = {"Words", "Numbers and reports", "Expressions", "About you", "A first contact", "A longer chat", "Relay a message"};
    /** Items in each echo lesson and in About you. */
    static final int ITEMS = 8;
    /** Seconds of quiet before the station sends the item again, and how many times it does before it closes kindly. */
    static final double NUDGE_S = 30;
    static final int NUDGES = 3;
    /** The contact lessons are a patient Partner on the band, not this class. */
    static boolean onAir(int kind) { return kind != CONTACT && kind != CHAT; }

    /** One thing to send back or to answer: what goes out, the words checked, and what it means. */
    static final class Item {
        final String text, meaning, key;
        Item(String text, String meaning) { this(text, meaning, null); }
        Item(String text, String meaning, String key) { this.text = text; this.meaning = meaning; this.key = key; }
    }

    final int kind;
    /** The Elmer when he teaches this lesson (the relay sked), or null. */
    final Elmer elmer;
    private final Dsp.Rng r;
    private final Profile me;
    /** Operator 0 is the teacher (for the relay, the station asking); operator 1 is the far station of the relay. */
    final List<Qso.Op> ops = new ArrayList<>();
    final List<Item> items = new ArrayList<>();
    private final List<Qso.Tx> plan = new ArrayList<>();
    private int at, firstTry, nudges, userOvers, phase;
    private boolean waiting, closed, missed;
    private String note = "";
    // The relay: which station's words the user passes on now, and which of them the other station has got.
    private static final int R_ASK = 0, R_CALL = 1, R_PASS = 2, R_BACK = 3, R_END = 4;
    private boolean[] got;

    Lesson(Dsp.Rng r, Qso.Scene scene, Profile me, int kind) { this(r, scene, me, kind, null); }

    /** With a teacher: the Elmer teaches it (his relay sked), otherwise a new operator. */
    Lesson(Dsp.Rng r, Qso.Scene scene, Profile me, int kind, Elmer teacher) {
        this.r = r; this.me = me; this.kind = Math.max(0, Math.min(COUNT - 1, kind));
        elmer = teacher;
        Qso.Gen g = new Qso.Gen(r, scene, null, new ArrayList<Qso.Tx>());
        Qso.Op t = teacher != null ? g.materialize(teacher.op) : g.op(Qso.CHATTY);
        t.key = "PADDLE"; t.chirp = false; t.rough = false; t.drift = false;
        ops.add(t);
        if (this.kind == RELAY) {
            Qso.Op b = g.op(Qso.CASUAL);
            b.chirp = false; b.rough = false; b.drift = false;
            ops.add(b);
        }
        build();
        plan.add(tx(0, intro(), 1.5));
    }

    private static Qso.Tx tx(int who, String text, double pause) { return new Qso.Tx(who, text.replaceAll("\\s+", " ").trim(), 1, pause); }
    /** QRS: the same over, a quarter slower. */
    private static Qso.Tx slow(Qso.Tx t, boolean qrs) { return qrs ? new Qso.Tx(t.who, t.text, 0.75, t.pause) : t; }
    private Qso.Op t() { return ops.get(0); }
    private String greet() { return Qso.greeting(t().hour); }
    int at() { return at; }
    int firstTry() { return firstTry; }
    int size() { return kind == RELAY ? 2 : items.size(); }
    /** Whether the lesson was finished (all items, or the relay both ways). */
    boolean complete() { return kind == RELAY ? phase == R_END : at >= items.size(); }

    // ---- what is practised ----

    private static final String[][] WORD_POOL = {
        {"NAME", "name"}, {"QTH", "my location"}, {"RIG", "radio"}, {"ANT", "antenna"}, {"WX", "weather"}, {"TNX", "thanks"}, {"FB", "fine business: great"},
        {"OM", "old man: any male operator"}, {"GM", "good morning"}, {"GE", "good evening"}, {"PSE", "please"}, {"AGN", "again"}, {"HR", "here"},
        {"ES", "and"}, {"UR", "your"}, {"RST", "signal report"}, {"PWR", "power"}, {"CQ", "calling any station"}, {"DE", "this is, from"},
        {"73", "best regards"}, {"QSL", "received, confirmed"}, {"GUD", "good"}, {"VY", "very"}, {"CU", "see you"}, {"DX", "long distance"},
        {"SUNNY", "sunny"}, {"RAIN", "rain"}, {"DIPOLE", "a dipole antenna"}, {"KEY", "key"}, {"QRS", "send slower"}, {"SRI", "sorry"}, {"HPE", "hope"},
    };
    private static final String[][] PHRASE_POOL = {
        {"TNX FER CALL", "thanks for the call"}, {"FB OM", "great, my friend"}, {"VY 73", "very best regards"}, {"GUD DX", "good DX to you"},
        {"HPE CUAGN", "hope to see you again"}, {"TNX FER QSO", "thanks for the contact"}, {"UR SIG FB", "your signal is fine"}, {"HW CPY?", "how do you copy me?"},
        {"PSE QRS", "please send slower"}, {"SRI QRM", "sorry, interference"}, {"TNX FER RPRT", "thanks for the report"}, {"CONDX GUD", "conditions are good"},
        {"GL ES 73", "good luck and best regards"}, {"QSB HR", "fading here"}, {"ALL OK", "all received"}, {"NICE SIG", "nice signal"},
        {"FB NAME", "a fine name"}, {"CUL", "see you later"}, {"TU 73", "thank you, best regards"}, {"GUD LUCK", "good luck"},
        {"NICE QSO", "a nice contact"}, {"WX HR SUNNY", "the weather here is sunny"}, {"TNX AGN", "thanks again"}, {"HPE TO MEET U AGN", "hope to meet you again"},
    };

    private String rst() { return (3 + r.nextInt(3)) + "" + (5 + r.nextInt(5)) + "9"; }
    private String time() { return Qso.Gen.pad(r.nextInt(24), 2) + (r.chance(0.5) ? "00" : "30") + "Z"; }

    private void build() {
        if (kind == WORDS) {
            List<String[]> p = pool(WORD_POOL);
            for (int i = 0; i < ITEMS; i++) {
                if (i < 5) items.add(new Item(p.get(i)[0], p.get(i)[1]));
                else { String[] a = p.get(i), b = p.get(i + 3); items.add(new Item(a[0] + " " + b[0], a[1] + ", " + b[1])); }
            }
        } else if (kind == NUMBERS) {
            String a = rst();
            items.add(new Item(a, "a report: readability " + a.charAt(0) + ", strength " + a.charAt(1) + ", tone 9"));
            items.add(new Item("RST " + rst(), "your signal report"));
            items.add(new Item("PWR " + (r.chance(0.5) ? 5 : 100) + " W", "power in watts"));
            int tc = r.nextInt(30) - 5;
            items.add(new Item("TEMP " + tc + " C", "temperature " + tc + " degrees"));
            String f = "70" + (10 + r.nextInt(30));
            items.add(new Item("QSY " + f, "move to " + f + " kHz"));
            String rr = rst();
            items.add(new Item("UR RST " + rr + " " + rr, "your report is " + rr + ", sent twice"));
            String tm = time();
            items.add(new Item("SKED " + tm, "a meeting on the air at " + tm.substring(0, 2) + ":" + tm.substring(2, 4) + " UTC"));
            items.add(new Item("UR RST " + rst() + " <BT> PWR " + (1 + r.nextInt(10)) * 10 + " W", "a report and power together"));
        } else if (kind == PHRASES) {
            List<String[]> p = pool(PHRASE_POOL);
            // Short ones first, longer ones later.
            List<String[]> pick = new ArrayList<>(p.subList(0, ITEMS));
            java.util.Collections.sort(pick, (x, y) -> x[0].length() - y[0].length());
            for (String[] s : pick) items.add(new Item(s[0], s[1]));
        } else if (kind == ABOUT) {
            items.add(new Item("UR NAME?", "your name", "NAME"));
            items.add(new Item("UR QTH?", "your location", "QTH"));
            items.add(new Item("HW CPY? UR RST?", "how you hear the teacher: a report such as 579", "RST"));
            items.add(new Item("UR RIG?", "your radio", "RIG"));
            items.add(new Item("UR ANT?", "your antenna: tell about it", "ANT"));
            items.add(new Item("PWR?", "your power in watts", "PWR"));
            items.add(new Item("WX?", "your weather", "WX"));
            items.add(new Item("NW ALL TOGETHER: RST NAME QTH", "a report, your name and your QTH in one over, as in a real contact", "ALL"));
        } else if (kind == RELAY) {
            String tm = time(), f = "70" + (10 + r.nextInt(30)), nm = ops.get(1).name;
            String[] msgs = {"SKED TMW " + tm + " " + f, "PSE QSY " + f, "HPY BDAY " + nm, "QSL VIA BURO", "NEW ANT UP <BT> RST " + rst(), "CU SUN " + tm};
            String[] back = {"OK " + tm, "R TNX", "QSL OK", "TNX " + t().name + " 73", "FB CU"};
            items.add(new Item(msgs[r.nextInt(msgs.length)], "the message for " + ops.get(1).call));
            items.add(new Item(back[r.nextInt(back.length)], "the answer for " + t().call));
        }
    }

    private List<String[]> pool(String[][] src) {
        List<String[]> p = new ArrayList<>(Arrays.asList(src));
        for (int i = p.size() - 1; i > 0; i--) { int j = r.nextInt(i + 1); String[] x = p.get(i); p.set(i, p.get(j)); p.set(j, x); }
        return p;
    }

    private String intro() {
        String y = me.call, T = t().call, n = me.name, g = greet();
        switch (kind) {
            case WORDS: return y + " DE " + T + " <BT> " + g + " " + n + " <BT> LESSON 1 <BT> I SEND A WORD <BT> U SEND IT BACK <BT> IF U MISS IT SEND AGN <BT> HR WE GO K";
            case NUMBERS: return y + " DE " + T + " <BT> " + g + " " + n + " <BT> LESSON 2 NUMBERS <BT> I SEND <BT> U SEND IT BACK <BT> AGN IF U MISS IT K";
            case PHRASES: return y + " DE " + T + " <BT> " + g + " " + n + " <BT> LESSON 3 <BT> EXPRESSIONS WE ALL USE <BT> SEND THEM BACK K";
            case ABOUT: return y + " DE " + T + " <BT> " + g + " " + n + " <BT> LESSON 4 <BT> NW I ASK <BT> U TELL ME ABT U K";
            default:
                if (elmer != null) return y + " DE " + T + " <BT> " + g + " " + n + " <BT> TDY A RELAY <BT> MY FRIEND " + ops.get(1).call + " CANT HR ME <BT> PSE QSP? K";
                return y + " DE " + T + " <BT> " + g + " <BT> " + ops.get(1).call + " CANT HR ME <BT> PSE QSP? K";
        }
    }

    // ---- the lesson running ----

    /** The next over once the frequency has been quiet for that long, or null to keep waiting. */
    public Qso.Tx silence(double seconds) {
        if (closed) return null;
        if (!plan.isEmpty()) {
            if (seconds < plan.get(0).pause) return null;
            Qso.Tx t = plan.remove(0);
            return out(new Qso.Tx(t.who, t.text, t.speed, 0));
        }
        if (!waiting && kind != RELAY) { next(); return null; }
        // seconds is the quiet since the last over, anyone's.
        if (seconds < NUDGE_S) return null;
        if (++nudges > NUDGES) return out(tx(0, "NO PROB " + me.name + " <BT> WE CAN TRY AGN ANY TIME <BT> 73 <SK>", 0));
        missed = true;
        return out(tx(0, nudge(), 0));
    }

    private Qso.Tx out(Qso.Tx t) {
        if (t.text.endsWith("<SK>")) closed = true;
        return t;
    }

    /** Plans the next item, or the end. */
    private void next() {
        if (kind == RELAY) return;
        if (at >= items.size()) {
            plan.add(tx(0, "FB " + me.name + " <BT> " + (firstTry >= items.size() - 1 ? "VY GUD" : "ALL DONE") + " <BT> LESSON " + (kind + 1) + " IS OVER <BT> TNX ES 73 <SK>", 1.2));
            return;
        }
        Item it = items.get(at);
        plan.add(tx(0, kind == ABOUT ? it.text + " K" : it.text, at == 0 ? 1.0 : 1.4));
        waiting = true; missed = false; nudges = 0;
    }

    private String nudge() {
        if (kind == RELAY) {
            if (phase == R_ASK) return "QSP? K";
            if (phase == R_PASS || phase == R_CALL) return "QSP " + ops.get(1).call + " PSE <BT> MSG " + items.get(0).text + " K";
            return me.call + " DE " + t().call + " <BT> ANS FM " + ops.get(1).call + "? K";
        }
        return "AGN <BT> " + items.get(at).text + (kind == ABOUT ? " K" : "");
    }

    public Qso.Tx hear(Heard h, double seconds, double offsetHz, double userWpm) {
        if (closed) return null;
        userOvers++;
        List<String> u = words(h);
        if (kind == RELAY) return relay(u, h);
        if (!waiting) return null;
        Item it = items.get(at);
        nudges = 0;
        if (kind == ABOUT ? answers(it, h, u) : matched(words(it.text), u, null) == words(it.text).size()) {
            waiting = false;
            if (!missed) firstTry++;
            note = it.text.replace(" <BT>", "") + ": " + it.meaning;
            at++;
            return tx(0, kind == ABOUT ? reply(it, h, u) : r.chance(0.5) ? "R" : "R R", 0.8);
        }
        missed = true;
        if (asksAgain(u)) return slow(tx(0, it.text + (kind == ABOUT ? " K" : ""), 1), u.contains("QRS"));
        return tx(0, kind == ABOUT ? "SRI <BT> " + it.text + " K" : "AGN <BT> " + it.text, 1);
    }

    /** About you: the over answers the question when it has the key word and something after it, or a report. */
    private boolean answers(Item it, Heard h, List<String> u) {
        boolean report = h.report != null || hasReport(u);
        switch (it.key) {
            case "RST": return report;
            case "ALL": return report && (h.values.containsKey("NAME") || u.contains("NAME")) && (h.values.containsKey("QTH") || u.contains("QTH"));
            case "PWR": return after(u, "PWR") != null || u.contains("W") && hasNumber(u);
            default: return h.values.containsKey(it.key) || after(u, it.key) != null;
        }
    }

    /** A warm answer that repeats what the user told, as a real operator would. */
    private String reply(Item it, Heard h, List<String> u) {
        String v = h.values.get(it.key);
        if (v == null) v = after(u, it.key);
        switch (it.key) {
            case "NAME": return "R FB " + (v == null ? me.name : v) + " <BT> NICE TO MEET U";
            case "QTH": return "R " + (v == null ? me.qth : v) + " <BT> FB";
            case "RST": return "R TNX FER RPRT";
            case "RIG": return "R " + (v == null ? "" : v) + " FB RIG";
            case "ANT": return "R " + (v == null ? "" : v) + " <BT> FB ANT <BT> WRKS FB HR";
            case "PWR": return "R " + (v == null ? "" : v + " W") + " FB";
            case "WX": return "R TNX <BT> WX HR " + t().wx;
            default: return "R R <BT> ALL OK <BT> FB " + me.name;
        }
    }

    // ---- the relay ----

    private Qso.Tx relay(List<String> u, Heard h) {
        Qso.Op a = t(), b = ops.get(1);
        nudges = 0;
        if (phase == R_ASK) {
            if (asksAgain(u)) return tx(0, b.call + " CANT HR ME <BT> PSE QSP? K", 1);
            phase = R_PASS;
            got = new boolean[words(items.get(0).text).size()];
            return tx(0, "R TNX <BT> PSE QSP " + b.call + " <BT> MSG " + items.get(0).text + " <BT> K", 1.2);
        }
        if (phase == R_PASS || phase == R_CALL) {
            List<String> m = words(items.get(0).text);
            String wa = after(u, "WA"), wb = after(u, "WB");
            if (wa != null || wb != null || asksAgain(u) && matched(m, u, null) == 0) {
                return slow(tx(0, part(items.get(0).text, wa, wb) + " K", 1), u.contains("QRS"));
            }
            int n = matched(m, u, got);
            if (n == 0) {
                // Called the far station without the message: it answers, ready to copy.
                if (u.contains(b.call) || h.toCall != null) { phase = R_CALL; return tx(1, me.call + " DE " + b.call + " GA K", 1.2); }
                return null;
            }
            String missing = missing(m, got);
            if (missing != null) return tx(1, missing + " K", 1.2);
            phase = R_BACK; got = new boolean[words(items.get(1).text).size()];
            return tx(1, "R R TNX QSP <BT> " + a.call + " PSE <BT> " + items.get(1).text + " <BT> K", 1.5);
        }
        if (phase == R_BACK) {
            List<String> m = words(items.get(1).text);
            String wa = after(u, "WA"), wb = after(u, "WB");
            if (wa != null || wb != null || asksAgain(u) && matched(m, u, null) == 0)
                return slow(tx(1, part(items.get(1).text, wa, wb) + " K", 1), u.contains("QRS"));
            if (matched(m, u, got) == 0) return null;
            String missing = missing(m, got);
            if (missing != null) return tx(0, missing + " K", 1.2);
            phase = R_END;
            firstTry = 2;
            note = "relayed both ways";
            plan.add(tx(1, "TNX QSP " + me.name + " 73 <SK>", 1.5));
            return tx(0, "R R " + items.get(1).text.replace("<BT>", "") + " <BT> TNX FER QSP " + me.name + " <BT> VY 73", 1.2);
        }
        return null;
    }

    /** What the receiving station asks for: WA (the word after) or WB (the word before) what it got, or AGN. */
    private static String missing(List<String> m, boolean[] got) {
        int miss = -1;
        for (int i = 0; i < m.size(); i++) if (!got[i]) { miss = i; break; }
        if (miss < 0) return null;
        if (miss > 0 && got[miss - 1]) return "WA " + m.get(miss - 1) + "?";
        for (int i = miss + 1; i < m.size(); i++) if (got[i]) return "WB " + m.get(i) + "?";
        return "AGN?";
    }

    /** The words after wa, before wb, or all of the message. */
    private static String part(String text, String wa, String wb) {
        List<String> m = words(text);
        int i = wa == null ? -1 : m.indexOf(wa), j = wb == null ? -1 : m.indexOf(wb);
        if (i >= 0 && i + 1 < m.size()) return join(m.subList(i + 1, m.size()));
        if (j > 0) return join(m.subList(0, j));
        return text;
    }

    // ---- reading the user's over ----

    private static final Set<String> FRAME = new HashSet<>(Arrays.asList("BT", "<BT>", "K", "KN", "<KN>", "AR", "<AR>"));

    /** The words of a text, prosigns and K left out. */
    static List<String> words(String text) {
        List<String> w = new ArrayList<>();
        for (String s : text.toUpperCase(java.util.Locale.ROOT).replace("?", " ? ").trim().split("\\s+")) if (!s.isEmpty() && !FRAME.contains(s)) w.add(s);
        return w;
    }
    private static List<String> words(Heard h) { return words(h.text); }
    private static String join(List<String> w) { StringBuilder b = new StringBuilder(); for (String s : w) { if (b.length() > 0) b.append(' '); b.append(s); } return b.toString(); }

    /** How many words of want appear in the over, in order (a longest common subsequence); marks them in got. */
    static int matched(List<String> want, List<String> over, boolean[] got) {
        int n = want.size(), m = over.size();
        int[][] d = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) for (int j = m - 1; j >= 0; j--)
            d[i][j] = want.get(i).equals(over.get(j)) ? 1 + d[i + 1][j + 1] : Math.max(d[i + 1][j], d[i][j + 1]);
        if (got != null) {
            int i = 0, j = 0;
            while (i < n && j < m) {
                if (want.get(i).equals(over.get(j))) { got[i] = true; i++; j++; }
                else if (d[i + 1][j] >= d[i][j + 1]) i++; else j++;
            }
        }
        return d[0][0];
    }

    private static boolean asksAgain(List<String> u) { return u.contains("AGN") || u.contains("RPT") || u.contains("QRS") || u.size() == 1 && u.get(0).equals("?"); }
    private static String after(List<String> u, String key) {
        int i = u.indexOf(key);
        while (i >= 0 && i + 1 < u.size() && (u.get(i + 1).equals("IS") || u.get(i + 1).equals("HR") || u.get(i + 1).equals("?"))) i++;
        return i >= 0 && i + 1 < u.size() ? u.get(i + 1) : null;
    }
    private static boolean hasReport(List<String> u) { for (String s : u) if (s.matches("[1-5][1-9N][1-9N]")) return true; return false; }
    private static boolean hasNumber(List<String> u) { for (String s : u) if (s.matches("[0-9]+")) return true; return false; }

    // ---- for the page and the log ----

    public String call() { return t().call; }
    public int stage() { return closed ? Partner.DONE : Partner.EXCHANGE; }
    public boolean done() { return closed; }

    public String suggest() {
        if (closed) return "";
        if (kind == ABOUT && waiting && at < items.size()) {
            switch (items.get(at).key) {
                case "NAME": return "NAME " + me.name + " " + me.name;
                case "QTH": return "QTH " + me.qth + " " + me.qth;
                case "RST": return "UR RST 579 579";
                case "RIG": return "RIG " + me.rig;
                case "ANT": return "ANT " + me.ant;
                case "PWR": return "PWR " + me.power + " W";
                case "WX": return "WX HR SUNNY";
                default: return "UR RST 579 <BT> NAME " + me.name + " <BT> QTH " + me.qth;
            }
        }
        if (kind == RELAY && phase == R_ASK) return t().call + " DE " + me.call + " R QSP K";
        return "";
    }

    public String hint() {
        if (closed) return complete() ? "Lesson done. Well done." : "The lesson has ended. Try it again any time.";
        String done = note.isEmpty() ? "" : " Last: " + note + ".";
        switch (kind) {
            case WORDS: case NUMBERS: case PHRASES:
                return "Send back what you hear, then wait. Missed it? Send AGN (or QRS for slower)." + done;
            case ABOUT:
                return "Answer the question about yourself; the suggestion is there if you want it." + done;
            default:
                if (phase == R_ASK) return t().call + " asks you to relay to " + ops.get(1).call + ", who cannot hear it. Say yes: R QSP.";
                if (phase == R_PASS) return "Copy the message, then call " + ops.get(1).call + " and pass it on: " + ops.get(1).call + " DE " + me.call + " QSP FM " + t().call + " <BT> (the message) K. Missed a word? Ask "
                    + t().call + " AGN, or WA / WB a word.";
                if (phase == R_CALL) return ops.get(1).call + " is ready: send the message.";
                return "Now pass " + ops.get(1).call + "'s answer back to " + t().call + ": " + t().call + " DE " + me.call + " (the answer) K.";
        }
    }

    public Heard.Expect expect() {
        Qso.Op o = t();
        Heard.Expect e = Heard.Expect.of(o.call, o.name, o.city, me);
        for (Item it : items) e.addNames(it.text.replace("<BT>", " ").replace("?", " "));
        if (kind == RELAY) { e.addNames(ops.get(1).call); e.addNames("QSP WA WB MSG"); }
        return e;
    }

    /** A lesson is not a contact: it goes into the progress, not the log. */
    public Partner.Contact result() {
        Partner.Contact k = new Partner.Contact();
        k.call = t().call; k.name = t().name; k.qth = t().city; k.complete = complete(); k.overs = 0;
        return k;
    }

    int userOvers() { return userOvers; }
}
