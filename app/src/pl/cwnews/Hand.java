package pl.cwnews;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Feedback on sending: from the key times of an over, how long the dashes are and how long the gaps inside letters,
 * between letters and between words, all in dots, against the book's 3, 1, 3 and 7. With the paddle the keyer makes
 * the dots, dashes and the gaps inside a letter, so only the spacing between letters and words is the sender's.
 * No Android imports.
 */
final class Hand {
    /** How the over was keyed: the values of the "sendwith" setting. */
    static final int KEY = 1, PADDLE = 2;
    static final double DASH = 3, INNER = 1, LETTER = 3, WORD = 7;

    static final class Over {
        long at;
        int with, marks;
        /** Speed from the dot, and the lengths in dots (NaN where the over had none). */
        double wpm, dash = Double.NaN, inner = Double.NaN, letter = Double.NaN, word = Double.NaN;
        /** How much the dashes and the letter gaps vary: standard deviation over the mean (NaN: too few). */
        double dashVar = Double.NaN, letterVar = Double.NaN;
        /** Dots and dashes too alike to tell apart by length; a long over read as one word, so no word gaps were heard. */
        boolean alike, noWordGaps;

        /** One line for the saved history. */
        String line() {
            return String.format(Locale.ROOT, "%d %d %d %.1f %.2f %.2f %.2f %.2f %.2f %.2f %d %d", at, with, marks, wpm, dash, inner, letter, word, dashVar, letterVar, alike ? 1 : 0, noWordGaps ? 1 : 0);
        }
        static Over parse(String l) {
            String[] p = l.trim().split(" ");
            if (p.length != 12) return null;
            try {
                Over o = new Over();
                o.at = Long.parseLong(p[0]); o.with = Integer.parseInt(p[1]); o.marks = Integer.parseInt(p[2]); o.wpm = Double.parseDouble(p[3]);
                o.dash = Double.parseDouble(p[4]); o.inner = Double.parseDouble(p[5]); o.letter = Double.parseDouble(p[6]); o.word = Double.parseDouble(p[7]);
                o.dashVar = Double.parseDouble(p[8]); o.letterVar = Double.parseDouble(p[9]); o.alike = p[10].equals("1"); o.noWordGaps = p[11].equals("1");
                return o;
            } catch (NumberFormatException e) { return null; }
        }
    }

    /**
     * Measures one over from its mark lengths and the gaps between them, in milliseconds, and what the decoder read
     * (null if unknown). When the reading has one element per mark, each mark and gap is taken as the reader took it;
     * otherwise they are sorted by length. Returns null for fewer than eight marks: too little to say anything.
     */
    static Over measure(double[] marks, double[] gaps, String read, int with, long at) {
        if (marks.length < 8 || gaps.length != marks.length - 1) return null;
        Over o = new Over();
        o.at = at; o.with = with; o.marks = marks.length;
        if (read != null && byReading(o, marks, gaps, read)) return o;
        double[] c = KeyDecoder.twoMeans(marks, marks.length, true);
        double bound = Math.sqrt(c[0] * c[1]);
        List<Double> dots = new ArrayList<>(), dashes = new ArrayList<>();
        for (double m : marks) (m > bound ? dashes : dots).add(m);
        double dot;
        if (c[1] / c[0] < 1.6 || dots.size() < 2 || dashes.size() < 2) {
            // One kind of mark only, or two that are not clearly apart: the gaps are measured against the shortest marks.
            o.alike = dots.size() >= 2 && dashes.size() >= 2;
            double[] s = marks.clone(); java.util.Arrays.sort(s);
            dot = s[s.length / 4];
            if (!o.alike && dashes.size() >= 2 && dots.size() < 2) o.dash = mean(dashes) / dot;
        } else {
            dot = mean(dots);
            o.dash = mean(dashes) / dot;
            o.dashVar = var(dashes);
        }
        o.wpm = 1200 / dot;
        // The gaps in dots, sorted into three groups in the log domain, starting from the book's 1, 3 and 7.
        int n = gaps.length;
        double[] g = new double[n];
        for (int i = 0; i < n; i++) g[i] = Math.log(Math.max(1e-3, gaps[i] / dot));
        double[] ctr = {0, Math.log(3), Math.log(7)};
        int[] cls = new int[n];
        for (int it = 0; it < 20; it++) {
            double[] sum = new double[3]; int[] cnt = new int[3];
            for (int i = 0; i < n; i++) {
                int b = 0;
                for (int k = 1; k < 3; k++) if (Math.abs(g[i] - ctr[k]) < Math.abs(g[i] - ctr[b])) b = k;
                cls[i] = b; sum[b] += g[i]; cnt[b]++;
            }
            for (int k = 0; k < 3; k++) if (cnt[k] > 0) ctr[k] = sum[k] / cnt[k];
        }
        List<List<Double>> grp = new ArrayList<>();
        for (int k = 0; k < 3; k++) grp.add(new ArrayList<>());
        for (int i = 0; i < n; i++) grp.get(cls[i]).add(gaps[i] / dot);
        if (!grp.get(0).isEmpty()) o.inner = mean(grp.get(0));
        if (!grp.get(1).isEmpty()) { o.letter = mean(grp.get(1)); o.letterVar = var(grp.get(1)); }
        if (!grp.get(2).isEmpty()) o.word = mean(grp.get(2));
        // Two groups that ended up close together are one: a hand without word gaps, or one that runs letters together.
        if (!Double.isNaN(o.letter) && !Double.isNaN(o.word) && o.word / o.letter < 1.4) { o.letter = mean(join(grp.get(1), grp.get(2))); o.word = Double.NaN; }
        return o;
    }

