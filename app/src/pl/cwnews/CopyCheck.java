package pl.cwnews;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Copy practice: after a contact between two other stations that the listener heard, they write down each station's
 * call, name, QTH and report, and it is checked against what was sent while they were listening. Only what was
 * sent in the overs they heard is asked for. No Android imports.
 */
final class CopyCheck {
    static final String[] FIELDS = {"call", "name", "qth", "rst"};
    static final int RIGHT = 0, CLOSE = 1, WRONG = 2, MISSED = 3;
    static final String[] MARK = {"right", "close", "wrong", "missed"};

    final int id;
    final double khz;
    final int overs;
    /** What was sent, per station (0 sent first) and field; null where it was not sent in the heard overs. */
    final String[][] sent = new String[2][4];
    boolean done;

    private CopyCheck(int id, double khz, int overs) { this.id = id; this.khz = khz; this.overs = overs; }

    private static final java.util.Set<String> NOT_A_NAME = new java.util.HashSet<>(java.util.Arrays.asList(
        "ES", "BK", "IS", "HR", "K", "KN", "AND", "PSE", "QTH", "OK", "R", "RPT", "NAME", "OP", "HW", "UR", "SRI", "TNX", "TU", "73", "AGN", "NR", "HERE"));

    /**
     * The facts of a finished contact from the overs the listener heard. calls are the two operators' calls; who[i]
     * and text[i] are the sender and text of each heard over. Returns null when there is too little to ask about
     * (fewer than two overs, or fewer than three facts with at least one besides the calls).
     */
    static CopyCheck of(int id, double khz, String[] calls, List<Integer> who, List<String> text) {
        if (calls.length != 2 || who.size() < 2) return null;
        CopyCheck c = new CopyCheck(id, khz, who.size());
        // A station comes first if it sent first in what was heard.
        int first = who.get(0);
        int[] order = {first, 1 - first};
        List<Map<String, Integer>> names = new ArrayList<>(), qths = new ArrayList<>();
        String[] rst = new String[2];
        boolean[] callHeard = new boolean[2];
        for (int k = 0; k < 2; k++) { names.add(new HashMap<>()); qths.add(new HashMap<>()); }
        for (int i = 0; i < who.size(); i++) {
            String[] w = text.get(i).toUpperCase(Locale.ROOT).trim().split("\\s+");
            int s = who.get(i);
            for (String x : w) for (int k = 0; k < 2; k++) if (x.equals(calls[k])) callHeard[k] = true;
            for (int j = 0; j < w.length; j++) {
                // NAME JOHN, NAME IS JOHN, NAME HR JOHN, OP JOHN: the sender's own name.
                if (w[j].equals("NAME") || w[j].equals("OP")) {
                    int v = j + 1;
                    if (v < w.length && (w[v].equals("IS") || w[v].equals("HR"))) v++;
                    if (v < w.length && w[v].matches("[A-Z]{2,}") && !NOT_A_NAME.contains(w[v])) names.get(s).merge(w[v], 1, Integer::sum);
                }
                // QTH KRAKOW, QTH IS, QTH NR, and a portable station's NR CITY after its park or summit.
                if (w[j].equals("QTH") || w[j].equals("NR") && j > 0 && !w[j - 1].equals("QTH")) {
                    int v = j + 1;
                    if (w[j].equals("QTH") && v < w.length && (w[v].equals("IS") || w[v].equals("NR") || w[v].equals("HR"))) v++;
                    String city = v + 1 < w.length && Qso.isCity(w[v] + " " + w[v + 1]) ? w[v] + " " + w[v + 1] : v < w.length && Qso.isCity(w[v]) ? w[v] : null;
                    if (city != null) qths.get(s).merge(city, 1, Integer::sum);
                }
                // The report this station gave: UR 579, UR RST 579, RST IS 579, or 5NN in a quick exchange.
                if (rst[s] == null && w[j].matches("[345][1-9N][1-9N]C?")) {
                    boolean after = w[j].equals("5NN");
                    for (int b = Math.max(0, j - 3); b < j; b++) if (w[b].equals("UR") || w[b].equals("RST")) after = true;
                    if (after) rst[s] = w[j];
                }
            }
        }
        int facts = 0, other = 0;
        for (int k = 0; k < 2; k++) {
            int s = order[k];
            if (callHeard[s]) { c.sent[k][0] = calls[s]; facts++; }
            String n = most(names.get(s)), q = most(qths.get(s));
            if (n != null) { c.sent[k][1] = n; facts++; other++; }
            if (q != null) { c.sent[k][2] = q; facts++; other++; }
            if (rst[s] != null) { c.sent[k][3] = rst[s]; facts++; other++; }
        }
        return facts >= 3 && other >= 1 ? c : null;
    }

