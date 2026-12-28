package pl.cwnews;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * An emergency communications net exercise the user joins in Morse: a directed net with check-ins, formal traffic
 * (radiograms), casualty, damage and weather reports, offers of help matched to requests, one emergency break from a
 * station in distress, a relay (QSP) to a weak station, recovery reports and the closing. Every over that opens,
 * carries traffic or closes is marked EXERCISE, as in a real drill. Humanitarian traffic only. The band asks it for
 * the next over whenever the frequency has been quiet. Deterministic from its random source. Pure Java.
 */
final class Emcomm implements Live {
    static final int FLOOD = 0, QUAKE = 1, HURRICANE = 2, RELIEF = 3, COUNT = 4;
    static final double KHZ = 7033.0;
    static final int WPM = 16;
    /** The phases, in the order they happen. */
    static final int OPEN = 0, QNI = 1, TRAFFIC = 2, USER_TFC = 3, BREAK = 4, MATCH = 5, QSP = 6, RECOVERY = 7, CLOSE = 8, OVER = 9;
    /** Operators: net control, the reporting station, the station offering help, the station in distress, the weak relay target. */
    static final int NC = 0, REPORTER = 1, HELPER = 2, DISTRESS = 3, WEAK = 4;
    /** Seconds of quiet before net control calls again, and how many silences before it moves on. */
    static final double NUDGE_S = 40;
    static final int SILENCES = 3;
    /** How many times a radiogram is asked for again before net control puts it off. */
    static final int TRIES = 3;

    private static final int W_NONE = 0, W_QNI = 1, W_TFC = 2, W_QSP = 3, W_REPORT = 4;
    private static final String[] MONTHS = {"JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"};
    private static final String[] TITLES = {"Flood", "Earthquake", "Hurricane", "War relief"};
    private static final String[] BLURBS = {
        "Central Europe, September: rivers over the banks in the Klodzko valley; phones and internet down.",
        "Southern Turkey, February: a strong earthquake at night; buildings down, frost, the phone network gone.",
        "Dominica in the Caribbean, September: a major hurricane has passed; no power, no phones, roads blocked.",
        "Poland, March: refugees cross from Ukraine in snow and frost; buses, beds and medicines must be coordinated."};

    static String title(int s) { return TITLES[clamp(s)]; }
    static String blurb(int s) { return BLURBS[clamp(s)]; }
    private static int clamp(int s) { return Math.max(0, Math.min(COUNT - 1, s)); }

    // ---- the scenarios ----

    /** A radiogram: precedence, addressee, text (X is the full stop) and signature. */
    private static final class Msg {
        final String prec, to, text, sig;
        Msg(String prec, String to, String text, String sig) { this.prec = prec; this.to = to; this.text = text; this.sig = sig; }
    }

    /** A message from the station in distress, what it needs sent to it, and what it says once it is safe. */
    private static final class Sos {
        final String text, spot, help, saved;
        Sos(String text, String spot, String help, String saved) { this.text = text; this.spot = spot; this.help = help; this.saved = saved; }
    }

    private static final class Scenario {
        String net, hqName, month;
        /** Call prefix, place and latitude and longitude (degrees, north and east positive) for net control, the three field stations, the weak one and the user. */
        String[] prefix, place;
        double[][] at;
        String[] wx, casualties, damage, supply, offers, extra, recovery;
        Msg[] user, relay;
        Sos[] sos;
    }

    private static Msg m(String prec, String to, String text, String sig) { return new Msg(prec, to, text, sig); }
    private static Sos sos(String text, String spot, String help, String saved) { return new Sos(text, spot, help, saved); }
    private static String[] a(String... s) { return s; }