    /** Labels each mark and gap from the reading; false if the reading does not line up with the marks. */
    private static boolean byReading(Over o, double[] marks, double[] gaps, String read) {
        List<List<String>> words = Morse.parse(read.toUpperCase(Locale.ROOT));
        List<Boolean> dash = new ArrayList<>(); List<Integer> gap = new ArrayList<>();
        int letters = 0;
        for (int w = 0; w < words.size(); w++) for (int c = 0; c < words.get(w).size(); c++) {
            String code = words.get(w).get(c);
            letters++;
            for (int e = 0; e < code.length(); e++) {
                dash.add(code.charAt(e) == '-');
                if (e < code.length() - 1) gap.add(0); else if (c < words.get(w).size() - 1) gap.add(1); else if (w < words.size() - 1) gap.add(2);
            }
        }
        if (dash.size() != marks.length) return false;
        List<Double> dots = new ArrayList<>(), dashes = new ArrayList<>();
        for (int i = 0; i < marks.length; i++) (dash.get(i) ? dashes : dots).add(marks[i]);
        if (dots.size() < 2) return false;
        double dot = mean(dots);
        o.wpm = 1200 / dot;
        if (!dashes.isEmpty()) { o.dash = mean(dashes) / dot; o.dashVar = var(dashes); }
        List<List<Double>> grp = new ArrayList<>();
        for (int k = 0; k < 3; k++) grp.add(new ArrayList<>());
        for (int i = 0; i < gaps.length; i++) grp.get(gap.get(i)).add(gaps[i] / dot);
        if (!grp.get(0).isEmpty()) o.inner = mean(grp.get(0));
        if (!grp.get(1).isEmpty()) { o.letter = mean(grp.get(1)); o.letterVar = var(grp.get(1)); }
        if (!grp.get(2).isEmpty()) o.word = mean(grp.get(2));
        o.noWordGaps = words.size() == 1 && letters >= 12;
        return true;
    }

    private static List<Double> join(List<Double> a, List<Double> b) { List<Double> l = new ArrayList<>(a); l.addAll(b); return l; }
    private static double mean(List<Double> l) { double s = 0; for (double x : l) s += x; return s / l.size(); }
    private static double var(List<Double> l) {
        if (l.size() < 3) return Double.NaN;
        double m = mean(l), s = 0;
        for (double x : l) s += (x - m) * (x - m);
        return Math.sqrt(s / (l.size() - 1)) / m;
    }

    /** The average of some overs, each value over the overs that have it. */
    static Over average(List<Over> l) {
        if (l.isEmpty()) return null;
        Over o = new Over();
        o.with = l.get(l.size() - 1).with; o.at = l.get(l.size() - 1).at;
        double[] s = new double[7]; int[] c = new int[7]; int alike = 0, none = 0;
        for (Over x : l) {
            double[] v = {x.wpm, x.dash, x.inner, x.letter, x.word, x.dashVar, x.letterVar};
            for (int k = 0; k < 7; k++) if (!Double.isNaN(v[k])) { s[k] += v[k]; c[k]++; }
            o.marks += x.marks;
            if (x.alike) alike++;
            if (x.noWordGaps) none++;
        }
        double[] r = new double[7];
        for (int k = 0; k < 7; k++) r[k] = c[k] == 0 ? Double.NaN : s[k] / c[k];
        o.wpm = r[0]; o.dash = r[1]; o.inner = r[2]; o.letter = r[3]; o.word = r[4]; o.dashVar = r[5]; o.letterVar = r[6];
        o.alike = alike * 2 > l.size();
        o.noWordGaps = none * 2 > l.size();
        return o;
    }

