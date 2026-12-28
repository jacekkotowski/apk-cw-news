package pl.cwnews;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A slice of the 40 m CW band with made-up contacts on it. Every station sends in real time on its own frequency.
 * A station is a tone whose pitch is its distance from the dial. This class writes the tones as they reach the
 * receiver, at full strength; the receiver's filter (Rx) then decides what is heard, so tuning across the band sweeps
 * signals in and out. Each operator has a fist, fading with its own rhythm, and sometimes a chirp, hard keying,
 * a rough note or a drifting rig.
 * Pure Java and thread-safe: the audio thread renders, the UI thread reads activity and the text sent so far.
 */
final class Band {
    static final double LOW = 7000, HIGH = 7040, NEWS = 7020;
    /** The story station: a net from a Script, keyed only while the listener is tuned to it. */
    static final double STORY = 7010;
    /** The old-time weather station (WxStation), off the band edge and off the calling frequencies. Off unless the service turns it on. */
    static final double WX = 7017.0;
    /** Silence between two weather bulletins. */
    static final double WX_PAUSE_S = 60;
    private static final int STORY_CHUNK = 20;
    private static final int[] STORY_KEYS = {Fist.KEYER, Fist.BUG, Fist.STRAIGHT, Fist.SIDESWIPER};
    private static final double MIN_GAP_KHZ = 0.3, RAMP_S = 0.005, HARD_RAMP_S = 0.0007, PEAK = 0.6, CHIRP_S = 0.012, CLICK_REACH_HZ = 1500;
    private static final int LOG_CHARS = 700;
    /** Below this strength (about 40 dB under a full signal) a station cannot be copied. */
    private static final double UNHEARD = PEAK * 0.01;
    /** How strong a station that answers the user is: the path loss it is given, 1 to 7 dB (S8 to S9), and its deepest fading. */
    static final double ANSWER_LOSS_DB = 1, ANSWER_LOSS_PER_DB = 0.15, ANSWER_QSB_DB = 3;

    interface Headlines { String next(); }

    private static final class Op {
        double offsetKhz, strength, phase;
        // Fading: two slow rhythms, a random wander and, on some paths, a fast flutter.
        double depthDb, p1, p2, w1, w2, wander, wanderTarget, flutter, pf, wf;
        /** Gain at the start and at the end of the block being rendered. */
        double g0, g1;
        /** Whether the path to this operator reaches the auroral zone or lies in daylight, and the rate of the aurora's flutter. */
        boolean northern, day;
        double auroraW, auroraPhase;
        // Faults of the signal.
        double chirpHz, chirpNow, ramp = RAMP_S, driftKhzPerS, drifted, hum, humPhase, humStep;
        /** Echoes on a long path, in samples and as gains: a short multipath echo, and the round-the-world one. */
        double echoDelay, echoGain, echoSwing, rtwDelay, rtwGain;
        Fist fist;
        /**
         * On the bands other than 40 m: the strength the path gives now, which strength glides to (-1: none), how the
         * signal comes (Prop.VIA_*), and a power step below the station's full power (a beacon's 10, 1 and 0.1 W).
         */
        double target = -1, step = 1;
        int via;
        /** The aurora's hoarse note: its spread in Hz (0: a clean tone), its filter and level, the noise that roughens it and that noise's source. */
        double hoarse, ha, hk, rough;
        long noise = 0x2545F4914F6CDD1DL;
        /** Meteor scatter (pingWait from 0 up): the ping heard now, 0 to 1, how fast it dies away, and seconds to the next. */
        double ping, pingTau = 0.3, pingWait = -1;
    }

    private static final class Station {
        double khz;
        Qso qso;
        Op[] op = new Op[0];
        int next, who, wait, run, pos, wordIdx, onFrames, allFrames;
        Keying key;
        /** What this station sent lately, for its echoes; null until one of its operators has an echo. */
        double[] ring;
        int ringAt;
        /** Binaural: the last samples for the later ear, and where the station sat (-1 left, +1 right) at the end of the last block. */
        double[] bin, binE;
        int binAt, binEAt;
        double binPan;
        String[] words = new String[0];
        final StringBuilder log = new StringBuilder();
        /** The user's partner when this is a live contact, the words of the over being sent, finished lines, and frames waiting for the user. */
        Live live;
        final StringBuilder partial = new StringBuilder();
        final List<String> lines = new ArrayList<>();
        long idle;
        /** The story station's own random source (null: the band's), whether it holds its next over, the run it stops at, and where its current over begins in the log. */
        Dsp.Rng own;
        boolean hold;
        /** A fixed element speed (the weather station), or 0 to follow the band's speed. */
        double fixedWpm;
        /** With fixedWpm: the spacing speed (Farnsworth), or 0 for the same as fixedWpm. */
        double fixedEff;
        int stopRun = Integer.MAX_VALUE, logMark;
        /** For copy practice: the overs of this contact the listener heard (tuned to it at their start or end). */
        final List<Integer> heardWho = new ArrayList<>();
        final List<String> heardText = new ArrayList<>();
        boolean txHeard;
        /** A beacon: its dashes are no one tuning up, and its transmissions loop (or, for the beacon project, wait for the next turn). */
        boolean beacon;
        /** For a looping beacon: seconds between its messages; for the meteor station, seconds until it goes off. */
        double gap, left;
    }

    private final int rate;
    private final Dsp.Rng rng;
    private final Headlines headlines;
    private int month;
    private double hourUtc = 12;
    private long sinceClock;
    // Where the listener is, and what kind of day it is. Without a place there is no propagation.
    private boolean placed, weekend;
    private double lat, lon;
    private String contest;
    private final List<Station> slots = new ArrayList<>();
    private double wpm = 20, eff = 12, tone = 600, lo = Rx.lo(Rx.NORMAL, 600), hi = Rx.hi(Rx.NORMAL, 600);
    private int blocks;
    private final Sky sky;
    private int weather = Sky.AUTO;
    /** +1 when stations above the dial sound higher (CW), -1 when they sound lower (CW-R). */
    private int sign = 1;
    /** For follow(): frames since a station was last keyed inside the filter, and whether a contact is audible in it now. */
    private long quietFrames;
    private boolean busyHere;
    // The story: the script, its station (outside slots), the index of each call, the first line of the loaded chunk,
    // the line to go to once the current over stops (-1 none), and whether its next or current over is in the filter.
    private Script story;
    private Station st;
    private java.util.Map<String, Integer> storyIdx;
    private int chunkStart, cutTo = -1;
    private boolean storyTuned;
    // The weather station, the real observation (null: made up), the place it is for and that place's latitude (NaN: the listener's).
    private Station wx;
    private WxStation.Obs wxReal;
    private String wxPlace = "";
    private double wxLat = Double.NaN;
    private boolean wxTuned;
    // The regulars (null: none, the default), their own random source, the date, and the QRS net with its station.
    private Regulars regs;
    private final Dsp.Rng regRng;
    private int day = 1, dow = 3;
    private Station netSt;
    private Net net;
    private int netDay = -1;
    private boolean netTuned;
    // The Elmer on 7028 (null: none, the default): his station, its own random source, seconds to his next CQ,
    // seconds since he last keyed, whether the receiver hears him, and the stations that call around him in sked 10.
    private Elmer elmer;
    private Station elmSt;
    private Dsp.Rng elmRng;
    private double elmGap, elmQuiet;
    private boolean elmTuned;
    private final List<Station> qrmSt = new ArrayList<>();
    // The example he works for the user to hear first: the step it shows (0: none) and the visitor's call.
    private int demoStep;
    private String demoWith = "";
    private static final double[] QRM_SIDE = {-1, 1, 1}, QRM_FAR = {0.36, 0.40, 0.28}, QRM_NEAR = {0.15, 0.17, 0.22}, QRM_DB_FAR = {14, 12, 16}, QRM_DB_NEAR = {6, 4, 8};
    // The slow corner around the Elmer (off by default): stations there send slowly, with their own random source.
    private boolean slowCorner;
    private Dsp.Rng slowRng;
    static final double SLOW_LO = 7026, SLOW_HI = 7031;
    // A crowd (a pile-up calling the user, or a DX working split with its callers): one station per operator, the
    // station that holds the live contact, its own random source, whether a DX comes by itself, and when the next does.
    private Crowd crowd;
    private final List<Station> crowdSt = new ArrayList<>();
    private Station holder;
    private final Dsp.Rng crowdRng;
    private boolean dxOn, crowdTuned;
    private double dxWait = -1, lastDial = NEWS;
    /** Relay clicks under the story station's tone: made after each render for the engine to add after the receiver. */
    private boolean relay;
    private Sounder storySnd;
    private double[] clicks = new double[0], ckLevel = new double[0], ckBright = new double[0];
    private double ckLast, clickLevel, clickBright = 1;
    /** Copy practice: the last finished contact between two other stations that the listener heard enough of. */
    private CopyCheck copy;
    private int copyId;

    /** Radar and sounders (off unless set, so the band is unchanged without them), and echoes on long paths. */
    private Radar radar;
    private Ionosonde sonde;
    private boolean echoes, binaural;
    /**
     * Binaural by pitch, as in the binaural receivers (KK7B) and the binaural mode of some transceivers: a station
     * BIN_HZ or more below your pitch sounds from the left, as far above from the right, the one you are tuned to in the
     * middle. The ear away from it hears it up to BIN_ITD_S later and BIN_ILD_DB quieter, as from a source to one side.
     */
    static final double BIN_HZ = 500, BIN_ITD_S = 0.0006, BIN_ILD_DB = 6, BIN_FAR = 1 - Math.pow(10, -BIN_ILD_DB / 20);
    /** The extra delay of an echo's far ear, which makes it sound wider than the station. */
    static final double BIN_DIFFUSE_S = 0.00035;
    /**
     * The head, for the stations (2.30.0): a station's pitch puts it at up to HEAD_DEG to one side. The far ear hears it
     * later by Woodworth's formula for a sphere of radius HEAD_M, times HEAD_LOW for the longer delay of low tones, and
     * quieter by a head shadow that grows with its pitch (little at 400 Hz, more at 1 kHz). A weak, far station sounds a
     * little wider (up to FAR_WIDE_S more delay to the far ear, less level difference) and has more of the room.
     */
    static final double HEAD_DEG = 80, HEAD_M = 0.0875, HEAD_LOW = 1.25, SOUND_MS = 343, FAR_WIDE_S = 0.00025;
    static final double HEAD_MAX_S = HEAD_LOW * HEAD_M / SOUND_MS * (Math.toRadians(HEAD_DEG) + Math.sin(Math.toRadians(HEAD_DEG))) + FAR_WIDE_S;
    /** Delay of the far ear for a station at angle theta (radians) and depth d (0 near and strong, 1 far and weak). */
    static double headItd(double theta, double d) { double t = Math.abs(theta); return HEAD_LOW * HEAD_M / SOUND_MS * (t + Math.sin(t)) + FAR_WIDE_S * d; }
    /** The level difference between the ears, in dB, for a tone of hz at angle theta and depth d. */
    static double headIld(double hz, double theta, double d) { return 6.5 * Math.sin(Math.abs(theta)) * Math.min(1.4, Math.sqrt(Math.max(100, hz) / 1000)) * (1 - 0.3 * d); }
    /** Depth from a station's level: 0 at full strength, 1 at 40 dB under it. */
    static double depth(double g) { return g <= 0 ? 1 : Math.max(0, Math.min(1, Math.log10(PEAK / g) / 2)); }
    // The room behind the stations with binaural on, and what each station sends to it in this block.
    private final Room room;
    private double[] sendL = new double[0], sendR = new double[0], beforeRadar = new double[0];
    private final long seed;
    static final double RTW_S = 0.1375, ECHO_MIN_KM = 4000, RTW_MIN_KM = 9000;

    // The band on the dial (40 m unless set), the year for the solar flux, the conditions on the other bands and
    // seconds until they are worked out again, and the band picker's words with the minute they are for.
    private Hf hf = Hf.ALL[Hf.M40];
    private int year = 2026;
    private Prop.Cond cond = new Prop.Cond();
    private double condWait;
    private String bandsCache = "[]";
    private int bandsMinute = -1;
    // On the other bands: beacons (the International Beacon Project's on 20, 15 and 10 m, others on 10 and 6 m), a
    // station heard only on meteor pings (6 and 2 m), FT8 (20, 15 and 10 m), with their own random source.
    private final List<Station> beacons = new ArrayList<>();
    private Station ncdxf, msSt;
    private int ncdxfSlot = -1;
    private double msWait = 20;
    private Dsp.Rng hfRng;
    private Ft8 ft8;

    Band(int rate, long seed, int month, Headlines headlines) {
        this.rate = rate; this.rng = new Dsp.Rng(seed); this.month = month; this.headlines = headlines; this.seed = seed;
        room = new Room(rate);
        regRng = new Dsp.Rng(seed * 0x2545F4914F6CDD1DL + 0x1234567L);
        crowdRng = new Dsp.Rng(seed * 0x9E3779B97F4A7C15L + 0x5DEECE66DL);
        sky = new Sky(seed * 31 + 7);
        setActivity(1);
    }

    /** Over-the-horizon radar and ionospheric sweeps: Radar.OFF, SOMETIMES or OFTEN. Their own random sources. */
    synchronized void setManMade(int mode) {
        if (mode > 0 && radar == null) { radar = new Radar(rate, seed * 0x632BE59BD9B4E019L + 0xAD, PEAK); sonde = new Ionosonde(rate, seed * 0x8CB92BA72F3D8DD7L + 0x5D, PEAK); }
        if (radar != null) { radar.setMode(mode); sonde.setMode(mode); radar.setBinaural(binaural); sonde.setBinaural(binaural); }
    }
    Radar radar() { return radar; }
    Ionosonde sonde() { return sonde; }

    /** Echoes on signals from far away: a faint copy a few ms late, and now and then one that went round the world. */
    synchronized void setEchoes(boolean on) { echoes = on; }
    /** Binaural by pitch (headphones): off by default. */
    synchronized void setBinaural(boolean on) { binaural = on; if (radar != null) { radar.setBinaural(on); sonde.setBinaural(on); } }
    /** Whether binaural is on, for the receiver's static. */
    synchronized boolean binaural() { return binaural; }

    /** 0 quiet, 1 normal, 2 busy. */
    synchronized void setActivity(int level) {
        int n = new int[]{3, 6, 9}[Math.max(0, Math.min(2, level))];
        while (slots.size() < n) { Station s = new Station(); s.wait = (int) ((1 + 20 * rng.uniform()) * rate); slots.add(s); }
        while (slots.size() > n) slots.remove(slots.size() - 1);
    }

    /** Band weather: a Sky mode, Sky.AUTO to follow season, time and chance. */
    synchronized void setWeather(int mode) { weather = Math.max(Sky.AUTO, Math.min(Sky.FLARE, mode)); }
    /** The three noise numbers for the receiver, written into out: ticks per second, seconds between crashes, crash gain. */
    synchronized void weather(double[] out) {
        // Static is worst on 80 m and fades out towards 2 m (staticK is 1 on 40 m, which leaves the numbers as they were).
        double k = hf.staticK;
        out[0] = sky.ticksPerSecond() * k; out[1] = k > 0 ? sky.crashEverySeconds() / k : 1e9; out[2] = sky.crashGain() * Math.sqrt(k);
    }
    /** One line about the weather (or, on the other bands, an opening) for the Band tab, or an empty string. */
    synchronized String sky() {
        String l = hfLabel();
        if (!l.isEmpty()) return l;
        // The flare and the aurora show on every band; thunderstorms hardly reach 10 m and not at all 6 and 2 m.
        return hf.staticK >= 0.3 || sky.flare() > 0.3 || sky.aurora() > 0.3 ? sky.label() : "";
    }
    /** The band's noise against 40 m as a gain, for the receiver. */
    synchronized double noiseGain() { return hf.noiseGain(); }

    /** The latest real K index, or NaN for none. */
    synchronized void setKp(double kp) { sky.setKp(kp); }

    synchronized void setSpeed(double wpm, double eff) { this.wpm = wpm; this.eff = Math.min(eff, wpm); }

    /** Sets the date and time the stations live in: month 0 to 11 and the UTC hour. The hour then runs on with the audio. */
    synchronized void setClock(int month, double hourUtc) { this.month = month; this.hourUtc = hourUtc; sinceClock = 0; }
    /** As above with the date: day of the month and day of the week (0 Sunday to 6 Saturday), for weekends and contests. */
    synchronized void setClock(int month, int day, int dow, double hourUtc) {
        setClock(month, hourUtc);
        this.day = day; this.dow = dow;
        weekend = dow == 0 || dow == 6;
        contest = Prop.contest(month, day, dow);
    }
    /** Puts the listener somewhere on Earth: from then on, who is heard and how strongly follows propagation. */
    synchronized void setPlace(double lat, double lon) { placed = true; this.lat = lat; this.lon = lon; }
    /** The contest that fills the band today, or null. The HF contests leave 6 and 2 m alone. */
    synchronized String contest() { return hf.vhf() ? null : contest; }
    /** The year, for the solar flux on the other bands. */
    synchronized void setYear(int year) { this.year = year; }
    private double hourUtcNow() { return (hourUtc + sinceClock / (double) rate / 3600) % 24; }
    private int hourNow() { return (int) ((hourUtc + sinceClock / (double) rate / 3600) % 24); }

    /** How many of the slots are in use at this time of day: evenings and weekends are busier. */
    private int active() {
        if (!placed) return slots.size();
        double f = Prop.activity(hourNow() + lon / 15, weekend, contest() != null);
        // When 6 or 2 m opens, everyone who can comes on: more stations than on an ordinary day.
        if (!hf.home()) f *= hf.vhf() && !hfWord.isEmpty() && !hfWord.equals("local") ? 1.3 : hf.busy(hourNow() + lon / 15);
        return Math.max(2, Math.min(slots.size() + (contest() != null ? 2 : 0), (int) Math.round(slots.size() * f)));
    }

