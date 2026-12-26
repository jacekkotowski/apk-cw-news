package pl.cwnews;

/**
 * Openings on the higher bands, worked out from the date and the hour, so the same day always brings the same
 * openings: sporadic E (mostly May to August, late in the morning and early in the evening, a little around
 * midwinter), tropospheric ducting on 2 m (some days, most of them in autumn) and meteors (a few pings a minute, most
 * around dawn, many more in the big showers). The aurora comes from Sky. Pure Java.
 */
final class Openings {
    private Openings() {}

    /** Sporadic E events a day and how strong they get, by month in the northern hemisphere. */
    private static final double[] ES_PER_DAY = {0.25, 0.1, 0.1, 0.4, 1.8, 3, 2.5, 1.5, 0.4, 0.1, 0.1, 0.25};
    private static final double[] ES_TOP = {0.5, 0.45, 0.45, 0.6, 0.85, 1, 1, 0.9, 0.6, 0.45, 0.45, 0.5};
    /** The share of days with a tropo opening on 2 m, by month. */
    private static final double[] TROPO_SHARE = {0.18, 0.15, 0.1, 0.1, 0.1, 0.15, 0.15, 0.18, 0.25, 0.3, 0.25, 0.18};
    /** Meteor showers: name, peak day of the year, hourly rate at the peak, and how many days either side it lasts. */
    static final String[] SHOWER = {"Quadrantids", "Lyrids", "Eta Aquariids", "Perseids", "Orionids", "Leonids", "Geminids", "Ursids"};
    private static final double[][] SHOWER_AT = {{3.5, 110, 0.6}, {112, 18, 1}, {126, 50, 2.5}, {224.5, 100, 2}, {294, 20, 2}, {321, 15, 1}, {348, 150, 1.2}, {356, 10, 0.6}};

    /** The openings now for a listener at lat, lon, with the aurora (0 to 1) from the sky. */
    static Prop.Cond at(int year, int month, int day, double hourUtc, double lat, double lon, double aurora) {
        Prop.Cond c = new Prop.Cond();
        c.sfi = Prop.solarFlux(year, month, day);
        c.aurora = aurora;
        double local = hourUtc + lon / 15;
        long d = dayNumber(year, month, day) + (long) Math.floor(local / 24);
        double h = local - 24 * Math.floor(local / 24);
        int m = lat >= 0 ? month : (month + 6) % 12;
        // Yesterday's events can run past midnight.
        for (int back = 1; back >= 0; back--) es(c, d - back, h + 24 * back, m, lat, lon);
        double t = d + h / 24, base = smooth(t / 2.5, 0x7A0L), share = 0.45 * TROPO_SHARE[month];
        c.tropo = Math.max(0, Math.min(1, (base - (1 - share)) / share)) * (0.7 + 0.3 * Math.cos(2 * Math.PI * (h - 5) / 24));
        if (c.tropo > 0) {
            double[] at = Prop.travel(lat, lon, 360 * smooth(t / 2.5, 0x7A1L), 100 + 300 * smooth(t / 2.5, 0x7A2L));
            c.tropoLat = at[0]; c.tropoLon = at[1];
        }
        return c;
    }

    /** Adds the sporadic E of one day (d, days since 1970) at hour h of that day, keeping the strongest cloud. */
    private static void es(Prop.Cond c, long d, double h, int m, double lat, double lon) {
        Dsp.Rng r = rng(d, 0xE5L);
        double limit = Math.exp(-ES_PER_DAY[m]), p = r.uniform();
        int n = 0;
        while (p > limit && n < 8) { n++; p *= r.uniform(); }
        for (int i = 0; i < n; i++) {
            double start = (r.chance(0.5) ? 10.5 : 18.5) + 1.5 * r.gauss(), len = 0.3 + 1.7 * r.uniform();
            double top = ES_TOP[m] * Math.pow(r.uniform(), 1.737), az = 360 * r.uniform(), km = 350 + 750 * r.uniform();
            double turn = 40 * (r.uniform() - 0.5), move = 300 * (r.uniform() - 0.5);
            double x = (h - start) / len;
            if (x <= 0 || x >= 1) continue;
            double e = top * Math.pow(Math.sin(Math.PI * x), 0.7);
            if (e <= c.es) continue;
            double[] at = Prop.travel(lat, lon, az + turn * x, km + move * x);
            c.es = e; c.esLat = at[0]; c.esLon = at[1];
        }
    }

    /** Meteor pings a minute between stations some 1000 km apart on 2 m: a few, most around dawn, many in a big shower. */
    static double meteors(int month, int day, double localHour) {
        double rate = 2 + 1.6 * Math.cos(2 * Math.PI * (localHour - 6) / 24);
        int s = shower(month, day);
        if (s >= 0) rate += SHOWER_AT[s][1] / 12 * showerShare(s, month, day);
        return rate;
    }

    /** The meteor shower on now (a fifth of its peak or more), or -1. */
    static int shower(int month, int day) {
        int best = -1;
        double top = 0.2;
        for (int i = 0; i < SHOWER_AT.length; i++) { double v = showerShare(i, month, day); if (v >= top) { top = v; best = i; } }
        return best;
    }

    private static double showerShare(int i, int month, int day) {
        double doy = new int[]{0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334}[Math.max(0, Math.min(11, month))] + day;
        double off = doy - SHOWER_AT[i][0];
        if (off > 182) off -= 365; else if (off < -182) off += 365;
        return Math.exp(-Math.pow(off / SHOWER_AT[i][2], 2));
    }

    /** Days since 1 January 1970 for a date, month 0 to 11. */
    static long dayNumber(int year, int month, int day) {
        int y = month < 2 ? year - 1 : year, mp = (month + 10) % 12;
        long era = Math.floorDiv(y, 400), yoe = y - era * 400, doy = (153L * mp + 2) / 5 + day - 1, doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        return era * 146097 + doe - 719468;
    }

    /** A random source fixed by a number and a salt, well mixed so nearby days differ. */
    private static Dsp.Rng rng(long n, long salt) {
        long z = n * 0x9E3779B97F4A7C15L + salt * 0xD1B54A32D192ED03L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L; z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL; z ^= z >>> 31;
        Dsp.Rng r = new Dsp.Rng(z);
        for (int i = 0; i < 4; i++) r.uniform();
        return r;
    }

    /** Smooth noise from 0 to 1 over x: fixed values at whole numbers, eased in between. */
    private static double smooth(double x, long salt) {
        double i = Math.floor(x), f = x - i, a = rng((long) i, salt).uniform(), b = rng((long) i + 1, salt).uniform();
        return a + (b - a) * f * f * (3 - 2 * f);
    }
}
