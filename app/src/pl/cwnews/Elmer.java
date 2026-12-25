package pl.cwnews;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The Elmer: an experienced operator who lives on 7028 kHz (the FISTS centre of activity for slow, friendly CW) and
 * teaches the user to hold a conversation, on the air and in Morse only. He is the same man every time (made once from
 * a seed), calls CQ slowly when the frequency is quiet, and remembers the user between skeds.
 *
 * The skeds are short steps in five units. A step is one new thing in one to three overs of the user's, so it is over
 * in a minute or two; the last step of a unit joins its pieces into one QSO. He says each thing about himself first
 * and then asks; the user's answer is read and answered as a person would. Help comes from him in CW: a short question
 * for a missing part, and on "?" or after a silence a sentence to copy ("SEND: NAME HR JACEK K"). There is no wrong and
 * no fail. Each step can be heard first (he works a visitor in the same way) and its lines read before it starts.
 * Pure Java.
 */
final class Elmer {
    static final double KHZ = 7028.0;

    /** The steps, 1 to 18, in five units. */
    static final int SKEDS = 18;
    static final int ANSWER = 1, REPORT = 2, GOODBYE = 3, FIRST_QSO = 4, NAME_STEP = 5, QTH_STEP = 6, INTRO = 7,
        ASK_STEP = 8, STATION = 9, WEATHER = 10, CHAT = 11, SURPRISE_STEP = 12, STORY_SKED = 13, CALL_CQ = 14, LEAD = 15,
        CROWD = 16, RELAY = 17, STRANGER = 18;
    static final String[] UNIT = {"First QSO", "About you", "Small talk", "Your turn", "On the band"};
    /** The first step of each unit, and one past the last step. */
    static final int[] UNIT_FROM = {1, 5, 8, 12, 16, 19};
    static final String[] TITLE = {"Answer his CQ", "A report", "Saying goodbye", "Your first QSO",
        "Your name", "Your QTH", "Name and QTH",
        "Ask him something", "Rig and antenna", "Weather", "A longer QSO",
        "A surprise question", "A story", "Call CQ", "You lead",
        "Copy in a crowd", "Relay a message", "A stranger"};
    static final String[] ABOUT = {
        "He calls CQ; you send your call. That is all.",
        "He gives you a report; you give him one.",
        "A report, then he says goodbye and you say yours.",
        "He calls you for the sked: your call, reports, goodbye. A whole QSO.",
        "He tells his name and asks yours.",
        "He tells where he is and asks where you are.",
        "You answer his CQ: report, name, QTH, goodbye.",
        "Now you ask him: his name, his QTH, his rig.",
        "Bragging about your rig and antenna, both ways.",
        "Weather and temperature, both ways.",
        "You answer his CQ and chat: everything so far.",
        "He asks something you did not expect. YES or NO will do.",
        "He tells a short story; you react and say one thing of yours.",
        "You call CQ; he answers; you give him a report.",
        "You call CQ and run the whole QSO; he only follows.",
        "Other stations call close to him. Copy only him (binaural helps).",
        "Two stations cannot hear each other: you pass the message across.",
        "Your first QSO with a station that is not your Elmer. He asks about it next time.",
    };
    /** In CW, what each step is about, for his goodbye at the step before ("NXT TIME NAMES"). */
    private static final String[] TOPIC = {"UR CALL", "RST", "73", "A WHOLE QSO", "NAMES", "QTH", "NAME ES QTH", "U ASK ME", "RIG ES ANT", "WX",
        "A LONGER QSO", "A SURPRISE", "A STORY", "U CALL CQ", "U LEAD", "QRM", "A RELAY", "A NEW STN"};

    /** How a step begins: he calls CQ and the user answers; he calls the user for the sked; he begins with the first thing; the user calls CQ. */
    static final int CQ_ANSWER = 0, SKED_CALL = 1, DIRECT = 2, YOU_CQ = 3;
    private static final int[] START = {CQ_ANSWER, DIRECT, DIRECT, SKED_CALL, DIRECT, DIRECT, CQ_ANSWER, DIRECT, DIRECT, DIRECT, CQ_ANSWER,
        DIRECT, DIRECT, YOU_CQ, YOU_CQ, SKED_CALL, SKED_CALL, SKED_CALL};
    /** Whether the user ends the QSO with their own 73 after his; otherwise he signs off once the step is done. */
    private static final boolean[] YOU_CLOSE = {false, false, true, true, false, false, true, false, false, false, true, false, false, false, true,
        true, true, true};

    /** Seconds of quiet before he helps, and how many quiet spells before he signs off kindly. */
    static final double NUDGE_S = 30;
    static final int SILENCES = 3;

    // What a QSO is made of. RIG and ANT are asked together.
    static final int E_RST = 0, E_NAME = 1, E_QTH = 2, E_ASK = 3, E_RIG = 4, E_ANT = 5, E_WX = 6, E_SURPRISE = 7, E_STORY = 8;
    static final String[] ELEMENT = {"RST", "NAME", "QTH", "ASKING", "RIG", "ANT", "WX", "QUESTION", "STORY"};

    final Qso.Op op;
    final String call, name, qth, rig, ant, wx;
    final int temp, power, age, since;
    final String[] stories;
    /** The seed he was made from. */
    final long seed;

    private Elmer(long seed, Qso.Op o, String[] stories, int since) {
        this.seed = seed;
        op = o; call = o.call; name = o.name; qth = o.city; rig = o.rig; ant = o.ant;
        wx = wxText(o);
        temp = o.temp; power = o.power; age = o.age; this.since = since; this.stories = stories;
    }

    /** The same Elmer for the same seed: call, name, QTH, rig, antenna, years on the air and two stories of his. */
    static Elmer of(long seed, Qso.Scene scene) {
        Dsp.Rng r = new Dsp.Rng(seed * 0x9E3779B97F4A7C15L + 0x4F1BBCDCBFA53E0BL);
        Qso.Gen g = new Qso.Gen(r, scene, null, new ArrayList<Qso.Tx>());
        Qso.Op o = g.op(Qso.CHATTY);
        for (int i = 0; i < 20 && (o.yl || o.site != null || o.qrp); i++) o = g.op(Qso.CHATTY);
        o.key = "PADDLE"; o.chirp = false; o.rough = false; o.drift = false; o.qrp = false; o.yl = false; o.site = null; o.ref = null;
        o.age = 58 + r.nextInt(18); o.years = Math.max(25, o.age - 18 - r.nextInt(10));
        if (o.rig == null || o.rig.isEmpty()) o.rig = "IC7300";
        if (o.ant == null || o.ant.isEmpty()) o.ant = "DIPOLE";
        if (o.power <= 0) o.power = 100;
        o.speed = 1; o.baseDb = 4;
        int since = 2026 - o.years;
        String[] pool = {
            "FIRST QSO " + since + " WID A HOMEBREW RIG",
            "I LEARNED CW IN THE ARMY",
            "MY FIRST KEY WAS MY GRANDPAS STRAIGHT KEY",
            "ONCE I WORKED VK ON 5 W WID A WIRE",
            "I WAS SHY TOO <BT> MY FIRST QSO TOOK 3 MIN TO START",
            "MY XYL SAYS I LOVE MY KEY MORE THAN HER HI",
        };
        int a = r.nextInt(pool.length), b = (a + 1 + r.nextInt(pool.length - 1)) % pool.length;
        return new Elmer(seed, o, new String[]{pool[a], pool[b]}, since);
    }