    private static Scenario scenario(int which) {
        Scenario x = new Scenario();
        if (which == FLOOD) {
            x.net = "KLODZKO FLOOD EMERGENCY NET"; x.hqName = "CRISIS CENTRE OPOLE";
            x.prefix = a("SP6", "SP6", "OK2", "SP6", "SP6");
            x.place = a("OPOLE", "NYSA", "JESENIK", "KLODZKO", "LADEK ZDROJ", "GLUCHOLAZY");
            x.at = new double[][]{{50.67, 17.93}, {50.47, 17.33}, {50.23, 17.20}, {50.43, 16.65}, {50.35, 16.88}, {50.32, 17.38}};
            x.wx = a("WX RAIN HEAVY TEMP 9 C RIVER STILL RISING", "WX RAIN NONSTOP WIND GUSTY TEMP 8 C RIVER LEVEL 412 CM RISING", "WX RAIN MODERATE FOG TEMP 10 C RIVER 385 CM STEADY");
            x.casualties = a("CASUALTIES 2 DEAD 7 INJURED 3 MISSING X 2 SERIOUS NEED AMBULANCE AND DOCTOR", "CASUALTIES 1 DEAD 5 INJURED 4 MISSING X 1 SERIOUS 4 MINOR X NEED BLOOD GROUP O NEG");
            x.damage = a("BRIDGE DOWN AT NYSA X ROAD 40 CUT X POWER OUT X CELL TOWERS DOWN", "WATER PLANT FLOODED X HOSPITAL ON GENERATOR X 2 HOUSES COLLAPSED");
            x.supply = a("NEED 500 LITRES DRINKING WATER 200 BLANKETS AND 300 FOOD RATIONS", "NEED 1000 SANDBAGS 3 PUMPS AND 200 LITRES GENERATOR FUEL");
            x.offers = a("QRV WITH 2 BOATS AND CREW OF 4", "QRV WITH 4X4 AND TRUCK 8 TONS", "QRV WITH 2 BOATS AND 1 HIGH CLEARANCE TRUCK");
            x.extra = a("WE ALSO HAVE VOLUNTEER DOCTOR AND 60 FREE BEDS IN SCHOOL", "WE ALSO HAVE SPARE 5 KW GENERATOR AND 100 LITRES FUEL", "WE ALSO HAVE 40 FREE BEDS IN SPORTS HALL AND 1 NURSE");
            x.recovery = a("ROAD 46 REOPENED ONE LANE", "POWER RESTORED TO SECTOR NORTH OF NYSA", "WATER DISTRIBUTION POINT OPEN AT MARKET SQUARE", "TEMPORARY BRIDGE OPEN FOR LIGHT VEHICLES", "ONE CELL TOWER BACK ON GENERATOR");
            x.user = new Msg[]{
                m("P", "CRISIS CENTRE OPOLE", "WATER RISING X BRIDGE CLOSED X NEED 2 BOATS", "FIRE CHIEF GLUCHOLAZY"),
                m("P", "RED CROSS OPOLE", "SCHOOL SHELTER HAS 120 PEOPLE X NEED 80 BLANKETS AND 300 LITRES WATER", "SHELTER MANAGER"),
                m("R", "CRISIS CENTRE OPOLE", "SANDBAG LINE HOLDING X 400 MORE SANDBAGS NEEDED BY 1800", "VOLUNTEER COORDINATOR"),
                m("W", "MARIA NOWAK WROCLAW", "FAMILY SAFE AT SCHOOL SHELTER X HOUSE FLOODED X NO PHONE X LOVE", "PIOTR NOWAK"),
                m("P", "COUNTY DOCTOR NYSA", "6 PATIENTS NEED INSULIN X 2 NEED DIALYSIS TRANSPORT TOMORROW", "CLINIC NURSE")};
            x.relay = new Msg[]{
                m("P", "MAYOR LADEK ZDROJ", "TRUCK WITH WATER ARRIVES 1600 X MEET IT AT CHURCH", "CRISIS CENTRE OPOLE"),
                m("P", "SHELTER LADEK ZDROJ", "BOIL ALL TAP WATER X WATER POINT AT SCHOOL", "HEALTH OFFICE KLODZKO"),
                m("P", "FIRE POST LADEK ZDROJ", "DAM LEVEL STABLE X KEEP LOW STREETS CLEAR UNTIL MORNING", "VOIVODE OFFICE"),
                m("W", "AID POST LADEK ZDROJ", "DOCTOR AND 30 DOSES INSULIN COMING BY BOAT AT 1700", "COUNTY DOCTOR NYSA")};
            x.sos = new Sos[]{
                sos("8 PERSONS ON ROOF 2 CHILDREN 1 ELDERLY X WATER AT FIRST FLOOR X NEED BOAT", "SCHOOL ON MILL STREET ROOF", "BOAT", "ALL 8 IN BOAT X CHILDREN SAFE"),
                sos("5 PERSONS ON ROOF INCLUDING BABY X GRANDMOTHER NEEDS OXYGEN X HOUSE WALL CRACKING", "RIVER STREET 4 ROOF", "BOAT", "ALL 5 IN BOAT X GRANDMOTHER ON OXYGEN"),
                sos("6 PERSONS ON CHURCH ROOF X 1 MAN INJURED BLEEDING X WATER RISING FAST X NEED HELICOPTER", "CHURCH ROOF NEAR STATION", "HELICOPTER", "ALL 6 LIFTED BY HELICOPTER X INJURED MAN GOING TO HOSPITAL")};
        } else if (which == QUAKE) {
            x.net = "GAZIANTEP EARTHQUAKE EMERGENCY NET"; x.hqName = "AFAD GAZIANTEP";
            x.prefix = a("TA9", "TA9", "TA1", "TA7", "TA7");
            x.place = a("GAZIANTEP", "ANTAKYA", "ADIYAMAN", "KAHRAMANMARAS", "MALATYA", "NURDAGI");
            x.at = new double[][]{{37.07, 37.38}, {36.20, 36.15}, {37.77, 38.28}, {37.58, 36.93}, {38.35, 38.32}, {37.18, 36.73}};
            x.wx = a("WX CLEAR WIND LIGHT TEMP MINUS 6 C AT NIGHT", "WX SNOW SHOWERS TEMP MINUS 3 C ROADS ICY", "WX CLOUDY SLEET TEMP 1 C FALLING TO MINUS 5 C");
            x.casualties = a("CASUALTIES 35 DEAD 120 INJURED 60 MISSING X 14 SERIOUS NEED AMBULANCE", "CASUALTIES 12 DEAD 80 INJURED 40 TRAPPED X NEED DOCTORS AND BLOOD ALL GROUPS");
            x.damage = a("COLLAPSED BUILDINGS IN OLD TOWN X ROAD TO AIRPORT CRACKED X POWER OUT", "HOSPITAL DAMAGED X PATIENTS IN CAR PARK X CELL TOWERS DOWN X GAS LEAKS");
            x.supply = a("NEED 400 TENTS 1000 BLANKETS AND DRINKING WATER 2000 LITRES", "NEED DIESEL FUEL FOR GENERATORS 500 LITRES AND DIALYSIS FOR 9 PATIENTS");
            x.offers = a("QRV WITH 2 TRUCKS AND 1 CRANE", "QRV WITH 3 BUSES 50 SEATS EACH", "QRV WITH 4X4 TEAM AND 80 TENTS");
            x.extra = a("WE ALSO HAVE VOLUNTEER SURGEON AND 40 FIELD BEDS", "WE ALSO HAVE 2 SPARE GENERATORS AND FUEL", "WE ALSO HAVE HEATED SHELTER FOR 200 PEOPLE");
            x.recovery = a("HIGHWAY TO GAZIANTEP REOPENED ONE LANE", "POWER RESTORED TO HOSPITAL SECTOR", "WATER DISTRIBUTION POINT OPEN AT STADIUM", "FIELD HOSPITAL OPEN NEAR BUS STATION", "ONE CELL TOWER WORKING AGAIN");
            x.user = new Msg[]{
                m("P", "AFAD GAZIANTEP", "300 PEOPLE SLEEP OUTSIDE X NEED 60 TENTS AND 400 BLANKETS", "DISTRICT GOVERNOR NURDAGI"),
                m("P", "PROVINCIAL DOCTOR GAZIANTEP", "20 INJURED AT SCHOOL YARD X 5 SERIOUS X NEED AMBULANCE AND OXYGEN", "HEALTH CENTRE NURSE"),
                m("R", "AFAD GAZIANTEP", "ROAD NORTH BLOCKED BY RUBBLE X NEED 1 BULLDOZER AND 2 TRUCKS", "MUNICIPAL ENGINEER"),
                m("W", "AYSE YILMAZ ANKARA", "WE ARE ALL ALIVE X HOUSE DAMAGED X SLEEPING IN TENT X DO NOT WORRY", "MEHMET YILMAZ"),
                m("P", "RED CRESCENT GAZIANTEP", "NEED BABY FOOD FOR 40 INFANTS AND 1000 LITRES DRINKING WATER", "CAMP LEADER NURDAGI")};
            x.relay = new Msg[]{
                m("P", "MAYOR MALATYA", "RESCUE TEAM FROM IZMIR ARRIVES 0600 X MEET AT STADIUM", "AFAD GAZIANTEP"),
                m("P", "HOSPITAL MALATYA", "20 UNITS BLOOD AND 2 DOCTORS COMING BY ROAD", "PROVINCIAL DOCTOR GAZIANTEP"),
                m("P", "SHELTER MALATYA", "DO NOT ENTER DAMAGED HOUSES X AFTERSHOCKS EXPECTED", "AFAD GAZIANTEP")};
            x.sos = new Sos[]{
                sos("TAPPING AND VOICES UNDER COLLAPSED BLOCK X 3 PERSONS TRAPPED 1 CHILD X NEED RESCUE TEAM", "BAKERY STREET NEXT TO MOSQUE", "RESCUE TEAM", "ALL 3 PULLED OUT ALIVE X CHILD IN AMBULANCE"),
                sos("MY FAMILY OF 6 OUTSIDE FALLEN HOUSE X FATHER TRAPPED LEG CRUSHED X NEED RESCUE TEAM AND DOCTOR", "SCHOOL STREET 12", "RESCUE TEAM", "FATHER FREED X DOCTOR WITH HIM X FAMILY IN TENT")};
        } else if (which == HURRICANE) {
            x.net = "DOMINICA HURRICANE EMERGENCY NET"; x.hqName = "NEOC ROSEAU";
            x.prefix = a("J73", "J73", "8P6", "J73", "J73");
            x.place = a("ROSEAU", "PORTSMOUTH", "BARBADOS", "GRAND BAY", "CASTLE BRUCE", "MARIGOT");
            x.at = new double[][]{{15.30, -61.38}, {15.57, -61.46}, {13.10, -59.62}, {15.24, -61.32}, {15.44, -61.26}, {15.54, -61.28}};
            x.wx = a("WX WIND 60 KNOTS GUSTS 80 RAIN HEAVY SEA 5 M", "WX WIND EASING 35 KNOTS RAIN SQUALLS TEMP 26 C RIVERS IN FLOOD", "WX RAIN HEAVY WIND 45 KNOTS SEA ROUGH LANDSLIDE RISK");
            x.casualties = a("CASUALTIES 4 DEAD 30 INJURED 9 MISSING X 6 SERIOUS NEED AMBULANCE AND DOCTOR", "CASUALTIES 2 DEAD 18 INJURED 12 MISSING X NEED INSULIN AND OXYGEN FOR 5");
            x.damage = a("MOST ROOFS GONE X COAST ROAD CUT BY LANDSLIDE X POWER OUT X CELL TOWERS DOWN", "HOSPITAL ON GENERATOR X WATER INTAKE BLOCKED X BRIDGE WASHED AWAY");
            x.supply = a("NEED 3000 LITRES DRINKING WATER 500 FOOD RATIONS AND 200 TARPS", "NEED GENERATOR FUEL 800 LITRES AND WATER PURIFYING TABLETS");
            x.offers = a("QRV WITH BOAT 12 TONS CARGO FOR DOMINICA", "QRV WITH 2 BOATS AND MEDICAL TEAM", "QRV WITH HELICOPTER FLIGHT AT FIRST LIGHT AND CARGO 600 KG");
            x.extra = a("WE ALSO HAVE 2 VOLUNTEER DOCTORS AND MEDICINES READY", "WE ALSO HAVE 3 SPARE GENERATORS AND FUEL", "WE ALSO HAVE SHELTER FOR 80 EVACUEES");
            x.recovery = a("ROAD TO AIRPORT REOPENED FOR TRUCKS", "POWER RESTORED TO HOSPITAL SECTOR", "WATER DISTRIBUTION POINT OPEN AT ROSEAU MARKET", "PORT OPEN FOR SMALL VESSELS", "CELL SERVICE BACK IN TOWN CENTRE");
            x.user = new Msg[]{
                m("P", "NEOC ROSEAU", "COAST ROAD BLOCKED X 40 HOMES WITHOUT ROOF X NEED 100 TARPS", "VILLAGE COUNCIL MARIGOT"),
                m("P", "CHIEF MEDICAL OFFICER ROSEAU", "3 DIALYSIS PATIENTS CANNOT TRAVEL X NEED HELICOPTER TOMORROW", "HEALTH CENTRE NURSE"),
                m("R", "RED CROSS ROSEAU", "CHURCH SHELTER HAS 95 PEOPLE X NEED 400 LITRES WATER DAILY", "SHELTER MANAGER"),
                m("W", "JOHN PIERRE LONDON", "WE ARE SAFE X HOUSE LOST ROOF X STAYING AT CHURCH X LOVE", "MARIE PIERRE"),
                m("P", "NEOC ROSEAU", "AIRSTRIP CLEAR AND USABLE X SEND INSULIN AND BABY FOOD", "DISTRICT OFFICER MARIGOT")};
            x.relay = new Msg[]{
                m("P", "COUNCIL CASTLE BRUCE", "SUPPLY BOAT ARRIVES 0900 X BRING 10 HELPERS TO BEACH", "NEOC ROSEAU"),
                m("P", "CLINIC CASTLE BRUCE", "DOCTOR AND MEDICINES COMING BY HELICOPTER AT NOON", "CHIEF MEDICAL OFFICER ROSEAU"),
                m("P", "SHELTER CASTLE BRUCE", "BOIL ALL WATER X DO NOT CROSS FLOODED RIVERS", "HEALTH OFFICE ROSEAU")};
            x.sos = new Sos[]{
                sos("9 PERSONS ON ROOF 3 CHILDREN 1 ELDERLY X RIVER OVER THE HOUSE FLOOR X NEED EVACUATION", "BLUE HOUSE BY RIVER BRIDGE", "BOAT", "ALL 9 TAKEN OFF BY BOAT X CHILDREN SAFE"),
                sos("5 PERSONS IN ROOFLESS SCHOOL X 1 WOMAN IN LABOUR X LANDSLIDE ABOVE US X NEED HELICOPTER", "PRIMARY SCHOOL ROOF", "HELICOPTER", "ALL 5 LIFTED BY HELICOPTER X MOTHER AT HOSPITAL")};
        } else {
            x.net = "BORDER REFUGEE RELIEF EMERGENCY NET"; x.hqName = "RED CROSS RZESZOW";
            x.prefix = a("SP8", "SP8", "SP7", "SP8", "SP8");
            x.place = a("RZESZOW", "PRZEMYSL", "CHELM", "DOROHUSK", "HREBENNE", "MEDYKA");
            x.at = new double[][]{{50.03, 22.00}, {49.78, 22.77}, {51.13, 23.47}, {51.17, 23.80}, {50.28, 23.58}, {49.80, 22.93}};
            x.wx = a("WX SNOW TEMP MINUS 9 C ROADS ICY", "WX CLEAR FROST TEMP MINUS 12 C WIND EAST", "WX SNOW SHOWERS WIND COLD TEMP MINUS 4 C");
            x.casualties = a("CASUALTIES NIL DEAD 6 SICK 1 SERIOUS X DIALYSIS PATIENT NEEDS TRANSFER", "CASUALTIES NIL DEAD 4 INJURED 11 SICK X 2 CHILDREN HIGH FEVER NEED DOCTOR");
            x.damage = a("STATION HEATING FAILED IN WAITING HALL X CELL NETWORK OVERLOADED", "POWER CUT AT TENT CAMP X ACCESS ROAD BLOCKED BY SNOW AND CARS");
            x.supply = a("NEED 300 BLANKETS 200 FOOD RATIONS BABY FOOD AND INTERPRETERS FOR UKRAINIAN", "NEED 2 HEATERS 1 GENERATOR AND INSULIN 40 DOSES");
            x.offers = a("QRV WITH 4 BUSES 55 SEATS EACH", "QRV WITH 2 BUSES AND 6 PRIVATE CARS", "QRV WITH TRUCK OF BLANKETS AND 3 VANS");
            x.extra = a("WE ALSO HAVE 150 FREE BEDS IN SPORTS HALL AND 2 INTERPRETERS", "WE ALSO HAVE VOLUNTEER DOCTOR AND 1 GENERATOR", "WE ALSO HAVE 70 FREE BEDS WITH FAMILIES");
            x.recovery = a("ACCESS ROAD CLEARED OF SNOW AND OPEN", "POWER RESTORED TO TENT CAMP", "WARM FOOD POINT OPEN AT RAILWAY STATION", "EXTRA TRAIN TO KRAKOW CONFIRMED", "HEATING WORKS AGAIN IN WAITING HALL");
            x.user = new Msg[]{
                m("P", "RED CROSS RZESZOW", "210 PEOPLE WAITING IN FROST X NEED 3 BUSES AND 200 BLANKETS", "CROSSING COORDINATOR MEDYKA"),
                m("P", "VOIVODE OFFICE", "30 CHILDREN AND 12 ELDERLY NEED BEDS TONIGHT X NEED INTERPRETER", "RECEPTION POINT LEADER"),
                m("R", "RED CROSS RZESZOW", "BABY FOOD ALMOST GONE X NEED 100 PACKS AND 500 LITRES WATER", "VOLUNTEER COORDINATOR"),
                m("W", "IRYNA KOVAL KRAKOW", "MOTHER AND CHILDREN SAFE IN POLAND X COMING BY TRAIN X LOVE", "OLHA KOVAL"),
                m("P", "COUNTY DOCTOR PRZEMYSL", "WOMAN NEEDS INSULIN X 2 PEOPLE IN WHEELCHAIRS NEED TRANSPORT", "PARAMEDIC MEDYKA")};
            x.relay = new Msg[]{
                m("P", "RECEPTION POINT HREBENNE", "2 BUSES ARRIVE 1400 X PREPARE 100 PEOPLE", "RED CROSS RZESZOW"),
                m("P", "SHELTER HREBENNE", "TRUCK WITH BLANKETS AND GENERATOR COMING TONIGHT", "VOIVODE OFFICE"),
                m("P", "FIRE POST HREBENNE", "INTERPRETER AND DOCTOR ON WAY X SHOW THEM THE HEATED TENT", "COUNTY DOCTOR CHELM")};
            x.sos = new Sos[]{
                sos("BUS STUCK IN SNOW 46 PEOPLE X CHILD 4 YEARS HIGH FEVER BREATHING HARD X NEED AMBULANCE", "BUS ON FOREST ROAD 3 KM WEST", "AMBULANCE", "CHILD IN AMBULANCE X ALL 46 MOVED TO WARM BUS"),
                sos("BUS DEAD IN FROST 38 PEOPLE 9 CHILDREN X OLD MAN CHEST PAIN X NO HEATING X NEED AMBULANCE AND BUS", "PARKING BY CHURCH ON ROUTE 12", "AMBULANCE", "OLD MAN IN AMBULANCE X ALL OTHERS IN WARM BUS")};
        }
        return x;
    }

