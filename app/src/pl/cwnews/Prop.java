package pl.cwnews;

/**
 * A simple picture of propagation and of when people are on the air. On 40 m, by day the band carries a few hundred
 * to about 1500 km and long paths are absorbed; by night long paths open and nearby stations fall into the skip zone.
 * Darkness is worked out from the sun's height at both ends and the middle of the path. The other bands are in path().
 * Pure Java.
 */
final class Prop {
    private Prop() {}

    /** Where the listener can be: name, latitude, longitude. */
    static final String[] REGION_NAME = {"Europe", "North America, east", "North America, west", "Japan and East Asia", "Australia and New Zealand", "South America", "Southern Africa"};
    static final double[][] REGION = {{50, 15}, {40, -77}, {40, -120}, {36, 138}, {-34, 150}, {-25, -50}, {-30, 25}};

    private static final double RAD = Math.PI / 180, EARTH_KM = 6371;

    /** The sun's height above the horizon in degrees, for a month (0 to 11, taken at its middle) and UTC hour. */
    static double sunElevation(double lat, double lon, int month, double hourUtc) {
        double day = 15 + 30.4 * month, decl = -23.44 * Math.cos(2 * Math.PI * (day + 10) / 365);
        double hourAngle = 15 * (hourUtc - 12) + lon;
        double s = Math.sin(lat * RAD) * Math.sin(decl * RAD) + Math.cos(lat * RAD) * Math.cos(decl * RAD) * Math.cos(hourAngle * RAD);
        return Math.asin(Math.max(-1, Math.min(1, s))) / RAD;
    }

    static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double a = Math.sin((lat2 - lat1) * RAD / 2), b = Math.sin((lon2 - lon1) * RAD / 2);
        double h = a * a + Math.cos(lat1 * RAD) * Math.cos(lat2 * RAD) * b * b;
        return 2 * EARTH_KM * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    /** 0 in daylight, 1 when the sun is 6 degrees or more below the horizon, in between during twilight. */
    private static double dark(double elevation) { return Math.max(0, Math.min(1, -elevation / 6)); }

    private static double ramp(double x, double x0, double x1, double y0, double y1) { return x <= x0 ? y0 : x >= x1 ? y1 : y0 + (y1 - y0) * (x - x0) / (x1 - x0); }

    private static double dayLoss(double km) {
        if (km < 100) return 4;
        if (km < 300) return 2;
        if (km < 1500) return 0;
        if (km < 2500) return ramp(km, 1500, 2500, 0, 14);
        if (km < 4000) return ramp(km, 2500, 4000, 14, 36);
        return Math.min(60, 36 + (km - 4000) / 250);
    }

    private static double nightLoss(double km) {
        if (km < 60) return 6;                      // ground wave
        if (km < 500) return 16;                    // skip zone
        if (km < 900) return ramp(km, 500, 900, 16, 2);
        if (km < 3000) return ramp(km, 900, 1300, 2, 0);
        if (km < 6000) return ramp(km, 3000, 6000, 0, 8);          // DX gets through, but weaker than the next country
        if (km < 12000) return ramp(km, 6000, 12000, 8, 14);
        return ramp(km, 12000, 19000, 14, 20);
    }

    /** Middle of the great circle between two places, from the average of the two direction vectors: {lat, lon}. */
    static double[] midpoint(double lat1, double lon1, double lat2, double lon2) {
        double x = Math.cos(lat1 * RAD) * Math.cos(lon1 * RAD) + Math.cos(lat2 * RAD) * Math.cos(lon2 * RAD);
        double y = Math.cos(lat1 * RAD) * Math.sin(lon1 * RAD) + Math.cos(lat2 * RAD) * Math.sin(lon2 * RAD);
        double z = Math.sin(lat1 * RAD) + Math.sin(lat2 * RAD), len = Math.sqrt(x * x + y * y + z * z);
        return new double[]{len < 1e-6 ? lat1 : Math.asin(z / len) / RAD, len < 1e-6 ? lon1 : Math.atan2(y, x) / RAD};
    }

