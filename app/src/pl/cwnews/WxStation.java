package pl.cwnews;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The old-time weather station at 7000 kHz: the text of its bulletin, from today's real weather (Open-Meteo) or from
 * weather made up for the season and the hour. No Android imports, so it is tested on a PC.
 *
 * The bulletin has the shape of the old coast-station and ship weather: VVV to tune on, a CQ, the observation (pressure
 * and its tendency, wind in Beaufort on eight points, visibility, sky, weather, temperature) and tomorrow's forecast.
 * Pressure tendency and visibility use the words of the sea-area forecasts. The call QWX is made up: the Q series is
 * not given to any country (it is kept for the Q codes), so no real station has it.
 */
final class WxStation {
    static final String CALL = "QWX";
    /** Element speed of the station, like a tape-sent broadcast; it does not follow the user's speed. */
    static final int WPM = 18;

    /** One observation and tomorrow's forecast. NaN means not known; such parts are left out of the bulletin. */
    static final class Obs {
        String hhmm = "";
        double tempC = Double.NaN, hpa = Double.NaN, trend = Double.NaN, windKmh = Double.NaN, windDeg = Double.NaN, cloud = Double.NaN, visM = Double.NaN;
        int code = -1;
        int tCode = -1;
        double tMin = Double.NaN, tMax = Double.NaN, tWindKmh = Double.NaN, tWindDeg = Double.NaN;
        /** True when it is real weather, false when made up. */
        boolean real;
    }

    /** A place for the weather: a name to send, and coordinates rounded to 0.1 degree. */
    static final class Place {
        final String name, country;
        final double lat, lon;
        Place(String name, String country, double lat, double lon) { this.name = name; this.country = country; this.lat = round1(lat); this.lon = round1(lon); }
    }

    private WxStation() {}

    static double round1(double v) { return Math.round(v * 10) / 10.0; }

    // ---- the words ----

    /** Beaufort force from a wind speed in km/h (the WMO table). */
    static int beaufort(double kmh) {
        double[] top = {1, 6, 12, 20, 29, 39, 50, 62, 75, 89, 103, 118};
        for (int f = 0; f < top.length; f++) if (kmh < top[f]) return f;
        return 12;
    }

    /** One of eight compass points for a direction the wind comes from, in degrees. */
    static String point8(double deg) {
        String[] p = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        int i = (int) Math.floor(((deg % 360 + 360) % 360 + 22.5) / 45) % 8;
        return p[i];
    }

    /** Pressure tendency over three hours, in hPa, as the sea-area forecasts say it. */
    static String trend(double d) {
        double a = Math.abs(d);
        if (a < 0.1) return "STEADY";
        String w = d > 0 ? "RISING" : "FALLING";
        if (a <= 1.5) return w + " SLOWLY";
        if (a <= 3.5) return w;
        if (a <= 6) return w + " QUICKLY";
        return w + " VERY RAPIDLY";
    }

    /** Visibility in metres: good above 5 nautical miles, moderate 2 to 5, poor 1000 m to 2, fog below 1000 m. */
    static String vis(double m) {
        if (m >= 9260) return "GOOD";
        if (m >= 3704) return "MODERATE";
        if (m >= 1000) return "POOR";
        return "FOG";
    }

    /** Cloud cover in per cent as eighths of the sky: clear, few, scattered, broken, overcast. */
    static String sky(double pct) {
        int okta = (int) Math.round(Math.max(0, Math.min(100, pct)) / 12.5);
        return okta == 0 ? "CLR" : okta <= 2 ? "FEW" : okta <= 4 ? "SCT" : okta <= 7 ? "BKN" : "OVC";
    }