    private static String wxText(Qso.Op o) {
        String w = o.wx == null || o.wx.isEmpty() ? "CLOUDY" : o.wx;
        return w.contains("TEMP") || w.matches(".*\\b-?\\d+ C\\b.*") ? w : w + " <BT> TEMP " + o.temp + " C";
    }

    /** Him as he is in this scene: his local hour and his weather now. */
    Qso.Op now(Qso.Scene sc) {
        if (sc == null) return op;
        Qso.Gen g = new Qso.Gen(new Dsp.Rng(call.hashCode()), sc, null, new ArrayList<Qso.Tx>());
        return g.materialize(op);
    }

    static int clamp(int n) { return Math.max(1, Math.min(SKEDS, n)); }
    /** How step n begins (CQ_ANSWER, SKED_CALL, DIRECT or YOU_CQ). */
    static int start(int n) { return START[clamp(n) - 1]; }
    /** Whether the user ends step n with their own 73. */
    static boolean youClose(int n) { return YOU_CLOSE[clamp(n) - 1]; }
    /** The unit of step n, 0 to 4. */
    static int unitOf(int n) { int u = 0; while (u + 1 < UNIT.length && clamp(n) >= UNIT_FROM[u + 1]) u++; return u; }
    /** Whether step n can be heard first: he works a visitor the same way. Not the crowd, the relay or the stranger. */
    static boolean demoable(int n) { return n >= 1 && n <= LEAD; }

    /** What step n practises, in order. Empty for the first (only the call) and for the step where the user leads. */
    static List<Integer> elements(int n) {
        List<Integer> e = new ArrayList<>();
        switch (n) {
            case REPORT: case GOODBYE: case FIRST_QSO: case CALL_CQ: e.add(E_RST); break;
            case NAME_STEP: e.add(E_NAME); break;
            case QTH_STEP: e.add(E_QTH); break;
            case INTRO: e.add(E_RST); e.add(E_NAME); e.add(E_QTH); break;
            case ASK_STEP: e.add(E_ASK); break;
            case STATION: e.add(E_RIG); e.add(E_ANT); break;
            case WEATHER: e.add(E_WX); break;
            case CHAT: e.add(E_RST); e.add(E_NAME); e.add(E_QTH); e.add(E_ASK); e.add(E_RIG); e.add(E_ANT); e.add(E_WX); break;
            case SURPRISE_STEP: e.add(E_SURPRISE); break;
            case STORY_SKED: e.add(E_STORY); break;
            case CROWD: e.add(E_RST); e.add(E_NAME); e.add(E_QTH); e.add(E_WX); break;
            default: break;
        }
        return e;
    }

    /** In CW, what step n is, for his plan of the day. */
    static String planText(int n) {
        switch (n) {
            case ANSWER: return "TDY JUST UR CALL";
            case REPORT: return "TDY JUST RST";
            case GOODBYE: return "TDY RST ES 73";
            case FIRST_QSO: return "TDY A WHOLE QSO";
            case NAME_STEP: return "TDY JUST NAMES";
            case QTH_STEP: return "TDY JUST QTH";
            case INTRO: return "TDY NAME ES QTH";
            case ASK_STEP: return "TDY U ASK ME";
            case STATION: return "TDY RIG ES ANT";
            case WEATHER: return "TDY WX";
            case CHAT: return "TDY A LONGER QSO";
            case SURPRISE_STEP: return "TDY A SURPRISE QUESTION HI";
            case STORY_SKED: return "TDY I TELL U A STORY";
            case CALL_CQ: return "TDY U CALL CQ <BT> I ANS U";
            case LEAD: return "TDY U LEAD <BT> U CALL CQ <BT> I ANS U";
            case CROWD: return "TDY QRM <BT> COPY ONLY ME <BT> I AM IN THE MIDDLE";
            case RELAY: return "TDY A RELAY";
            default: return "TDY A QSO WID A NEW FRIEND";
        }
    }

    /** In CW, what comes after step n, for his goodbye; "" after the last. */
    static String nextText(int n) { return n >= 1 && n < SKEDS ? "NXT TIME " + TOPIC[n] : ""; }

    /** One CQ, slow, as he calls when the frequency is quiet. */
    String cq(Dsp.Rng r) { return r.chance(0.3) ? "CQ FISTS CQ FISTS DE " + call + " " + call + " K" : "CQ CQ CQ DE " + call + " " + call + " QRS PSE K"; }

    /**
     * What he sends now while nobody is in a sked with him: one or two CQs, and now and then a slow station answers and
     * they have a short QSO the user can listen to (visitor is that station, operator 1, or null).
     */
    List<Qso.Tx> cycle(Dsp.Rng r, Qso.Op visitor, String greet) {
        List<Qso.Tx> t = new ArrayList<>();
        t.add(new Qso.Tx(0, cq(r), 1, 0.5));
        if (visitor == null) { if (r.chance(0.6)) t.add(new Qso.Tx(0, cq(r), 1, 7)); return t; }
        String v = visitor.call, E = call;
        String vn = visitor.name == null ? "OM" : visitor.name, vq = visitor.city == null ? "" : visitor.city;
        String rep = (5) + "" + (6 + r.nextInt(4)) + "9", back = "5" + (7 + r.nextInt(3)) + "9";
        t.add(new Qso.Tx(1, E + " DE " + v + " " + v + " K", 1, 3));
        t.add(new Qso.Tx(0, v + " DE " + E + " <BT> " + greet + " OM TNX FER CALL <BT> UR RST " + rep + " " + rep + " <BT> NAME HR " + name + " " + name
            + " <BT> QTH " + qth + " <BT> HW? " + v + " DE " + E + " K", 1, 1.5));
        t.add(new Qso.Tx(1, E + " DE " + v + " <BT> R TNX " + name + " <BT> UR RST " + back + " " + back + " <BT> NAME " + vn + " " + vn
            + (vq.isEmpty() ? "" : " <BT> QTH " + vq) + " <BT> RIG " + (visitor.rig == null ? "TCVR" : visitor.rig) + " <BT> TNX FER QSO 73 " + E + " DE " + v + " K", 1, 2));
        t.add(new Qso.Tx(0, v + " DE " + E + " <BT> R TNX " + vn + " FB <BT> HPE CUAGN <BT> 73 " + v + " DE " + E + " <SK>", 1, 1.5));
        t.add(new Qso.Tx(1, "TU EE", 1, 1));
        return t;
    }