    /** Whether a path touches the auroral zone: either end, or its middle, is above 55 degrees north or south. */
    static boolean highLatitude(double lat1, double lon1, double lat2, double lon2) {
        return Math.abs(lat1) > 55 || Math.abs(lat2) > 55 || Math.abs(midpoint(lat1, lon1, lat2, lon2)[0]) > 55;
    }

    /** Extra loss in dB on the path between two places, on top of what power and antenna give. */
    static double pathLossDb(double lat1, double lon1, double lat2, double lon2, int month, double hourUtc) {
        double km = distanceKm(lat1, lon1, lat2, lon2);
        double[] mid = midpoint(lat1, lon1, lat2, lon2);
        double midLat = mid[0], midLon = mid[1];
        double e1 = sunElevation(lat1, lon1, month, hourUtc), e2 = sunElevation(lat2, lon2, month, hourUtc), em = sunElevation(midLat, midLon, month, hourUtc);
        double night = (dark(e1) + dark(e2) + dark(em)) / 3;
        // Daylight on any part of the path absorbs more than its share, so it counts for more than a straight mix.
        double day = Math.pow(1 - night, 0.6), nl = nightLoss(km), loss = nl + day * (dayLoss(km) - nl);
        // Around sunrise and sunset at either end, long paths get a lift.
        if (km > 3000 && Math.min(Math.abs(e1), Math.abs(e2)) < 6) loss -= 4;
        return Math.max(0, loss);
    }

    // ---- the other bands ----

    /** How a signal gets to the listener: by the F layer (or the ground), sporadic E, tropospheric ducting, the aurora, or meteor trails. */
    static final int VIA_SKY = 0, VIA_ES = 1, VIA_TROPO = 2, VIA_AURORA = 3, VIA_MS = 4;
    /** A path loss and how it gets there. */
    static final class Path { double db; int via; }

    /** The conditions beyond the hour and the season: the solar flux and the openings on the higher bands now (Openings). */
    static final class Cond {
        /** Solar flux, 10.7 cm, in solar flux units: about 70 at the bottom of a cycle, 150 to 200 at the top. */
        double sfi = 130;
        /** Sporadic E: strength 0 (none) to 1 (a rare opening on 2 m), and where its cloud is. */
        double es, esLat, esLon;
        /** Tropospheric ducting on 2 m: strength 0 to 1, and where the high pressure sits. */
        double tropo, tropoLat, tropoLon;
        /** The aurora, 0 to 1. */
        double aurora;
    }

    /**
     * The solar flux for a date, after solar cycle 25: up from about 70 at the end of 2019 to about 165 late in 2024,
     * and down again towards 2031 (cycle 26 is taken as a copy). A 27-day ripple follows the sun's turning.
     */
    static double solarFlux(int year, int month, int day) {
        double t = year + (month + (day - 0.5) / 30.4) / 12;
        while (t < 2019.9) t += 11;
        while (t >= 2030.9) t -= 11;
        double shape = t < 2024.8 ? Math.pow(Math.sin(Math.PI / 2 * (t - 2019.9) / 4.9), 2) : Math.pow(Math.cos(Math.PI / 2 * (t - 2024.8) / 6.1), 2);
        double days = year * 365.25 + month * 30.44 + day;
        return (70 + 95 * shape) * (1 + 0.1 * Math.sin(2 * Math.PI * days / 27));
    }

