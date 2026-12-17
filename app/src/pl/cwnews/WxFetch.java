package pl.cwnews;

import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The weather station's two requests to Open-Meteo (no key, CC BY 4.0): today's weather for the chosen place, at
 * most once an hour and only with real weather on, and the town lookup when the user presses Find. Only rounded
 * coordinates and the typed town name leave the phone.
 *
 * Settings: wxreal (0 off, 1 on), wxplace (the name sent in the bulletin), wxlat and wxlon (floats, rounded to 0.1),
 * wxjson (the last good answer), wxat (when it came), wxtry (the last attempt) and wxerr (why the last one failed).
 */
final class WxFetch {
    private WxFetch() {}
    /** A little under an hour, so the hourly check of the service does not slip past an hour. */
    static final long EVERY_MS = 55 * 60000L, RETRY_MS = 10 * 60000L;
    /** A real report older than this is not sent; the station makes the weather up instead. */
    static final long KEEP_MS = 12 * 3600000L;
    private static final int CONNECT_MS = 15000, READ_MS = 20000, MAX_BYTES = 256 * 1024;
    private static final AtomicBoolean BUSY = new AtomicBoolean();

    static boolean hasPlace(SharedPreferences p) { return p.contains("wxlat") && p.contains("wxlon"); }

    /** Whether the hourly fetch is due: real weather on, a place chosen, the last report old and no attempt just now. */
    static boolean due(SharedPreferences p) {
        long now = System.currentTimeMillis();
        return p.getInt("wxreal", 0) == 1 && hasPlace(p) && now - p.getLong("wxat", 0) > EVERY_MS && now - p.getLong("wxtry", 0) > RETRY_MS;
    }

    /** Fetches today's weather if due (or forced). Returns true when a new report was stored. Call it off the main thread. */
    static boolean weather(SharedPreferences p, boolean force) {
        if (p.getInt("wxreal", 0) != 1 || !hasPlace(p)) return false;
        if (!force && !due(p)) return false;
        if (!BUSY.compareAndSet(false, true)) return false;
        try {
            p.edit().putLong("wxtry", System.currentTimeMillis()).commit();
            String err;
            try {
                String json = new String(fetch(WxStation.url(p.getFloat("wxlat", 0), p.getFloat("wxlon", 0))), "UTF-8");
                if (WxStation.parse(json) != null) {
                    p.edit().putString("wxjson", json).putLong("wxat", System.currentTimeMillis()).putString("wxerr", "").commit();
                    return true;
                }
                err = "The weather service sent an answer the station could not read";
            } catch (IOException e) { err = problem(e); }
            catch (RuntimeException e) { err = "Fetch failed: " + e; }
            p.edit().putString("wxerr", err).commit();
            return false;
        } finally { BUSY.set(false); }
    }

    /** Looks up a town, or reads a typed position such as "52.2, 21.0" without asking anyone. Off the main thread. */
    static WxStation.Place find(String text) throws IOException {
        WxStation.Place t = WxStation.typedPlace(text);
        if (t != null) return t;
        // The lookup matches a bare name: "Berlin, Germany" (as Settings shows a found place) is looked up as Berlin.
        String name = text.contains(",") ? text.substring(0, text.indexOf(',')).trim() : text.trim();
        if (name.isEmpty()) return null;
        return WxStation.parsePlace(new String(fetch(WxStation.geoUrl(name)), "UTF-8"));
    }

    /** The report the station should send: the stored one while it is fresh and real weather is on, otherwise null (made up). */
    static WxStation.Obs report(SharedPreferences p) {
        if (p.getInt("wxreal", 0) != 1 || !hasPlace(p)) return null;
        if (System.currentTimeMillis() - p.getLong("wxat", 0) > KEEP_MS) return null;
        return WxStation.parse(p.getString("wxjson", ""));
    }

    /** Puts the station on the band with the current report, for the chosen place or else the QTH of "Your station". */
    static void apply(SharedPreferences p, Band b, String qth) {
        if (b == null) return;
        b.setWx(true);
        WxStation.Obs o = report(p);
        String place = hasPlace(p) ? p.getString("wxplace", "") : "";
        if (place.isEmpty()) place = qth;
        b.setWxData(o, place, hasPlace(p) ? p.getFloat("wxlat", 0) : Double.NaN);
    }

    /** One line for Settings: what the station sends now. */
    static String status(SharedPreferences p) {
        if (p.getInt("wxreal", 0) != 1) return "Made-up weather, new each hour.";
        if (!hasPlace(p)) return "Choose a place first. Until then the weather is made up.";
        WxStation.Obs o = report(p);
        String err = p.getString("wxerr", "");
        if (o != null) {
            long min = (System.currentTimeMillis() - p.getLong("wxat", 0)) / 60000;
            return "Real weather for " + p.getString("wxplace", "") + ", fetched " + (min < 1 ? "just now" : min + " min ago")
                + (err.isEmpty() ? "." : ". The last update failed: " + err + ".");
        }
        if (!err.isEmpty()) return "Could not get the weather: " + err + ". Made-up weather until it works.";
        return "Getting the weather for " + p.getString("wxplace", "") + "…";
    }

    private static String problem(IOException e) {
        if (e instanceof UnknownHostException) return "no network, or the server name was not found";
        if (e instanceof SocketTimeoutException) return "the server took too long to answer";
        if (e instanceof javax.net.ssl.SSLException) return "the secure connection could not be verified";
        return String.valueOf(e.getMessage());
    }

    private static byte[] fetch(String address) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(address).openConnection();
        try {
            h.setConnectTimeout(CONNECT_MS); h.setReadTimeout(READ_MS);
            h.setRequestProperty("User-Agent", "CWNews/2.0 (Android, weather station easter egg)");
            h.setRequestProperty("Accept", "application/json");
            int code = h.getResponseCode();
            if (code != 200) throw new IOException("the server answered HTTP " + code);
            try (InputStream in = h.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) {
                    out.write(b, 0, n);
                    if (out.size() > MAX_BYTES) throw new IOException("the answer is too large");
                }
                return out.toByteArray();
            }
        } finally { h.disconnect(); }
    }
}
