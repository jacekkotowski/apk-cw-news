package pl.cwnews;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

/**
 * The logbook's rules, apart from storage: the QSL card each contact brings and when it arrives, the ADIF export,
 * and the awards. Every contact is simulated practice; the ADIF says so in each record. Pure Java.
 */
final class Logbook {
    static final long DAY = 86400000L;
    static final int VIA_NONE = 0, VIA_DIRECT = 1, VIA_BUREAU = 2;
    static final String[] VIA = {"", "direct", "via bureau"};
    /** Number of QSL card designs the page can draw. */
    static final int DESIGNS = 4;
    static final int QRP_W = 5;

    /** One logged contact. */
    static final class Rec {
        long id, at;
        String call = "", name = "", qth = "", sent = "", rcvd = "";
        double khz;
        boolean complete, regular;
        int overs;
        /** The other station's power and the user's, in watts (0 unknown). */
        int power, myPower;
        /** "SOTA", "POTA", "FIELD" or "" and the reference, if the other station was portable. */
        String site = "", ref = "";
    }

    /**
     * How the QSL card for a contact comes: regulars always send one direct, the same day; others about four in ten
     * direct, about half via the bureau 2 to 9 days later, and some never. A contact that did not finish brings none.
     * Decided from the record alone, so it never changes.
     */
    static int via(Rec r) {
        if (!r.complete) return VIA_NONE;
        if (r.regular) return VIA_DIRECT;
        int h = mix(r);
        int u = h % 100;
        return u < 40 ? VIA_DIRECT : u < 88 ? VIA_BUREAU : VIA_NONE;
    }

    /** When the card arrives (milliseconds), or 0 for none. Direct cards come within an hour. */
    static long arrives(Rec r) {
        int v = via(r);
        if (v == VIA_NONE) return 0;
        int h = mix(r) / 100;
        if (v == VIA_DIRECT) return r.at + 60000L * (1 + h % 50);
        return r.at + DAY * (2 + h % 8) + 3600000L * (h / 8 % 12);
    }

    /** The card design, from the other station's call. */
    static int design(String call) { return ((call == null ? 0 : call.hashCode()) & 0x7FFFFFFF) % DESIGNS; }

    private static int mix(Rec r) {
        long x = r.id * 0x9E3779B97F4A7C15L ^ (r.call.hashCode() * 0xC2B2AE3D27D4EB4FL) ^ r.at;
        x ^= x >>> 31; x *= 0xBF58476D1CE4E5B9L; x ^= x >>> 29;
        return (int) ((x >>> 1) & 0x3FFFFFFF);
    }