    /** One or two plain sentences on what to work on first, or that the timing is close to the book. */
    static String advice(Over o) {
        if (o == null) return "";
        List<String> s = new ArrayList<>();
        boolean own = o.with != PADDLE;   // with the paddle the keyer makes the elements and the gaps inside letters
        if (own && o.alike) s.add("Your dots and dashes are hard to tell apart. Make a dash three times as long as a dot.");
        if (own && !Double.isNaN(o.dash) && o.dash < 2.5) s.add(String.format(Locale.ROOT, "Your dashes are short, %.1f dots. Hold them a little longer; the book says 3.", o.dash));
        if (own && !Double.isNaN(o.dash) && o.dash > 3.8) s.add(String.format(Locale.ROOT, "Your dashes are long, %.1f dots. The book says 3.", o.dash));
        if (own && !Double.isNaN(o.inner) && o.inner > 1.7) s.add(String.format(Locale.ROOT, "The gaps inside your letters are long, %.1f dots, so a letter can be read as two. Keep a letter's dots and dashes together.", o.inner));
        if (own && !Double.isNaN(o.inner) && o.inner < 0.6) s.add(String.format(Locale.ROOT, "The gaps inside your letters are very short, %.1f dots, so the dots and dashes run together.", o.inner));
        if (!Double.isNaN(o.letter) && o.letter < 2.2) s.add(String.format(Locale.ROOT, "Your letters run together: %.1f dots between them. Leave a pause as long as a dash between letters.", o.letter));
        if (o.noWordGaps) s.add("No pauses between words were heard, so it all read as one word. Pause about 7 dots between words.");
        if (!Double.isNaN(o.word) && o.word < 4.5) s.add(String.format(Locale.ROOT, "Your words run together: %.1f dots between them. Pause about 7 dots between words.", o.word));
        if (!Double.isNaN(o.letter) && !Double.isNaN(o.word) && o.letter > 4.5 && o.letter > 0.65 * o.word) s.add(String.format(Locale.ROOT, "The gaps between your letters (%.1f dots) are nearly as long as between words (%.1f), so words can break apart.", o.letter, o.word));
        if (own && !Double.isNaN(o.dashVar) && o.dashVar > 0.25 && s.size() < 2) s.add("Your dashes vary in length. Try an even rhythm.");
        if (!Double.isNaN(o.letterVar) && o.letterVar > 0.4 && s.size() < 2) s.add("The pauses between your letters vary a lot. Try to keep them even.");
        if (s.isEmpty()) {
            if (!own) return Double.isNaN(o.letter) ? "The keyer makes your dots and dashes. Send a few words to see your spacing."
                : String.format(Locale.ROOT, "Your spacing is close to the book: %.1f dots between letters%s.", o.letter, Double.isNaN(o.word) ? "" : String.format(Locale.ROOT, " and %.1f between words", o.word));
            List<String> p = new ArrayList<>();
            if (!Double.isNaN(o.dash)) p.add(String.format(Locale.ROOT, "dashes %.1f dots", o.dash));
            if (!Double.isNaN(o.letter)) p.add(String.format(Locale.ROOT, "%.1f%s between letters", o.letter, p.isEmpty() ? " dots" : ""));
            if (!Double.isNaN(o.word)) p.add(String.format(Locale.ROOT, "%.1f between words", o.word));
            return p.isEmpty() ? "Send a few words to see your timing." : "Your timing is close to the book: " + String.join(", ", p) + ".";
        }
        return s.size() == 1 ? s.get(0) : s.get(0) + " " + s.get(1);
    }

    /** For the page: the last over, the average of the last ten, how many overs, and the advice on the average. */
    static String json(List<Over> hist) {
        if (hist.isEmpty()) return "{\"n\":0}";
        Over last = hist.get(hist.size() - 1);
        Over avg = average(hist.subList(Math.max(0, hist.size() - 10), hist.size()));
        return "{\"n\":" + hist.size() + ",\"last\":" + one(last) + ",\"avg\":" + one(avg) + ",\"advice\":" + quote(advice(hist.size() >= 3 ? avg : last)) + ",\"lastAdvice\":" + quote(advice(last)) + "}";
    }

    private static String one(Over o) {
        return String.format(Locale.ROOT, "{\"at\":%d,\"with\":%d,\"wpm\":%s,\"dash\":%s,\"inner\":%s,\"letter\":%s,\"word\":%s,\"alike\":%b}", o.at, o.with, num(o.wpm), num(o.dash), num(o.inner), num(o.letter), num(o.word), o.alike);
    }
    private static String num(double v) { return Double.isNaN(v) ? "null" : String.format(Locale.ROOT, "%.2f", v); }
    private static String quote(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }

    /** The saved history (one over per line), and the same with an over added, keeping the last 30. */
    static List<Over> parseAll(String s) {
        List<Over> l = new ArrayList<>();
        if (s == null) return l;
        for (String x : s.split("\n")) { Over o = Over.parse(x); if (o != null) l.add(o); }
        return l;
    }
    static String saveAll(List<Over> l) {
        StringBuilder b = new StringBuilder();
        for (int i = Math.max(0, l.size() - 30); i < l.size(); i++) b.append(l.get(i).line()).append('\n');
        return b.toString();
    }
}