    // ---- the state ----

    private final Dsp.Rng r;
    private final Profile me;
    private final int scenario, hour, min, month, day;
    private final Scenario x;
    final List<Qso.Op> ops = new ArrayList<>();
    private final double[] offset = new double[5], level = new double[5];
    private final List<Qso.Tx> plan = new ArrayList<>();
    private final Msg userMsg, relayMsg;
    private final Sos sos;
    private final String wx, wxLater, casualty, damage, supply, offer, extra, recovery1, recovery2;
    private final String userText, relayText;

    private int phase = OPEN, nextPhase = OPEN, wait = W_NONE, silences, roster, tries, userOvers;
    /** The planned over after which the user's turn starts, and which turn. */
    private Qso.Tx gaTx;
    private int gaWait;
    private boolean checkedIn, closed, passed, repeated, delivered, reported, gotHeader;
    /** The emergency break is on the air: nobody else transmits. */
    private Qso.Tx sosStart, sosEnd;
    private boolean sosOn, sosHeard, stoodBy = true;
    private int statedCheck = -1;
    private boolean[] relayGot;
    private Qso.Tx closeTx, last;

    Emcomm(Dsp.Rng r, Qso.Scene scene, Profile me, int scenario, int utcHour, int utcMin, int month, int day) {
        this.r = r; this.me = me;
        this.scenario = clamp(scenario);
        hour = ((utcHour % 24) + 24) % 24; min = ((utcMin % 60) + 60) % 60;
        this.month = ((month % 12) + 12) % 12; this.day = Math.max(1, Math.min(31, day));
        x = scenario(this.scenario);
        // A small seed gives small first numbers: draw a few away so that every seed varies.
        for (int i = 0; i < 12; i++) r.uniform();
        userMsg = pick(x.user); relayMsg = pick(x.relay); sos = pick(x.sos);
        wx = pick(x.wx); wxLater = pick(x.wx); casualty = pick(x.casualties); damage = pick(x.damage); supply = pick(x.supply);
        offer = pick(x.offers); extra = pick(x.extra);
        int i = r.nextInt(x.recovery.length), j = (i + 1 + r.nextInt(x.recovery.length - 1)) % x.recovery.length;
        recovery1 = x.recovery[i]; recovery2 = x.recovery[j];
        Qso.Gen g = new Qso.Gen(r, scene, null, new ArrayList<Qso.Tx>());
        for (int k = 0; k < 5; k++) {
            Qso.Op o = g.op(Qso.CASUAL);
            String call;
            do { call = x.prefix[k] + letters(); } while (call.equals(me.call) || taken(call));
            o.call = call; o.city = x.place[k]; o.lat = x.at[k][0]; o.lon = x.at[k][1];
            o.chirp = false; o.rough = false; o.drift = false; o.qsbDb = 3;
            // The one on the roof keys by hand, in a hurry.
            o.key = k == DISTRESS ? "STRAIGHT KEY" : "PADDLE";
            ops.add(o);
            offset[k] = k == NC ? 0 : k == WEAK ? 0.35 : (r.chance(0.5) ? 1 : -1) * (0.03 + 0.09 * r.uniform());
            level[k] = k == NC ? -3 : k == WEAK ? -26 : k == DISTRESS ? -14 - 4 * r.uniform() : -8 - 8 * r.uniform();
        }
        userText = header("1", userMsg.prec, me.call, check(userMsg.text), userPlace()) + " <BT> " + userMsg.to + " <BT> " + userMsg.text + " <BT> " + userMsg.sig + " <AR>";
        relayText = header("2", relayMsg.prec, call(NC), check(relayMsg.text), x.place[NC]) + " <BT> " + relayMsg.to + " <BT> " + relayMsg.text + " <BT> " + relayMsg.sig + " <AR>";
    }