    /**
     * Step n run with a learner who sends what he would tell them to send: the overs in order, his as who 0 and the
     * learner's as who 1. With demo it is a QSO with a visitor, as he works one for the user to hear first (it starts
     * with a CQ and has none of his teaching); otherwise the learner's lines are the user's own, to read before the step.
     */
    List<Qso.Tx> rehearse(Profile learner, int n, Qso.Scene sc, Dsp.Rng r, boolean demo) {
        Memory mm = new Memory();
        for (int i = 1; i < clamp(n); i++) mm.finish(i);
        mm.last = Math.max(1, clamp(n) - 1);
        Sked k = new Sked(this, mm, learner, n, false, r, sc, demo);
        List<Qso.Tx> out = new ArrayList<>();
        Qso.Tx t = k.silence(1.5);
        if (t != null) out.add(new Qso.Tx(0, t.text, 1, 1));
        for (int i = 0; i < 24 && !k.done(); i++) {
            String l = k.line();
            if (l == null) break;
            out.add(new Qso.Tx(1, l, 1, 2));
            t = k.hear(Heard.parse(l, k.expect()), 4, 0, 15);
            if (t != null) out.add(new Qso.Tx(0, t.text, 1, Math.max(1, t.pause)));
        }
        return out;
    }

    /** The user's own lines for step n, to read before it: what they will send if all goes well. */
    List<String> lines(Profile me, int n) {
        List<String> l = new ArrayList<>();
        if (n == RELAY || n == STRANGER) return l;
        List<Qso.Tx> tx = rehearse(me, n, new Qso.Scene(5, 12), new Dsp.Rng(n * 7919L + 13), false);
        for (int i = 0; i < tx.size(); i++) {
            Qso.Tx t = tx.get(i);
            if (t.who != 1) continue;
            // His surprise question is not known before; a YES or a NO answers any of them.
            boolean surprise = n == SURPRISE_STEP && i > 0 && tx.get(i - 1).text.contains("BTW ");
            l.add(surprise ? "YES K" : t.text);
        }
        return l;
    }

    /** At the next sked he says one thing about the QSO with the stranger, taken from what was missing in it. */
    static String debrief(Partner.Contact c) {
        String who = c.call == null || c.call.isEmpty() ? "THE NEW STN" : c.call;
        if (c.overs == 0) return "";
        if (c.yourName == null || c.yourName.isEmpty()) return "UR QSO WID " + who + " FB <BT> NXT TIME SEND UR NAME 2 TIMES";
        if (c.yourQth == null || c.yourQth.isEmpty()) return "UR QSO WID " + who + " FB <BT> NXT TIME TELL UR QTH";
        if (!c.complete) return "UR QSO WID " + who + " FB <BT> NXT TIME END WID 73";
        return "UR QSO WID " + who + " VY FB <BT> U ARE READY FER ANY QSO";
    }

    // ---- what he remembers ----

    /**
     * Between skeds: the last step, those done, those done without any help (a star), the elements that needed help last
     * time, and his sending speed. Saved as text; the twelve skeds of 2.24.0 are read into the steps they became.
     */
    static final class Memory {
        int last, done, clean, eff = 10;
        long day;
        final List<Integer> hard = new ArrayList<>();
        String debrief = "";

        boolean finished(int n) { return (done >> (n - 1) & 1) != 0; }
        /** Whether step n was done once without any help. */
        boolean star(int n) { return (clean >> (n - 1) & 1) != 0; }
        /** The first step not yet done, or the last one when all are. */
        int next() { for (int n = 1; n <= SKEDS; n++) if (!finished(n)) return n; return SKEDS; }
        void finish(int n) { done |= 1 << (n - 1); }
        void star(int n, boolean on) { if (on) clean |= 1 << (n - 1); }
        /** His spacing speed for a learner who listens at userEff WPM: that, moved by what he learned in the skeds (eff starts at 10). */
        int effFor(int userEff, int charWpm) { return Math.max(6, Math.min(charWpm, userEff + eff - 10)); }

        String save() {
            StringBuilder h = new StringBuilder();
            for (int e : hard) { if (h.length() > 0) h.append(','); h.append(e); }
            return last + "|" + done + "|" + day + "|" + eff + "|" + h + "|" + debrief.replace('|', ' ') + "|" + clean + "|2";
        }

        /** The skeds of 2.24.0 (index 1 to 12) and the steps each one became. */
        private static final int[][] OLD = {{}, {1, 2, 3, 4}, {5}, {6, 7}, {8}, {9}, {10, 11}, {12}, {14, 15}, {13}, {16}, {17}, {18}};

        static Memory load(String s) {
            Memory m = new Memory();
            if (s == null || s.isEmpty()) return m;
            String[] p = s.split("\\|", -1);
            try {
                m.last = Integer.parseInt(p[0]); m.done = Integer.parseInt(p[1]); m.day = Long.parseLong(p[2]); m.eff = Integer.parseInt(p[3]);
                if (p.length > 4 && !p[4].isEmpty()) for (String x : p[4].split(",")) m.hard.add(Integer.parseInt(x));
                if (p.length > 5) m.debrief = p[5];
                if (p.length > 7 && p[7].equals("2")) m.clean = Integer.parseInt(p[6]);
                else {
                    int d = 0, last = 0;
                    for (int k = 1; k < OLD.length; k++) if ((m.done >> (k - 1) & 1) != 0) for (int x : OLD[k]) d |= 1 << (x - 1);
                    if (m.last >= 1 && m.last < OLD.length) for (int x : OLD[m.last]) last = Math.max(last, x);
                    m.done = d; m.last = last;
                }
            } catch (RuntimeException e) { return new Memory(); }
            return m;
        }
    }

    // ---- what his overs mean, for the Meaning switch ----