    /** The weather of a WMO code (as Open-Meteo gives it), or "" for codes 0 to 3, which the sky already says. */
    static String weather(int c) {
        switch (c) {
            case 45: case 48: return "FOG";
            case 51: return "LIGHT DRIZZLE";
            case 53: return "DRIZZLE";
            case 55: return "HEAVY DRIZZLE";
            case 56: case 57: return "FREEZING DRIZZLE";
            case 61: return "LIGHT RAIN";
            case 63: return "RAIN";
            case 65: return "HEAVY RAIN";
            case 66: case 67: return "FREEZING RAIN";
            case 71: return "LIGHT SNOW";
            case 73: return "SNOW";
            case 75: return "HEAVY SNOW";
            case 77: return "SNOW GRAINS";
            case 80: case 81: return "SHOWERS";
            case 82: return "HEAVY SHOWERS";
            case 85: case 86: return "SNOW SHOWERS";
            case 95: return "THUNDERSTORM";
            case 96: case 99: return "THUNDERSTORM WITH HAIL";
            default: return "";
        }
    }

    /** Tomorrow in one or two words, from the day's WMO code. */
    static String day(int c) {
        switch (c) {
            case 0: return "CLEAR";
            case 1: return "FAIR";
            case 2: return "PARTLY CLOUDY";
            case 3: return "OVERCAST";
            default: return weather(c);
        }
    }

    /** A temperature in whole degrees, minus spelt out as the old stations did. */
    static String deg(double t) {
        long r = Math.round(t);
        return r < 0 ? "MINUS " + (-r) : String.valueOf(r);
    }

    /** Whether the weather code is a thunderstorm, for the band's static. */
    static boolean thunder(int c) { return c == 95 || c == 96 || c == 99; }

    // ---- the bulletin ----

    /** The whole bulletin for place (any text; it is made sendable). Parts that are not known are left out. */
    static String bulletin(Obs o, String place) {
        // Letters, digits and a decimal point inside a number (a typed position such as 52.2N 21.0E).
        String where = TextNorm.forMorse(place == null ? "" : place).replaceAll("(?<=\\d)\\.(?=\\d)", "\u0001")
            .replaceAll("[^A-Z0-9 \u0001]", " ").replace('\u0001', '.').replaceAll("\\s+", " ").trim();
        StringBuilder b = new StringBuilder();
        b.append("VVV VVV VVV DE ").append(CALL).append(' ').append(CALL).append(' ').append(CALL);
        b.append(" <BT> CQ CQ CQ DE ").append(CALL).append(" <BT> WX");
        if (!where.isEmpty()) b.append(' ').append(where);
        if (!o.hhmm.isEmpty()) b.append(" OBS ").append(o.hhmm).append('Z');
        if (!Double.isNaN(o.hpa)) {
            b.append(" <BT> BAR ").append(Math.round(o.hpa));
            if (!Double.isNaN(o.trend)) b.append(' ').append(trend(o.trend));
        }
        if (!Double.isNaN(o.windKmh)) {
            int f = beaufort(o.windKmh);
            b.append(" <BT> WIND ");
            if (f == 0 || Double.isNaN(o.windDeg)) b.append(f == 0 ? "CALM" : String.valueOf(f));
            else b.append(point8(o.windDeg)).append(' ').append(f);
        }
        if (!Double.isNaN(o.visM)) b.append(" <BT> VIS ").append(vis(o.visM));
        if (!Double.isNaN(o.cloud)) b.append(" <BT> SKY ").append(sky(o.cloud));
        String w = o.code >= 0 ? weather(o.code) : "";
        if (!w.isEmpty() && !(w.equals("FOG") && !Double.isNaN(o.visM) && vis(o.visM).equals("FOG"))) b.append(" <BT> ").append(w);
        if (!Double.isNaN(o.tempC)) b.append(" <BT> TEMP ").append(deg(o.tempC)).append('C');
        if (o.tCode >= 0 || !Double.isNaN(o.tMax)) {
            b.append(" <BT> FCST TMW");
            String d = o.tCode >= 0 ? day(o.tCode) : "";
            if (!d.isEmpty()) b.append(' ').append(d);
            if (!Double.isNaN(o.tWindKmh)) {
                int f = beaufort(o.tWindKmh);
                b.append(" WIND ");
                if (f == 0 || Double.isNaN(o.tWindDeg)) b.append(f == 0 ? "CALM" : String.valueOf(f));
                else b.append(point8(o.tWindDeg)).append(' ').append(f);
            }
            if (!Double.isNaN(o.tMin) && !Double.isNaN(o.tMax)) b.append(" TEMP ").append(deg(o.tMin)).append(" TO ").append(deg(o.tMax)).append('C');
        }
        b.append(" <BT> ").append(CALL).append(" <AR>");
        return b.toString();
    }