    private <T> T pick(T[] a) { return a[r.nextInt(a.length)]; }
    private String letters() { String s = ""; for (int i = 0; i < 3; i++) s += (char) ('A' + r.nextInt(26)); return s; }
    private boolean taken(String call) { for (Qso.Op o : ops) if (o.call.equals(call)) return true; return false; }

    private String call(int who) { return ops.get(who).call; }
    int scenario() { return scenario; }
    int phase() { return phase; }
    /** The place the user is given for the exercise. */
    String userPlace() { return x.place[5]; }
    /** Where net control sits, and the field stations. */
    String place(int who) { return x.place[who]; }
    double offsetKhz(int i) { return offset[i]; }
    double levelDb(int i) { return level[i]; }
    boolean messagePassed() { return passed; }
    boolean relayDone() { return delivered; }
    boolean checkedIn() { return checkedIn; }
    /** Whether emergency traffic is on the air now. */
    boolean emergency() { return sosOn; }

    /** The check of a radiogram text: the number of words in it, X counted, prosigns not. */
    static int check(String text) {
        int n = 0;
        for (String w : text.trim().split("\\s+")) if (!w.isEmpty() && !w.startsWith("<")) n++;
        return n;
    }

    /** "50 26N 16 39E". */
    static String coords(double lat, double lon) { return degrees(lat) + (lat < 0 ? "S" : "N") + " " + degrees(lon) + (lon < 0 ? "W" : "E"); }
    private static String degrees(double v) {
        int m = (int) Math.round(Math.abs(v) * 60);
        return m / 60 + " " + (m % 60 < 10 ? "0" : "") + m % 60;
    }
    /** The four-character Maidenhead locator. */
    static String locator(double lat, double lon) {
        double a = lon + 180, b = lat + 90;
        return "" + (char) ('A' + (int) (a / 20)) + (char) ('A' + (int) (b / 10)) + (int) (a % 20 / 2) + (int) (b % 10);
    }