    private static final Map<String, String> PLAIN = new HashMap<>();
    static {
        String[] d = {
            "DE", "from", "K", "over", "KN", "over (only you)", "<BT>", "—", "<SK>", "(end of contact)", "R", "received", "RR", "all received",
            "TNX", "thanks", "TU", "thank you", "FER", "for", "FB", "great", "UR", "your", "U", "you", "HR", "here", "HW", "how",
            "CPY", "copy", "RST", "signal report", "RPRT", "report", "QTH", "location", "WX", "weather", "ANT", "antenna", "RIG", "radio",
            "PWR", "power", "ES", "and", "OM", "old man (friend)", "GM", "good morning", "GA", "good afternoon", "GE", "good evening",
            "PSE", "please", "AGN", "again", "NW", "now", "TDY", "today", "TMW", "tomorrow", "SKED", "a meeting on the air", "QRG", "frequency",
            "CU", "see you", "CUAGN", "see you again", "HPE", "hope", "73", "best regards", "QSO", "contact", "VY", "very", "GUD", "good",
            "NXT", "next", "SRI", "sorry", "QRM", "interference", "QRS", "send slower", "QRX", "wait", "STN", "station", "WID", "with",
            "ABT", "about", "SMTHG", "something", "EG", "for example", "ANS", "answer", "CMG", "coming", "ELMER", "mentor",
            "HI", "(laughter)", "BTW", "by the way", "XYL", "wife", "NR", "number", "MIN", "minutes", "W", "watts", "C", "°C",
            "PROB", "problem", "QSP", "relay", "WRKD", "worked", "HLP", "help", "YRS", "years", "QRP", "low power (5 W or less)",
            "FISTS", "(a CW club)", "CQ", "calling anyone", "1ST", "first", "TIME", "time", "ALL", "all", "OK", "OK",
            "THATS", "that is", "BK", "back to you", "EE", "(dit dit: bye)", "<AR>", "(end of message)", "CL", "closing down",
        };
        for (int i = 0; i + 1 < d.length; i += 2) PLAIN.put(d[i], d[i + 1]);
    }

    /** A plain-English reading of a CW over: abbreviations spelled out, other words kept. */
    static String plain(String cw) {
        StringBuilder b = new StringBuilder();
        for (String w : cw.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            String q = w.endsWith("?") && w.length() > 1 ? w.substring(0, w.length() - 1) : w;
            String p = PLAIN.get(q);
            if (b.length() > 0) b.append(' ');
            b.append(p == null ? q : p).append(w.endsWith("?") && w.length() > 1 ? "?" : "");
        }
        return b.toString().replace(" — ", " · ").replace("—", "·");
    }

    // ---- a sked ----

    /** One step with the user: a short QSO that teaches one new thing. A Live like a partner or the net. */
    static final class Sked implements Live {
        static final int CALL = 0, RUN = 1, CLOSE = 2, LEAD_CQ = 3, LEAD_RUN = 4, OVER = 5;

        final Elmer e;
        private final boolean viaCq, demo;
        private final int start;
        /** He in this scene, for the greeting and the weather. */
        private final Qso.Op o;
        private final String wx;
        final Memory m;
        final Profile me;
        final int n;
        private final Dsp.Rng r;
        private final List<Integer> todo = new ArrayList<>();
        private final Set<Integer> got = new HashSet<>(), helped = new HashSet<>(), missed = new HashSet<>();
        private final Set<String> told = new HashSet<>();
        private final List<Qso.Tx> plan = new ArrayList<>();
        private final String rep;
        private final String[] surprise;
        private int stage, silences, tries, overs;
        private boolean closed, gotName, leadRst, leadName, leadQth, recorded;
        private String lastText = "", userName = "", meaning = "";
        private Set<String> others = new HashSet<>();

        /** viaCq: the user answered his CQ (their call over comes next); otherwise the step begins as it is set to. */
        Sked(Elmer e, Memory m, Profile me, int n, boolean viaCq, Dsp.Rng r) { this(e, m, me, n, viaCq, r, null, false); }
        Sked(Elmer e, Memory m, Profile me, int n, boolean viaCq, Dsp.Rng r, Qso.Scene scene) { this(e, m, me, n, viaCq, r, scene, false); }

        /** demo: a QSO with a visitor that shows the step, as he works one for the user to hear; me is then the visitor. */
        Sked(Elmer e, Memory m, Profile me, int n, boolean viaCq, Dsp.Rng r, Qso.Scene scene, boolean demo) {
            this.e = e; this.m = m; this.me = me; this.r = r; this.viaCq = viaCq; this.demo = demo;
            o = e.now(scene); wx = wxText(o);
            int k = clamp(n);
            // The relay and the stranger are not his to run: answering his CQ then is a friendly chat with everything in it.
            this.n = k == RELAY || k == STRANGER ? CHAT : k;
            int st = start(this.n);
            if (demo && (st == SKED_CALL || st == DIRECT)) st = CQ_ANSWER;
            start = st;
            rep = "5" + (7 + r.nextInt(3)) + "9";
            String[][] pool = {
                {"HW LONG HAM?", "YRS YR NEW NOVICE MONTH MONTHS WEEK WEEKS"},
                {"WAT KEY U USE?", "KEY PADDLE BUG STRAIGHT KEYER IAMBIC COOTIE SIDESWIPER PADDLES"},
                {"QRP?", "QRP QRO W WATTS"},
                {"U LIKE CW?", "LIKE LOVE FB CW"},
                {"U HAVE QSL CARD?", "QSL BURO LOTW EQSL CARD"},
                {"ANY DX LATELY?", "DX WRKD NIL"},
            };
            surprise = pool[r.nextInt(pool.length)];
            gotName = !demo && (m.finished(NAME_STEP) || m.last > NAME_STEP);
            List<Integer> el = elements(this.n);
            if (demo && this.n == ANSWER) el.add(E_RST);   // heard first, answering goes on to the report
            if (!el.isEmpty()) {
                todo.add(el.get(0));
                // What needed help last time comes next, after the first thing.
                if (!demo) for (int x : m.hard) if (el.contains(x) && !todo.contains(x)) todo.add(x);
                for (int x : el) if (!todo.contains(x)) todo.add(x);
            }
            if (lead()) stage = viaCq ? CALL : LEAD_CQ;
            else stage = start == DIRECT && !viaCq ? RUN : CALL;
            if (!viaCq) {
                if (start == CQ_ANSWER) plan.add(tx(e.cq(r), 1));
                else if (start == SKED_CALL) plan.add(tx(me.call + " " + me.call + " DE " + e.call + " " + e.call + " SKED K", 1));
                else if (start == DIRECT) plan.add(tx(first(false, ""), 1));
                else if (!demo) plan.add(tx(sign() + " <BT> " + greet() + " " + who() + " <BT> " + planText(this.n) + " <BT> PSE CALL CQ NW K", 1));
            }
        }