    /** The place km away from lat, lon in the direction az (degrees from north): {lat, lon}. */
    static double[] travel(double lat, double lon, double az, double km) {
        double d = km / EARTH_KM, a = az * RAD, la = lat * RAD;
        double la2 = Math.asin(Math.sin(la) * Math.cos(d) + Math.cos(la) * Math.sin(d) * Math.cos(a));
        double lo2 = lon * RAD + Math.atan2(Math.sin(a) * Math.sin(d) * Math.cos(la), Math.cos(d) - Math.sin(la) * Math.sin(la2));
        double lo = lo2 / RAD;
        while (lo > 180) lo -= 360;
        while (lo < -180) lo += 360;
        return new double[]{la2 / RAD, lo};
    }

    /** The Maidenhead locator of a place, six characters (JO70FB). */
    static String locator(double lat, double lon) {
        double x = Math.max(0, Math.min(359.999, lon + 180)), y = Math.max(0, Math.min(179.999, lat + 90));
        return "" + (char) ('A' + (int) (x / 20)) + (char) ('A' + (int) (y / 10)) + (char) ('0' + (int) (x % 20 / 2)) + (char) ('0' + (int) (y % 10))
            + (char) ('A' + (int) (x % 2 * 12)) + (char) ('A' + (int) (y % 1 * 24));
    }

    /** The direction from one place to another in degrees from north, 0 to 360. */
    static double bearing(double lat1, double lon1, double lat2, double lon2) {
        double y = Math.sin((lon2 - lon1) * RAD) * Math.cos(lat2 * RAD);
        double x = Math.cos(lat1 * RAD) * Math.sin(lat2 * RAD) - Math.sin(lat1 * RAD) * Math.cos(lat2 * RAD) * Math.cos((lon2 - lon1) * RAD);
        return (Math.atan2(y, x) / RAD + 360) % 360;
    }

    /** The point a fraction f of the way along the great circle from one place to the other: {lat, lon}. */
    static double[] point(double lat1, double lon1, double lat2, double lon2, double f) {
        double x1 = Math.cos(lat1 * RAD) * Math.cos(lon1 * RAD), y1 = Math.cos(lat1 * RAD) * Math.sin(lon1 * RAD), z1 = Math.sin(lat1 * RAD);
        double x2 = Math.cos(lat2 * RAD) * Math.cos(lon2 * RAD), y2 = Math.cos(lat2 * RAD) * Math.sin(lon2 * RAD), z2 = Math.sin(lat2 * RAD);
        double d = Math.acos(Math.max(-1, Math.min(1, x1 * x2 + y1 * y2 + z1 * z2)));
        if (d < 1e-6) return new double[]{lat1, lon1};
        double a = Math.sin((1 - f) * d) / Math.sin(d), b = Math.sin(f * d) / Math.sin(d);
        double x = a * x1 + b * x2, y = a * y1 + b * y2, z = a * z1 + b * z2;
        return new double[]{Math.atan2(z, Math.sqrt(x * x + y * y)) / RAD, Math.atan2(y, x) / RAD};
    }

    /**
     * The F2 layer's critical frequency in MHz over a place: higher with the solar flux and the sun's height, higher on
     * a winter day than a summer one at middle latitudes (and the other way round at night), highest near the equator.
     */
    static double foF2(double lat, double lon, int month, double hourUtc, double sfi) {
        double el = sunElevation(lat, lon, month, hourUtc);
        int m = lat >= 0 ? month : (month + 6) % 12;
        double winter = 0.5 + 0.5 * Math.cos((m + 0.5) * 2 * Math.PI / 12);
        double tropics = 1 + 0.3 * Math.max(0, 1 - Math.abs(lat) / 40);
        double noon = (4.6 + 0.042 * (sfi - 70)) * (0.95 + 0.3 * winter) * tropics;
        double night = (2.6 + 0.017 * (sfi - 70)) * (1.15 - 0.3 * winter);
        double light = Math.max(0, Math.min(1, (el + 6) / 36));
        return night + (noon - night) * Math.sqrt(light);
    }