    private String time(int later) {
        int t = (hour * 60 + min + later) % (24 * 60);
        return Qso.Gen.pad(t / 60, 2) + Qso.Gen.pad(t % 60, 2) + "Z";
    }
    private String header(String nr, String prec, String from, int ck, String place) {
        return "NR " + nr + " " + prec + " " + from + " " + ck + " " + place + " " + time(0) + " " + MONTHS[month] + " " + day;
    }
    private String radiogram(String nr, String prec, int who, String to, String text, String sig) {
        return header(nr, prec, call(who), check(text), x.place[who]) + " <BT> " + to + " <BT> " + text + " <BT> " + sig + " <AR>";
    }
    private String qth(int who) { return "QTH " + coords(x.at[who][0], x.at[who][1]) + " LOC " + locator(x.at[who][0], x.at[who][1]); }

    // ---- the script ----

    private static Qso.Tx tx(int who, String text, double pause) { return tx(who, text, pause, 1); }
    private static Qso.Tx tx(int who, String text, double pause, double speed) { return new Qso.Tx(who, text.replaceAll("\\s+", " ").trim(), speed, pause); }
    private Qso.Tx say(int who, String text, double pause) { Qso.Tx t = tx(who, text, pause); plan.add(t); return t; }
    private Qso.Tx nc(String text) { return say(NC, text, 1.5 + r.uniform()); }
    private Qso.Tx field(int who, String text) { return say(who, text, 1.5 + 1.5 * r.uniform()); }