        private static Qso.Tx tx(String text, double pause) { return new Qso.Tx(0, text.replaceAll("\\s+", " ").trim(), 1, pause); }
        private boolean lead() { return n == LEAD || n == CALL_CQ; }
        private String greet() { return Qso.greeting(o.hour); }
        private String who() { return gotName ? me.name : "OM"; }
        private String sign() { return me.call + " DE " + e.call; }
        int sked() { return n; }
        int helps() { return helped.size(); }
        boolean complete() { return stage == OVER && (lead() ? leadRst : got.containsAll(todo)); }
        /** For the crowd: how far the sked has come, 0 to 1; the other stations come closer as it goes on. */
        double progress() { return todo.isEmpty() ? 0 : Math.min(1, got.size() / (double) todo.size()); }
        /** For the page: the things of this step done so far, and how many there are (the call, or the report when you lead, counts as one). */
        int gotCount() { return lead() ? (leadRst ? 1 : 0) : todo.isEmpty() ? (stage == OVER ? 1 : 0) : got.size(); }
        int allCount() { return lead() || todo.isEmpty() ? 1 : todo.size(); }
        /** The words the other stations near him have sent, so a copy of theirs can be told apart from a miss. */
        void others(Set<String> w) { others = w == null ? new HashSet<String>() : w; }
        /** A plain-English reading of his last over. */
        String meaning() { return meaning; }
        /** What is practised now, for the header: the current element, or "" before and after. */
        String now() {
            if (lead()) return "you lead";
            int c = current();
            return c < 0 ? "" : label(c);
        }
        static String label(int el) {
            switch (el) { case E_RST: return "reports"; case E_NAME: return "your name"; case E_QTH: return "your QTH"; case E_ASK: return "you ask him";
                case E_RIG: case E_ANT: return "rig and antenna"; case E_WX: return "weather"; case E_SURPRISE: return "a surprise question"; default: return "a story"; }
        }

        private int current() { if (stage != RUN) return -1; for (int x : todo) if (!got.contains(x)) return x; return -1; }

        private Qso.Tx out(Qso.Tx t) {
            if (t == null) return null;
            lastText = t.text; meaning = plain(t.text);
            if (t.text.endsWith("<SK>")) { closed = true; stage = OVER; record(); }
            return t;
        }

        public String call() { return e.call; }
        public int stage() { return stage == CALL || stage == LEAD_CQ ? Partner.CALL : stage == CLOSE ? Partner.BYE : stage == OVER ? Partner.DONE : Partner.EXCHANGE; }
        public boolean done() { return closed; }
        public String suggest() { return ""; }
        public String hint() { return ""; }
        public Heard.Expect expect() {
            Heard.Expect x = Heard.Expect.of(e.call, e.name, e.qth, me);
            x.addNames(surprise[1]);
            x.addNames("SUNNY CLOUDY CLDY RAIN SNOW FOG WINDY COLD HOT WARM OVERCAST CLEAR DRY WET HLP HELP YES NO NEW PADDLE BUG STORY WOW NICE");
            return x;
        }
        public Partner.Contact result() {
            Partner.Contact c = new Partner.Contact();
            c.call = e.call; c.name = e.name; c.qth = e.qth; c.rstSent = ""; c.rstRcvd = rep; c.complete = complete(); c.overs = 0;
            return c;
        }

        // ---- quiet ----

        public Qso.Tx silence(double seconds) {
            if (closed) return null;
            if (!plan.isEmpty()) {
                if (seconds < plan.get(0).pause) return null;
                Qso.Tx t = plan.remove(0);
                return out(new Qso.Tx(t.who, t.text, t.speed, 0));
            }
            if (seconds < NUDGE_S) return null;
            silences++;
            if (stage == CLOSE) return out(tx("R R " + who() + " <BT> CUAGN <BT> 73 TU <SK>", 0));
            if (silences >= SILENCES) return out(tx("NO PROB " + who() + " <BT> CUAGN SAME QRG <BT> 73 <SK>", 0));
            return out(help(silences > 1 ? "AGN " : ""));
        }

        /** What he waits for now, as the line he would tell the learner to send; null when nothing is awaited. */
        String line() {
            switch (stage) {
                case CALL: return e.call + " DE " + me.call + " K";
                case LEAD_CQ: return "CQ CQ CQ DE " + me.call + " " + me.call + " K";
                case LEAD_RUN:
                    if (leadRst) return "TNX FER QSO <BT> 73 " + e.call + " DE " + me.call + " <SK>";
                    return n == CALL_CQ ? e.call + " DE " + me.call + " <BT> UR RST 599 599 K"
                        : e.call + " DE " + me.call + " <BT> UR RST 599 599 <BT> NAME " + me.name + " <BT> QTH " + me.qth + " <BT> HW? K";
                case CLOSE: return "TNX FER QSO <BT> 73 <SK>";
                case RUN: {
                    int c = current();
                    if (c < 0) return null;
                    String s = model(c);
                    return s.endsWith(" K") || s.endsWith("<SK>") ? s : s + " K";
                }
                default: return null;
            }
        }

        /** A sentence to copy for what he waits for now. */
        private Qso.Tx help(String pre) {
            String l = line();
            if (l == null) return null;
            if (stage == RUN) helped.add(current());
            return tx(pre + "SEND: " + l, 0.8);
        }

        private String model(int el) {
            switch (el) {
                case E_RST: return "UR RST 599 599";
                case E_NAME: return "NAME HR " + me.name + " " + me.name;
                case E_QTH: return "QTH " + me.qth + " " + me.qth;
                case E_ASK: return told.contains("RIG") ? told.contains("ANT") ? "UR WX?" : "UR ANT?" : "UR RIG?";
                case E_RIG: return "RIG " + (me.rig.isEmpty() ? "TCVR 100 W" : me.rig);
                case E_ANT: return "ANT " + (me.ant.isEmpty() ? "DIPOLE" : me.ant);
                case E_WX: return "WX HR CLOUDY";
                case E_SURPRISE: return surpriseModel();
                default: return "FB <BT> MY FIRST QSO WAS LAST YEAR HI";
            }
        }
        private String surpriseModel() {
            switch (surprise[0]) {
                case "HW LONG HAM?": return "NEW HAM <BT> 1 YR";
                case "WAT KEY U USE?": return "PADDLE";
                case "QRP?": return "NO <BT> " + me.power + " W";
                case "U LIKE CW?": return "YES I LIKE CW";
                case "U HAVE QSL CARD?": return "YES QSL VIA BURO";
                default: return "NO DX YET";
            }
        }

        // ---- the user's over ----