    private static String most(Map<String, Integer> m) {
        String best = null; int n = 0;
        for (Map.Entry<String, Integer> e : m.entrySet()) if (e.getValue() > n) { n = e.getValue(); best = e.getKey(); }
        return best;
    }

    /** The marks for what the listener wrote, you[station][field] (missing or empty counts as missed). */
    int[][] grade(String[][] you) {
        int[][] m = new int[2][4];
        for (int k = 0; k < 2; k++) for (int f = 0; f < 4; f++) {
            if (sent[k][f] == null) { m[k][f] = -1; continue; }
            String y = you != null && k < you.length && you[k] != null && f < you[k].length && you[k][f] != null ? clean(you[k][f], f) : "";
            String s = clean(sent[k][f], f);
            if (y.isEmpty()) m[k][f] = MISSED;
            else if (y.equals(s)) m[k][f] = RIGHT;
            else m[k][f] = (f == 3 ? diff(y, s) == 1 && y.length() == s.length() : s.length() >= 4 && Heard.cost(y, s) <= 1) ? CLOSE : WRONG;
        }
        return m;
    }

    /** The score in percent: a close one counts half. */
    int score(int[][] m) {
        int n = 0; double got = 0;
        for (int[] r : m) for (int x : r) { if (x < 0) continue; n++; if (x == RIGHT) got += 1; else if (x == CLOSE) got += 0.5; }
        return n == 0 ? 0 : (int) Math.round(100 * got / n);
    }

    /** Upper case, letters, digits and the slash; a report's cut numbers (5NN) read as digits. */
    static String clean(String s, int field) {
        String t = s.toUpperCase(Locale.ROOT).replaceAll(field == 2 ? "[^A-Z0-9/ ]" : "[^A-Z0-9/]", "").replaceAll("\\s+", " ").trim();
        if (field == 3) t = t.replace('N', '9').replace('T', '0').replace('O', '0');
        return t;
    }

    private static int diff(String a, String b) { int d = 0; for (int i = 0; i < Math.min(a.length(), b.length()); i++) if (a.charAt(i) != b.charAt(i)) d++; return d + Math.abs(a.length() - b.length()); }

    /** For the page before the check: which fields to ask, per station; never the answers. */
    String askJson() {
        StringBuilder b = new StringBuilder("{\"id\":" + id + ",\"khz\":" + String.format(Locale.ROOT, "%.1f", khz) + ",\"overs\":" + overs + ",\"ask\":[");
        for (int k = 0; k < 2; k++) {
            if (k > 0) b.append(',');
            b.append('[');
            boolean any = false;
            for (int f = 0; f < 4; f++) if (sent[k][f] != null) { if (any) b.append(','); b.append('"').append(FIELDS[f]).append('"'); any = true; }
            b.append(']');
        }
        return b.append("]}").toString();
    }

    /** The result for the page: the score and, per asked field, what was written and what was sent. */
    String resultJson(String[][] you, int[][] m) {
        StringBuilder b = new StringBuilder("{\"score\":" + score(m) + ",\"rows\":[");
        boolean any = false;
        for (int k = 0; k < 2; k++) for (int f = 0; f < 4; f++) {
            if (m[k][f] < 0) continue;
            if (any) b.append(',');
            any = true;
            String y = you != null && k < you.length && you[k] != null && f < you[k].length && you[k][f] != null ? you[k][f].toUpperCase(Locale.ROOT).trim() : "";
            b.append("{\"st\":").append(k).append(",\"f\":\"").append(FIELDS[f]).append("\",\"you\":").append(quote(y)).append(",\"sent\":").append(quote(sent[k][f])).append(",\"mark\":\"").append(MARK[m[k][f]]).append("\"}");
        }
        return b.append("]}").toString();
    }

    private static String quote(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }
}