    /**
     * The part of the band, in kHz, where that kind of contact gathers. The IARU Region 1 band plan (in force since
     * October 2020) gives 7000 to 7040 kHz to CW and names one centre of activity, QRP at 7030; the rest is custom:
     * long-distance stations low in the band, contest stations in the lower part (Region 1 has had no contest segment
     * since 2011, each contest sets its own), parks near 7024 (the WWFF frequency), summits around 7032 (SOTA in
     * Europe), slow and beginning operators high in the segment. Nobody keys on the band edge itself.
     */
    static double[] zoneRange(int zone) { return Hf.ALL[Hf.M40].zone(zone); }

    private double freeFrequency(int zone) {
        for (int tries = 0; tries < 30; tries++) {
            // Most stations go where their kind gathers; some do not care, and a full corner spills over.
            double[] z = hf.zone(tries < 12 && rng.chance(0.85) ? zone : Qso.ANYWHERE);
            double f = z[0] + (z[1] - z[0]) * rng.uniform();
            boolean ok = hf.home() ? Math.abs(f - NEWS) > 0.4 && (st == null || Math.abs(f - STORY) > 0.4) && (wx == null || Math.abs(f - WX) > 0.4) && (netSt == null || Math.abs(f - Net.KHZ) > 0.5) && !inCrowd(f) && !nearElmer(f) && !nearEmcomm(f)
                : !inCrowd(f) && !nearBeacon(f);
            for (Station s : slots) if (s.qso != null && Math.abs(s.khz - f) < MIN_GAP_KHZ) ok = false;
            if (ok) return f;
        }
        if (!hf.home()) { double[] z = hf.zone(Qso.ANYWHERE); return z[0] + (z[1] - z[0]) * rng.uniform(); }
        double f = LOW + 0.5 + (HIGH - LOW - 0.8) * rng.uniform();
        // No extra draw for this, so the band's random sequence is the same with and without a story or the weather.
        if (st != null && Math.abs(f - STORY) <= 0.4) f = f < STORY ? STORY - 0.41 : STORY + 0.41;
        if (wx != null && Math.abs(f - WX) <= 0.4) f = f < WX ? WX - 0.41 : WX + 0.41;
        return f;
    }

    private void spawn(Station s) {
        String h = headlines == null ? null : headlines.next();
        Qso.Scene scene = placed ? new Qso.Scene(month, hourNow(), lat, lon, weekend, contest() != null) : new Qso.Scene(month, hourNow());
        scene.qrn = sky.noise(); scene.aurora = sky.aurora() > 0.3;
        scene.skn = skn();
        if (!hf.home()) { scene.band = hf; scene.cond = cond; }
        int reg = hf.home() ? pickRegular() : -1;
        Qso q = s.qso = Qso.generate(rng, scene, h == null ? null : Qso.shortHeadline(h), reg < 0 ? null : regs.ops[reg]);
        s.khz = reg >= 0 && homeFree(regs.khz[reg], s) ? regs.khz[reg] : freeFrequency(q.zone);
        s.fixedWpm = 0; s.fixedEff = 0;
        if (slowCorner && hf.home()) slow(s);
        s.next = 0; s.who = 0; s.key = null; s.log.setLength(0);
        s.heardWho.clear(); s.heardText.clear();
        // The generator decides how strong each operator is, so the reports they exchange match what is heard.
        s.op = new Op[q.call.length];
        for (int i = 0; i < s.op.length; i++) s.op[i] = initOp(q, i);
        s.wait = (int) (q.tx.get(0).pause * rate);
    }

    /** Makes operator i of a contact: strength, fading, fist and faults. The order of the random draws is part of the band's behaviour. */
    private Op initOp(Qso q, int i) {
        Op o = new Op();
        o.offsetKhz = i == 0 ? 0 : rng.gauss() * 0.04;
        // Weak signals that can still be copied are lifted by a fifth of their loss (8 dB at the edge), because a
        // signal that far down was inaudible under the noise. Beyond 40 dB nothing is heard, as before.
        double loss = q.lossDb[i];
        o.strength = PEAK * Math.pow(10, -(loss < 40 ? 0.8 * loss : loss) / 20);
        o.depthDb = q.qsbDb[i];
        o.p1 = 2 * Math.PI * rng.uniform(); o.p2 = 2 * Math.PI * rng.uniform();
        o.w1 = 2 * Math.PI / (10 + 35 * rng.uniform()); o.w2 = 2 * Math.PI / (2 + 6 * rng.uniform());
        o.wander = o.wanderTarget = rng.uniform();
        if (rng.chance(0.07)) { o.flutter = 0.2 + 0.25 * rng.uniform(); o.wf = 2 * Math.PI * (6 + 8 * rng.uniform()); }
        o.auroraW = 2 * Math.PI * (12 + 8 * o.p1 / (2 * Math.PI));
        if (placed) {
            o.northern = Prop.highLatitude(lat, lon, q.lat[i], q.lon[i]);
            double[] mid = Prop.midpoint(lat, lon, q.lat[i], q.lon[i]);
            o.day = Prop.sunElevation(mid[0], mid[1], month, hourUtcNow()) > 0;
            if (!hf.home()) via(o, Prop.path(hf, lat, lon, q.lat[i], q.lon[i], month, hourUtcNow(), cond));
        }
        o.g0 = o.g1 = gain(o);
        o.fist = Fist.of(q.key[i], q.style[i] == Qso.NOVICE, rng);
        if (q.chirp[i]) o.chirpHz = (rng.chance(0.5) ? 1 : -1) * (12 + 30 * rng.uniform());
        if (q.rough[i]) { o.hum = 0.35 + 0.35 * rng.uniform(); o.humStep = 2 * Math.PI * (rng.chance(0.5) ? 100 : 120) / rate; }
        if (q.drift[i]) o.driftKhzPerS = (rng.chance(0.5) ? 1 : -1) * (0.0003 + 0.0012 * rng.uniform());
        if (rng.chance(0.08)) o.ramp = HARD_RAMP_S; else if (rng.chance(0.2)) o.ramp = 0.008;
        if (placed) echoFor(o, Prop.distanceKm(lat, lon, q.lat[i], q.lon[i]), q.call[i]);
        return o;
    }

    /**
     * Echoes for a path of km: beyond ECHO_MIN_KM a second ray arrives 1 to 5 ms late at a quarter to half the
     * strength, its delay swaying slowly so the sum turns watery; beyond RTW_MIN_KM, for a third of the calls, the
     * signal that went the long way round the world arrives 0.14 s late, 12 to 18 dB down. Taken from the call, so the
     * band's random draws do not move.
     */
    private void echoFor(Op o, double km, String call) {
        double[] e = echo(km, call, rate);
        o.echoDelay = e[0]; o.echoGain = e[1]; o.echoSwing = e[2]; o.rtwDelay = e[3]; o.rtwGain = e[4];
    }

    /** The echoes of a path: {delay, gain, sway} of the short one and {delay, gain} of the round-the-world one, in samples. */
    static double[] echo(double km, String call, int rate) {
        double[] out = new double[5];
        Dsp.Rng e = new Dsp.Rng((call == null ? 0 : call.hashCode()) * 0x9E3779B97F4A7C15L + 0x1F);
        double d = e.uniform(), g = e.uniform(), w = e.uniform(), rtw = e.uniform(), rg = e.uniform();
        if (km >= ECHO_MIN_KM) { out[0] = (0.001 + 0.004 * d) * rate; out[1] = 0.25 + 0.25 * g; out[2] = 0.0003 * rate * (0.5 + w); }
        if (km >= RTW_MIN_KM && rtw < 0.33) { out[3] = RTW_S * rate; out[4] = Math.pow(10, -(12 + 6 * rg) / 20); }
        return out;
    }

    /** The station's echo of what it sent delay samples ago, read between samples. */
    private static double echoAt(Station s, double delay) {
        int n = s.ring.length;
        double at = s.ringAt - delay;
        while (at < 0) at += n;
        int i0 = (int) at; double f = at - i0;
        return s.ring[i0 % n] * (1 - f) + s.ring[(i0 + 1) % n] * f;
    }

    /** The operator's strength right now, with fading. */
    private double gain(Op o) {
        double down = o.depthDb * (0.55 * (0.5 - 0.5 * Math.cos(o.p1)) + 0.25 * (0.5 - 0.5 * Math.cos(o.p2)) + 0.2 * o.wander);
        double g = o.strength * Math.pow(10, -down / 20) * (1 - o.flutter * (0.5 + 0.5 * Math.sin(o.pf))) * skyFactor(o.northern, o.day, sky.aurora(), sky.flare(), o.auroraPhase, hf.flareDb);
        return o.pingWait >= 0 ? g * o.ping : g;
    }

    /**
     * What the weather does to one operator's signal. An aurora makes a path through the auroral zone flutter and
     * lose 12 dB; a solar flare takes 30 dB off every path through daylight.
     */
    static double skyFactor(boolean northern, boolean day, double aurora, double flare, double phase) { return skyFactor(northern, day, aurora, flare, phase, 30); }

    /** As above, with the depth of the flare's fade-out on the band in dB (30 on 40 m; more on 80 m, little on 10 m). */
    static double skyFactor(boolean northern, boolean day, double aurora, double flare, double phase, double flareDb) {
        double f = 1;
        if (northern) f *= (1 - 0.5 * aurora * (0.5 + 0.5 * Math.sin(phase))) * Math.pow(10, -12 * aurora / 20);
        if (day) f *= Math.pow(10, -flareDb * flare / 20);
        return f;
    }

    private void startTx(Station s) {
        Qso.Tx t = s.qso.tx.get(s.next);
        Op o = s.op[t.who];
        s.who = t.who;
        s.run = 0; s.pos = 0; s.wordIdx = -1; s.partial.setLength(0);
        s.logMark = s.log.length();
        s.txHeard = inPass(s, lastDial);
        if (t.carrier > 0) {
            s.key = Keying.carrier(t.carrier, rate);
            s.words = new String[0];
            s.log.append(s.beacon ? "- " : "\n(someone tuning up) ");
        } else {
            Timing tm = s.fixedWpm > 0 ? new Timing(s.fixedWpm, s.fixedEff > 0 ? Math.min(s.fixedWpm, s.fixedEff * t.speed) : s.fixedWpm) : new Timing(wpm * t.speed, eff * t.speed);
            s.key = Keying.build(t.text, tm, rate, o.fist, s.own != null ? s.own : rng);
            if (o.strength < UNHEARD) {
                // The other half of a contact, beyond the skip or too far away: nothing to copy here.
                s.words = new String[0];
                s.log.append("\n(the other station, not heard here) ");
            } else {
                s.words = t.text.trim().split("\\s+");
                s.log.append('\n').append(s.qso.call[t.who]).append(": ");
            }
        }
        advanceWords(s);
        if (s.log.length() > 2 * LOG_CHARS) { int cut = s.log.length() - LOG_CHARS; s.log.delete(0, cut); s.logMark = Math.max(0, s.logMark - cut); }
    }

    private void advanceWords(Station s) {
        if (s.words.length != s.key.wordStart.length) return;
        while (s.wordIdx + 1 < s.key.wordStart.length && s.run >= s.key.wordStart[s.wordIdx + 1]) {
            String w = s.words[++s.wordIdx];
            // A station heard only on meteor pings: the words that came between pings are gaps.
            Op o = s.op[s.who];
            if (o.pingWait >= 0 && o.ping < 0.15) w = s.log.length() > 3 && s.log.substring(s.log.length() - 4).equals("... ") ? null : "...";
            if (w != null) s.log.append(w).append(' ');
            if (s.live != null) s.partial.append(s.words[s.wordIdx]).append(' ');
        }
    }

    private void endTx(Station s) {
        if (s == st) { storyEnd(s); return; }
        if (s == wx) { wxEnd(s); return; }
        if (s == netSt) { netEnd(s); return; }
        if (s == elmSt) { elmEnd(s); return; }
        if (s.beacon) { beaconEnd(s); return; }
        if (qrmSt.contains(s)) { s.key = null; s.next++; s.partial.setLength(0); if (s.next < s.qso.tx.size()) s.wait = Math.max(1, (int) (s.qso.tx.get(s.next).pause * rate)); else qrmNew(s); return; }
        if (s.own == crowdRng && crowdSt.contains(s)) { crowdEnd(s); return; }
        s.key = null;
        Qso.Tx done = s.qso.tx.get(s.next);
        if (s.live == null && done.carrier == 0 && (s.txHeard || inPass(s, lastDial))) { s.heardWho.add(done.who); s.heardText.add(done.text); }
        s.next++;
        if (s.live instanceof Emcomm) {
            // Several stations on one frequency: each line under the call of who sent it.
            s.lines.add(s.qso.call[done.who] + ": " + (s.partial.length() > 0 ? done.text : "(not heard here)"));
            s.partial.setLength(0);
            s.idle = 0;
            if (s.next < s.qso.tx.size()) s.wait = Math.max(1, (int) (s.qso.tx.get(s.next).pause * rate));
            else if (s.live.done()) { s.live = null; s.qso = null; s.lines.clear(); freeSlot(s); s.wait = (int) ((6 + 34 * rng.uniform()) * rate); }
            else s.wait = 1 << 30;
            return;
        }
        if (s.live != null) {
            // A live contact waits for the user: the station is not replaced, and what it just sent goes into the transcript.
            if (s.partial.length() > 0) { s.lines.add(s.qso.call[0] + ": " + s.qso.tx.get(s.next - 1).text); s.partial.setLength(0); }
            else s.lines.add(s.qso.call[0] + ": (not heard here)");
            s.idle = 0;
            if (s.next < s.qso.tx.size()) s.wait = (int) (s.qso.tx.get(s.next).pause * rate);
            else if (s.live.done()) { s.live = null; s.qso = null; s.lines.clear(); s.wait = (int) ((6 + 34 * rng.uniform()) * rate); }
            else s.wait = 1 << 30;
            return;
        }
        if (s.next >= s.qso.tx.size()) {
            if (!s.heardWho.isEmpty()) {
                CopyCheck c = CopyCheck.of(copyId + 1, s.khz, s.qso.call, s.heardWho, s.heardText);
                if (c != null) { copy = c; copyId++; }
                s.heardWho.clear(); s.heardText.clear();
            }
            s.qso = null;
            s.wait = (int) ((6 + 34 * rng.uniform()) * rate);
        } else {
            s.wait = (int) (s.qso.tx.get(s.next).pause * rate);
        }
    }

    /** As {@link #render(double[], int, double, double, double, double)} with the normal filter. */
    void render(double[] lr, int frames, double dialKhz, double toneHz) { render(lr, frames, dialKhz, toneHz, Rx.lo(Rx.NORMAL, toneHz), Rx.hi(Rx.NORMAL, toneHz)); }

    /** As {@link #render(double[], int, double, double, double, double, int)} on the upper side (CW). */
    void render(double[] lr, int frames, double dialKhz, double toneHz, double loHz, double hiHz) { render(lr, frames, dialKhz, toneHz, loHz, hiHz, 1); }