        public Qso.Tx hear(Heard h, double seconds, double offsetHz, double userWpm) {
            if (closed) return null;
            silences = 0; overs++;
            List<String> u = words(h);
            boolean wantsHelp = u.contains("HLP") || u.contains("HELP") || u.size() == 1 && u.get(0).equals("?");
            boolean again = (h.requests.contains("AGN") || h.requests.contains("RPT") || h.requests.contains("QRS")) && h.questions.isEmpty() && h.values.isEmpty() && h.report == null;
            if (again) {
                boolean qrs = h.requests.contains("QRS");
                if (qrs) m.eff = Math.max(6, m.eff - 1);
                return out(new Qso.Tx(0, lastText.isEmpty() ? "QRZ? DE " + e.call + " K" : lastText, qrs ? 0.75 : 1, 1));
            }
            if (wantsHelp) return out(help(""));
            if (h.unreadable) return out(tx("SRI ? <BT> PSE AGN K", 1));
            String answers = answer(h);
            switch (stage) {
                case CALL: return out(opening(answers));
                case LEAD_CQ:
                    if (u.contains("CQ")) { stage = LEAD_RUN; return out(tx(me.call + " DE " + e.call + " " + e.call + " K", 1.5)); }
                    return out(tx("PSE CALL CQ <BT> I ANS U K", 1));
                case LEAD_RUN: return out(lead(h, u, answers));
                case CLOSE: return out(tx(seq(answers, "R R " + who(), demo ? "" : "CUAGN", "73 TU <SK>"), 1.2));
                default: return out(run(h, u, answers));
            }
        }

        /** His answer to the user's call: the first real over, or for the first step (only the call) his kind goodbye. */
        private Qso.Tx opening(String answers) {
            if (lead()) { stage = LEAD_CQ; return tx(first(true, answers), 1.2); }
            stage = RUN;
            if (todo.isEmpty()) {
                StringBuilder b = new StringBuilder(sign()).append(" <BT> ").append(greet()).append(' ').append(who()).append(" TNX FER CALL <BT> ");
                if (!answers.isEmpty()) b.append(answers).append(" <BT> ");
                if (m.last == 0) b.append("I AM UR ELMER <BT> NO STRESS HI <BT> ");
                return tx(b.append(seq("UR CALL WAS FB", "THATS ALL TDY", nextText(n), "73 CUAGN <SK>")).toString(), 1.2);
            }
            return tx(first(true, answers), 1.2);
        }

        /**
         * His first real over: the greeting, what he remembers, the plan of the day, then the first thing of the step,
         * said about himself and asked. afterCall: the user has called him (thanked when it was an answer to his CQ).
         */
        private String first(boolean afterCall, String answers) {
            StringBuilder b = new StringBuilder(sign()).append(" <BT> ").append(greet()).append(' ').append(who());
            b.append(afterCall && (viaCq || start == CQ_ANSWER) ? " TNX FER CALL <BT> " : " <BT> ");
            if (!answers.isEmpty()) b.append(answers).append(" <BT> ");
            if (!demo) {
                if (m.last == 0) b.append("I AM UR ELMER <BT> NO STRESS HI <BT> ");
                else if (!m.debrief.isEmpty()) { b.append(m.debrief).append(" <BT> "); m.debrief = ""; }
                else if (!m.hard.isEmpty() && todo.contains(m.hard.get(0))) b.append("LAST TIME ").append(ELEMENT[m.hard.get(0)]).append(" NEEDED HELP <BT> NO PROB <BT> ");
                b.append(planText(n)).append(" <BT> ");
            }
            if (lead()) return b.append("PSE CALL CQ NW K").toString();
            int c = todo.isEmpty() ? E_RST : todo.get(0);
            if (c == E_RST) return b.append("UR RST ").append(rep).append(' ').append(rep).append(" <BT> HW CPY? ").append(sign()).append(" K").toString();
            return b.append(say(c)).append(" K").toString();
        }

        /** A turn of the QSO: what the user gave is acknowledged, then the next thing is said and asked, or the goodbye. */
        private Qso.Tx run(Heard h, List<String> u, String answers) {
            int c = current();
            // In the crowd: words of the other stations that are not the user's own mean the wrong station was copied.
            if (n == CROWD && copiedOthers(u)) { tries++; missed.add(c < 0 ? E_RST : c); return tx("THAT WAS THE OTHER STN <BT> COPY ONLY ME <BT> I AM IN THE MIDDLE <BT> AGN" + (c >= 0 ? " " + question(c) : "") + " K", 1.2); }
            List<String> acks = new ArrayList<>();
            boolean asked = !h.questions.isEmpty();
            // Everything the over answers counts, also what was not asked yet.
            for (int x : todo) {
                if (got.contains(x)) continue;
                if (x == E_ASK ? asked : x == E_SURPRISE || x == E_STORY ? x == c && reacts(x, h, u) : gives(x, h, u)) {
                    got.add(x); acks.add(ack(x, h, u));
                }
            }
            if (!answers.isEmpty()) acks.add(answers);
            if (c >= 0 && !got.contains(c)) {
                // The thing asked for is not there.
                tries++;
                missed.add(c);
                String head = acks.isEmpty() ? "" : join(acks) + " <BT> ";
                if (tries >= 3) { tries = 0; helped.add(c); return tx(head + "SEND: " + model(c) + " K", 1.2); }
                return tx(head + shortQuestion(c) + " K", 1.2);
            }
            tries = 0;
            int next = current();
            String head = acks.isEmpty() ? "R" : join(acks);
            if (next < 0) return goodbye(head);
            return tx(head + " <BT> " + say(next) + " K", 1.2);
        }

        /** The step is done: his thanks and praise, what comes next time, and 73; the user's 73 ends it when it is theirs to end. */
        private Qso.Tx goodbye(String head) {
            String praise = demo ? "" : helped.isEmpty() && missed.isEmpty() ? "VY FB <BT> ALL OK FIRST TIME" : helped.isEmpty() ? "FB" : "FB <BT> NO PROB";
            String nx = demo ? "" : nextText(n);
            if (youClose(n)) { stage = CLOSE; return tx(seq(head, "TNX FER QSO " + who(), praise, nx, "73 " + sign() + " K"), 1.2); }
            return tx(seq(head, praise, nx, "73 CUAGN " + who() + " <SK>"), 1.2);
        }

        /** He says it about himself first, then asks. */
        private String say(int el) {
            switch (el) {
                case E_NAME: told.add("NAME"); return "NAME HR IS " + e.name + " " + e.name + " <BT> UR NAME?";
                case E_QTH: told.add("QTH"); return "QTH HR IS " + e.qth + " <BT> UR QTH?";
                case E_ASK: return "NW U ASK ME SMTHG";
                case E_RIG: case E_ANT: {
                    StringBuilder b = new StringBuilder();
                    if (!told.contains("RIG")) { b.append("RIG HR ").append(e.rig).append(" <BT> "); told.add("RIG"); }
                    if (!told.contains("ANT")) { b.append("ANT ").append(e.ant).append(" <BT> "); told.add("ANT"); }
                    boolean rigGot = got.contains(E_RIG), antGot = got.contains(E_ANT);
                    return b.append(rigGot ? "UR ANT?" : antGot ? "UR RIG?" : "UR RIG ES ANT?").toString();
                }
                case E_WX: told.add("WX"); return "WX HR " + wx + " <BT> UR WX?";
                case E_SURPRISE: return "BTW " + surprise[0];
                case E_STORY: return "BTW " + e.stories[r.nextInt(e.stories.length)] + " HI <BT> ES U?";
                default: return "UR RST " + rep + " <BT> HW CPY?";
            }
        }