    /** Fills the plan with the next phase of the exercise. */
    private void fill() {
        if (nextPhase >= OVER) return;
        phase = nextPhase++;
        String C = call(NC), A = call(REPORTER), B = call(HELPER), D = call(DISTRESS), W = call(WEAK), Y = me.call;
        switch (phase) {
            case OPEN:
                say(NC, "QST QST QST DE " + C + " " + C + " <BT> EXERCISE EXERCISE EXERCISE <BT> THIS IS THE " + x.net + " <BT> NET CONTROL AT " + x.hqName
                    + " TACTICAL CALL " + x.place[NC] + " CONTROL <BT> DIRECTED NET <BT> EMERGENCY AND PRIORITY TFC FIRST <BT> QNI WITH QTH AND QTC PSE K", 1.5);
                break;
            case QNI:
                field(REPORTER, "DE " + A + " " + A + " " + x.place[REPORTER] + " QTC 2 PRIORITY K");
                roster++;
                nc(A + " R UR NR " + roster + " <BT> " + x.place[REPORTER] + " QTC 2 <BT> QRX <BT> QNI? K");
                field(HELPER, "DE " + B + " " + B + " " + x.place[HELPER] + " QTC 1 ROUTINE K");
                roster++;
                nc(B + " R UR NR " + roster + " <BT> " + x.place[HELPER] + " QTC 1 <BT> QRX <BT> QNI? K");
                field(DISTRESS, "DE " + D + " " + D + " " + x.place[DISTRESS] + " QTC NIL QRV K");
                roster++;
                nc(D + " R UR NR " + roster + " <BT> " + x.place[DISTRESS] + " QRU <BT> QRV PSE <BT> QNI? K");
                Qso.Tx more = nc("ANY MORE QNI? <BT> EXERCISE <BT> QNI PSE K");
                if (!checkedIn) { gaTx = more; gaWait = W_QNI; }
                break;
            case TRAFFIC:
                nc(A + " DE " + C + " <BT> GA UR TFC K");
                field(REPORTER, C + " DE " + A + " <BT> EXERCISE <BT> " + radiogram("1", "P", REPORTER, x.hqName, casualty, "FIELD LEADER " + x.place[REPORTER]) + " K");
                nc(A + " R NR 1 QSL <BT> CASUALTY REPORT NOTED <BT> NEXT K");
                field(REPORTER, C + " DE " + A + " <BT> EXERCISE <BT> " + radiogram("2", "P", REPORTER, x.hqName, damage + " X " + supply, "FIELD LEADER " + x.place[REPORTER]) + " K");
                nc(A + " R NR 2 QSL <BT> INFRASTRUCTURE DAMAGE AND SUPPLY REQUEST NOTED <BT> " + B + " PSE GA UR TFC K");
                field(HELPER, C + " DE " + B + " <BT> EXERCISE <BT> " + radiogram("1", "R", HELPER, x.hqName, offer + " X " + extra, "COORDINATOR " + x.place[HELPER]) + " K");
                nc(B + " R NR 1 QSL <BT> TNX FER OFFER <BT> QRX K");
                nc(B + " DE " + C + " <BT> UR WX ES QTH? K");
                field(HELPER, C + " DE " + B + " <BT> " + wx + " <BT> " + qth(HELPER) + " <BT> QRK 4 QSA 3 K");
                nc(B + " R TNX WX <BT> QRX K");
                break;
            case USER_TFC: {
                if (!checkedIn) { fill(); return; }
                Qso.Tx t = nc(Y + " DE " + C + " <BT> PSE SEND UR TFC K");
                gaTx = t; gaWait = W_TFC;
                break;
            }
            case BREAK:
                sosStart = say(DISTRESS, "BREAK BREAK EMERGENCY " + D + " " + D, 3);
                say(NC, "ALL STNS QRX <BT> EMERGENCY TFC <BT> " + D + " GA K", 0.8);
                say(DISTRESS, C + " DE " + D + " <BT> EXERCISE <BT> " + radiogram("1", "EMERGENCY", DISTRESS, x.hqName, sos.text, "OP " + D + " AND NEIGHBOURS")
                    + " <BT> " + sos.spot + " <BT> " + qth(DISTRESS) + " <BT> BATT LOW QRX 15 MIN K", 1);
                nc(D + " R NR 1 QSL <BT> EXERCISE EMERGENCY COPIED <BT> HELP COMING <BT> SAVE BATT <BT> QRX");
                sosEnd = plan.get(plan.size() - 1);
                break;
            case MATCH:
                nc(B + " DE " + C + " <BT> PRIORITY <BT> " + sos.help + " NEEDED AT " + x.place[DISTRESS] + " " + sos.spot + " <BT> " + qth(DISTRESS) + " <BT> QSL? K");
                field(HELPER, C + " DE " + B + " <BT> R QSL <BT> " + x.place[DISTRESS] + " " + sos.spot + " <BT> " + sos.help + " ASSIGNED ETA 20 MIN K");
                nc(D + " DE " + C + " <BT> " + sos.help + " ASSIGNED ETA 20 MIN <BT> STAY WHERE U ARE <BT> QSL? K");
                field(DISTRESS, "R QSL " + sos.help + " 20 MIN <BT> TNX <BT> QRX K");
                nc(B + " DE " + C + " <BT> PSE CTC " + A + " AT " + x.place[REPORTER] + " FOR SUPPLY AND TRANSPORT <BT> QSL? K");
                field(HELPER, "R QSL <BT> WILL CTC " + A + " FOR " + x.place[REPORTER] + " SUPPLY K");
                nc(A + " DE " + C + " <BT> " + B + " WILL BRING HELP <BT> QSL? K");
                field(REPORTER, "R QSL <BT> TNX " + B + " <BT> 73 K");
                break;
            case QSP: {
                if (!checkedIn) { fill(); return; }
                Qso.Tx t = nc(Y + " DE " + C + " <BT> PSE QSP 1 TO " + W + " AT " + x.place[WEAK] + " <BT> HE CANT HR ME <BT> EXERCISE <BT> " + relayText + " K");
                gaTx = t; gaWait = W_QSP;
                break;
            }
            case RECOVERY:
                field(DISTRESS, C + " DE " + D + " <BT> EXERCISE <BT> " + sos.saved + " <BT> TNX ALL <BT> BATT ALMOST FLAT QRT K");
                nc(D + " R FB <BT> " + x.place[DISTRESS] + " EVACUATION CONFIRMED <BT> 73 K");
                nc("ALL STNS <BT> ROAD ES WX REPORTS PSE <BT> " + A + " GA K");
                field(REPORTER, C + " DE " + A + " <BT> " + wxLater + " <BT> " + recovery1 + " K");
                nc(A + " R TNX <BT> " + B + " GA K");
                field(HELPER, C + " DE " + B + " <BT> " + recovery2 + " <BT> NO MORE TFC QRU K");
                nc(B + " R TNX <BT> " + recovery2 + " NOTED <BT> ALL STNS QTC? K");
                field(REPORTER, "DE " + A + " QRU NIL K");
                break;
            case CLOSE:
                closeTx = say(NC, C + " <BT> EXERCISE ENDS <BT> TNX ALL STNS FER QNI <BT> NET CLOSED <BT> 73 DE " + C + " <SK>", 2);
                break;
            default:
        }
    }

    // ---- the band asks ----

    /** The next over once the frequency has been quiet for that long, or null to keep waiting. */
    public Qso.Tx silence(double seconds) {
        if (closed) return null;
        if (wait != W_NONE) {
            if (seconds < NUDGE_S) return null;
            if (++silences >= SILENCES) return out(giveUp());
            return out(nudge());
        }
        if (plan.isEmpty()) fill();
        if (plan.isEmpty()) return null;
        if (seconds < plan.get(0).pause) return null;
        Qso.Tx t = plan.remove(0);
        if (t == sosStart) { sosOn = true; sosHeard = true; }
        if (t == sosEnd) sosOn = false;
        if (t == gaTx) { gaTx = null; wait = gaWait; silences = 0; }
        if (t == closeTx) closed = true;
        return out(new Qso.Tx(t.who, t.text, t.speed, 0));
    }