    /**
     * Adds all stations to the stereo buffer (interleaved), as they reach a receiver set to dialKhz with a CW pitch of
     * toneHz. The tones are not filtered here; loHz and hiHz are the receiver's passband and only decide which
     * stations are worth rendering. With sign -1 (CW-R) a station above the dial sounds below the pitch instead of above it.
     */
    synchronized void render(double[] lr, int frames, double dialKhz, double toneHz, double loHz, double hiHz, int sign) {
        this.sign = sign < 0 ? -1 : 1;
        sign = this.sign;
        boolean slow = ++blocks % 50 == 0;
        sinceClock += frames;
        sky.advance(frames / (double) rate, month, (hourNow() + (placed ? lon / 15 : 0) + 24) % 24, placed ? lat : 50, weather);
        tone = toneHz; lo = loHz; hi = hiHz;
        if (clicks.length < frames) { clicks = new double[frames]; ckLevel = new double[frames]; ckBright = new double[frames]; }
        java.util.Arrays.fill(clicks, 0, frames, 0);
        if (sendL.length < frames) { sendL = new double[frames]; sendR = new double[frames]; beforeRadar = new double[2 * frames]; }
        java.util.Arrays.fill(sendL, 0, frames, 0); java.util.Arrays.fill(sendR, 0, frames, 0);
        double dt = frames / (double) rate, chirpKeep = Math.exp(-1 / (CHIRP_S * rate));
        int active = active(), index = 0;
        boolean keyedHere = false, contactHere = false, home = hf.home();
        if (!home) { propagate(dt); storyTuned = wxTuned = netTuned = elmTuned = false; }
        for (Station s : slots) {
            index++;
            if (s.qso == null) {
                s.wait -= frames;
                if (s.wait <= 0) { if (index <= active) spawn(s); else s.wait = 20 * rate; }
                continue;
            }
            int on0 = s.onFrames;
            renderStation(s, lr, frames, dialKhz, toneHz, loHz, hiHz, sign, slow, dt, chirpKeep);
            if (s.qso != null) {
                Op cur = s.op[s.who];
                boolean inPass = Rx.gain(loHz, hiHz, toneHz + sign * (s.khz + cur.offsetKhz + cur.drifted - dialKhz) * 1000) > 0.25;
                if (inPass && heard(s)) contactHere = true;
                if (inPass && cur.strength >= UNHEARD && s.onFrames > on0) keyedHere = true;
            }
        }
        if (home && st != null) {
            // The story keys only while its sender is in the filter (the same test as inPass above). Tuned away in the
            // middle of an over, it stops at the end of the word and sends that over again once you are back.
            Op so = st.op[st.qso.tx.get(st.next).who];
            boolean in = Rx.gain(loHz, hiHz, toneHz + sign * (st.khz + so.offsetKhz + so.drifted - dialKhz) * 1000) > 0.25;
            storyTuned = in;
            if (st.key == null) st.hold = !in;
            else if (!in && cutTo < 0) cut(st, chunkStart + st.next);
            int on0 = st.onFrames;
            if (relay) java.util.Arrays.fill(ckLevel, 0, frames, 0);
            renderStation(st, lr, frames, dialKhz, toneHz, loHz, hiHz, sign, slow, dt, chirpKeep);
            if (in) { contactHere = true; if (st.onFrames > on0) keyedHere = true; }
            if (relay) for (int i = 0; i < frames; i++) {
                boolean k = ckLevel[i] > 0;
                if (k) { ckLast = ckLevel[i]; storySnd.setBright(ckBright[i]); }
                clicks[i] = Sounder.MIX * ckLast * storySnd.step(k);
            }
        }
        if (home && wx != null) {
            Op wo = wx.op[0];
            boolean in = Rx.gain(loHz, hiHz, toneHz + sign * (wx.khz + wo.offsetKhz - dialKhz) * 1000) > 0.25;
            wxTuned = in;
            int on0 = wx.onFrames;
            renderStation(wx, lr, frames, dialKhz, toneHz, loHz, hiHz, sign, slow, dt, chirpKeep);
            if (in) { contactHere = true; if (wx.onFrames > on0) keyedHere = true; }
        }
        if (home && regs != null && blocks % 100 == 0) maybeStartNet();
        if (home && netSt != null) {
            Station n = netSt;
            if (n.key == null && n.next >= n.qso.tx.size()) {
                if (n.live == null) n.idle += frames;   // with the user in the net, renderStation counts the quiet
                queue(n, net.silence(n.idle / (double) rate));
            }
            Op no = n.op[n.who];
            boolean in = Rx.gain(loHz, hiHz, toneHz + sign * (n.khz + no.offsetKhz - dialKhz) * 1000) > 0.25;
            netTuned = in;
            int on0 = n.onFrames;
            renderStation(n, lr, frames, dialKhz, toneHz, loHz, hiHz, sign, slow, dt, chirpKeep);
            if (in) { contactHere = true; if (n.onFrames > on0) keyedHere = true; }
        }
        if (home && elmSt != null) {
            Station n = elmSt;
            if (n.key == null) elmQuiet += dt; else elmQuiet = 0;
            if (n.live == null && n.key == null && n.next >= n.qso.tx.size()) { elmGap -= dt; if (elmGap <= 0 && elmerAwake()) elmCycle(); }
            if (n.live instanceof Elmer.Sked && ((Elmer.Sked) n.live).sked() == Elmer.CROWD) qrmTick();
            else if (!qrmSt.isEmpty()) qrmSt.clear();
            Op eo = n.op[n.who];
            boolean in = Rx.gain(loHz, hiHz, toneHz + sign * (n.khz + eo.offsetKhz - dialKhz) * 1000) > 0.25;
            elmTuned = in;
            int on0 = n.onFrames;
            renderStation(n, lr, frames, dialKhz, toneHz, loHz, hiHz, sign, slow, dt, chirpKeep);
            if (in) { contactHere = true; if (n.onFrames > on0) keyedHere = true; }
            for (Station q : qrmSt) renderStation(q, lr, frames, dialKhz, toneHz, loHz, hiHz, sign, slow, dt, chirpKeep);
        }
        if (!home && renderHf(lr, frames, dialKhz, toneHz, loHz, hiHz, sign, slow, dt, chirpKeep)) keyedHere = true;
        lastDial = dialKhz;
        if (radar != null && !hf.vhf()) {
            if (binaural) System.arraycopy(lr, 0, beforeRadar, 0, 2 * frames);
            radar.render(lr, frames, dialKhz); sonde.render(lr, frames, dialKhz, toneHz, sign);
            // The radar and the sounders are far away: they send to the room as a far station does.
            if (binaural) for (int i = 0; i < frames; i++) { sendL[i] += 1.5 * (lr[2 * i] - beforeRadar[2 * i]); sendR[i] += 1.5 * (lr[2 * i + 1] - beforeRadar[2 * i + 1]); }
        }
        if (dxOn && crowd == null && hf.dx()) { if (dxWait < 0) dxWait = 120 + 240 * crowdRng.uniform(); dxWait -= dt; if (dxWait <= 0) startDx(); }
        if (crowd != null) {
            for (Crowd.Burst b : crowd.advance(dt)) {
                Station c = crowdStation(b.who);
                c.khz = crowd.khz(b.who);
                queue(c, new Qso.Tx(0, b.text, b.speed, 0));
            }
            boolean any = false, in = false;
            for (Station c : crowdSt) {
                if (c == null) continue;
                int on0 = c.onFrames;
                renderStation(c, lr, frames, dialKhz, toneHz, loHz, hiHz, sign, slow, dt, chirpKeep);
                if (c.key != null) any = true;
                if (inPass(c, dialKhz)) { in = true; contactHere = true; if (c.onFrames > on0) keyedHere = true; }
            }
            crowdTuned = in;
            if (holder != null && holder.live != null && crowd instanceof Pileup) holder.idle = any ? 0 : holder.idle + frames;
            if (crowd.gone() && !any) endCrowd();
        }
        // With binaural on, the stations sound in a small, quiet room rather than inside your head; off, nothing changes.
        if (binaural) room.process(sendL, sendR, lr, frames); else room.idle();
        quietFrames = keyedHere ? 0 : quietFrames + frames;
        busyHere = contactHere;
    }

    // ---- the other bands ----

    /**
     * Puts the receiver on another band (an Hf id). Only 40 m has the news, the story, the weather station, the Elmer,
     * the net and the regulars, and they wait there. The other bands bring their own beacons, meteor pings and FT8.
     * False while a contact with the user is on.
     */
    synchronized boolean setHf(int id) {
        Hf b = Hf.of(id);
        if (b == hf) return true;
        if (liveStation() != null) return false;
        if (hfRng == null) hfRng = new Dsp.Rng(seed * 0x5851F42D4C957F2DL + 0x14057B7EF767814FL);
        hf = b;
        if (crowd != null) endCrowd();
        for (Station s : slots) { s.qso = null; s.key = null; s.wait = (int) ((0.3 + 3 * hfRng.uniform()) * rate); }
        beacons.clear(); ncdxf = null; msSt = null; ncdxfSlot = -1; msWait = 10 + 60 * hfRng.uniform();
        ft8 = b.ft8Khz == b.ft8Khz ? new Ft8() : null;
        condWait = 0;
        hfWord = "";
        if (!b.home()) { propagate(0); buildBeacons(); }
        if (radar != null) { radar.setRange(b.cwLo, b.cwHi); sonde.setRange(b.lo, b.hi); }
        quietFrames = 0;
        return true;
    }

    /** The band on the dial. */
    synchronized Hf hf() { return hf; }

    /** How an operator's signal comes on this band: by sporadic E, ducting, the aurora (hoarse) or the usual way. */
    private void via(Op o, Prop.Path p) {
        o.via = p.via;
        o.hoarse = p.via == Prop.VIA_AURORA ? (hf.id == Hf.M2 ? 260 : 90) : 0;
        if (o.hoarse > 0) { o.ha = 1 - Math.exp(-2 * Math.PI * o.hoarse / rate); o.hk = Math.sqrt(12 * (2 - o.ha) / o.ha); }
        if (hf.vhf()) o.northern = false;
    }

    // The word for the band on the dial now (bandWord), from the last time the conditions were worked out.
    private String hfWord = "";

    /** On the other bands: the openings and every station's strength again, every 10 seconds. */
    private void propagate(double dt) {
        condWait -= dt;
        if (condWait > 0) return;
        condWait = 10;
        double h = hourUtcNow();
        cond = placed ? Openings.at(year, month, day, h, lat, lon, sky.aurora()) : new Prop.Cond();
        if (!placed) return;
        hfWord = bandWord(hf, cond, h);
        for (Station s : slots) if (s.live == null) retune(s, h);
        for (Station s : beacons) retune(s, h);
        if (ft8 != null) ft8.retune(h);
    }

    /** The strength each operator of a station should have now, from its path and its own power. */
    private void retune(Station s, double h) {
        if (s.qso == null) return;
        for (int i = 0; i < s.op.length && i < s.qso.lat.length; i++) {
            Op o = s.op[i];
            if (o.pingWait >= 0) continue;
            Prop.Path p = placed ? Prop.path(hf, lat, lon, s.qso.lat[i], s.qso.lon[i], month, h, cond) : new Prop.Path();
            o.target = strengthFor(s.qso.baseDb[i] + p.db) * o.step;
            via(o, p);
        }
    }

    /** A full-strength signal less a loss in dB, as the generator's stations are made (beyond 40 dB nothing is heard). */
    private static double strengthFor(double lossDb) {
        double loss = Math.min(60, lossDb);
        return PEAK * Math.pow(10, -(loss < 40 ? 0.8 * loss : loss) / 20);
    }

    /** The other bands' own stations: beacons, the meteor station and FT8. True if one of them keyed in the filter. */
    private boolean renderHf(double[] lr, int frames, double dialKhz, double toneHz, double loHz, double hiHz, int sign, boolean slow, double dt, double chirpKeep) {
        if (hf.beaconKhz == hf.beaconKhz) ncdxfTick();
        if (hf.vhf()) msTick(dt);
        boolean keyed = false;
        for (int i = -2; i < beacons.size(); i++) {
            Station x = i == -2 ? ncdxf : i == -1 ? msSt : beacons.get(i);
            if (x == null || x.qso == null) continue;
            int on0 = x.onFrames;
            renderStation(x, lr, frames, dialKhz, toneHz, loHz, hiHz, sign, slow, dt, chirpKeep);
            if (x.onFrames > on0 && inPass(x, dialKhz) && heard(x)) keyed = true;
        }
        if (ft8 != null) ft8.render(lr, frames, dialKhz, toneHz, loHz, hiHz, sign);
        return keyed;
    }

    /** The International Beacon Project: 18 beacons take turns, 10 s each, on 14100, 18110, 21150, 24930 and 28200 kHz. */
    static final String[] NCDXF = {"4U1UN", "VE8AT", "W6WX", "KH6RS", "ZL6B", "VK6RBP", "JA2IGY", "RR9O", "VR2B", "4S7B", "ZS6DN", "5Z4B", "4X6TU", "OH2B", "CS3B", "LU4AA", "OA4B", "YV5B"};
    private static final double[][] NCDXF_AT = {{40.75, -73.97}, {68.36, -133.72}, {37.16, -121.9}, {20.75, -156.43}, {-41.06, 175.59}, {-32.11, 116.05},
        {34.46, 136.78}, {54.98, 82.9}, {22.27, 114.15}, {6.9, 79.86}, {-25.9, 28.27}, {-1.0, 37.0}, {32.06, 34.81}, {60.32, 24.83}, {32.8, -17.0},
        {-34.6, -58.4}, {-12.07, -76.95}, {10.4, -66.9}};

    /** The project's beacon sending on a band at a UTC second of the day: 4U1UN starts on 14100 at 00:00:00, and each turn moves up a band. */
    static int ncdxfAt(double utcSeconds, int step) { return (((int) Math.floor(utcSeconds / 10) - step) % 18 + 18) % 18; }

    /**
     * At each 10-second turn the next beacon of the project: its call at 22 wpm with 100 W, then four dashes of a
     * second at 100 W, 10 W, 1 W and 0.1 W, so how many dashes come through tells how good the path is.
     */
    private void ncdxfTick() {
        int slot = (int) Math.floor(hourUtcNow() * 360);
        if (slot == ncdxfSlot) return;
        ncdxfSlot = slot;
        int i = ncdxfAt(slot * 10.0, hf.beaconStep);
        String call = NCDXF[i];
        Station x = new Station();
        x.khz = hf.beaconKhz; x.own = hfRng; x.fixedWpm = 22; x.beacon = true;
        Qso q = Qso.story(new String[]{call, call, call, call}, new int[]{0}, new String[]{call}, new double[]{0});
        for (int k = 0; k < 4; k++) { q.tx.add(new Qso.Tx(k, "", 1, k == 0 ? 0.35 : 0.12, 1.0)); q.lat[k] = NCDXF_AT[i][0]; q.lon[k] = NCDXF_AT[i][1]; q.baseDb[k] = 4; }
        x.qso = q;
        x.op = new Op[4];
        for (int k = 0; k < 4; k++) {
            Op o = new Op();
            o.step = Math.pow(10, -k / 2.0);
            o.fist = Fist.of(Fist.KEYER, false, hfRng);
            o.depthDb = 4 + 6 * hfRng.uniform();
            o.w1 = 2 * Math.PI / 25; o.w2 = 2 * Math.PI / 4;
            x.op[k] = o;
        }
        retune(x, hourUtcNow());
        for (Op o : x.op) { o.strength = o.target; o.g0 = o.g1 = gain(o); }
        x.wait = 1;
        ncdxf = x;
    }

    /** After a beacon's message: its next part, or for a looping beacon a pause and the message again. */
    private void beaconEnd(Station s) {
        s.key = null;
        s.next++;
        if (s.next < s.qso.tx.size()) { s.wait = Math.max(1, (int) (s.qso.tx.get(s.next).pause * rate)); return; }
        if (s == ncdxf) { s.qso = null; return; }
        s.next = 0;
        s.wait = (int) (s.gap * rate);
    }

    /** Whether a frequency is on or next to a beacon or the meteor station. */
    private boolean nearBeacon(double f) {
        if (hf.beaconKhz == hf.beaconKhz && Math.abs(f - hf.beaconKhz) <= 1) return true;
        for (Station b : beacons) if (Math.abs(f - b.khz) <= 0.5) return true;
        return msSt != null && Math.abs(f - msSt.khz) <= 0.5;
    }

    /**
     * The beacons at the bottom of 6 m and in 28190 to 28225 kHz: made once per band and place, from the generator's
     * places at the distances where they tell of an opening, each on its own frequency, sending its call and locator.
     */
    private void buildBeacons() {
        // {kHz, nearest km, farthest km, direction (NaN: any)}: from Europe, 10 m has them in Spain, South America, North
        // America, southern Africa, the Balkans, Scandinavia and Japan; 6 m one nearby and the rest where sporadic E reaches.
        double[][] at;
        if (hf.id == Hf.M10) at = new double[][]{{28191.0, 1200, 2300, 230}, {28194.5, 7000, 11000, 230}, {28203.5, 5500, 8000, 295}, {28208.0, 7500, 10500, 175},
            {28212.5, 800, 1600, 150}, {28217.0, 1000, 1800, 0}, {28221.5, 8000, 10000, 40}};
        else if (hf.id == Hf.M6) at = new double[][]{{50004.0, 60, 250, Double.NaN}, {50009.5, 900, 2300, 235}, {50014.0, 700, 1500, 195}, {50019.5, 900, 1600, 0},
            {50024.0, 1000, 1600, 290}, {50028.5, 800, 1400, 140}};
        else return;
        Dsp.Rng r = new Dsp.Rng(0xBEAC04L + hf.id * 7919L + Math.round(lat * 10) * 104729L + Math.round(lon * 10));
        for (double[] w0 : at) {
            Qso.Scene sc = placed ? new Qso.Scene(month, hourNow(), lat, lon, false, false) : new Qso.Scene(month, hourNow());
            sc.minKm = w0[1]; sc.maxKm = w0[2]; sc.az = w0[3];
            Qso.Op w = Qso.regulars(r.nextInt(1 << 30), sc, 1)[0];
            String call = w.call + "/B";
            Station x = new Station();
            x.khz = w0[0]; x.own = new Dsp.Rng(r.nextInt(1 << 30) + 1L); x.beacon = true; x.gap = 2 + 3 * r.uniform();
            x.fixedWpm = 12 + 6 * r.uniform();
            Qso q = Qso.story(new String[]{call}, new int[]{0}, new String[]{"VVV VVV DE " + call + " " + Prop.locator(w.lat, w.lon)}, new double[]{0});
            q.tx.add(new Qso.Tx(0, "", 1, 0.5, 4));
            q.lat[0] = w.lat; q.lon[0] = w.lon; q.baseDb[0] = 8 + 8 * r.uniform();
            x.qso = q;
            Op o = new Op();
            o.fist = Fist.of(Fist.KEYER, false, x.own);
            o.depthDb = 4 + 6 * r.uniform();
            o.w1 = 2 * Math.PI / (15 + 30 * r.uniform()); o.w2 = 2 * Math.PI / (3 + 5 * r.uniform());
            x.op = new Op[]{o};
            retune(x, hourUtcNow());
            o.strength = o.target; o.g0 = o.g1 = gain(o);
            x.wait = (int) ((0.5 + 8 * r.uniform()) * rate);
            beacons.add(x);
        }
    }

    /**
     * On 6 and 2 m: now and then a station some 700 to 2000 km away calls CQ for a quarter of an hour or so. The band
     * does not carry it; it comes through only while a meteor trail lasts, a word or a few letters at a time.
     */
    private void msTick(double dt) {
        if (msSt != null) {
            msSt.left -= dt;
            if (msSt.left <= 0 && msSt.key == null) { msSt = null; msWait = 120 + 600 * hfRng.uniform(); }
            return;
        }
        if (!placed || (msWait -= dt) > 0) return;
        Qso.Scene sc = new Qso.Scene(month, hourNow(), lat, lon, weekend, false);
        sc.minKm = 700; sc.maxKm = 2000;
        Qso.Op w = Qso.regulars(hfRng.nextInt(1 << 30), sc, 1)[0];
        Station x = new Station();
        x.khz = hf.id == Hf.M2 ? 144098.5 + 3 * hfRng.uniform() : 50086 + 8 * hfRng.uniform();
        x.own = new Dsp.Rng(hfRng.nextInt(1 << 30) + 1L); x.beacon = true; x.gap = 1.5;
        x.fixedWpm = 20 + 6 * hfRng.uniform();
        x.left = (8 + 17 * hfRng.uniform()) * 60;
        x.qso = Qso.story(new String[]{w.call}, new int[]{0}, new String[]{"CQ CQ DE " + w.call + " " + w.call + " " + w.call + " K"}, new double[]{0});
        Op o = new Op();
        o.fist = Fist.of(Fist.KEYER, false, x.own);
        o.strength = strengthFor(6 + 0.5 * w.baseDb);
        o.pingWait = 0;
        x.op = new Op[]{o};
        x.wait = (int) (2 * rate);
        msSt = x;
    }