    /** The records for the Log tab, newest first as given, each with its card. */
    static String json(List<Rec> recs) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < recs.size(); i++) {
            Rec r = recs.get(i);
            if (i > 0) b.append(',');
            b.append("{\"id\":").append(q("" + r.id)).append(",\"at\":").append(r.at).append(",\"call\":").append(q(r.call)).append(",\"name\":").append(q(r.name))
                .append(",\"qth\":").append(q(r.qth)).append(",\"sent\":").append(q(r.sent)).append(",\"rcvd\":").append(q(r.rcvd))
                .append(",\"khz\":").append(String.format(Locale.ROOT, "%.2f", r.khz)).append(",\"complete\":").append(r.complete).append(",\"overs\":").append(r.overs)
                .append(",\"power\":").append(r.power).append(",\"myPower\":").append(r.myPower).append(",\"site\":").append(q(r.site)).append(",\"ref\":").append(q(r.ref))
                .append(",\"regular\":").append(r.regular)
                .append(",\"qsl\":{\"via\":").append(q(VIA[via(r)])).append(",\"arrives\":").append(arrives(r)).append(",\"design\":").append(design(r.call)).append("}}");
        }
        return b.append(']').toString();
    }

    // ---- ADIF ----

    /** The whole log as an ADIF 3.1.4 file. Every record is marked as a simulated practice contact. */
    static String adif(List<Rec> recs, String myCall, String version, long now) {
        StringBuilder b = new StringBuilder();
        b.append("CW News logbook export. These are simulated practice contacts made in the CW News app, not real radio contacts.\n");
        field(b, "ADIF_VER", "3.1.4"); field(b, "PROGRAMID", "CW News"); field(b, "PROGRAMVERSION", version);
        field(b, "CREATED_TIMESTAMP", stamp(now, "yyyyMMdd HHmmss"));
        b.append("<EOH>\n\n");
        // Oldest first, as logging programs expect.
        for (int i = recs.size() - 1; i >= 0; i--) {
            Rec r = recs.get(i);
            field(b, "CALL", r.call);
            field(b, "QSO_DATE", stamp(r.at, "yyyyMMdd"));
            field(b, "TIME_ON", stamp(r.at, "HHmmss"));
            Hf band = Hf.at(r.khz);
            field(b, "BAND", band == null ? "40m" : band.adif);
            field(b, "FREQ", String.format(Locale.ROOT, "%.4f", r.khz / 1000));
            field(b, "MODE", "CW");
            field(b, "RST_SENT", r.sent);
            field(b, "RST_RCVD", r.rcvd);
            field(b, "NAME", r.name);
            field(b, "QTH", r.qth);
            if (r.myPower > 0) field(b, "TX_PWR", "" + r.myPower);
            if (r.power > 0) field(b, "RX_PWR", "" + r.power);
            if (r.site.equals("SOTA")) field(b, "SOTA_REF", r.ref);
            if (r.site.equals("POTA")) field(b, "POTA_REF", r.ref);
            if (myCall != null && !myCall.isEmpty()) field(b, "STATION_CALLSIGN", myCall);
            field(b, "QSO_COMPLETE", r.complete ? "Y" : "N");
            field(b, "COMMENT", "Simulated practice contact in CW News, not a real QSO");
            b.append("<EOR>\n");
        }
        return b.toString();
    }

    private static void field(StringBuilder b, String name, String value) {
        if (value == null || value.isEmpty()) return;
        String v = value.replace('\n', ' ').replace('<', '(').replace('>', ')');
        b.append('<').append(name).append(':').append(v.getBytes(StandardCharsets.UTF_8).length).append('>').append(v).append(' ');
        if (name.equals("COMMENT") || name.equals("PROGRAMVERSION") || name.equals("CREATED_TIMESTAMP") || name.equals("ADIF_VER") || name.equals("PROGRAMID")) b.append('\n');
    }

    static String stamp(long at, String pattern) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat(pattern, Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new java.util.Date(at));
    }

    // ---- awards ----

    /** Steps of each award; the last step is the award itself. */
    static final int[] COUNTRY_STEPS = {5, 10, 25, 50}, QRP_STEPS = {10, 25, 50, 100}, SUMMIT_STEPS = {1, 5, 10, 25}, PARK_STEPS = {1, 5, 10, 25};

    /**
     * Awards from finished contacts: countries (by call prefix), contacts made at 5 W or less, different summits and
     * parks worked, and the regulars (all of them for the award).
     */
    static String awardsJson(List<Rec> recs, Regulars regs) {
        Set<String> countries = new HashSet<>(), summits = new HashSet<>(), parks = new HashSet<>(), regulars = new HashSet<>();
        int qrp = 0, qrpQrp = 0;
        for (Rec r : recs) {
            if (!r.complete) continue;
            countries.add(Profile.country(r.call));
            if (r.myPower > 0 && r.myPower <= QRP_W) { qrp++; if (r.power > 0 && r.power <= QRP_W) qrpQrp++; }
            if (r.site.equals("SOTA") && !r.ref.isEmpty()) summits.add(r.ref);
            if (r.site.equals("POTA") && !r.ref.isEmpty()) parks.add(r.ref);
            if (regs != null ? regs.index(r.call) >= 0 : r.regular) regulars.add(r.call);
        }
        int all = Regulars.COUNT;
        StringBuilder b = new StringBuilder("[");
        award(b, "countries", "Countries", "Different countries worked, by call prefix.", countries.size(), COUNTRY_STEPS); b.append(',');
        award(b, "qrp", "QRP", "Contacts made with 5 W or less" + (qrpQrp > 0 ? " (" + qrpQrp + " of them QRP to QRP)" : "") + ".", qrp, QRP_STEPS); b.append(',');
        award(b, "summits", "Summits", "Different SOTA summits worked.", summits.size(), SUMMIT_STEPS); b.append(',');
        award(b, "parks", "Parks", "Different POTA parks worked.", parks.size(), PARK_STEPS); b.append(',');
        award(b, "regulars", "Worked all regulars", "Each of the band's " + all + " regulars worked at least once.", regulars.size(), new int[]{5, 10, all});
        return b.append(']').toString();
    }

    private static void award(StringBuilder b, String id, String title, String what, int n, int[] steps) {
        int reached = 0;
        while (reached < steps.length && n >= steps[reached]) reached++;
        int goal = reached < steps.length ? steps[reached] : steps[steps.length - 1];
        b.append("{\"id\":").append(q(id)).append(",\"title\":").append(q(title)).append(",\"what\":").append(q(what)).append(",\"n\":").append(n)
            .append(",\"goal\":").append(goal).append(",\"step\":").append(reached).append(",\"steps\":").append(steps.length).append(",\"done\":").append(reached == steps.length).append('}');
    }

    static String q(String t) { return Regulars.q(t == null ? "" : t); }
}