    private Qso.Tx out(Qso.Tx t) { last = t; return t; }

    private Qso.Tx nudge() {
        String C = call(NC), Y = me.call, W = call(WEAK);
        switch (wait) {
            case W_QNI: return tx(NC, "ANY MORE QNI? <BT> EXERCISE <BT> QNI PSE DE " + C + " K", 0);
            case W_TFC: return tx(NC, Y + " DE " + C + " <BT> PSE SEND UR TFC K", 0);
            case W_QSP: return tx(NC, Y + " DE " + C + " <BT> QSP TO " + W + "? K", 0);
            default: return tx(NC, Y + " DE " + C + " <BT> NR 2 QSP? K", 0);
        }
    }

    private Qso.Tx giveUp() {
        wait = W_NONE;
        return tx(NC, "NIL " + me.call + " <BT> WL CALL U LATER", 0);
    }

    public Qso.Tx hear(Heard h, double seconds, double offsetHz, double userWpm) {
        if (closed) return null;
        userOvers++;
        String C = call(NC), Y = me.call, W = call(WEAK);
        List<String> u = tokens(h.text);
        boolean mine = h.userCallHeard || h.fromCall != null && near(h.fromCall, Y) || has(u, Y);
        if (sosOn) {
            stoodBy = false;
            return out(tx(NC, Y + " QRX <BT> EMERGENCY TFC", 0.8));
        }
        silences = 0;
        if (!checkedIn && phase != CLOSE && (mine || h.fromCall != null)) {
            checkedIn = true; roster++;
            String late = phase > QNI ? "LATE QNI NOTED <BT> " : "";
            if (wait == W_QNI) wait = W_NONE;
            if (gaWait == W_QNI) gaTx = null;
            return out(tx(NC, Y + " R " + late + "UR NR " + roster + (phase <= USER_TFC ? " QTC 1" : "") + " <BT> QRX", 1.5));
        }
        switch (wait) {
            case W_QNI:
                return out(tx(NC, "QNI? PSE SEND DE UR CALL K", 1.2));
            case W_TFC:
                return radiogramIn(u);
            case W_QSP:
                return relayIn(u, h);
            case W_REPORT:
                if ((u.contains("OK") || u.contains("QSL") || u.contains("QSP") || u.contains("R")) && !u.contains("?")) {
                    wait = W_NONE; reported = true;
                    return out(tx(NC, Y + " R TNX " + me.name + " <BT> NR 2 QSP OK <BT> FB", 1.2));
                }
                return out(tx(NC, Y + " DE " + C + " <BT> NR 2 QSP? K", 1.2));
            default:
                if (asksAgain(u) && last != null) return out(tx(last.who, last.text, 1.2, u.contains("QRS") ? 0.75 : 1));
                return null;
        }
    }

    /** The user's radiogram, or a part of it asked for again. */
    private Qso.Tx radiogramIn(List<String> u) {
        String C = call(NC), Y = me.call;
        int nr = u.indexOf("NR");
        int expected = check(userMsg.text);
        List<String> text = null;
        int stated = -1;
        if (nr >= 0) {
            List<List<String>> part = new ArrayList<>();
            List<String> cur = new ArrayList<>();
            for (int i = nr; i < u.size(); i++) {
                if (u.get(i).equals("BT")) { part.add(cur); cur = new ArrayList<>(); }
                else if (u.get(i).equals("AR")) break;
                else cur.add(u.get(i));
            }
            part.add(cur);
            // The check stands after the sender's call; failing that, it is the first number after the precedence.
            List<String> head = part.get(0);
            for (int i = 2; i + 1 < head.size() && stated < 0; i++) if (near(head.get(i), Y)) stated = number(head.get(i + 1));
            for (int i = 3; i < head.size() && stated < 0; i++) if (number(head.get(i)) >= 0) stated = number(head.get(i));
            text = part.size() > 2 ? trim(part.get(2)) : new ArrayList<String>();
            gotHeader = true;
        } else if (asksAgain(u) || u.size() < 3) {
            return out(tx(NC, Y + " DE " + C + " <BT> GA UR NR 1 <BT> HEADER, ADDRESS, TEXT, SIGNATURE K", 1.2, u.contains("QRS") ? 0.75 : 1));
        } else {
            // Only the text, sent again.
            text = new ArrayList<>();
            for (String s : u) if (!(s.equals("DE") || s.equals("TEXT") || s.equals("R") || s.equals("BT") || s.equals("AR") || near(s, Y) || s.equals(C))) text.add(s);
            trim(text);
            stated = statedCheck;
            if (!gotHeader) stated = -1;
        }
        boolean shortText = text.size() * 2 < expected;
        if (!shortText && stated == text.size()) {
            wait = W_NONE; passed = true;
            return out(tx(NC, Y + " R NR 1 QSL <BT> EXERCISE TFC RECEIVED <BT> TNX", 1.5));
        }
        repeated = true;
        statedCheck = stated;
        if (++tries >= TRIES) {
            wait = W_NONE;
            return out(tx(NC, "SRI QRM <BT> " + Y + " WL CALL U LATER", 1.5));
        }
        if (shortText) return out(tx(NC, Y + " PSE AGN TEXT K", 1.5));
        if (stated < 0) return out(tx(NC, Y + " CK? <BT> PSE AGN HEADER ES TEXT K", 1.5));
        return out(tx(NC, Y + " CK " + stated + "? I COUNT " + text.size() + " <BT> PSE TEXT AGN K", 1.5));
    }

    /** The user passes the relay message to the weak station. */
    private Qso.Tx relayIn(List<String> u, Heard h) {
        String Y = me.call, W = call(WEAK);
        List<String> want = tokens(relayMsg.text);
        boolean toWeak = has(u, W) || h.toCall != null && near(h.toCall, W);
        if (relayGot == null) relayGot = new boolean[want.size()];
        String wa = after(u, "WA"), wb = after(u, "WB");
        int matched = Lesson.matched(want, u, null);
        // A question to net control: the message again.
        if (wa != null || wb != null || asksAgain(u) && matched * 2 < want.size()) {
            int who = toWeak ? WEAK : NC;
            if (who == WEAK) return out(tx(WEAK, Y + " DE " + W + " <BT> GA UR TFC K", 1.2));
            return out(tx(NC, part(wa, wb) + " K", 1.2, u.contains("QRS") ? 0.75 : 1));
        }
        boolean message = u.contains("NR") && u.contains("BT") || matched * 2 >= want.size() || matched(relayGot) > 0 && matched > 0;
        if (!message) {
            if (toWeak) return out(tx(WEAK, Y + " DE " + W + " GA K", 1.2));
            return null;
        }
        Lesson.matched(want, u, relayGot);
        int miss = -1;
        for (int i = 0; i < relayGot.length && miss < 0; i++) if (!relayGot[i]) miss = i;
        if (miss >= 0) return out(tx(WEAK, (matched(relayGot) * 2 < want.size() || miss == 0 || !relayGot[miss - 1] ? "AGN TEXT" : "WA " + want.get(miss - 1) + "?") + " K", 1.5));
        delivered = true; wait = W_REPORT;
        return out(tx(WEAK, Y + " DE " + W + " <BT> R NR 2 TU <BT> 73 K", 1.5));
    }