    /** A meteor trail now and then: it flashes up and dies away within a second on 2 m, slower on 6 m, and once in a while lasts for seconds. */
    private void ping(Op o, Dsp.Rng r, double dt) {
        o.ping = o.ping > 0.002 ? o.ping * Math.exp(-dt / o.pingTau) : 0;
        o.pingWait -= dt;
        if (o.pingWait > 0) return;
        double perS = Openings.meteors(month, day, localHourOfDay()) * (hf.id == Hf.M6 ? 2.5 : 1) / 60;
        o.pingWait = -Math.log(1 - r.uniform()) / Math.max(0.001, perS);
        o.ping = Math.max(o.ping, 0.25 + 0.75 * r.uniform());
        o.pingTau = (hf.id == Hf.M6 ? 1 : 0.2) * (r.chance(0.1) ? 8 : 0.5 + r.uniform());
    }

    /** One sample of the aurora's roughness: noise below o.hoarse Hz, about 1 on average, that the tone is multiplied by. */
    private static double hoarse(Op o) {
        long z = o.noise;
        z ^= z << 13; z ^= z >>> 7; z ^= z << 17;
        o.noise = z;
        o.rough += o.ha * (((z >>> 11) * 0x1.0p-53 - 0.5) - o.rough);
        return 0.15 + o.hk * o.rough;
    }

    /**
     * FT8 at the top of the CW part of 20, 15 and 10 m: up to eight stations in 15-second periods (the even or the odd
     * ones), each sending 79 tones of 0.16 s, 6.25 Hz apart, with the three Costas patterns a decoder looks for. With the
     * filter opened it is a soft warble beside the CW. Its stations come from where the band is open.
     */
    private final class Ft8 {
        static final int N = 8;
        final double[] off = new double[N], amp = new double[N], phase = new double[N], lat = new double[N], lon = new double[N], base = new double[N], until = new double[N];
        final boolean[] odd = new boolean[N];
        final int[][] tones = new int[N][79];

        void renew(int k, double now) {
            Qso.Op w = Qso.regulars(hfRng.nextInt(1 << 30), scene(), 1)[0];
            lat[k] = w.lat; lon[k] = w.lon; base[k] = 6 + w.baseDb;
            off[k] = 200 + 2700 * hfRng.uniform(); odd[k] = hfRng.chance(0.5);
            int[] costas = {3, 1, 4, 0, 6, 5, 2};
            for (int i = 0; i < 79; i++) tones[k][i] = i < 7 ? costas[i] : i >= 36 && i < 43 ? costas[i - 36] : i >= 72 ? costas[i - 72] : hfRng.nextInt(8);
            until[k] = now + 60 + 180 * hfRng.uniform();
            amp[k] = level(k, hourUtcNow());
        }

        double level(int k, double h) { return placed ? 0.5 * strengthFor(base[k] + Prop.path(hf, Band.this.lat, Band.this.lon, lat[k], lon[k], month, h, cond).db) : 0.1 * PEAK; }

        void retune(double h) { for (int k = 0; k < N; k++) if (until[k] > 0) amp[k] = level(k, h); }

        void render(double[] lr, int frames, double dialKhz, double toneHz, double loHz, double hiHz, int sign) {
            double now = hourUtcNow() * 3600;
            for (int k = 0; k < N; k++) {
                if (now > until[k]) renew(k, now);
                if (amp[k] < UNHEARD * 0.3) continue;
                double rel = now % 30 - (odd[k] ? 15.5 : 0.5);
                if (rel < -0.2 || rel > 12.7) continue;
                double hz0 = toneHz + sign * (hf.ft8Khz + off[k] / 1000 - dialKhz) * 1000;
                if (Math.max(Rx.gain(loHz, hiHz, hz0), Rx.gain(loHz, hiHz, hz0 + sign * 44)) < 0.002 || hz0 < 30 || hz0 > 6000) continue;
                for (int i = 0; i < frames; i++) {
                    double t = rel + i / (double) rate;
                    if (t < 0 || t >= 12.64) continue;
                    double hz = hz0 + sign * 6.25 * tones[k][(int) (t / 0.16)];
                    phase[k] += 2 * Math.PI * hz / rate;
                    if (phase[k] > 2 * Math.PI) phase[k] -= 2 * Math.PI;
                    double v = amp[k] * Math.min(1, Math.min(t, 12.64 - t) / 0.01) * Math.sin(phase[k]);
                    lr[2 * i] += 0.55 * v; lr[2 * i + 1] += 0.55 * v;
                }
            }
        }

        boolean json(StringBuilder b, boolean first) {
            double rel = hourUtcNow() * 3600 % 30;
            for (int k = 0; k < N; k++) {
                if (amp[k] < UNHEARD || until[k] <= 0) continue;
                boolean on = (odd[k] ? rel >= 15.5 && rel < 28.14 : rel >= 0.5 && rel < 13.14);
                if (!first) b.append(',');
                first = false;
                b.append('[').append(num(hf.ft8Khz + off[k] / 1000 + 0.02)).append(',').append(num(Math.min(1, amp[k] / PEAK * 1.2))).append(',').append(on ? "0.84" : "0").append(']');
            }
            return first;
        }
    }

    /** For the band picker: each band's name and one word for how it is now. Worked out once a minute. */
    synchronized String bandsJson() {
        double h = hourUtcNow();
        int minute = (int) Math.floor(h * 60);
        if (minute == bandsMinute) return bandsCache;
        bandsMinute = minute;
        Prop.Cond c = placed ? Openings.at(year, month, day, h, lat, lon, sky.aurora()) : null;
        StringBuilder b = new StringBuilder("[");
        for (Hf x : Hf.ALL) b.append(x.id > 0 ? "," : "").append("{\"id\":").append(x.id).append(",\"name\":").append(quote(x.name)).append(",\"w\":").append(quote(c == null ? "" : bandWord(x, c, h))).append('}');
        return bandsCache = b.append(']').toString();
    }

    /** One word for a band now: DX, open, local or closed; on 6 and 2 m, and for sporadic E on 10 m, the opening's name. */
    private String bandWord(Hf x, Prop.Cond c, double h) {
        double near = 99, mid = 99, far = 99;
        boolean es = false, tropo = false, aurora = false;
        double[] kms = {300, 1200, 2200, 4500, 8000};
        for (int az = 0; az < 360; az += 30) for (int i = 0; i < kms.length; i++) {
            double[] p = Prop.travel(lat, lon, az, kms[i]);
            Prop.Path pa = Prop.path(x, lat, lon, p[0], p[1], month, h, c);
            if (pa.db < 22) { es |= pa.via == Prop.VIA_ES; tropo |= pa.via == Prop.VIA_TROPO; aurora |= pa.via == Prop.VIA_AURORA; }
            if (i == 0) near = Math.min(near, pa.db); else if (i < 3) mid = Math.min(mid, pa.db); else far = Math.min(far, pa.db);
        }
        if (es) return "Es";
        if (aurora) return "aurora";
        if (tropo) return "tropo";
        if (x.vhf()) return "local";
        return far < 16 ? "DX" : mid < 16 ? "open" : near < 16 ? "local" : "closed";
    }

    /** A line about the band on the dial, if it is not 40 m: an opening, a meteor shower, or that it is closed; else empty. */
    private String hfLabel() {
        if (hf.home() || !placed) return "";
        Prop.Cond c = cond;
        if ((hf.vhf() || hf.id == Hf.M10) && c.es > 0 && (4 + 25 * c.es) * 5 > hf.mhz) {
            double km = 2 * Prop.distanceKm(lat, lon, c.esLat, c.esLon);
            return "Sporadic E: loud signals from about " + Math.round(km / 100) * 100 + " km to the " + compass(Prop.bearing(lat, lon, c.esLat, c.esLon)) + ".";
        }
        if (hf.vhf() && c.aurora > 0.3) return "Aurora: hoarse, hissing signals from stations to the north.";
        if (hf.id == Hf.M2 && c.tropo > 0.3) return "Tropo: stations far beyond the horizon come in.";
        if (hf.vhf()) { int sh = Openings.shower(month, day); return sh >= 0 ? "The " + Openings.SHOWER[sh] + ": more meteor pings than usual." : ""; }
        return hfWord.equals("closed") ? hf.name + " is closed now: it opens when the sun is up." : "";
    }

    private static String compass(double az) { return new String[]{"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"}[(int) Math.round(az / 45) % 8]; }

    // ---- the crowd: a pile-up calling the user, or a DX working split ----

    private boolean inPass(Station s, double dialKhz) {
        Op o = s.op[s.who];
        return o.strength >= UNHEARD && Rx.gain(lo, hi, tone + sign * (s.khz + o.offsetKhz + o.drifted - dialKhz) * 1000) > 0.25;
    }

    /** Whether f is where the crowd is: the DX's frequency and its callers up 1 to 2 kHz (a pile-up keeps its own spot clear). */
    private boolean inCrowd(double f) {
        if (crowd == null) return false;
        double b = crowd.baseKhz();
        if (crowd instanceof Dx) return f > b - 0.5 && f < b + Dx.UP_HI + 0.3;
        return Math.abs(f - b) < 0.6;
    }

    private Station crowdStation(int who) {
        while (crowdSt.size() <= who) crowdSt.add(null);
        Station x = crowdSt.get(who);
        if (x != null) return x;
        x = new Station();
        x.own = crowdRng;
        x.qso = Qso.live(crowd.ops().get(who));
        x.op = new Op[]{crowdOp(x.qso, crowdRng)};
        x.khz = crowd.khz(who);
        x.wait = 1 << 30;
        crowdSt.set(who, x);
        if (who == 0 && crowd instanceof Dx) holder = x;
        return x;
    }

    /** One station of the crowd: its strength from the path, its fading and its key. */
    private Op crowdOp(Qso q, Dsp.Rng r) {
        Op o = new Op();
        double loss = q.lossDb[0];
        o.strength = PEAK * Math.pow(10, -0.8 * loss / 20);
        o.depthDb = Math.min(8, q.qsbDb[0]);
        o.p1 = 2 * Math.PI * r.uniform(); o.p2 = 2 * Math.PI * r.uniform();
        o.w1 = 2 * Math.PI / (10 + 30 * r.uniform()); o.w2 = 2 * Math.PI / (2 + 6 * r.uniform());
        o.wander = o.wanderTarget = r.uniform();
        o.g0 = o.g1 = gain(o);
        o.fist = Fist.of(q.key[0], false, r);
        if (q.chirp[0]) o.chirpHz = (r.chance(0.5) ? 1 : -1) * (10 + 25 * r.uniform());
        if (q.drift[0]) o.driftKhzPerS = (r.chance(0.5) ? 1 : -1) * 0.0004;
        return o;
    }

    private void crowdEnd(Station s) {
        s.key = null;
        Qso.Tx t = s.qso.tx.get(s.next);
        s.next++;
        s.partial.setLength(0);
        if (holder != null && holder.live != null) {
            if (inPass(s, lastDial)) holder.lines.add(s.qso.call[0] + ": " + t.text);
            while (holder.lines.size() > 60) holder.lines.remove(0);
            holder.idle = 0;
        }
        s.wait = s.next < s.qso.tx.size() ? Math.max(1, (int) (s.qso.tx.get(s.next).pause * rate)) : 1 << 30;
        crowd.sent(crowdSt.indexOf(s));
        // The user's contact with the DX is over: the card closes and the DX goes on with its pile-up.
        if (s == holder && crowd instanceof Dx && holder.live != null && holder.live.done()) { holder.live = null; holder.lines.clear(); }
    }

    private void endCrowd() {
        crowd = null; crowdSt.clear(); holder = null; crowdTuned = false;
        dxWait = 1500 + 1500 * crowdRng.uniform();
    }

    /** Lets a rare DX working split come by itself now and then (off by default, and in the tests). */
    synchronized void setDx(boolean on) { dxOn = on; }

    /** A DX starts now in the low part of the band, working split. False if a crowd is already on. */
    synchronized boolean startDx() {
        if (crowd != null) return false;
        if (!hf.dx()) return false;
        double base = (hf.home() ? 7001.5 : hf.cwLo + 1.5) + 5.8 * crowdRng.uniform();
        base = Math.round(base * 10) / 10.0;
        Dx d = new Dx(new Dsp.Rng(crowdRng.nextInt(1 << 30) * 0x2545F4914F6CDD1DL + 17), scene(), base, 900 + 600 * crowdRng.uniform());
        crowd = d;
        crowdStation(0);
        for (Station x : slots) if (x.qso != null && x.live == null && inCrowd(x.khz)) { x.qso = null; x.key = null; x.wait = 5 * rate; }
        return true;
    }

    /** The user's pile-up starts on its frequency; the callers come after the user's CQ (afterS seconds). */
    synchronized boolean startPileup(Pileup p, double afterS) {
        if (liveStation() != null) return false;
        if (crowd != null) endCrowd();
        crowd = p;
        holder = new Station();
        holder.khz = p.baseKhz();
        holder.qso = Qso.group(new ArrayList<Qso.Op>());
        holder.live = p;
        holder.wait = 1 << 30;
        p.start(afterS);
        return true;
    }

    /** The DX near rx (on its frequency or among its callers), if the user may call it now. */
    synchronized Dx dxNear(double rxKhz) {
        if (!(crowd instanceof Dx) || liveStation() != null) return null;
        double b = crowd.baseKhz();
        return rxKhz > b - 0.4 && rxKhz < b + Dx.UP_HI + 0.3 ? (Dx) crowd : null;
    }

    /** The user starts calling the DX: it becomes the live contact. */
    synchronized Dx joinDx(double rxKhz, Profile me) {
        Dx d = dxNear(rxKhz);
        if (d == null) return null;
        d.join(me);
        crowdStation(0);
        holder.live = d;
        holder.lines.clear(); holder.partial.setLength(0);
        return d;
    }

    /** The user's transmit frequency while a pile-up runs (it stays where it started), or NaN. */
    synchronized double pileKhz() { return crowd instanceof Pileup ? crowd.baseKhz() : Double.NaN; }
    /** For the page: the DX on the band, or null. */
    synchronized Dx dx() { return crowd instanceof Dx ? (Dx) crowd : null; }
    /** For the tests: the crowd's stations that are keying now, and their frequencies. */
    synchronized int crowdKeying() { int n = 0; for (Station c : crowdSt) if (c != null && c.key != null) n++; return n; }

