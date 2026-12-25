package pl.cwnews;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The band's regulars: about twenty operators seeded once per install, who come back on later days at their own
 * frequency and at their own hours, and who remember the user after a contact (name, QTH, rig and the weather they
 * had). Regular 0 is the old-timer, on 7023 kHz most evenings; regular 1 runs the weekly QRS net. Pure Java.
 */
final class Regulars {
    static final int COUNT = 20;
    static final int OLD_TIMER = 0, NET_CONTROL = 1;
    static final double OLD_TIMER_KHZ = 7023.0;
    /** When a regular is on the air, in their own local time. */
    static final int MORNING = 0, LUNCH = 1, EVENING = 2, NIGHT = 3, WEEKEND = 4;
    private static final String[] PATTERN_NAME = {"mornings", "around noon", "evenings", "late at night", "weekend days"};

    /** What a regular remembers about the user. */
    static final class Memory {
        int times; long last; String name = "", qth = "", rig = "", wx = "";
    }

    final Qso.Op[] ops;
    final double[] khz;
    final int[] pattern;
    /** Days of the week each one is on, as bits: bit 0 is Sunday. */
    final int[] days;
    final long seed;
    private final Map<String, Memory> memory = new HashMap<>();

    Regulars(long seed, Qso.Scene scene) {
        this.seed = seed;
        ops = Qso.regulars(seed, scene, COUNT);
        khz = new double[COUNT]; pattern = new int[COUNT]; days = new int[COUNT];
        Dsp.Rng r = new Dsp.Rng(seed ^ 0x5DEECE66DL);
        for (int i = 0; i < 3; i++) r.uniform();
        for (int i = 0; i < COUNT; i++) {
            Qso.Op o = ops[i];
            if (i == OLD_TIMER) { khz[i] = OLD_TIMER_KHZ; pattern[i] = EVENING; days[i] = 0x7F & ~(1 << r.nextInt(7)); continue; }
            if (i == NET_CONTROL) { khz[i] = Net.KHZ; pattern[i] = EVENING; days[i] = 0x7F & ~(1 << r.nextInt(7)) | (1 << Net.DOW); continue; }
            int zone = o.style == Qso.NOVICE || o.speed < 0.8 ? Qso.SLOW_END : o.qrp && r.chance(0.7) ? Qso.QRP_CORNER : o.style == Qso.TERSE ? Qso.FAST_END : Qso.ANYWHERE;
            double[] z = Band.zoneRange(zone), any = Band.zoneRange(Qso.ANYWHERE);
            double f;
            int tries = 0;
            // A corner that is full of homes already sends the regular elsewhere in the band.
            do { double[] in = tries < 20 ? z : any; f = Math.round((in[0] + (in[1] - in[0]) * r.uniform()) * 10) / 10.0; } while (tries++ < 80 && !freeHome(f, i));
            khz[i] = f;
            double u = r.uniform();
            pattern[i] = u < 0.2 ? MORNING : u < 0.3 ? LUNCH : u < 0.75 ? EVENING : u < 0.85 ? NIGHT : WEEKEND;
            int d = 0;
            while (Integer.bitCount(d) < 3 + r.nextInt(4)) d |= 1 << r.nextInt(7);
            days[i] = pattern[i] == WEEKEND ? 0x41 : d;
        }
    }

    private boolean freeHome(double f, int upTo) {
        if (Math.abs(f - Band.NEWS) < 0.6 || Math.abs(f - Band.STORY) < 0.6 || Math.abs(f - Band.WX) < 0.6 || Math.abs(f - Net.KHZ) < 0.6 || Math.abs(f - OLD_TIMER_KHZ) < 0.6 || Math.abs(f - Elmer.KHZ) < 0.6) return false;
        for (int k = 0; k < upTo; k++) if (Math.abs(khz[k] - f) < 0.5) return false;
        return true;
    }

    /** Whether regular i is on the air on that UTC day of the week (0 Sunday) and UTC hour, in their own local time. */
    boolean onAir(int i, int dowUtc, double hourUtc) {
        double local = hourUtc + ops[i].utcOff;
        int dow = dowUtc;
        if (local >= 24) { local -= 24; dow = (dow + 1) % 7; } else if (local < 0) { local += 24; dow = (dow + 6) % 7; }
        // A late session past midnight belongs to the evening before.
        int day = pattern[i] == NIGHT && local < 3 ? (dow + 6) % 7 : dow;
        if ((days[i] & (1 << day)) == 0) return false;
        switch (pattern[i]) {
            case MORNING: return local >= 7 && local < 10;
            case LUNCH: return local >= 12 && local < 14;
            case EVENING: return local >= 18 && local < 23;
            case NIGHT: return local >= 22 || local < 2;
            default: return local >= 9 && local < 17;
        }
    }