    // ---- made-up weather ----

    /**
     * Plausible weather for the month (0 January), the local hour and the latitude, steady within one hour: the same
     * seed gives the same weather. A storm on the band (Sky) brings a thunderstorm here too.
     */
    static Obs madeUp(long seed, int month, double hourLocal, double lat, double hourUtc, boolean storm) {
        // Mixed first: a small seed would start the source with tiny numbers, and every draw would lean the same way.
        long z = seed * 0x9E3779B97F4A7C15L + 0x6A09E667F3BCC909L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L; z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL; z ^= z >>> 31;
        Dsp.Rng r = new Dsp.Rng(z);
        Obs o = new Obs();
        double a = Math.abs(lat), mean = 30 - 0.42 * a, amp = 0.2 * a;
        int m = lat < 0 ? (month + 6) % 12 : month;
        double season = mean - amp * Math.cos(2 * Math.PI * m / 12.0);
        o.tempC = season + 3 * Math.cos(2 * Math.PI * (hourLocal - 15) / 24) + 3 * r.gauss();
        o.hpa = Math.max(975, Math.min(1045, 1013 + 9 * r.gauss()));
        o.trend = 1.4 * r.gauss();
        o.windKmh = 6 + Math.abs(r.gauss()) * 14 + (storm ? 25 : 0);
        o.windDeg = 360 * r.uniform();
        o.cloud = storm ? 90 + 10 * r.uniform() : 100 * r.uniform();
        boolean fogTime = (m >= 9 || m <= 1) && hourLocal >= 4 && hourLocal <= 9;
        if (storm) o.code = 95;
        else if (o.cloud > 75 && r.chance(0.45)) o.code = o.tempC < 1 ? (r.chance(0.6) ? 71 : 73) : (r.chance(0.5) ? 61 : r.chance(0.5) ? 63 : 80);
        else if (o.cloud < 30 && fogTime && r.chance(0.3)) o.code = 45;
        else o.code = o.cloud < 10 ? 0 : o.cloud < 40 ? 1 : o.cloud < 80 ? 2 : 3;
        o.visM = o.code == 45 ? 300 + 600 * r.uniform() : o.code >= 51 ? 4000 + 6000 * r.uniform() : 15000 + 25000 * r.uniform();
        int[] days = {0, 1, 2, 3, 3, 61, 63, 80, 2, 1};
        o.tCode = days[r.nextInt(days.length)];
        double tm = season + 2 * r.gauss();
        o.tMin = tm - 3 - 2 * r.uniform();
        o.tMax = tm + 3 + 2 * r.uniform();
        if (o.tCode >= 61 && o.tMax < 2) o.tCode = 71;
        if (o.tCode >= 61 && o.tMin > 3 && season > 15 && r.chance(0.3)) o.tCode = 95;
        o.tWindKmh = 6 + Math.abs(r.gauss()) * 16;
        o.tWindDeg = 360 * r.uniform();
        int h = ((int) Math.floor(hourUtc) % 24 + 24) % 24;
        o.hhmm = (h < 10 ? "0" : "") + h + "00";
        o.real = false;
        return o;
    }

    // ---- Open-Meteo ----