    private static int matched(boolean[] got) { int n = 0; for (boolean b : got) if (b) n++; return n; }

    /** The relayed message, or its part after wa or before wb. */
    private String part(String wa, String wb) {
        List<String> w = tokens(relayText);
        int i = wa == null ? -1 : w.lastIndexOf(wa), j = wb == null ? -1 : w.indexOf(wb);
        List<String> out = i >= 0 && i + 1 < w.size() ? w.subList(i + 1, w.size()) : j > 0 ? w.subList(0, j) : null;
        if (out == null) return relayText;
        StringBuilder b = new StringBuilder();
        for (String s : out) b.append(b.length() > 0 ? " " : "").append(s.equals("BT") || s.equals("AR") ? "<" + s + ">" : s);
        return b.toString();
    }

    // ---- reading the user's over ----

    /** The words of an over, the prosigns BT (also =) and AR as BT and AR, a question mark on its own. */
    private static List<String> tokens(String text) {
        List<String> w = new ArrayList<>();
        String up = text.toUpperCase(Locale.ROOT).replace("<BT>", " BT ").replace("=", " BT ").replace("<AR>", " AR ").replace("?", " ? ");
        for (String s : up.trim().split("\\s+")) if (!s.isEmpty()) w.add(s);
        return w;
    }
    /** Without the K and the like that end an over. */
    private static List<String> trim(List<String> w) {
        while (!w.isEmpty() && Arrays.asList("K", "KN", "<KN>", "AR", "BT", "<SK>", "SK").contains(w.get(w.size() - 1))) w.remove(w.size() - 1);
        return w;
    }
    private static boolean near(String a, String b) { return a.equals(b) || a.length() > 3 && Heard.cost(a, b) <= 1; }
    private static boolean has(List<String> u, String call) { for (String s : u) if (near(s, call)) return true; return false; }
    private static int number(String s) { return s.matches("[0-9]{1,3}") ? Integer.parseInt(s) : -1; }
    private static boolean asksAgain(List<String> u) { return u.contains("AGN") || u.contains("RPT") || u.contains("QRS") || u.contains("?"); }
    private static String after(List<String> u, String key) { int i = u.indexOf(key); return i >= 0 && i + 1 < u.size() ? u.get(i + 1) : null; }

    // ---- for the page and the log ----

    public String call() { return call(NC); }
    public int stage() { return closed ? Partner.DONE : !checkedIn ? Partner.CALL : passed ? Partner.CHAT : Partner.EXCHANGE; }
    public boolean done() { return closed; }

    public String suggest() {
        if (closed || sosOn) return "";
        String C = call(NC), Y = me.call, W = call(WEAK);
        if (!checkedIn && phase < CLOSE) return "DE " + Y + " " + Y + " " + userPlace() + " QTC 1 K";
        switch (wait) {
            case W_TFC: return userText + " K";
            case W_QSP: return W + " DE " + Y + " QTC 1 <BT> " + relayText + " K";
            case W_REPORT: return C + " DE " + Y + " NR 2 QSP OK K";
            default: return "";
        }
    }

    public String hint() {
        if (closed) return "The exercise has ended and the net is closed. " + summary();
        if (sosOn) return "Emergency traffic has priority: do not transmit. Listen and copy.";
        if (!checkedIn) return "This is an exercise; your station is at " + userPlace() + ". When the net control asks for check-ins (QNI), send DE, your call, your place and QTC 1 (one message waiting).";
        switch (wait) {
            case W_TFC: return "Send your message: header, then BT, addressee, BT, text, BT, signature, AR. The number after your call is the check: the count of words in the text.";
            case W_QSP: return "Copy the message from net control, then call " + call(WEAK) + " (a little higher in pitch, weak) and pass it: " + call(WEAK) + " DE " + me.call + " QTC 1, then the whole message. Missed a word? Ask " + call(NC) + " AGN, or WA or WB a word.";
            case W_REPORT: return "Report back to net control: " + call(NC) + " DE " + me.call + " NR 2 QSP OK K.";
            default: return "You are checked in. Listen and copy the traffic; wait until net control calls you.";
        }
    }

    public Heard.Expect expect() {
        Heard.Expect e = Heard.Expect.of(call(NC), "", x.place[NC], me);
        e.addNames("QNI QTC QSP QRX QRU QRV QSL NR CK EXERCISE EMERGENCY BREAK NIL TEXT AGN WA WB");
        for (int i = 0; i < ops.size(); i++) e.addNames(call(i) + " " + x.place[i]);
        e.addNames(userPlace()); e.addNames(userText.replace("<BT>", " ").replace("<AR>", " ")); e.addNames(relayText.replace("<BT>", " ").replace("<AR>", " "));
        return e;
    }

    /** What happened to the user's part, in plain words. */
    String summary() {
        StringBuilder b = new StringBuilder(title(scenario)).append(" net: ");
        if (!checkedIn) return b.append("you listened to the exercise and did not check in.").toString();
        b.append(passed ? repeated ? "your message passed after a repeat" : "your message passed first time" : "your message was not passed");
        b.append("; ").append(delivered ? reported ? "relay passed" : "relay passed but not reported back" : "relay not done");
        if (sosHeard) b.append("; ").append(stoodBy ? "you stood by for emergency traffic" : "you transmitted during emergency traffic");
        return b.append('.').toString();
    }

    public Partner.Contact result() {
        Partner.Contact k = new Partner.Contact();
        Qso.Op c = ops.get(NC);
        k.call = c.call; k.name = c.name; k.qth = x.place[NC]; k.power = c.power;
        k.complete = passed; k.overs = userOvers;
        k.ref = "EMCOMM EXERCISE " + title(scenario).toUpperCase(Locale.ROOT);
        return k;
    }
}