    /** The index of the regular with that call, or -1. A portable suffix does not count. */
    int index(String call) {
        if (call == null) return -1;
        for (int i = 0; i < COUNT; i++) if (ops[i].call.equals(call)) return i;
        return -1;
    }

    /** What regular i remembers about the user, or null if they have not worked yet. */
    synchronized Memory memory(int i) { Memory m = memory.get(ops[i].call); return m == null || m.times == 0 ? null : m; }

    /** After a contact with regular i: they remember what they heard this time, and keep what they knew. */
    synchronized void remember(int i, long at, String name, String qth, String rig, String wx) {
        Memory m = memory.get(ops[i].call);
        if (m == null) { m = new Memory(); memory.put(ops[i].call, m); }
        m.times++; m.last = at;
        if (name != null && !name.isEmpty()) m.name = name;
        if (qth != null && !qth.isEmpty()) m.qth = qth;
        if (rig != null && !rig.isEmpty()) m.rig = rig;
        if (wx != null && !wx.isEmpty()) m.wx = wx;
    }

    /** How many different regulars the user has worked. */
    synchronized int worked() { int n = 0; for (Memory m : memory.values()) if (m.times > 0) n++; return n; }

    synchronized String memoryJson() {
        StringBuilder b = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Memory> e : memory.entrySet()) {
            Memory m = e.getValue();
            if (!first) b.append(',');
            first = false;
            b.append(q(e.getKey())).append(":{\"t\":").append(m.times).append(",\"l\":").append(m.last).append(",\"n\":").append(q(m.name))
                .append(",\"q\":").append(q(m.qth)).append(",\"r\":").append(q(m.rig)).append(",\"w\":").append(q(m.wx)).append('}');
        }
        return b.append('}').toString();
    }

    /** Loads what was saved with memoryJson. Calls that are not regulars of this seed are dropped; bad text is ignored. */
    @SuppressWarnings("unchecked")
    synchronized void loadMemory(String json) {
        memory.clear();
        Object root;
        try { root = WxStation.Json.parse(json == null || json.isEmpty() ? "{}" : json); } catch (RuntimeException e) { return; }
        if (!(root instanceof Map)) return;
        for (Map.Entry<String, Object> e : ((Map<String, Object>) root).entrySet()) {
            if (index(e.getKey()) < 0 || !(e.getValue() instanceof Map)) continue;
            Map<String, Object> v = (Map<String, Object>) e.getValue();
            Memory m = new Memory();
            m.times = (int) num(v.get("t")); m.last = (long) num(v.get("l"));
            m.name = str(v.get("n")); m.qth = str(v.get("q")); m.rig = str(v.get("r")); m.wx = str(v.get("w"));
            if (m.times > 0) memory.put(e.getKey(), m);
        }
    }

    /** For the Log tab: every regular with where and when to find them, and whether the user has worked them. */
    synchronized String listJson() {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < COUNT; i++) {
            Qso.Op o = ops[i];
            Memory m = memory.get(o.call);
            if (i > 0) b.append(',');
            b.append("{\"call\":").append(q(o.call)).append(",\"name\":").append(q(o.name)).append(",\"qth\":").append(q(o.city))
                .append(",\"khz\":").append(String.format(Locale.ROOT, "%.1f", khz[i])).append(",\"when\":").append(q(when(i)))
                .append(",\"role\":").append(q(i == OLD_TIMER ? "the old-timer" : i == NET_CONTROL ? "QRS net control" : ""))
                .append(",\"worked\":").append(m == null ? 0 : m.times).append('}');
        }
        return b.append(']').toString();
    }

    /** "evenings, 6 days a week" and the like. */
    String when(int i) {
        int n = Integer.bitCount(days[i]);
        return PATTERN_NAME[pattern[i]] + (pattern[i] == WEEKEND ? "" : n == 7 ? ", every day" : ", " + n + " days a week");
    }

    private static double num(Object v) { return v instanceof Double ? (Double) v : 0; }
    private static String str(Object v) { return v instanceof String ? (String) v : ""; }
    static String q(String t) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < t.length(); i++) { char c = t.charAt(i); if (c == '"' || c == '\\') b.append('\\'); if (c >= ' ') b.append(c); }
        return b.append('"').toString();
    }

}