        private String question(int el) { String s = say(el); int q = s.lastIndexOf("<BT>"); return q < 0 ? s : s.substring(q + 5); }

        private String shortQuestion(int el) {
            switch (el) {
                case E_RST: return "UR RST?";
                case E_NAME: return "NAME?";
                case E_QTH: return "QTH?";
                case E_ASK: return "U ASK ME <BT> ANY QUESTION";
                case E_RIG: return got.contains(E_ANT) ? "ES UR RIG?" : "UR RIG?";
                case E_ANT: return got.contains(E_RIG) ? "ES UR ANT?" : "UR ANT?";
                case E_WX: return "UR WX?";
                case E_SURPRISE: return surprise[0];
                default: return "ES U?";
            }
        }

        /** Whether the over gives this element. */
        private boolean gives(int el, Heard h, List<String> u) {
            switch (el) {
                case E_RST: return h.report != null || hasReport(u);
                case E_NAME: return h.values.containsKey("NAME") || u.contains(me.name.toUpperCase(Locale.ROOT)) && !me.name.isEmpty();
                case E_QTH: return h.values.containsKey("QTH") || containsAll(u, me.qth) && (u.contains("QTH") || current() == E_QTH);
                case E_RIG: return h.values.containsKey("RIG") || containsAll(u, me.rig) && current() == E_RIG;
                case E_ANT: return h.values.containsKey("ANT") || containsAll(u, me.ant) && (current() == E_RIG || current() == E_ANT);
                case E_WX: {
                    if (h.values.containsKey("WX")) return true;
                    for (String w : new String[]{"SUNNY", "CLOUDY", "CLDY", "RAIN", "SNOW", "FOG", "WINDY", "COLD", "HOT", "WARM", "OVERCAST", "CLEAR", "DRY", "WET", "SUN"}) if (u.contains(w)) return true;
                    return false;
                }
                default: return false;
            }
        }

        /** A reaction to his question or story: something sensible, a YES or a NO will do. */
        private boolean reacts(int el, Heard h, List<String> u) {
            List<String> w = new ArrayList<>(u);
            w.remove(e.call); w.remove(me.call); w.remove("DE");
            if (w.isEmpty()) return false;
            if (el == E_STORY) return h.known >= 0.3 || w.size() >= 2;
            if (w.contains("YES") || w.contains("NO") || w.contains("NIL")) return true;
            for (String k : surprise[1].split(" ")) if (w.contains(k)) return true;
            if (surprise[0].startsWith("HW LONG")) for (String x : w) if (x.matches("[0-9]+")) return true;
            return false;
        }

        /** What he says to what the user told: their own words back, warmly. */
        private String ack(int el, Heard h, List<String> u) {
            switch (el) {
                case E_RST: { String rp = h.report != null ? h.report : firstReport(u); return "R TNX FER RPRT" + (rp == null ? "" : " " + rp); }
                case E_NAME: {
                    String v = value(h, u, "NAME"); if (v == null) v = value(h, u, "OP"); if (v == null) v = me.name;
                    v = v.split(" ")[0]; userName = v;
                    boolean knew = gotName; gotName = true;
                    return knew ? "R " + v + " GUD TO HR U AGN" : "R FB " + v + " <BT> NICE TO MEET U";
                }
                case E_QTH: { String v = value(h, u, "QTH"); if (v == null) v = me.qth; return "R " + v + " FB QTH"; }
                case E_RIG: { String v = value(h, u, "RIG"); return "R " + (v == null ? "" : v + " ") + "FB RIG"; }
                case E_ANT: {
                    String v = value(h, u, "ANT"); if (v == null) v = me.ant;
                    boolean same = v != null && !v.isEmpty() && e.ant.contains(v.split(" ")[0]);
                    return "R " + (v == null ? "" : v + " ") + "FB ANT" + (same ? " <BT> SAME AS MINE HI" : "");
                }
                case E_WX: return "R TNX FER WX";
                case E_SURPRISE: return "R FB TNX";
                case E_STORY: return "HI HI <BT> FB";
                case E_ASK: return "";   // his answers to the question follow
                default: return "R";
            }
        }

        /** The value after a key word in the over, without HR and IS ("NAME HR IS JACEK" gives JACEK); null when there is none. */
        private static String value(Heard h, List<String> u, String key) {
            int i = u.indexOf(key);
            if (i >= 0) {
                int j = i + 1;
                while (j < u.size() && (u.get(j).equals("HR") || u.get(j).equals("IS") || u.get(j).equals("<BT>"))) j++;
                StringBuilder b = new StringBuilder();
                for (int k = j; k < u.size() && k < j + 3; k++) {
                    String w = u.get(k);
                    if (w.equals("?") || w.equals("DE") || w.equals("ES") || w.equals("UR") || w.equals("73") || isKey(w) || b.toString().endsWith(w)) break;
                    if (b.length() > 0) b.append(' ');
                    b.append(w);
                }
                if (b.length() > 0) return b.toString();
            }
            String v = h.values.get(key);
            if (v == null) return null;
            v = v.replaceAll("^(HR |IS )+", "").trim();
            return v.isEmpty() || v.equals("HR") || v.equals("IS") ? null : v;
        }
        private static boolean isKey(String w) { return w.equals("NAME") || w.equals("QTH") || w.equals("RIG") || w.equals("ANT") || w.equals("WX") || w.equals("RST") || w.equals("PWR") || w.equals("OP"); }

        /** His answers to the user's questions, from who he is. */
        private String answer(Heard h) {
            List<String> a = new ArrayList<>();
            for (String q : h.questions) {
                switch (q) {
                    case "NAME": a.add("NAME HR " + e.name + " " + e.name); told.add("NAME"); break;
                    case "QTH": a.add("QTH " + e.qth); told.add("QTH"); break;
                    case "RIG": a.add("RIG " + e.rig); told.add("RIG"); break;
                    case "ANT": a.add("ANT " + e.ant); told.add("ANT"); break;
                    case "WX": a.add("WX " + wx); told.add("WX"); break;
                    case "PWR": a.add("PWR " + e.power + " W"); break;
                    case "RST": a.add("UR RST " + rep + " " + rep); break;
                    case "AGE": a.add("AGE " + e.age + " HI"); break;
                    case "KEY": a.add("KEY HR PADDLE"); break;
                    case "JOB": a.add(e.age >= 65 ? "RETIRED HI" : "ENGINEER"); break;
                    case "HOBBY": a.add("CW ES GARDEN"); break;
                    case "QSL": a.add("QSL VIA BURO ES LOTW"); break;
                    case "CONDX": a.add("CONDX GUD HR"); break;
                    default: break;
                }
            }
            return join(a);
        }