    /** One busy station's block: its fading and drift, then its keying sample by sample. The story station uses it too. */
    private void renderStation(Station s, double[] lr, int frames, double dialKhz, double toneHz, double loHz, double hiHz, int sign, boolean slow, double dt, double chirpKeep) {
        Dsp.Rng r0 = s.own != null ? s.own : rng;
        for (Op o : s.op) {
            if (slow) o.wanderTarget = r0.uniform();
            o.wander += 0.02 * (o.wanderTarget - o.wander);
            o.p1 += o.w1 * dt; o.p2 += o.w2 * dt; o.pf += o.wf * dt; o.auroraPhase += o.auroraW * dt;
            // On the other bands the path changes as the day goes on, and meteor trails come and go.
            if (o.target >= 0) o.strength += (o.target - o.strength) * Math.min(1, dt / 6);
            if (o.pingWait >= 0) ping(o, r0, dt);
            if (o.driftKhzPerS != 0) {
                o.drifted += o.driftKhzPerS * dt;
                if (Math.abs(o.drifted) > 0.06) o.driftKhzPerS = -o.driftKhzPerS;
            }
            o.g0 = o.g1; o.g1 = gain(o);
        }
        Op o = null;
        double hz = 0, step = 0, ramp = 0, left = 0.55 + 0.1 * Math.sin(s.khz * 7), right = 1.1 - left;
        boolean audible = false, echo = false, bin = false;
        double echoPart = 0;
        double sway = 0, pan0 = s.binPan, pan1 = s.binPan, binHz = toneHz;
        for (int i = 0; i < frames; i++) {
            if (s.key == null) {
                if (--s.wait > 0) continue;
                if (s.hold) { s.wait = 0; continue; }
                startTx(s);
                o = null;
            }
            if (o == null) {
                o = s.op[s.who];
                hz = toneHz + sign * (s.khz + o.offsetKhz + o.drifted - dialKhz) * 1000;
                // Hard keying splatters, so such a station is rendered even when its tone is outside the filter.
                boolean inFilter = Math.max(o.g0, o.g1) * Rx.gain(loHz, hiHz, hz) > 0.0008;
                audible = hz > 30 && hz < 6000 && (inFilter || (o.ramp < 0.002 && Math.abs(hz - toneHz) < CLICK_REACH_HZ));
                step = 2 * Math.PI * hz / rate; ramp = o.ramp * rate;
                echo = echoes && audible && (o.echoGain > 0 || o.rtwGain > 0);
                bin = binaural && audible;
                if (bin) {
                    if (s.bin == null || s.bin.length < (int) (HEAD_MAX_S * rate) + 3) { s.bin = new double[(int) (HEAD_MAX_S * rate) + 3]; s.binAt = 0; }
                    pan1 = Math.max(-1, Math.min(1, (hz - toneHz) / BIN_HZ));
                    binHz = hz;
                    if (s.binPan == 0 && pan0 == 0) pan0 = pan1;
                }
                if (echo) {
                    int need = (int) Math.max(o.rtwDelay, o.echoDelay + o.echoSwing) + 2;
                    if (s.ring == null || s.ring.length < need) { s.ring = new double[need]; s.ringAt = 0; }
                    sway = o.echoDelay + o.echoSwing * Math.sin(o.p2 * 0.7);
                }
                if (s == st && relay) {
                    // As loud as the station is in the filter; the clicks a little duller or brighter with its pitch.
                    clickLevel = hz > 30 && hz < 6000 ? Math.min(1, Math.max(o.g0, o.g1) / PEAK) * Math.min(1, Rx.gain(loHz, hiHz, hz)) : 0;
                    clickBright = 1 + 0.25 * Math.max(-1, Math.min(1, (hz - toneHz) / 400));
                }
            }
            s.allFrames++;
            int r = s.key.runs[s.run];
            double v = 0;
            if (r > 0) {
                s.onFrames++;
                if (s == st && relay && clickLevel > 0) { ckLevel[i] = clickLevel; ckBright[i] = clickBright; }
                if (audible) {
                    if (s.pos == 0) o.chirpNow = o.chirpHz;
                    double e = Math.min(ramp, r / 2.0), env = 1;
                    if (s.pos < e) env = 0.5 - 0.5 * Math.cos(Math.PI * (s.pos + 0.5) / e);
                    else if (s.pos >= r - e) env = 0.5 - 0.5 * Math.cos(Math.PI * (r - s.pos - 0.5) / e);
                    if (o.hum > 0) { env *= 1 - o.hum * (0.5 + 0.5 * Math.sin(o.humPhase)); o.humPhase += o.humStep; if (o.humPhase > 2 * Math.PI) o.humPhase -= 2 * Math.PI; }
                    v = (o.g0 + (o.g1 - o.g0) * i / frames) * env * Math.sin(o.phase);
                    if (o.hoarse > 0) v *= hoarse(o);
                    if (!echo && !bin) { lr[2 * i] += v * left; lr[2 * i + 1] += v * right; }
                    o.phase += step;
                    if (o.chirpNow != 0) { o.phase += 2 * Math.PI * o.chirpNow / rate; o.chirpNow *= chirpKeep; if (Math.abs(o.chirpNow) < 0.05) o.chirpNow = 0; }
                    if (o.phase > 2 * Math.PI) o.phase -= 2 * Math.PI; else if (o.phase < 0) o.phase += 2 * Math.PI;
                }
            }
            if (echo) {
                // The echoes follow the signal through key-up too, so the last element of an over has its ghost.
                double e = 0;
                if (o.echoGain > 0) e += o.echoGain * echoAt(s, sway);
                if (o.rtwGain > 0) e += o.rtwGain * echoAt(s, o.rtwDelay);
                s.ring[s.ringAt] = v;
                if (++s.ringAt >= s.ring.length) s.ringAt = 0;
                v += e;
                echoPart = e;
                if (!bin) { lr[2 * i] += v * left; lr[2 * i + 1] += v * right; }
            }
            if (bin) {
                // The ear on the station's side hears it now; the other later and quieter, as a head would have it.
                double p = pan0 + (pan1 - pan0) * i / frames, theta = Math.toRadians(HEAD_DEG) * p;
                double d = depth(o.g0 + (o.g1 - o.g0) * i / frames), ild = headIld(binHz, theta, d);
                double nearG = 0.55 * Math.pow(10, 0.3 * ild / 20), far = 0.55 * Math.pow(10, -0.7 * ild / 20);
                double direct = v - echoPart;
                s.bin[s.binAt] = direct;
                int n = s.bin.length;
                double at = s.binAt - headItd(theta, d) * rate;
                while (at < 0) at += n;
                int i0 = (int) at; double f = at - i0, late = s.bin[i0 % n] * (1 - f) + s.bin[(i0 + 1) % n] * f;
                double nearE = 0, lateE = 0;
                if (echo) {
                    // The echo comes from a little wider than the station: the far ear later and nearly as loud, so it sounds far, not doubled.
                    if (s.binE == null || s.binE.length < s.bin.length + (int) (BIN_DIFFUSE_S * rate) + 2) { s.binE = new double[s.bin.length + (int) (BIN_DIFFUSE_S * rate) + 2]; s.binEAt = 0; }
                    int ne = s.binE.length;
                    s.binE[s.binEAt] = echoPart;
                    double ae = s.binEAt - (headItd(theta, d) + BIN_DIFFUSE_S) * rate;
                    while (ae < 0) ae += ne;
                    int e0 = (int) ae; double fe = ae - e0;
                    lateE = 0.55 * (1 - 0.5 * BIN_FAR * Math.abs(p)) * (s.binE[e0 % ne] * (1 - fe) + s.binE[(e0 + 1) % ne] * fe);
                    nearE = 0.55 * echoPart;
                    if (++s.binEAt >= ne) s.binEAt = 0;
                }
                if (++s.binAt >= n) s.binAt = 0;
                double l, rr;
                if (p >= 0) { l = late * far + lateE; rr = direct * nearG + nearE; }
                else { l = direct * nearG + nearE; rr = late * far + lateE; }
                lr[2 * i] += l; lr[2 * i + 1] += rr;
                // What goes to the room: more of a far station, and more of its echoes.
                double sd = 0.5 + d, se = 1.6;
                if (p >= 0) { sendL[i] += late * far * sd + lateE * se; sendR[i] += direct * nearG * sd + nearE * se; }
                else { sendL[i] += direct * nearG * sd + nearE * se; sendR[i] += late * far * sd + lateE * se; }
            }
            if (++s.pos >= Math.abs(r)) {
                s.pos = 0; s.run++;
                advanceWords(s);
                // stopRun is only set on the story station, to stop an over at the end of a word.
                if (s.run >= s.key.runs.length || s.run >= s.stopRun) { endTx(s); o = null; if (s.qso == null) break; }
            }
        }
        if (binaural) s.binPan = pan1;
        if (s.live != null) s.idle = s.key == null && s.next >= s.qso.tx.size() ? s.idle + frames : 0;
    }

    /**
     * A small, quiet room for headphones: what makes the stations sound outside your head instead of between your ears.
     * Eight early reflections in the first 21 ms, each to one ear, from the walls on that side or across; then a soft
     * diffuse tail (four delay lines mixed by a Householder matrix, dying away in about 0.45 s, the highs sooner), different
     * in each ear. All of it well under the stations: the reflections about 13 dB, the tail about 20 dB.
     */
    static final class Room {
        private static final double[] ER_MS = {3.1, 4.7, 6.3, 8.9, 11.2, 13.7, 17.3, 21.1};
        private static final double[] ER_G = {0.30, 0.30, 0.24, 0.24, 0.17, 0.17, 0.11, 0.11};
        private static final double ER = 0.25, TAIL = 0.10, RT60_S = 0.45, PRE_MS = 9, TAIL_HZ = 3500, WALL_HZ = 5000;
        private static final double[] LINE_MS = {31.3, 37.9, 43.7, 53.1};
        private final int[] erAt = new int[ER_MS.length], lineLen = new int[LINE_MS.length];
        private final double[] lineG = new double[LINE_MS.length], damp = new double[LINE_MS.length];
        private final double[][] lines = new double[LINE_MS.length][];
        private final int[] linePos = new int[LINE_MS.length];
        private final double[] inL, inR, y = new double[4];
        private final int n, pre;
        private int at;
        private final double dampK, wallK;
        private double wallL, wallR;
        private boolean clear = true;

        Room(int rate) {
            pre = (int) Math.round(PRE_MS / 1000 * rate);
            n = (int) Math.ceil(ER_MS[ER_MS.length - 1] / 1000 * rate) + pre + 2;
            inL = new double[n]; inR = new double[n];
            for (int k = 0; k < ER_MS.length; k++) erAt[k] = (int) Math.round(ER_MS[k] / 1000 * rate);
            for (int k = 0; k < LINE_MS.length; k++) {
                lineLen[k] = (int) Math.round(LINE_MS[k] / 1000 * rate);
                lines[k] = new double[lineLen[k]];
                lineG[k] = Math.pow(10, -3 * LINE_MS[k] / 1000 / RT60_S);
            }
            dampK = 1 - Math.exp(-2 * Math.PI * TAIL_HZ / rate);
            wallK = 1 - Math.exp(-2 * Math.PI * WALL_HZ / rate);
        }

        /** Nothing playing through it: forget what it held, once, so it starts clean next time. */
        void idle() {
            if (clear) return;
            java.util.Arrays.fill(inL, 0); java.util.Arrays.fill(inR, 0);
            for (double[] l : lines) java.util.Arrays.fill(l, 0);
            java.util.Arrays.fill(damp, 0); wallL = wallR = 0; clear = true;
        }

        /** Adds the room's sound of sendL and sendR (what the stations send) to the interleaved stereo out. */
        void process(double[] sendL, double[] sendR, double[] out, int frames) {
            clear = false;
            for (int i = 0; i < frames; i++) {
                inL[at] = sendL[i]; inR[at] = sendR[i];
                // Early reflections, to the left ear and the right in turn: two from the wall on that side, then two from across.
                double el = 0, er = 0;
                for (int k = 0; k < erAt.length; k++) {
                    int j = at - erAt[k]; if (j < 0) j += n;
                    boolean toLeft = (k & 1) == 0, same = (k & 2) == 0;
                    double x = toLeft == same ? inL[j] : inR[j];
                    if (toLeft) el += ER_G[k] * x; else er += ER_G[k] * x;
                }
                wallL += wallK * (el - wallL); wallR += wallK * (er - wallR);
                // The tail: fed after a short pause by both sides, read out differently for each ear.
                int jp = at - pre; if (jp < 0) jp += n;
                double feed = 0.5 * (inL[jp] + inR[jp]);
                double sum = 0;
                for (int k = 0; k < 4; k++) { y[k] = lines[k][linePos[k]]; sum += y[k]; }
                for (int k = 0; k < 4; k++) {
                    double m = y[k] - 0.5 * sum;
                    damp[k] += dampK * (m - damp[k]);
                    lines[k][linePos[k]] = lineG[k] * damp[k] + (k % 2 == 0 ? feed : -feed);
                    if (++linePos[k] >= lineLen[k]) linePos[k] = 0;
                }
                double tl = y[0] - y[2] + 0.5 * y[1], tr = y[1] - y[3] + 0.5 * y[2];
                out[2 * i] += ER * wallL + TAIL * tl;
                out[2 * i + 1] += ER * wallR + TAIL * tr;
                if (++at >= n) at = 0;
            }
        }
    }

    // ---- the story station ----

    /**
     * Plays a story on STORY, from line (an index in s.lines), or turns it off with null. The same story again keeps
     * its position. The pitch offsets are worked out before the lock is taken, as that takes a moment for a big net.
     */
    void setStory(Script s, int line) {
        int[] off = s == null || s.lines.isEmpty() || s.calls.length == 0 ? null : Script.offsetsHz(s);
        setStory(s, line, off);
    }

    private synchronized void setStory(Script s, int line, int[] offsetsHz) {
        if (offsetsHz == null) { story = null; st = null; storyIdx = null; cutTo = -1; storyTuned = false; return; }
        if (story != null && same(story, s)) return;
        story = s;
        storyIdx = new java.util.HashMap<>();
        for (int i = 0; i < s.calls.length; i++) storyIdx.put(s.calls[i], i);
        // Its own random source, seeded from the title: a character always sounds the same, and the band's own draws do not move.
        Dsp.Rng r = new Dsp.Rng(s.title.hashCode() * 0x9E3779B97F4A7C15L + 0x5EED);
        Station x = new Station();
        x.khz = STORY; x.own = r;
        x.op = new Op[s.calls.length];
        for (int i = 0; i < x.op.length; i++) x.op[i] = storyOp(i, offsetsHz[i], r);
        st = x; cutTo = -1;
        loadStory(Math.max(0, Math.min(s.lines.size() - 1, line)));
        x.wait = rate;
        // A contact already on top of the story makes room.
        for (Station o : slots) if (o.qso != null && o.live == null && Math.abs(o.khz - STORY) <= 0.4) { o.qso = null; o.key = null; o.wait = 5 * rate; }
    }

    private static boolean same(Script a, Script b) {
        if (a == b) return true;
        int n = a.lines.size();
        return a.title.equals(b.title) && n == b.lines.size() && a.calls.length == b.calls.length
            && a.lines.get(0).text.equals(b.lines.get(0).text) && a.lines.get(n - 1).text.equals(b.lines.get(n - 1).text);
    }

    /** One of the story's operators: S7 to S9, gentle fading, a clean note, and a fist by turns: keyer, bug, straight key, sideswiper. */
    private Op storyOp(int i, int offsetHz, Dsp.Rng r) {
        Op o = new Op();
        o.offsetKhz = offsetHz / 1000.0;
        double loss = 2 + 10 * r.uniform();
        o.strength = PEAK * Math.pow(10, -0.8 * loss / 20);
        o.depthDb = 2 + 2 * r.uniform();
        o.p1 = 2 * Math.PI * r.uniform(); o.p2 = 2 * Math.PI * r.uniform();
        o.w1 = 2 * Math.PI / (20 + 40 * r.uniform()); o.w2 = 2 * Math.PI / (5 + 10 * r.uniform());
        o.wander = o.wanderTarget = r.uniform();
        o.g0 = o.g1 = gain(o);
        o.fist = Fist.of(STORY_KEYS[i % STORY_KEYS.length], false, r);
        return o;
    }

    /** Loads the overs from line on, a chunk at a time, as the station's contact. */
    private void loadStory(int line) {
        int n = Math.min(STORY_CHUNK, story.lines.size() - line);
        int[] who = new int[n]; String[] text = new String[n]; double[] pause = new double[n];
        for (int i = 0; i < n; i++) {
            Script.Line l = story.lines.get(line + i);
            Integer w = storyIdx.get(l.speaker);
            who[i] = w == null ? 0 : w; text[i] = l.text; pause[i] = l.pauseS;
        }
        st.qso = Qso.story(story.calls, who, text, pause);
        chunkStart = line; st.next = 0; st.who = who[0];
    }

    /** Stops the over being sent at the end of its current word; then line comes next. */
    private void cut(Station s, int line) {
        cutTo = line;
        int stop = s.key.runs.length;
        // The run before a word's first element is the gap after the word before.
        for (int w : s.key.wordStart) if (w > s.run) { stop = w - 1; break; }
        s.stopRun = stop;
    }

    private void storyEnd(Station s) {
        s.key = null; s.stopRun = Integer.MAX_VALUE;
        if (cutTo >= 0) {
            int to = cutTo; cutTo = -1;
            // An over cut off by tuning away is sent again in full, so the broken one leaves no trace in the copy.
            if (to == chunkStart + s.next) s.log.setLength(Math.min(s.log.length(), s.logMark));
            loadStory(to);
            s.wait = rate;
            return;
        }
        s.next++;
        int line = chunkStart + s.next;
        if (line >= story.lines.size()) { loadStory(0); s.wait = 60 * rate; return; }
        if (s.next >= s.qso.tx.size()) loadStory(line);
        s.wait = (int) (Math.max(0.5, story.lines.get(line).pauseS) * rate);
    }

    /** The story's line being sent, or the next one; 0 without a story. */
    synchronized int storyLine() { return st == null ? 0 : cutTo >= 0 ? cutTo : chunkStart + st.next; }

    /** Goes to a line: the over being sent stops at the end of its word, with the normal ramp, and that line comes next. */
    synchronized void setStoryLine(int line) {
        if (st == null) return;
        line = Math.max(0, Math.min(story.lines.size() - 1, line));
        if (st.key != null) cut(st, line);
        else { loadStory(line); st.wait = rate; }
    }

    /**
     * The story for the page: {"on":false}, or its title, episode (1-based, of eps) and episode title, line and total,
     * the call and full name of who sends now (or next), whether it is keying, and whether it waits for you to tune in.
     */
    synchronized String storyJson() {
        if (st == null) return "{\"on\":false}";
        int n = storyLine();
        Script.Line l = story.lines.get(n);
        Integer w = storyIdx.get(l.speaker);
        String name = w == null ? l.speaker : story.names[w];
        String ep = l.episode >= 0 && l.episode < story.episodes.size() ? story.episodes.get(l.episode).title : "";
        return "{\"on\":true,\"khz\":" + num(STORY) + ",\"title\":" + quote(story.title) + ",\"ep\":" + (l.episode + 1) + ",\"eps\":" + story.episodes.size()
            + ",\"epTitle\":" + quote(ep) + ",\"line\":" + n + ",\"total\":" + story.lines.size() + ",\"call\":" + quote(l.speaker) + ",\"now\":" + quote(name)
            + ",\"sending\":" + (st.key != null) + ",\"waiting\":" + (st.key == null && st.hold) + "}";
    }

    // ---- the weather station ----

    /**
     * Turns the weather station at WX on or off. Its operator is a tape machine: exact keying at WxStation.WPM, a
     * steady S9 signal with no fading, and a faint 100 Hz hum on the note. It has its own random source, so the
     * band's own draws do not move.
     */
    synchronized void setWx(boolean on) {
        if (!on) { wx = null; wxTuned = false; return; }
        if (wx != null) return;
        Dsp.Rng r = new Dsp.Rng(0x57A7105EL);
        Station x = new Station();
        x.khz = WX; x.own = r; x.fixedWpm = WxStation.WPM;
        Op o = new Op();
        o.strength = PEAK;
        o.g0 = o.g1 = gain(o);
        o.fist = Fist.of(Fist.KEYER, false, r);
        o.hum = 0.18; o.humStep = 2 * Math.PI * 100 / rate;
        x.op = new Op[]{o};
        wx = x;
        x.qso = Qso.story(new String[]{WxStation.CALL}, new int[]{0}, new String[]{wxText()}, new double[]{0});
        x.next = 0; x.who = 0;
        x.wait = 2 * rate;
        for (Station s : slots) if (s.qso != null && s.live == null && Math.abs(s.khz - WX) <= 0.5) { s.qso = null; s.key = null; s.wait = 5 * rate; }
    }