    /** The forecast request: current weather, pressure of the last three hours, today and tomorrow, all in UTC. */
    static String url(double lat, double lon) {
        return String.format(java.util.Locale.ROOT, "https://api.open-meteo.com/v1/forecast?latitude=%.1f&longitude=%.1f"
            + "&current=temperature_2m,weather_code,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,visibility"
            + "&hourly=pressure_msl&past_hours=3&forecast_hours=1"
            + "&daily=weather_code,temperature_2m_max,temperature_2m_min,wind_speed_10m_max,wind_direction_10m_dominant"
            + "&forecast_days=2&timezone=UTC", round1(lat), round1(lon));
    }

    /** The place lookup for a town name. */
    static String geoUrl(String name) {
        try { return "https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&format=json&name=" + java.net.URLEncoder.encode(name.trim(), "UTF-8"); }
        catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); }
    }

    /** Reads a forecast answer, or returns null when it is not one (an error message, cut off, not JSON). */
    static Obs parse(String json) {
        try { return readForecast(json); } catch (RuntimeException e) { return null; }
    }

    @SuppressWarnings("unchecked")
    private static Obs readForecast(String json) {
        Object root = Json.parse(json);
        if (!(root instanceof Map)) throw new IllegalArgumentException("not a forecast");
        Map<String, Object> m = (Map<String, Object>) root;
        Object cur = m.get("current");
        if (!(cur instanceof Map)) throw new IllegalArgumentException("no current weather");
        Map<String, Object> c = (Map<String, Object>) cur;
        Obs o = new Obs();
        o.real = true;
        Object t = c.get("time");
        if (t instanceof String && ((String) t).length() >= 16) o.hhmm = ((String) t).substring(11, 13) + ((String) t).substring(14, 16);
        o.tempC = num(c.get("temperature_2m"));
        o.hpa = num(c.get("pressure_msl"));
        o.windKmh = num(c.get("wind_speed_10m"));
        o.windDeg = num(c.get("wind_direction_10m"));
        o.cloud = num(c.get("cloud_cover"));
        o.visM = num(c.get("visibility"));
        double code = num(c.get("weather_code"));
        o.code = Double.isNaN(code) ? -1 : (int) code;
        Object hourly = m.get("hourly");
        if (hourly instanceof Map) {
            Object p = ((Map<String, Object>) hourly).get("pressure_msl");
            if (p instanceof List && ((List<Object>) p).size() >= 2) {
                List<Object> l = (List<Object>) p;
                double first = num(l.get(0)), last = num(l.get(l.size() - 1));
                if (!Double.isNaN(first) && !Double.isNaN(last)) o.trend = (last - first) * 3.0 / (l.size() - 1);
            }
        }
        Object daily = m.get("daily");
        if (daily instanceof Map) {
            Map<String, Object> d = (Map<String, Object>) daily;
            double tc = at(d.get("weather_code"), 1);
            o.tCode = Double.isNaN(tc) ? -1 : (int) tc;
            o.tMax = at(d.get("temperature_2m_max"), 1);
            o.tMin = at(d.get("temperature_2m_min"), 1);
            o.tWindKmh = at(d.get("wind_speed_10m_max"), 1);
            o.tWindDeg = at(d.get("wind_direction_10m_dominant"), 1);
        }
        return o;
    }

    /** Reads a place lookup answer: the first result, or null when nothing was found. */
    static Place parsePlace(String json) {
        try { return readPlace(json); } catch (RuntimeException e) { return null; }
    }

    @SuppressWarnings("unchecked")
    private static Place readPlace(String json) {
        Object root = Json.parse(json);
        if (!(root instanceof Map)) return null;
        Object res = ((Map<String, Object>) root).get("results");
        if (!(res instanceof List) || ((List<Object>) res).isEmpty()) return null;
        Object f = ((List<Object>) res).get(0);
        if (!(f instanceof Map)) return null;
        Map<String, Object> p = (Map<String, Object>) f;
        double lat = num(p.get("latitude")), lon = num(p.get("longitude"));
        if (Double.isNaN(lat) || Double.isNaN(lon)) return null;
        Object n = p.get("name"), c = p.get("country");
        return new Place(n instanceof String ? (String) n : "", c instanceof String ? (String) c : "", lat, lon);
    }

    /** Coordinates typed as "52.2, 21.0" (latitude, longitude), or null. Nothing is looked up for these. */
    static Place typedPlace(String text) {
        if (text == null) return null;
        java.util.regex.Matcher mt = java.util.regex.Pattern.compile("^\\s*(-?\\d{1,2}(?:\\.\\d+)?)\\s*[,; ]\\s*(-?\\d{1,3}(?:\\.\\d+)?)\\s*$").matcher(text);
        if (!mt.matches()) return null;
        double lat = Double.parseDouble(mt.group(1)), lon = Double.parseDouble(mt.group(2));
        if (Math.abs(lat) > 90 || Math.abs(lon) > 180) return null;
        double la = round1(lat), lo = round1(lon);
        String name = String.format(java.util.Locale.ROOT, "%.1f%s %.1f%s", Math.abs(la), la < 0 ? "S" : "N", Math.abs(lo), lo < 0 ? "W" : "E");
        return new Place(name, "", lat, lon);
    }

    private static double num(Object v) { return v instanceof Double ? (Double) v : Double.NaN; }
    @SuppressWarnings("unchecked")
    private static double at(Object list, int i) { return list instanceof List && ((List<Object>) list).size() > i ? num(((List<Object>) list).get(i)) : Double.NaN; }

    /** A small JSON reader: objects become maps, arrays lists, numbers doubles; null, true and false as such. */
    static final class Json {
        private final String s;
        private int i;
        private Json(String s) { this.s = s; }

        static Object parse(String text) {
            if (text == null) throw new IllegalArgumentException("empty");
            Json j = new Json(text);
            j.ws();
            Object v = j.value();
            j.ws();
            if (j.i != j.s.length()) throw new IllegalArgumentException("text after the JSON");
            return v;
        }

        private void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        private IllegalArgumentException bad() { return new IllegalArgumentException("bad JSON at " + i); }

        private Object value() {
            if (i >= s.length()) throw bad();
            char c = s.charAt(i);
            if (c == '{') {
                i++; Map<String, Object> m = new LinkedHashMap<>(); ws();
                if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
                while (true) {
                    ws(); if (i >= s.length() || s.charAt(i) != '"') throw bad();
                    String k = string(); ws();
                    if (i >= s.length() || s.charAt(i) != ':') throw bad();
                    i++; ws(); m.put(k, value()); ws();
                    if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
                    if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
                    throw bad();
                }
            }
            if (c == '[') {
                i++; List<Object> l = new ArrayList<>(); ws();
                if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
                while (true) {
                    ws(); l.add(value()); ws();
                    if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
                    if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
                    throw bad();
                }
            }
            if (c == '"') return string();
            if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            int st = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (st == i) throw bad();
            try { return Double.parseDouble(s.substring(st, i)); } catch (NumberFormatException e) { throw bad(); }
        }

        private String string() {
            StringBuilder b = new StringBuilder();
            i++;
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return b.toString();
                if (c != '\\') { b.append(c); continue; }
                if (i >= s.length()) break;
                char e = s.charAt(i++);
                switch (e) {
                    case 'n': b.append('\n'); break;
                    case 't': b.append('\t'); break;
                    case 'r': b.append('\r'); break;
                    case 'b': b.append('\b'); break;
                    case 'f': b.append('\f'); break;
                    case 'u':
                        if (i + 4 > s.length()) throw bad();
                        b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; break;
                    default: b.append(e);
                }
            }
            throw bad();
        }
    }
}
