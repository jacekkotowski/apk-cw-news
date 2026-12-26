package pl.cwnews;

/**
 * The bands on the dial: 80, 40, 20, 15, 10, 6 and 2 m. Each has the range the dial covers, its CW segment, where each
 * kind of contact gathers (the Qso zones) and the ribbon over the waterfall, after the IARU Region 1 band plans (HF in
 * force since 16 October 2020, VHF since December 2020) and the customs around them. 40 m is the home band, with the
 * news, the story, the weather station, the Elmer and the net; its numbers are exactly those of the band before there
 * were others. Pure Java.
 *
 * From the plans: the CW segments; 80 m 3500-3510 priority for intercontinental contacts and 3510-3560 contest
 * preferred; 20 m 14000-14060 contest preferred; the QRS centres 3555, 14055, 21055, 28055 and the QRP centres 3560,
 * 7030, 14060, 21060, 28060; the digital segments; the International Beacon Project on 14100, 21150 and 28200 (10 m
 * also 28190-28225 for beacons); 6 m 50000-50030 coordinated beacons, 50050 centre of activity, 50090 intercontinental
 * centre; 2 m 144000-144025 satellite downlinks, 144050 CW calling, 144100 random meteor scatter, 144110-144160 EME.
 * Custom: DX at the bottom of each band, ragchews in the middle, WWFF (3544, 7024, 14044, 21044, 28044), FISTS
 * (3558, 7028, 14058, 21058, 28058), SOTA around 7032, 14062 and 21062.
 */
final class Hf {
    static final int M80 = 0, M40 = 1, M20 = 2, M15 = 3, M10 = 4, M6 = 5, M2 = 6;
    /** When a ribbon mark shows: always, only on a contest weekend, or not on one. */
    static final int ALWAYS = 0, CONTEST_ONLY = 1, NO_CONTEST = 2;

    final int id;
    final String name, adif;
    /** A frequency in MHz for the physics (absorption, MUF). */
    final double mhz;
    /** The range the dial covers, and the CW segment inside it, in kHz. */
    final double lo, hi, cwLo, cwHi;
    /** Where the dial goes the first time this band is chosen. */
    final double start;
    /** The band's noise against 40 m in dB, the share of 40 m's thunderstorm static, and how deep a solar flare cuts sunlit paths. */
    final double noiseDb, staticK, flareDb;
    /** The International Beacon Project frequency and its place in the schedule (14.100 is 0, 21.150 is 2, 28.200 is 4), or NaN. */
    final double beaconKhz;
    final int beaconStep;
    /** Where FT8 sits, if the dial passes it, or NaN. */
    final double ft8Khz;
    /** By Qso zone: {lo, hi} in kHz. */
    private final double[][] zone;
    /** The ribbon: {lo, hi, label, priority, kind, when}. A point (lo == hi) is a calling frequency. */
    final Object[][] plan;

    private Hf(int id, String name, String adif, double mhz, double lo, double hi, double cwLo, double cwHi, double start,
               double noiseDb, double staticK, double flareDb, double beaconKhz, int beaconStep, double ft8Khz, double[][] zone, Object[][] plan) {
        this.id = id; this.name = name; this.adif = adif; this.mhz = mhz; this.lo = lo; this.hi = hi; this.cwLo = cwLo; this.cwHi = cwHi; this.start = start;
        this.noiseDb = noiseDb; this.staticK = staticK; this.flareDb = flareDb; this.beaconKhz = beaconKhz; this.beaconStep = beaconStep; this.ft8Khz = ft8Khz;
        this.zone = zone; this.plan = plan;
    }

    /** The home band, with the special stations. */
    boolean home() { return id == M40; }
    /** VHF: 6 and 2 m, where sky waves off the F layer hardly ever come back. */
    boolean vhf() { return id >= M6; }
    /** Whether a rare DX working split can come by (not on VHF). */
    boolean dx() { return id <= M10; }

    /** The part of the band where that kind of contact gathers; a zone the band does not know is the whole CW part. */
    double[] zone(int z) { double[] r = z >= 0 && z < zone.length ? zone[z] : zone[0]; return new double[]{r[0], r[1]}; }

    /** The noise against 40 m as a gain. */
    double noiseGain() { return Math.pow(10, noiseDb / 20); }

    /**
     * How busy the band is at a local hour against 40 m: 80 m is an evening and night band, 20 m a daytime one; 15 and
     * 10 m and the VHF bands have few stations unless they are open (the caller decides that).
     */
    double busy(double localHour) {
        double h = ((localHour % 24) + 24) % 24;
        switch (id) {
            case M80: return h >= 17 || h < 1 ? 1.1 : h < 6 ? 0.7 : 0.55;
            case M20: return h >= 7 && h < 21 ? 1.0 : 0.6;
            case M15: case M10: return h >= 8 && h < 18 ? 0.9 : 0.5;
            case M6: case M2: return 0.45;
            default: return 1;
        }
    }

    // A zone table in the order of the Qso zones: ANYWHERE, FAST_END, QRP_CORNER, SLOW_END, PARK, SUMMIT, CONTEST, RAGCHEW.
    private static double[][] hfZones(double b) {
        return new double[][]{{b + 0.5, b + 69.7}, {b + 0.5, b + 25}, {b + 59.2, b + 61}, {b + 52, b + 58.5}, {b + 43.5, b + 45.5}, {b + 61.5, b + 66}, {b + 0.5, b + 50}, {b + 30, b + 52}};
    }

    private static Object[] mark(double lo, double hi, String label, int p, String kind, int when) { return new Object[]{lo, hi, label, p, kind, when}; }