    /** Today's real observation for place (null: make the weather up), and the place's latitude (NaN: the listener's). From the next bulletin on. */
    synchronized void setWxData(WxStation.Obs real, String place, double lat) { wxReal = real; wxPlace = place == null ? "" : place; wxLat = lat; }

    private String wxText() {
        WxStation.Obs o = wxReal;
        if (o == null) {
            double h = hourUtcNow(), la = !Double.isNaN(wxLat) ? wxLat : placed ? lat : 50, local = (h + (placed ? lon / 15 : 0) + 24) % 24;
            // The same weather for the whole hour: the seed is the month and the hour.
            long seed = 0x3C6EF372FE94F82BL ^ (month * 100L + (long) Math.floor(h)) * 0x9E3779B97F4A7C15L ^ Double.doubleToLongBits(la);
            o = WxStation.madeUp(seed, month, local, la, h, sky.thunder() == Sky.T_STORM);
        }
        return WxStation.bulletin(o, wxPlace);
    }

    private void wxEnd(Station s) {
        s.key = null;
        s.next = 0;
        s.qso = Qso.story(new String[]{WxStation.CALL}, new int[]{0}, new String[]{wxText()}, new double[]{0});
        s.wait = (int) (WX_PAUSE_S * rate);
    }

    /** The weather station for the page: {"on":false}, or its frequency, call, whether the weather is real, the place and whether it is keying. */
    synchronized String wxJson() {
        if (wx == null) return "{\"on\":false}";
        return "{\"on\":true,\"khz\":" + num(WX) + ",\"call\":" + quote(WxStation.CALL) + ",\"real\":" + (wxReal != null) + ",\"place\":" + quote(wxPlace)
            + ",\"obs\":" + quote(wxReal != null ? wxReal.hhmm : "") + ",\"sending\":" + (wx.key != null) + "}";
    }

    /** For the tests: the text of the bulletin being sent or coming next, or null with the station off. */
    synchronized String wxBulletin() { return wx == null || wx.qso == null ? null : wx.qso.tx.get(0).text; }

    /** For the tests: the frequency of each busy random station, without the story. */
    synchronized double[] slotKhz() {
        int n = 0;
        for (Station s : slots) if (s.qso != null) n++;
        double[] f = new double[n];
        n = 0;
        for (Station s : slots) if (s.qso != null) f[n++] = s.khz;
        return f;
    }

    private static String num(double v) { return String.format(java.util.Locale.ROOT, "%.2f", v); }
    private static double level(Op o) { return Math.min(1, o.g1 / PEAK * 1.2); }

    /** One entry per busy station: {"k": kHz, "l": level 0..1, "on": keying right now}. */
    synchronized String activityJson() {
        StringBuilder b = new StringBuilder("[");
        boolean first = true;
        for (Station s : every()) {
            if (s.qso == null || s.op.length == 0) continue;
            Op o = s.op[s.who];
            if (!first) b.append(',');
            first = false;
            b.append("{\"k\":").append(num(s.khz + o.offsetKhz + o.drifted)).append(",\"l\":").append(num(level(o))).append(",\"on\":").append(s.key != null).append('}');
        }
        return b.append(']').toString();
    }

    /**
     * For a waterfall: one [kHz, level 0..1, share of the time keyed] per busy station since the last call.
     * Reading it starts a new interval.
     */
    synchronized String waterfallJson() {
        StringBuilder b = new StringBuilder("[");
        boolean first = true;
        for (Station s : every()) {
            if (s.qso == null || s.op.length == 0) continue;
            Op o = s.op[s.who];
            double duty = s.allFrames == 0 ? 0 : s.onFrames / (double) s.allFrames;
            s.onFrames = s.allFrames = 0;
            if (!first) b.append(',');
            first = false;
            b.append('[').append(num(s.khz + o.offsetKhz + o.drifted)).append(',').append(num(level(o))).append(',').append(num(duty)).append(']');
        }
        // The radar is a wide band of pulses; a sweep is a point that races up the band.
        if (ft8 != null) first = ft8.json(b, first);
        if (radar != null && radar.on() && !hf.vhf()) {
            double w = radar.widthKhz(), c = radar.centerKhz(), lv = Math.min(1, radar.level());
            for (double k = c - w / 2; k <= c + w / 2; k += 0.25) {
                if (k < hf.lo - 1 || k > hf.hi + 1) continue;
                if (!first) b.append(','); first = false;
                b.append('[').append(num(k)).append(',').append(num(lv * 0.6)).append(",0.5]");
            }
        }
        if (sonde != null && sonde.on() && !hf.vhf() && sonde.khz() >= hf.lo - 1 && sonde.khz() <= hf.hi + 1) {
            if (!first) b.append(',');
            b.append('[').append(num(sonde.khz())).append(',').append(num(Math.min(1, sonde.level()))).append(",1]");
        }
        return b.append(']').toString();
    }

    /** Every station that can be on the air: the slots, the story, the weather station, the net and the crowd. */
    private List<Station> every() {
        List<Station> l = new ArrayList<>(slots);
        if (!hf.home()) {
            l.addAll(beacons);
            if (ncdxf != null) l.add(ncdxf);
            if (msSt != null) l.add(msSt);
            for (Station c : crowdSt) if (c != null) l.add(c);
            return l;
        }
        if (st != null) l.add(st);
        if (wx != null) l.add(wx);
        if (netSt != null) l.add(netSt);
        if (elmSt != null) l.add(elmSt);
        l.addAll(qrmSt);
        for (Station c : crowdSt) if (c != null) l.add(c);
        return l;
    }

    /** The station nearest the dial among those the filter lets through, not counting the story. */
    private Station tuned(double dialKhz) { return tuned(dialKhz, false); }

    private Station tuned(double dialKhz, boolean withStory) {
        Station best = null; double bestKhz = Double.MAX_VALUE;
        for (Station s : withStory ? every() : slots) {
            if (s.qso == null || s.op.length == 0) continue;
            double away = Math.abs(s.khz - dialKhz);
            if (away < bestKhz && Rx.gain(lo, hi, tone + sign * (s.khz - dialKhz) * 1000) > 0.1) { bestKhz = away; best = s; }
        }
        return best;
    }

    /** What the station nearest the dial has sent so far, or an empty string. The story's prosigns are shown as written, such as {@code <BT>}. */
    synchronized String copy(double dialKhz) {
        Station s = tuned(dialKhz, true);
        if (s == null) return "";
        String t = s.log.toString().trim();
        return t.length() > LOG_CHARS ? t.substring(t.length() - LOG_CHARS) : t;
    }

    /** Whether at least one side of the contact can be copied here. */
    private static boolean heard(Station s) { for (Op o : s.op) if (o.strength >= UNHEARD) return true; return false; }

    /** The frequency of the next busy station above (dir 1) or below (dir -1) the dial, wrapping round. News, and the story when on, count as stations. */
    synchronized double next(double dialKhz, int dir) {
        List<Double> f = new ArrayList<>();
        if (hf.home()) {
            f.add(NEWS);
            if (st != null) f.add(STORY);
            if (wx != null) f.add(WX);
            if (netSt != null) f.add(Net.KHZ);
            if (elmSt != null) f.add(Elmer.KHZ);
        } else {
            for (Station b : beacons) if (b.qso != null && heard(b)) f.add(b.khz);
            if (ncdxf != null && ncdxf.qso != null && heard(ncdxf)) f.add(ncdxf.khz);
        }
        if (crowd instanceof Dx) f.add(crowd.baseKhz());
        for (Station s : slots) if (s.qso != null && heard(s)) f.add(s.khz);
        if (f.isEmpty()) return dialKhz;
        double best = Double.NaN, wrap = Double.NaN;
        for (double x : f) {
            if (dir > 0 ? x > dialKhz + 0.05 : x < dialKhz - 0.05) {
                if (Double.isNaN(best) || (dir > 0 ? x < best : x > best)) best = x;
            }
            if (Double.isNaN(wrap) || (dir > 0 ? x < wrap : x > wrap)) wrap = x;
        }
        return Double.isNaN(best) ? wrap : best;
    }

    /**
     * Where to go when this frequency has gone quiet, in kHz, or NaN to stay. It stays while a contact can be heard in
     * the filter, unless nothing has been keyed there for deadS seconds. Otherwise, after quietS seconds of silence it
     * names the strongest station that can be heard; a lone CQ or a contact about to end counts for less.
     */
    /** The "When a contact ends" setting: 0 stays; 1, 2, 3 go to the strongest after 10, 30 or 60 s of quiet. */
    static double followDelayS(int setting) { return setting <= 0 ? 0 : setting == 1 ? 10 : setting == 2 ? 30 : 60; }

    synchronized double follow(double rxKhz, double quietS, double deadS) {
        for (Station s : slots) if (s.live != null) return Double.NaN;
        // Tuned to the story, it stays: the story is never left by itself.
        if (st != null && storyTuned) return Double.NaN;
        // So is the weather station, also in the silence between its bulletins.
        if (wx != null && wxTuned) return Double.NaN;
        if (netSt != null && netTuned) return Double.NaN;
        if (elmSt != null && (elmTuned || elmSt.live != null)) return Double.NaN;
        if (crowd != null && (crowdTuned || holder != null && holder.live != null)) return Double.NaN;
        if (!(quietFrames >= quietS * rate && !busyHere) && quietFrames < deadS * rate) return Double.NaN;
        Station best = null; double bestScore = 0;
        for (Station s : slots) {
            if (s.qso == null || !heard(s) || Math.abs(s.khz - rxKhz) <= 0.25) continue;
            double score = 0;
            for (Op o : s.op) if (o.strength >= UNHEARD) score = Math.max(score, level(o));
            if (s.qso.kind == Qso.CQ || s.qso.kind == Qso.TUNE) score *= 0.3;
            if (s.qso.tx.size() - s.next < 2) score *= 0.5;
            if (best == null || score > bestScore) { best = s; bestScore = score; }
        }
        if (best == null) return Double.NaN;
        quietFrames = 0;
        return best.khz;
    }

    // ---- the regulars, the QRS net and straight key night ----

    /** Turns the regulars on (with their memory) or off with null. Off is the default, and leaves the band as it was. */
    synchronized void setRegulars(Regulars r) { regs = r; if (r == null) { netSt = null; net = null; } }
    synchronized Regulars regulars() { return regs; }

    /** The day of the week, the hour and the day of the month where the listener is (UTC without a place). */
    private double localHour() { return hourUtcNow() + (placed ? lon / 15 : 0); }
    private int localDow() { double h = localHour(); return h >= 24 ? (dow + 1) % 7 : h < 0 ? (dow + 6) % 7 : dow; }
    private int localDay() { double h = localHour(); return h >= 24 ? day + 1 : h < 0 ? day - 1 : day; }
    private double localHourOfDay() { double h = localHour(); return h >= 24 ? h - 24 : h < 0 ? h + 24 : h; }

    /** Straight key night: the first Saturday of the month, from 18:00 to midnight local time, with the regulars on. */
    synchronized boolean skn() {
        if (regs == null) return false;
        double h = localHourOfDay();
        return localDow() == 6 && localDay() <= 7 && h >= 18;
    }

    /**
     * Which regular, if any, makes the next contact: one on the air now and not already on the band. The old-timer
     * comes first in their evenings; otherwise about one contact in five is a regular's. Draws only from the regulars'
     * own random source.
     */
    private int pickRegular() {
        if (regs == null) return -1;
        int dowUtc = hourUtcNow() < hourUtc ? (dow + 1) % 7 : dow;
        double h = hourUtcNow();
        List<Integer> on = new ArrayList<>();
        for (int i = 0; i < Regulars.COUNT; i++) {
            if (i == Regulars.NET_CONTROL && netSt != null) continue;
            if (!regs.onAir(i, dowUtc, h) || onBand(regs.ops[i].call)) continue;
            on.add(i);
        }
        if (on.isEmpty()) return -1;
        double u = regRng.uniform();
        if (on.contains(Regulars.OLD_TIMER) && u < 0.7) return Regulars.OLD_TIMER;
        if (u > 0.2) return -1;
        return on.get(regRng.nextInt(on.size()));
    }

    private boolean onBand(String call) {
        for (Station s : slots) if (s.qso != null) for (String c : s.qso.call) if (c.equals(call)) return true;
        if (netSt != null) for (String c : netSt.qso.call) if (c.equals(call)) return true;
        return false;
    }

    /** Whether a regular's home frequency is clear for them. */
    private boolean homeFree(double f, Station self) {
        if (Math.abs(f - NEWS) <= 0.4 || st != null && Math.abs(f - STORY) <= 0.4 || wx != null && Math.abs(f - WX) <= 0.4 || netSt != null && Math.abs(f - Net.KHZ) <= 0.5 || nearElmer(f) || nearEmcomm(f)) return false;
        for (Station s : slots) if (s != self && s.qso != null && Math.abs(s.khz - f) < MIN_GAP_KHZ) return false;
        return true;
    }

    /** The net starts by itself on its day at its hour, once. */
    private void maybeStartNet() {
        if (netSt != null || month * 100 + day == netDay) return;
        double h = localHourOfDay();
        if (localDow() == Net.DOW && h >= Net.HOUR && h < Net.HOUR + 0.5) startNet();
    }

    /** Starts the QRS net now (it also starts by itself at its time). Three to five regulars check in. */
    synchronized boolean startNet() {
        if (regs == null || netSt != null) return false;
        netDay = month * 100 + day;
        List<Qso.Op> in = new ArrayList<>();
        List<Integer> pool = new ArrayList<>();
        for (int i = 2; i < Regulars.COUNT; i++) if (!onBand(regs.ops[i].call)) pool.add(i);
        int n = Math.min(pool.size(), 3 + regRng.nextInt(3));
        for (int k = 0; k < n; k++) in.add(regs.ops[pool.remove(regRng.nextInt(pool.size()))]);
        Dsp.Rng r = new Dsp.Rng(regRng.nextInt(1 << 30) * 0x9E3779B97F4A7C15L + 99);
        net = new Net(r, scene(), regs.ops[Regulars.NET_CONTROL], in);
        Station x = new Station();
        x.khz = Net.KHZ; x.own = r; x.fixedWpm = Net.WPM;
        x.qso = Qso.group(net.ops);
        x.op = new Op[net.ops.size()];
        for (int i = 0; i < x.op.length; i++) x.op[i] = netOp(x.qso, i, r);
        x.next = 0; x.who = 0; x.wait = 1 << 30;
        netSt = x;
        for (Station s : slots) if (s.qso != null && s.live == null && Math.abs(s.khz - Net.KHZ) <= 0.5) { s.qso = null; s.key = null; s.wait = 5 * rate; }
        return true;
    }

    /** One station of the net: its strength from the path, gentle fading, a small offset, and its own key. */
    private Op netOp(Qso q, int i, Dsp.Rng r) {
        Op o = new Op();
        o.offsetKhz = i == 0 ? 0 : r.gauss() * 0.03;
        double loss = Math.min(30, q.lossDb[i]);
        o.strength = PEAK * Math.pow(10, -0.8 * loss / 20);
        o.depthDb = 2 + 4 * r.uniform();
        o.p1 = 2 * Math.PI * r.uniform(); o.p2 = 2 * Math.PI * r.uniform();
        o.w1 = 2 * Math.PI / (15 + 30 * r.uniform()); o.w2 = 2 * Math.PI / (4 + 8 * r.uniform());
        o.wander = o.wanderTarget = r.uniform();
        o.g0 = o.g1 = gain(o);
        o.fist = Fist.of(q.key[i], false, r);
        return o;
    }

    private void netEnd(Station s) {
        s.key = null;
        Qso.Tx t = s.qso.tx.get(s.next);
        if (s.live != null) s.lines.add(s.qso.call[t.who] + ": " + t.text);
        s.partial.setLength(0);
        s.next++;
        s.idle = 0;
        if (s.next < s.qso.tx.size()) s.wait = Math.max(1, (int) (s.qso.tx.get(s.next).pause * rate));
        else s.wait = 1 << 30;
        // A net nobody joined is gone when it closes; one the user is in stays until they end it.
        if (net.done() && s.next >= s.qso.tx.size() && s.live == null) netSt = null;
    }

    /** Whether the user can check in to the net from rx: tuned to it while it takes check-ins. */
    synchronized boolean canCheckIn(double rxKhz) {
        return netSt != null && netSt.live == null && net.takingCheckIns() && Math.abs(rxKhz - Net.KHZ) <= 0.3 && liveStation() == null;
    }

    /** The user joins the net: from now on it is the live contact, and the user's overs go to it. */
    synchronized Net joinNet(double rxKhz, Profile me) {
        if (!canCheckIn(rxKhz)) return null;
        net.join(me);
        netSt.live = net;
        netSt.lines.clear(); netSt.partial.setLength(0);
        return net;
    }

    /** Relay clicks under the story station's tone. */
    synchronized void setRelay(boolean on) { if (on && storySnd == null) storySnd = new Sounder(rate, 0x570E7L); relay = on; }
    /** The story station's relay clicks of the last render, mono, to be added after the receiver. */
    double[] clicks() { return clicks; }

    /** Copy practice: the last contact heard, or null. */
    synchronized CopyCheck copyCheck() { return copy; }
    /** For the page: what to ask for the last contact heard, or null once it has been checked. Never the answers. */
    synchronized String copyJson() { return copy == null || copy.done ? "null" : copy.askJson(); }