    /** The highest frequency in MHz that the F2 layer carries over a path now, hop by hop: the weakest hop decides. */
    static double muf(double lat1, double lon1, double lat2, double lon2, int month, double hourUtc, double sfi) {
        double km = distanceKm(lat1, lon1, lat2, lon2);
        int hops = Math.max(1, (int) Math.ceil(km / 3800));
        double hop = km / hops, m = 1 + 2.4 * Math.pow(hop / 3000, 0.85), f = Double.MAX_VALUE;
        for (int i = 0; i < hops; i++) { double[] p = point(lat1, lon1, lat2, lon2, (i + 0.5) / hops); f = Math.min(f, foF2(p[0], p[1], month, hourUtc, sfi)); }
        return f * m;
    }

    private static double day80(double km) {
        if (km < 60) return 3;                       // ground wave
        if (km < 400) return 8;                      // straight up and down, through the daytime absorption
        if (km < 900) return ramp(km, 400, 900, 8, 24);
        if (km < 2000) return ramp(km, 900, 2000, 24, 45);
        return Math.min(60, 45 + (km - 2000) / 200);
    }

    private static double night80(double km) {
        if (km < 60) return 3;
        if (km < 3000) return 0;                     // the whole continent
        if (km < 6000) return ramp(km, 3000, 6000, 0, 10);
        if (km < 10000) return ramp(km, 6000, 10000, 10, 18);
        return ramp(km, 10000, 19000, 18, 26);
    }

    /**
     * Extra loss in dB on a path on a band, and how the signal comes. 40 m is pathLossDb above, unchanged. 80 m works
     * like 40 m, with more absorption by day and long paths open at night. 20, 15 and 10 m are open where the
     * frequency is under the path's MUF: by day, longer into the night on 20 m in summer, and on 10 m mostly towards
     * the sunlit south when the sun is quiet; short paths fall into the skip zone. On 6 and 2 m only nearby stations
     * come in, unless sporadic E, ducting, the aurora (or, on 10 m, sporadic E too) opens a path.
     */
    static Path path(Hf band, double lat1, double lon1, double lat2, double lon2, int month, double hourUtc, Cond c) {
        Path p = new Path();
        if (band.id == Hf.M40) { p.db = pathLossDb(lat1, lon1, lat2, lon2, month, hourUtc); return p; }
        double km = distanceKm(lat1, lon1, lat2, lon2);
        if (band.id == Hf.M80) {
            double[] mid = midpoint(lat1, lon1, lat2, lon2);
            double e1 = sunElevation(lat1, lon1, month, hourUtc), e2 = sunElevation(lat2, lon2, month, hourUtc), em = sunElevation(mid[0], mid[1], month, hourUtc);
            double night = (dark(e1) + dark(e2) + dark(em)) / 3, day = Math.pow(1 - night, 0.4), nl = night80(km);
            double loss = nl + day * (day80(km) - nl);
            if (km > 3000 && Math.min(Math.abs(e1), Math.abs(e2)) < 6) loss -= 5;
            p.db = Math.max(0, loss);
            return p;
        }
        if (!band.vhf()) {
            if (km < 60) { p.db = 4; return p; }
            double muf = muf(lat1, lon1, lat2, lon2, month, hourUtc, c.sfi), x = band.mhz / muf;
            double over = x <= 1 ? 0 : x < 1.15 ? ramp(x, 1, 1.15, 0, 26) : Math.min(60, 26 + 120 * (x - 1.15));
            int hops = Math.max(1, (int) Math.ceil(km / 3800));
            double[] mid = midpoint(lat1, lon1, lat2, lon2);
            double sun = Math.max(0, Math.sin(sunElevation(mid[0], mid[1], month, hourUtc) * RAD));
            double absorb = hops * 2.0 * Math.pow(14 / band.mhz, 2) * Math.sqrt(sun);
            double dist = km < 2500 ? 0 : km < 10000 ? ramp(km, 2500, 10000, 0, 10) : ramp(km, 10000, 20000, 10, 18);
            p.db = Math.min(60, dist + absorb + over);
        } else {
            // Line of sight and a little beyond.
            double reach = band.id == Hf.M6 ? 350 : 300;
            p.db = km < 30 ? 4 : km < reach ? ramp(km, 30, reach, 4, 30) : Math.min(60, 30 + (km - reach) / (band.id == Hf.M6 ? 10 : 8));
            if (c.tropo > 0 && band.id == Hf.M2) {
                // Ducting under a high: both ends inside it, out to 1500 km at its strongest.
                double r = 500 + 700 * c.tropo, far = 300 + 1200 * c.tropo;
                if (km < far && distanceKm(lat1, lon1, c.tropoLat, c.tropoLon) < r && distanceKm(lat2, lon2, c.tropoLat, c.tropoLon) < r) {
                    double t = 8 + 22 * km / far;
                    if (t < p.db) { p.db = t; p.via = VIA_TROPO; }
                }
            }
            if (c.aurora > 0.3 && km < 1800 && Math.abs(lat1) > 45 && Math.abs(lat2) > 45 && lat1 * lat2 > 0) {
                // Both stations beam north into the aurora: a hoarse signal from anywhere in reach.
                double a = 12 + 14 * (1 - c.aurora) + km / 200 + (band.id == Hf.M2 ? 4 : 0);
                if (a < p.db) { p.db = a; p.via = VIA_AURORA; }
            }
        }
        if (c.es > 0 && (band.id == Hf.M10 || band.vhf()) && km > 600 && km < 2400) {
            // One hop off a sporadic E cloud: the path's middle must be under it, and the band below its MUF, which
            // grows with the cloud's strength and the length of the hop.
            double[] mid = midpoint(lat1, lon1, lat2, lon2);
            if (distanceKm(mid[0], mid[1], c.esLat, c.esLon) < 350) {
                double mufEs = (4 + 25 * c.es) * (1 + 4 * Math.pow(Math.min(km, 2300) / 2300, 1.2));
                if (band.mhz < mufEs) {
                    double e = 2 + 10 * band.mhz / mufEs;
                    if (e < p.db) { p.db = e; p.via = VIA_ES; }
                }
            }
        }
        return p;
    }