    private static Object[][] hfPlan(double b, double digiTop, double beaconLo, double beaconHi, boolean sota) {
        java.util.List<Object[]> l = new java.util.ArrayList<>();
        l.add(mark(b, b + 25, "DX", 3, "dx", NO_CONTEST));
        l.add(mark(b, b + (b == 14000 ? 60 : 50), "CONTEST", 4, "contest", CONTEST_ONLY));
        l.add(mark(b + 30, b + 52, "RAGCHEW", 2, "chat", NO_CONTEST));
        l.add(mark(b + 44, b + 44, "WWFF", 1, "park", ALWAYS));
        l.add(mark(b + 55, b + 55, "QRS", 4, "slow", ALWAYS));
        l.add(mark(b + 58, b + 58, "FISTS", 2, "slow", ALWAYS));
        l.add(mark(b + 60, b + 60, "QRP", 5, "qrp", ALWAYS));
        if (sota) l.add(mark(b + 62, b + 62, "SOTA", 2, "sota", ALWAYS));
        l.add(mark(b + 70, digiTop, "DIGITAL", 1, "digi", ALWAYS));
        l.add(mark(beaconLo, beaconHi, "BEACONS", 4, "beacon", ALWAYS));
        return l.toArray(new Object[0][]);
    }

    static final Hf[] ALL = {
        new Hf(M80, "80 m", "80m", 3.55, 3500, 3570, 3500, 3570, 3540, 5, 1.5, 34, Double.NaN, -1, Double.NaN,
            new double[][]{{3500.5, 3569.7}, {3500.5, 3510}, {3559.2, 3561}, {3552, 3558.5}, {3543.5, 3545.5}, {3561.5, 3566}, {3510, 3560}, {3525, 3552}},
            new Object[][]{mark(3500, 3510, "DX", 3, "dx", ALWAYS), mark(3510, 3560, "CONTEST", 4, "contest", CONTEST_ONLY),
                mark(3525, 3552, "RAGCHEW", 2, "chat", NO_CONTEST), mark(3544, 3544, "WWFF", 1, "park", ALWAYS), mark(3555, 3555, "QRS", 4, "slow", ALWAYS),
                mark(3558, 3558, "FISTS", 2, "slow", ALWAYS), mark(3560, 3560, "QRP", 5, "qrp", ALWAYS)}),
        // 40 m keeps the numbers it always had: chatty operators go anywhere, as before.
        new Hf(M40, "40 m", "40m", 7.0, Band.LOW, Band.HIGH, Band.LOW, Band.HIGH, Band.NEWS, 0, 1, 30, Double.NaN, -1, Double.NaN,
            new double[][]{{Band.LOW + 0.5, Band.HIGH - 0.3}, {Band.LOW + 0.5, 7009.5}, {7029.2, 7031}, {7034.5, Band.HIGH - 0.3}, {7023.5, 7025.5}, {7031.5, 7034}, {Band.LOW + 0.5, 7025}, {Band.LOW + 0.5, Band.HIGH - 0.3}},
            new Object[][]{mark(Band.LOW, 7010, "DX", 3, "dx", NO_CONTEST), mark(Band.LOW, 7025, "CONTEST", 4, "contest", CONTEST_ONLY),
                mark(7024, 7024, "WWFF", 1, "park", ALWAYS), mark(7030, 7030, "QRP", 5, "qrp", ALWAYS), mark(7032, 7032, "SOTA", 2, "sota", ALWAYS)}),
        new Hf(M20, "20 m", "20m", 14.05, 14000, 14101, 14000, 14070, 14030, -3, 0.55, 14, 14100, 0, 14074,
            hfZones(14000), hfPlan(14000, 14099, 14100, 14100, true)),
        new Hf(M15, "15 m", "15m", 21.05, 21000, 21151, 21000, 21070, 21030, -5, 0.35, 8, 21150, 2, 21074,
            hfZones(21000), hfPlan(21000, 21149, 21150, 21150, true)),
        new Hf(M10, "10 m", "10m", 28.05, 28000, 28226, 28000, 28070, 28030, -6, 0.25, 5, 28200, 4, 28074,
            hfZones(28000), hfPlan(28000, 28190, 28190, 28225, false)),
        new Hf(M6, "6 m", "6m", 50.05, 50000, 50100, 50000, 50100, 50050, -7, 0.1, 0, Double.NaN, -1, Double.NaN,
            new double[][]{{50030.5, 50099.7}, {50085, 50099.7}, {50045, 50060}, {50045, 50060}, {50045, 50060}, {50045, 50060}, {50030.5, 50099.7}, {50050, 50080}},
            new Object[][]{mark(50000, 50030, "BEACONS", 3, "beacon", ALWAYS), mark(50050, 50050, "CALL", 4, "call", ALWAYS), mark(50090, 50090, "DX", 5, "dx", ALWAYS)}),
        new Hf(M2, "2 m", "2m", 144.05, 144000, 144150, 144025, 144150, 144050, -8, 0, 0, Double.NaN, -1, Double.NaN,
            new double[][]{{144025.5, 144099.5}, {144025.5, 144045}, {144045, 144058}, {144045, 144058}, {144045, 144058}, {144045, 144058}, {144025.5, 144099.5}, {144052, 144080}},
            new Object[][]{mark(144000, 144025, "SAT", 1, "digi", ALWAYS), mark(144050, 144050, "CALL", 5, "call", ALWAYS),
                mark(144100, 144100, "MS", 4, "ms", ALWAYS), mark(144110, 144150, "EME", 2, "digi", ALWAYS)}),
    };

    static Hf of(int id) { return ALL[Math.max(0, Math.min(ALL.length - 1, id))]; }

    /** The band a frequency in kHz is on, or null. */
    static Hf at(double khz) { for (Hf b : ALL) if (khz >= b.lo - 0.5 && khz <= b.hi + 0.5) return b; return null; }
}