    /**
     * The band plan for the waterfall: the stations that keep to one frequency, as {"k": kHz, "c": label, "t": what,
     * "on": whether on the air now, "me": the Elmer}, the slow corner as {"lo","hi"} (or null), and the plan's
     * segments and calling frequencies (PLAN) as {"lo","hi","c","p","g"}.
     */
    synchronized String planJson() {
        StringBuilder b = new StringBuilder("{\"st\":[");
        int n = 0;
        boolean home = hf.home();
        if (home) n = planItem(b, n, NEWS, "NEWS", "your news bulletin", true, false);
        if (home && wx != null) n = planItem(b, n, WX, WxStation.CALL, "the weather station", true, false);
        if (home && st != null) n = planItem(b, n, STORY, "STORY", "the story station", true, false);
        if (home && regs != null) n = planItem(b, n, Regulars.OLD_TIMER_KHZ, regs.ops[Regulars.OLD_TIMER].call, "the old-timer, most evenings", false, false);
        if (home && regs != null) n = planItem(b, n, Net.KHZ, regs.ops[Regulars.NET_CONTROL].call, netSt != null ? "the QRS net, on now" : "the QRS net, Wednesdays", netSt != null, false);
        if (home && elmer != null) n = planItem(b, n, Elmer.KHZ, elmer.call, "your Elmer", elmSt != null && (elmSt.key != null || elmSt.live != null), true);
        if (crowd instanceof Dx) n = planItem(b, n, crowd.baseKhz(), ((Dx) crowd).dxCall, "a rare station, split", true, false);
        b.append("],\"slow\":").append(home && slowCorner ? "{\"lo\":" + num(SLOW_LO) + ",\"hi\":" + num(SLOW_HI) + "}" : "null").append(",\"seg\":[");
        boolean test = contest() != null;
        int k = 0;
        for (Object[] g : hf.plan) {
            int when = (Integer) g[5];
            if (when == Hf.CONTEST_ONLY && !test || when == Hf.NO_CONTEST && test) continue;
            b.append(k++ > 0 ? "," : "").append("{\"lo\":").append(num((Double) g[0])).append(",\"hi\":").append(num((Double) g[1])).append(",\"c\":").append(quote((String) g[2])).append(",\"p\":").append(g[3]).append(",\"g\":").append(quote((String) g[4])).append('}');
        }
        b.append("]}");
        return b.toString();
    }

    private static int planItem(StringBuilder b, int n, double khz, String label, String what, boolean on, boolean me) {
        if (n > 0) b.append(',');
        b.append("{\"k\":").append(num(khz)).append(",\"c\":").append(quote(label)).append(",\"t\":").append(quote(what)).append(",\"on\":").append(on).append(",\"me\":").append(me).append('}');
        return n + 1;
    }

    /** For the page: the net and straight key night. */
    synchronized String eventsJson() {
        String dx = crowd instanceof Dx ? "{\"call\":" + quote(((Dx) crowd).dxCall) + ",\"khz\":" + num(crowd.baseKhz()) + ",\"lo\":" + num(crowd.baseKhz() + Dx.UP_LO) + ",\"hi\":" + num(crowd.baseKhz() + Dx.UP_HI) + "}" : "null";
        return "{\"skn\":" + skn() + ",\"net\":" + (netSt != null) + ",\"netKhz\":" + num(Net.KHZ) + ",\"checkIn\":" + (netSt != null && net.takingCheckIns()) + ",\"dx\":" + dx + ",\"pile\":" + (crowd instanceof Pileup) + "}";
    }

    /** A regular on the air now and not on the band, to answer the user's CQ; -1 if none. Uses the caller's random source. */
    synchronized int freeRegular(Dsp.Rng r) {
        if (regs == null) return -1;
        int dowUtc = hourUtcNow() < hourUtc ? (dow + 1) % 7 : dow;
        double h = hourUtcNow();
        List<Integer> on = new ArrayList<>();
        for (int i = 0; i < Regulars.COUNT; i++) {
            if (i == Regulars.NET_CONTROL && netSt != null) continue;
            if (regs.onAir(i, dowUtc, h) && !onBand(regs.ops[i].call)) on.add(i);
        }
        return on.isEmpty() ? -1 : on.get(r.nextInt(on.size()));
    }

    /** For the tests: the net, or null. */
    synchronized Net net() { return netSt == null ? null : net; }

    /** For the tests: the calls on the band now, one entry per busy slot (the first operator's call). */
    synchronized List<String> slotCalls() { List<String> c = new ArrayList<>(); for (Station s : slots) if (s.qso != null) c.add(s.qso.call[0]); return c; }

    // ---- the Elmer on 7028 and the slow corner around him ----

    /** In a relay the two stations are this far below and above (in kHz): with binaural on, one in each ear. */
    static final double RELAY_KHZ = 0.25;

    /**
     * Puts the Elmer on 7028, or takes him off with null. He sends with charWpm characters and effWpm spacing. The same
     * Elmer again only changes his speed. His own random source keeps the band's draws as they are.
     */
    synchronized void setElmer(Elmer e, double charWpm, double effWpm) {
        if (e == null) { elmer = null; elmSt = null; qrmSt.clear(); demoStep = 0; return; }
        if (elmer != null && elmSt != null && elmer.call.equals(e.call)) { elmSt.fixedWpm = charWpm; elmSt.fixedEff = Math.min(charWpm, effWpm); return; }
        elmer = e;
        elmRng = new Dsp.Rng(e.call.hashCode() * 0x9E3779B97F4A7C15L + 0x7028);
        Station x = new Station();
        x.khz = Elmer.KHZ; x.own = elmRng; x.fixedWpm = charWpm; x.fixedEff = Math.min(charWpm, effWpm);
        elmSt = x;
        List<Qso.Op> ops = new ArrayList<>();
        ops.add(e.op);
        elmBuild(ops, false);
        x.next = x.qso.tx.size(); x.wait = 1 << 30;
        elmGap = 12 + 20 * elmRng.uniform();
        for (Station s : slots) if (s.qso != null && s.live == null && nearElmer(s.khz)) { s.qso = null; s.key = null; s.wait = 5 * rate; }
    }

    /** The slow corner, 7026 to 7031 kHz: stations there send slowly and sometimes call CQ FISTS or CQ QRS. Off by default. */
    synchronized void setSlowCorner(boolean on) {
        slowCorner = on;
        if (on && slowRng == null) slowRng = new Dsp.Rng(0x5EED7028L);
    }

    private boolean nearElmer(double f) { return elmSt != null && Math.abs(f - Elmer.KHZ) <= 0.45; }

    /** A station put in the slow corner (or one that lands there) sends 10 to 14 WPM with wide spacing. */
    private void slow(Station s) {
        boolean in = s.khz >= SLOW_LO && s.khz <= SLOW_HI;
        if (!in && slowRng.chance(0.12)) {
            for (int t = 0; t < 8 && !in; t++) {
                double f = SLOW_LO + (SLOW_HI - SLOW_LO) * slowRng.uniform();
                boolean ok = !nearElmer(f);
                for (Station o : slots) if (o != s && o.qso != null && Math.abs(o.khz - f) < MIN_GAP_KHZ) ok = false;
                if (ok) { s.khz = f; in = true; }
            }
        }
        if (!in) return;
        int eff = 10 + slowRng.nextInt(5);
        s.fixedEff = eff; s.fixedWpm = Math.min(20, eff + 3 + slowRng.nextInt(4));
        List<Qso.Tx> tx = s.qso.tx;
        for (int i = 0; i < tx.size(); i++) {
            Qso.Tx t = tx.get(i);
            if (t.who == 0 && t.text.startsWith("CQ") && t.text.contains(" DE ") && slowRng.chance(0.4))
                tx.set(i, new Qso.Tx(t.who, t.text.replaceFirst(" DE ", slowRng.chance(0.5) ? " FISTS DE " : " QRS DE "), t.speed, t.pause, t.carrier));
        }
    }

    /** One operator, steady (for the Elmer and those with him): its strength that many dB down, a little fading, its own key. */
    private Op steadyOp(Qso q, int i, double dbDown, double depthDb, double offKhz, Dsp.Rng r) {
        Op o = new Op();
        o.offsetKhz = offKhz;
        o.strength = PEAK * Math.pow(10, -dbDown / 20);
        o.depthDb = depthDb;
        o.p1 = 2 * Math.PI * r.uniform(); o.p2 = 2 * Math.PI * r.uniform();
        o.w1 = 2 * Math.PI / (15 + 30 * r.uniform()); o.w2 = 2 * Math.PI / (4 + 8 * r.uniform());
        o.wander = o.wanderTarget = r.uniform();
        o.g0 = o.g1 = gain(o);
        o.fist = Fist.of(q.key[i], false, r);
        return o;
    }

    /** His station with these operators (he is the first); in a relay the two are below and above, the far one weaker. */
    private void elmBuild(List<Qso.Op> ops, boolean relay) { elmBuild(ops, relay, false); }

    /** clear: the others are steady and only a little weaker than he is (an example to be heard first). */
    private void elmBuild(List<Qso.Op> ops, boolean relay, boolean clear) {
        Station s = elmSt;
        Qso q = Qso.group(ops);
        s.qso = q; s.next = 0; s.who = 0; s.key = null; s.partial.setLength(0); s.idle = 0;
        s.op = new Op[ops.size()];
        for (int i = 0; i < s.op.length; i++) {
            double db = i == 0 ? 3 : relay ? 14 : clear ? 7 : Math.max(6, Math.min(24, 0.8 * q.lossDb[i]));
            double depth = i == 0 ? 1 : relay ? 5 : clear ? 2 : Math.max(2, q.qsbDb[i]);
            double off = relay ? (i == 0 ? -RELAY_KHZ : RELAY_KHZ) : i == 0 ? 0 : elmRng.gauss() * 0.03;
            s.op[i] = steadyOp(q, i, db, depth, off, elmRng);
        }
    }

    /** His local hour now. */
    private double elmHour() { return ((hourNow() + (placed ? lon / 15 : 0)) % 24 + 24) % 24; }
    /** He is on from six in the morning to eleven at night. */
    private boolean elmerAwake() { double h = elmHour(); return h >= 6 && h < 23; }

    /** He calls CQ once or twice; now and then a slow station answers and they have a short QSO. */
    private void elmCycle() {
        demoStep = 0;
        Qso.Op v = null;
        Qso.Scene sc = scene();
        if (elmRng.chance(0.35)) {
            Qso.Gen g = new Qso.Gen(elmRng, sc, null, new ArrayList<Qso.Tx>());
            v = g.op(elmRng.chance(0.5) ? Qso.NOVICE : Qso.CASUAL);
        }
        List<Qso.Op> ops = new ArrayList<>();
        ops.add(elmer.op);
        if (v != null) ops.add(v);
        elmBuild(ops, false);
        for (Qso.Tx t : elmer.cycle(elmRng, v, Qso.greeting(elmer.now(sc).hour))) elmSt.qso.tx.add(t);
        elmSt.wait = Math.max(1, (int) (elmSt.qso.tx.get(0).pause * rate));
        elmGap = 120 + 120 * elmRng.uniform();
    }

    private void elmEnd(Station s) {
        s.key = null;
        Qso.Tx t = s.qso.tx.get(s.next);
        if (s.live != null) { s.lines.add(s.qso.call[t.who] + ": " + (s.partial.length() > 0 ? t.text : "(not heard here)")); }
        s.partial.setLength(0);
        s.next++;
        s.idle = 0;
        if (s.next < s.qso.tx.size()) { s.wait = Math.max(1, (int) (s.qso.tx.get(s.next).pause * rate)); return; }
        s.wait = 1 << 30;
        if (s.live != null && s.live.done()) { s.live = null; s.lines.clear(); elmGap = 60 + 60 * elmRng.uniform(); qrmSt.clear(); }
    }

    /** A clear frequency near from (searched outwards in 0.5 kHz steps), or NaN. */
    synchronized double quietSpot(double from) {
        for (int k = 0; k < 24; k++) {
            double f = from + (k % 2 == 0 ? 1 : -1) * 0.5 * ((k + 1) / 2);
            if (f > hf.cwLo + 0.5 && f < hf.cwHi - 0.5 && clearAt(f)) return f;
        }
        return Double.NaN;
    }

    /** For the tests and the page: the Elmer, or null. */
    synchronized Elmer elmer() { return elmer; }

    /**
     * He works a visitor now in a QSO that shows step n, for the user to hear before doing it: the visitor sends what the
     * user will send. Returns the visitor's call, or null when he is busy or off, or the step has no example.
     */
    synchronized String elmerDemo(int n) {
        if (elmSt == null || elmSt.live != null || liveStation() != null || !Elmer.demoable(n)) return null;
        Qso.Scene sc = scene();
        Qso.Gen g = new Qso.Gen(elmRng, sc, null, new ArrayList<Qso.Tx>());
        Qso.Op v = g.op(Qso.CASUAL);
        Profile vp = new Profile(v.call, v.name == null || v.name.isEmpty() ? "OM" : v.name, v.city == null ? "" : v.city, v.rig == null ? "" : v.rig,
            v.ant == null ? "" : v.ant, v.power <= 0 ? 100 : v.power, 15, Profile.PATIENT, Profile.TYPING);
        List<Qso.Tx> tx = elmer.rehearse(vp, n, sc, new Dsp.Rng(elmRng.nextInt(1 << 30) + 1L), true);
        if (tx.isEmpty()) return null;
        List<Qso.Op> ops = new ArrayList<>();
        ops.add(elmer.op); ops.add(v);
        elmBuild(ops, false, true);
        elmSt.qso.tx.addAll(tx);
        elmSt.log.setLength(0); elmSt.lines.clear();
        elmSt.wait = rate;
        elmGap = 90 + 60 * elmRng.uniform();
        demoStep = n; demoWith = v.call;
        return v.call;
    }

    /** Whether the example he works for the user is on the air now. */
    private boolean demoRunning() { return demoStep > 0 && elmSt != null && elmSt.live == null && elmSt.qso != null && elmSt.next < elmSt.qso.tx.size(); }

    /**
     * For the page: whether he is on, and while his example runs the step it shows, the visitor's call and a plain
     * reading of the last over in it.
     */
    synchronized String elmerJson() {
        if (elmSt == null || elmer == null) return "{\"on\":false}";
        boolean d = demoRunning();
        String text = "";
        int i = elmSt.next - 1;
        if ((d || elmSt.live == null) && i >= 0 && i < elmSt.qso.tx.size()) text = elmSt.qso.tx.get(i).text;
        return "{\"on\":true,\"call\":" + quote(elmer.call) + ",\"demo\":" + (d ? demoStep : 0) + ",\"with\":" + quote(d ? demoWith : "")
            + ",\"mean\":" + quote(text.isEmpty() ? "" : Elmer.plain(text)) + ",\"awake\":" + elmerAwake() + "}";
    }

    /** Whether the user can answer him from rx: tuned to him, and his CQ is on the air or ended a moment ago. */
    synchronized boolean elmerCalling(double rxKhz) {
        if (elmSt == null || elmSt.live != null || liveStation() != null || demoRunning() || Math.abs(rxKhz - Elmer.KHZ) > 0.3) return false;
        Station s = elmSt;
        int i = s.key != null ? s.next : s.next - 1;
        if (i < 0 || i >= s.qso.tx.size()) return false;
        Qso.Tx t = s.qso.tx.get(i);
        return t.who == 0 && t.text.startsWith("CQ") && (s.key != null || elmQuiet < 45);
    }

    /**
     * A sked (or his relay) starts on his station: what he was sending stops, and the live contact's operators go on
     * the air. The first over comes from the sked, through tickLive, or after the user's call.
     */
    synchronized boolean elmerStart(Live l, List<Qso.Op> ops) {
        if (elmSt == null || liveStation() != null) return false;
        boolean relay = l instanceof Lesson && ((Lesson) l).kind == Lesson.RELAY;
        elmBuild(ops, relay);
        Station s = elmSt;
        s.log.setLength(0); s.lines.clear();
        s.live = l;
        s.wait = 1 << 30;
        demoStep = 0;
        qrmSt.clear();
        if (l instanceof Elmer.Sked && ((Elmer.Sked) l).sked() == Elmer.CROWD) for (int i = 0; i < QRM_SIDE.length; i++) { Station x = new Station(); x.own = elmRng; qrmSt.add(x); qrmNew(x); }
        return true;
    }

    /** A new contact for one of the stations that call around him in the crowd sked. */
    private void qrmNew(Station x) {
        Qso q; int k = 0;
        do { q = Qso.generate(elmRng, scene(), null); } while (q.kind != Qso.RAGCHEW && q.kind != Qso.QUICK && ++k < 12);
        x.qso = q; x.next = 0; x.who = 0; x.key = null; x.log.setLength(0); x.partial.setLength(0);
        x.op = new Op[q.call.length];
        for (int j = 0; j < x.op.length; j++) x.op[j] = steadyOp(q, j, 12, 3, 0, elmRng);
        x.fixedWpm = 16 + elmRng.nextInt(6); x.fixedEff = x.fixedWpm - elmRng.nextInt(3);
        x.wait = (int) ((0.5 + 3 * elmRng.uniform()) * rate);
        if (x.khz == 0) x.khz = Elmer.KHZ + 0.4;
    }

    /** The crowd comes closer and louder as the sked goes on. */
    private void qrmTick() {
        double p = ((Elmer.Sked) elmSt.live).progress();
        for (int i = 0; i < qrmSt.size(); i++) {
            Station x = qrmSt.get(i);
            x.khz = Elmer.KHZ + QRM_SIDE[i] * (QRM_FAR[i] - (QRM_FAR[i] - QRM_NEAR[i]) * p);
            double db = QRM_DB_FAR[i] - (QRM_DB_FAR[i] - QRM_DB_NEAR[i]) * p;
            for (Op o : x.op) o.strength = PEAK * Math.pow(10, -db / 20);
        }
    }

    /** For the tests: the stations of the crowd around him, as {kHz, dB down} each. */
    synchronized List<double[]> crowdAround() {
        List<double[]> l = new ArrayList<>();
        for (Station x : qrmSt) l.add(new double[]{x.khz, -20 * Math.log10(x.op[0].strength / PEAK)});
        return l;
    }

    /** For the tests: the speeds of the busy stations whose frequency is in [lo, hi], as {kHz, char WPM, spacing WPM} (0 for the band's). */
    synchronized List<double[]> speedsIn(double lo, double hi) {
        List<double[]> l = new ArrayList<>();
        for (Station x : slots) if (x.qso != null && x.khz >= lo && x.khz <= hi) l.add(new double[]{x.khz, x.fixedWpm, x.fixedEff});
        return l;
    }