        /**
         * The user leads: he follows, giving back what the user gives. In Call CQ he signs off once he has the report; in
         * You lead the user's 73 ends it.
         */
        private Qso.Tx lead(Heard h, List<String> u, String answers) {
            List<String> a = new ArrayList<>();
            boolean rst = h.report != null || hasReport(u), nm = h.values.containsKey("NAME"), qt = h.values.containsKey("QTH");
            boolean close = h.closings.contains("73") || h.closings.contains("SK") || u.contains("<SK>") || u.contains("TU") && leadRst;
            if (rst && !leadRst) { leadRst = true; a.add("R TNX FER RPRT <BT> UR RST " + rep + " " + rep); }
            if (nm && !leadName) { leadName = true; String v = value(h, u, "NAME"); v = v == null ? me.name : v.split(" ")[0]; userName = v; gotName = true; a.add("R " + v + " <BT> NAME HR " + e.name + " " + e.name); }
            if (qt && !leadQth) { leadQth = true; a.add("QTH " + e.qth); }
            if (!answers.isEmpty()) a.add(answers);
            if (n == CALL_CQ && leadRst) {
                String praise = demo ? "" : helped.isEmpty() ? "UR CQ WAS FB" : "FB";
                return tx(seq(sign(), a.isEmpty() ? "R" : join(a), praise, demo ? "" : nextText(n), "73 CUAGN " + who() + " <SK>"), 1.2);
            }
            if (close && leadRst) {
                return tx((a.isEmpty() ? "R " : join(a) + " <BT> ") + "TNX " + who() + (demo ? "" : " <BT> FB U LEAD VY WELL") + " <BT> 73 TU <SK>", 1.2);
            }
            if (a.isEmpty()) {
                tries++;
                if (tries >= 3) { tries = 0; return help(""); }
                return tx(sign() + " <BT> UR RPRT? K", 1);
            }
            tries = 0;
            return tx(sign() + " <BT> " + join(a) + " <BT> BK", 1.2);
        }

        private static final Set<String> COMMON = new HashSet<>(Arrays.asList("DE", "K", "KN", "R", "RR", "TNX", "TU", "FER", "UR", "ES", "HR", "IS", "NAME", "OP", "QTH", "RST", "RIG", "ANT",
            "WX", "PWR", "W", "C", "TEMP", "FB", "GM", "GA", "GE", "OM", "73", "CQ", "QSO", "BK", "AGN", "HW", "CPY", "SO", "NW", "PSE", "<BT>", "<SK>", "<KN>", "<AR>", "BT", "SK", "AR",
            "599", "579", "589", "559", "5NN", "57N", "58N", "CALL", "GUD", "TO", "U", "ME", "AND", "THE", "IN", "AT", "VY", "HPE", "CUAGN", "CU", "DR", "MY", "AS", "ON", "OK", "YES", "NO"));
        /** Whether the over holds at least two of the other stations' words that are not common words and not the user's own. */
        private boolean copiedOthers(List<String> u) {
            if (others.isEmpty()) return false;
            Set<String> mine = new HashSet<>();
            for (String x : (me.call + " " + me.name + " " + me.qth + " " + me.rig + " " + me.ant + " " + e.call + " " + e.name + " " + e.qth).split("\\s+")) mine.add(x);
            int k = 0;
            for (String w : u) if (others.contains(w) && !COMMON.contains(w) && !mine.contains(w) && !w.matches("\\d+")) k++;
            return k >= 2;
        }

        /** Notes what this step taught in the memory: once, when it ends or is left. A demo leaves no trace. */
        void record() {
            if (recorded || demo) return;
            recorded = true;
            m.last = n;
            m.hard.clear();
            for (int x : todo) if (helped.contains(x)) m.hard.add(x);
            if (complete()) {
                m.finish(n);
                boolean clean = helped.isEmpty() && missed.isEmpty();
                m.star(n, clean);
                if (clean) m.eff = Math.min(Math.max(6, m.eff + 1), 16);
            }
            if (helped.size() >= 2) m.eff = Math.max(6, m.eff - 1);
        }

        /** A plain summary for the card after the step. */
        String summary() {
            String t = TITLE[n - 1];
            // Left at once, before anything was said, leaves no card; a step he ended after the silences does, to try again.
            if (!complete()) return overs == 0 && silences == 0 ? "" : t + " with " + e.call + " ended early. That is fine: he is on " + num(KHZ) + " any time.";
            StringBuilder b = new StringBuilder(t + " with " + e.call + ": done");
            if (helped.isEmpty() && missed.isEmpty()) b.append(", all without help.");
            else if (helped.isEmpty()) b.append(".");
            else {
                b.append("; with help on ");
                int k = 0;
                for (int x : todo) if (helped.contains(x)) { if (k++ > 0) b.append(", "); b.append(label(x)); }
                b.append(".");
            }
            if (n < SKEDS) b.append(" Next: ").append(TITLE[n]).append(".");
            return b.toString();
        }
    }

    // ---- reading ----

    private static final Set<String> FRAME = new HashSet<>(Arrays.asList("BT", "<BT>", "K", "KN", "<KN>", "AR", "<AR>"));
    static List<String> words(Heard h) {
        List<String> w = new ArrayList<>();
        for (String s : h.tokens.isEmpty() ? h.text.toUpperCase(Locale.ROOT).replace("?", " ? ").trim().split("\\s+") : h.tokens.toArray(new String[0]))
            if (!s.isEmpty() && !FRAME.contains(s)) w.add(s.toUpperCase(Locale.ROOT));
        return w;
    }
    private static boolean hasReport(List<String> u) { return firstReport(u) != null; }
    private static String firstReport(List<String> u) { for (String w : u) if (w.matches("[1-5][1-9N][1-9N]")) return w.replace('N', '9'); return null; }
    private static boolean containsAll(List<String> u, String s) {
        if (s == null || s.trim().isEmpty()) return false;
        for (String w : s.toUpperCase(Locale.ROOT).trim().split("\\s+")) if (!u.contains(w)) return false;
        return true;
    }
    private static String join(List<String> a) { StringBuilder b = new StringBuilder(); for (String s : a) { if (s.isEmpty()) continue; if (b.length() > 0) b.append(" <BT> "); b.append(s); } return b.toString(); }
    /** The parts that are not empty, joined with <BT>. */
    private static String seq(String... parts) { return join(Arrays.asList(parts)); }
    static String num(double khz) { return String.format(Locale.ROOT, "%.0f", khz); }
}