    /** The major CW contest that fills the band on this date, or null. dow is 0 for Sunday to 6 for Saturday. */
    static String contest(int month, int day, int dow) {
        int saturday = dow == 6 ? day : dow == 0 ? day - 1 : -1;
        if (saturday < 1) return null;
        if (month == 10 && saturday >= 24 && saturday <= 29) return "CQ WW CW";
        if (month == 1 && saturday >= 15 && saturday <= 21) return "ARRL DX CW";
        if (month == 4 && saturday >= 24 && saturday <= 30) return "CQ WPX CW";
        if (month == 6 && saturday >= 8 && saturday <= 14) return "IARU HF Championship";
        if (month == 7 && saturday >= 8 && saturday <= 14) return "WAE DX CW";
        if (month == 3 && saturday >= 1 && saturday <= 7) return "SP DX Contest";
        return null;
    }

    /** How likely someone is to be at the key at that local hour: little in the small hours, less during work. */
    static double awake(double localHour, boolean weekend) {
        double h = ((localHour % 24) + 24) % 24;
        if (h >= 1 && h < 5) return 0.3;
        if (h < 7 || h >= 23) return 0.6;
        if (!weekend && h >= 9 && h < 16) return 0.6;
        return 1;
    }

    /** How busy the band is where the listener is, as a share of the activity setting. */
    static double activity(double localHour, boolean weekend, boolean contest) {
        if (contest) return 1.25;
        double h = ((localHour % 24) + 24) % 24;
        double a = h >= 17 && h < 23 ? 1 : h >= 7 && h < 17 ? 0.7 : h >= 5 || h < 1 ? 0.6 : 0.45;
        return Math.min(1.1, a * (weekend ? 1.25 : 1));
    }
}