    /** For the tests: the offsets in kHz of the live station's operators from its frequency, or null. */
    synchronized double[] liveOffsets() {
        Station x = liveStation();
        if (x == null) return null;
        double[] d = new double[x.op.length];
        for (int i = 0; i < d.length; i++) d[i] = x.khz + x.op[i].offsetKhz;
        return d;
    }

    /** For the tests: the finished lines of the live contact. */
    synchronized List<String> liveLines() { Station s = liveStation(); return s == null ? new ArrayList<String>() : new ArrayList<>(s.lines); }

    /** For the tests: what his station sends now or sent last, or "". */
    synchronized String elmerText() {
        if (elmSt == null || elmSt.qso == null) return "";
        int i = elmSt.key != null ? elmSt.next : elmSt.next - 1;
        return i >= 0 && i < elmSt.qso.tx.size() ? elmSt.qso.tx.get(i).text : "";
    }

    // ---- a live contact with the user ----

    /** The scene the stations are generated in right now, for building a live partner that fits the band. */
    synchronized Qso.Scene scene() {
        Qso.Scene sc = placed ? new Qso.Scene(month, hourNow(), lat, lon, weekend, contest() != null) : new Qso.Scene(month, hourNow());
        sc.qrn = sky.noise(); sc.aurora = sky.aurora() > 0.3;
        sc.skn = skn();
        if (!hf.home()) { sc.band = hf; sc.cond = cond; }
        return sc;
    }

    /** The contact of a station near the dial that is calling CQ and is not yet in a live contact, or null. */
    synchronized Qso cqNear(double rxKhz) {
        Station s = tuned(rxKhz);
        return s != null && s.live == null && s.qso.kind == Qso.CQ && heard(s) ? s.qso : null;
    }

    /** Whether no station is within the usual spacing of this frequency, so the user may call CQ there. */
    synchronized boolean clearAt(double khz) {
        if (khz < hf.lo || khz > hf.hi) return false;
        if (hf.home()) {
            if (Math.abs(khz - NEWS) <= 0.4) return false;
            if (st != null && Math.abs(khz - STORY) <= 0.4) return false;
            if (wx != null && Math.abs(khz - WX) <= 0.4) return false;
            if (netSt != null && Math.abs(khz - Net.KHZ) <= 0.5) return false;
            if (nearElmer(khz)) return false;
            if (nearEmcomm(khz)) return false;
        } else if (nearBeacon(khz)) return false;
        if (inCrowd(khz)) return false;
        for (Station s : slots) if (s.qso != null && Math.abs(s.khz - khz) < MIN_GAP_KHZ) return false;
        return true;
    }

    /** Whether the live partner is keying right now. */
    synchronized boolean liveSending() { Station s = liveStation(); return s != null && s.key != null; }

    /** The live station's frequency in kHz, or NaN. */
    synchronized double liveKhz() { Station s = liveStation(); return s == null ? Double.NaN : s.khz; }

    /** Whether a live contact is running. */
    synchronized boolean hasLive() { return liveStation() != null; }

    private Station liveStation() {
        for (Station s : slots) if (s.live != null) return s;
        if (holder != null && holder.live != null) return holder;
        if (elmSt != null && elmSt.live != null) return elmSt;
        return netSt != null && netSt.live != null ? netSt : null;
    }

    /**
     * Turns the CQ station near the dial into a live one. It keeps its frequency, strength and fist; what it still has to
     * send of its CQ finishes, and then it waits for the user. Returns false if there is no such station or one is already live.
     */
    synchronized boolean takeOver(double rxKhz, Partner p) {
        if (liveStation() != null) return false;
        Station s = tuned(rxKhz);
        if (s == null || s.live != null || s.qso.kind != Qso.CQ || !s.qso.call[0].equals(p.call())) return false;
        s.live = p;
        s.lines.clear(); s.partial.setLength(0); s.idle = 0;
        // The CQs still to come are not sent: the station waits to be answered after the one on the air.
        int keep = s.key != null ? s.next + 1 : s.next;
        while (s.qso.tx.size() > keep) s.qso.tx.remove(s.qso.tx.size() - 1);
        if (s.key == null) s.wait = 1 << 30;
        return true;
    }

    /** A new live station appears on the user's frequency and answers the user's CQ. */
    synchronized boolean answerMe(double txKhz, Partner p) { return answerMe(txKhz, p, 0); }

    /** As above, but the partner waits this many seconds first, for the user's own CQ to finish. */
    synchronized boolean answerMe(double txKhz, Partner p, double afterS) {
        if (liveStation() != null) return false;
        Station s = null;
        for (Station x : slots) if (x.qso == null) { s = x; break; }
        if (s == null) for (Station x : slots) { s = x; break; }
        if (s == null) return false;
        Qso q = Qso.live(p.op());
        // A station that answers you is one you can copy: S8 to S9, a far one a little weaker, and fading only gently.
        q.lossDb[0] = ANSWER_LOSS_DB + Math.min(40, Math.max(0, q.lossDb[0])) * ANSWER_LOSS_PER_DB;
        q.qsbDb[0] = Math.min(ANSWER_QSB_DB, q.qsbDb[0]);
        Qso.Tx first = p.first();
        if (first != null) q.tx.add(first);
        s.qso = q; s.khz = txKhz; s.live = p;
        s.next = 0; s.who = 0; s.key = null; s.log.setLength(0); s.lines.clear(); s.partial.setLength(0); s.idle = 0;
        s.op = new Op[]{initOp(q, 0)};
        s.op[0].offsetKhz = 0;
        s.wait = first == null ? 1 << 30 : (int) ((first.pause + afterS) * rate);
        return true;
    }

    /**
     * A lesson on the air starts on txKhz: the teacher (and for the relay, the far station) as one station with its
     * operators, steady and clean; the far station of a relay weaker and fading, a little higher in pitch.
     */
    synchronized boolean startLesson(double txKhz, Lesson l) {
        if (liveStation() != null) return false;
        Station s = null;
        for (Station x : slots) if (x.qso == null) { s = x; break; }
        if (s == null) for (Station x : slots) { s = x; break; }
        if (s == null) return false;
        Qso q = Qso.group(l.ops);
        s.qso = q; s.khz = txKhz; s.live = l;
        s.next = 0; s.who = 0; s.key = null; s.log.setLength(0); s.lines.clear(); s.partial.setLength(0); s.idle = 0;
        Dsp.Rng r = new Dsp.Rng(q.call[0].hashCode() * 0x9E3779B97F4A7C15L + 5);
        s.op = new Op[l.ops.size()];
        for (int i = 0; i < s.op.length; i++) {
            Op o = new Op();
            boolean far = i == 1;
            o.offsetKhz = far ? RELAY_KHZ : l.kind == Lesson.RELAY ? -RELAY_KHZ : 0;
            o.strength = PEAK * Math.pow(10, -(far ? 16 : 2) / 20.0);
            o.depthDb = far ? 6 : 1;
            o.p1 = 2 * Math.PI * r.uniform(); o.p2 = 2 * Math.PI * r.uniform();
            o.w1 = 2 * Math.PI / (15 + 30 * r.uniform()); o.w2 = 2 * Math.PI / (4 + 8 * r.uniform());
            o.wander = o.wanderTarget = r.uniform();
            o.g0 = o.g1 = gain(o);
            o.fist = Fist.of(q.key[i], false, r);
            s.op[i] = o;
        }
        s.wait = 1 << 30;   // the lesson's first over comes through tickLive, like every later one
        return true;
    }

    /**
     * An emergency net exercise starts on khz: all its stations as one, each at its own offset and strength, at a fixed
     * speed. Others close by are moved away. Returns false if a contact is already running.
     */
    synchronized boolean startEmcomm(double khz, Emcomm e) {
        if (liveStation() != null) return false;
        Station s = null;
        for (Station x : slots) if (x.qso == null) { s = x; break; }
        if (s == null) for (Station x : slots) { s = x; break; }
        if (s == null) return false;
        for (Station x : slots) if (x != s && x.qso != null && x.live == null && Math.abs(x.khz - khz) <= 0.7) { x.qso = null; x.key = null; x.wait = 5 * rate; }
        Qso q = Qso.group(e.ops);
        s.qso = q; s.khz = khz; s.live = e;
        s.next = 0; s.who = 0; s.key = null; s.log.setLength(0); s.lines.clear(); s.partial.setLength(0); s.idle = 0;
        s.heardWho.clear(); s.heardText.clear();
        Dsp.Rng r = new Dsp.Rng(q.call[0].hashCode() * 0x9E3779B97F4A7C15L + 7);
        s.own = r; s.fixedWpm = Emcomm.WPM; s.fixedEff = Emcomm.WPM;   // so that QRS can widen the spacing s.beacon = false; s.hold = false; s.stopRun = Integer.MAX_VALUE;
        s.op = new Op[e.ops.size()];
        for (int i = 0; i < s.op.length; i++) {
            Op o = new Op();
            o.offsetKhz = e.offsetKhz(i);
            o.strength = PEAK * Math.pow(10, e.levelDb(i) / 20);
            o.depthDb = i == 0 ? 1 : i == Emcomm.WEAK ? 5 : 3;
            o.p1 = 2 * Math.PI * r.uniform(); o.p2 = 2 * Math.PI * r.uniform();
            o.w1 = 2 * Math.PI / (15 + 30 * r.uniform()); o.w2 = 2 * Math.PI / (4 + 8 * r.uniform());
            o.wander = o.wanderTarget = r.uniform();
            o.g0 = o.g1 = gain(o);
            o.fist = Fist.of(q.key[i], false, r);
            s.op[i] = o;
        }
        s.wait = 1 << 30;   // the first over comes through tickLive, like every later one
        return true;
    }

    /** A slot an exercise used goes back to following the band. */
    private static void freeSlot(Station s) { s.own = null; s.fixedWpm = 0; s.fixedEff = 0; }

    private boolean nearEmcomm(double f) {
        for (Station s : slots) if (s.live instanceof Emcomm && f >= s.khz - 0.6 && f <= s.khz + 0.9) return true;
        return false;
    }

    /** The user's over has ended: the live partner hears it and queues its reply after a natural pause. */
    synchronized void userOver(Heard h, double seconds, double wpm, double txKhz) { userOver(h, seconds, wpm, txKhz, 0); }

    /** As above, with the seconds the user's own sending takes: the reply comes after them. */
    synchronized void userOver(Heard h, double seconds, double wpm, double txKhz, double afterS) {
        Station s = liveStation();
        if (s == null) return;
        s.idle = 0;
        s.lines.add("YOU: " + h.text.trim());
        if (s.live instanceof Crowd) { ((Crowd) s.live).userOver(h, afterS, s.live instanceof Pileup ? crowd.baseKhz() : txKhz); return; }
        if (s == elmSt && !qrmSt.isEmpty() && s.live instanceof Elmer.Sked) {
            Set<String> w = new HashSet<>();
            for (Station q : qrmSt) for (int i = Math.max(0, q.next - 1); i <= q.next && i < q.qso.tx.size(); i++) for (String x : q.qso.tx.get(i).text.split("\\s+")) w.add(x);
            ((Elmer.Sked) s.live).others(w);
        }
        double offHz = (txKhz - s.khz) * 1000;
        // Sent away from the partner's frequency, the over is not heard there: the contact does not follow the dial.
        if (s.live instanceof Partner && Math.abs(offHz) > ((Partner) s.live).hearsHz())
            s.lines.add(String.format(java.util.Locale.ROOT, "(%s did not hear you: you sent %.2f kHz away from it)", s.qso.call[0], Math.abs(offHz) / 1000));
        Qso.Tx t = s.live.hear(h, seconds, offHz, wpm);
        queue(s, t == null || afterS <= 0 ? t : new Qso.Tx(t.who, t.text, t.speed, t.pause + afterS, t.carrier));
    }

    /** Silence is passed to the partner once a second: a gentle prompt, and in the end a kind sign-off. */
    synchronized void tickLive() {
        Station s = liveStation();
        if (s == null || s == holder || s.key != null || s.next < s.qso.tx.size()) return;
        queue(s, s.live.silence(s.idle / (double) rate));
    }

    private void queue(Station s, Qso.Tx t) {
        if (t == null) return;
        s.qso.tx.add(t);
        if (s.key == null && s.next == s.qso.tx.size() - 1) s.wait = Math.max(1, (int) (t.pause * rate));
    }

    /** Ends the live contact: the station goes quiet and its slot is free again. */
    synchronized void endLive() {
        Station s = liveStation();
        if (s == null) return;
        if (s == netSt) { net.leave(); s.live = null; s.lines.clear(); s.partial.setLength(0); if (net.done()) netSt = null; return; }
        if (s == elmSt) {
            s.live = null; s.key = null; s.lines.clear(); s.partial.setLength(0);
            s.next = s.qso.tx.size(); s.wait = 1 << 30; elmGap = 45; qrmSt.clear();
            return;
        }
        if (s == holder) {
            if (crowd instanceof Dx) { ((Dx) crowd).leave(); s.live = null; s.lines.clear(); s.partial.setLength(0); }
            else endCrowd();
            return;
        }
        if (s.live instanceof Emcomm) freeSlot(s);
        s.live = null; s.qso = null; s.key = null; s.lines.clear(); s.partial.setLength(0);
        s.wait = (int) ((6 + 34 * rng.uniform()) * rate);
    }

    /** State of the live contact for the page. The transcript is split so the page can show it after each over, as it is sent, or not at all. */
    synchronized String liveJson() {
        Station s = liveStation();
        if (s == null) return "{\"on\":false}";
        StringBuilder l = new StringBuilder("[");
        int from = Math.max(0, s.lines.size() - 14);
        for (int i = from; i < s.lines.size(); i++) { if (i > from) l.append(','); l.append(quote(s.lines.get(i))); }
        l.append(']');
        Live p = s.live;
        String extra = "";
        boolean sending = s.key != null;
        if (p instanceof Pileup) {
            Pileup u = (Pileup) p;
            extra = ",\"pile\":" + quote(Pileup.KIND[u.kind]) + ",\"worked\":" + u.worked() + ",\"waiting\":" + u.waiting() + (u.waitingCq() ? ",\"cqWait\":true" : "");
            for (Station c : crowdSt) if (c != null && c.key != null) sending = true;
        } else if (p instanceof Elmer.Sked) {
            Elmer.Sked k = (Elmer.Sked) p;
            extra = ",\"sked\":" + k.sked() + ",\"skedTitle\":" + quote(Elmer.TITLE[k.sked() - 1]) + ",\"skedNow\":" + quote(k.now())
                + ",\"skedGot\":" + k.gotCount() + ",\"skedAll\":" + k.allCount() + ",\"meaning\":" + quote(k.meaning());
        } else if (p instanceof Elmer.Practice) {
            // A lesson of words: Morse only like a sked, and what is sent goes as it is (no calls around it).
            Elmer.Practice w = (Elmer.Practice) p;
            extra = ",\"words\":" + w.p + ",\"wordsTitle\":" + quote(w.title()) + ",\"skedGot\":" + w.gotCount() + ",\"skedAll\":" + w.allCount() + ",\"meaning\":" + quote(w.meaning());
        } else if (p instanceof Emcomm) {
            Emcomm m = (Emcomm) p;
            extra = ",\"emcomm\":" + m.scenario() + ",\"emPhase\":" + m.phase() + ",\"emTitle\":" + quote(Emcomm.title(m.scenario())) + ",\"emergency\":" + m.emergency();
        } else if (p instanceof Lesson) {
            Lesson n = (Lesson) p;
            extra = ",\"lesson\":" + n.kind + ",\"item\":" + n.at() + ",\"items\":" + n.size();
            if (n.elmer != null) extra += ",\"sked\":" + Elmer.RELAY + ",\"skedTitle\":" + quote(Elmer.TITLE[Elmer.RELAY - 1]) + ",\"skedNow\":\"relay\",\"skedGot\":" + Math.min(n.at(), n.size()) + ",\"skedAll\":" + n.size();
        } else if (p instanceof Partner && ((Partner) p).waitingCq()) extra = ",\"cqWait\":true";
        else if (p instanceof Dx) extra = ",\"split\":true,\"listenLo\":" + num(s.khz + Dx.UP_LO) + ",\"listenHi\":" + num(s.khz + Dx.UP_HI);
        // What the other station's last over means in plain English, for the Meaning switch (a sked keeps its own).
        if (!(p instanceof Elmer.Sked) && !(p instanceof Elmer.Practice)) {
            String last = "";
            for (int i = s.lines.size() - 1; i >= 0 && last.isEmpty(); i--) { String x = s.lines.get(i); int c = x.indexOf(": "); if (!x.startsWith("YOU:") && c > 0) last = x.substring(c + 2); }
            extra += ",\"meaning\":" + quote(last.isEmpty() || last.equals("(not heard here)") ? "" : Elmer.plain(last));
        }
        boolean cqWait = p instanceof Partner && ((Partner) p).waitingCq();
        return "{\"on\":true,\"net\":" + (s == netSt) + extra + ",\"call\":" + quote(cqWait ? "" : p.call()) + ",\"stage\":" + p.stage() + ",\"done\":" + p.done() + ",\"sending\":" + sending
            + ",\"khz\":" + num(s.khz) + ",\"hint\":" + quote(p.hint()) + ",\"suggest\":" + quote(p.suggest()) + ",\"lines\":" + l + ",\"partial\":" + quote(s.partial.toString().trim()) + "}";
    }

    private static String quote(String t) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < t.length(); i++) { char c = t.charAt(i); if (c == '"' || c == '\\') b.append('\\'); if (c >= ' ') b.append(c); }
        return b.append('"').toString();
    }

    /** Who the user is in a contact with (a partner or the net), or null. */
    synchronized Live livePartner() { Station s = liveStation(); return s == null ? null : s.live; }
}
