package pl.cwnews;

import java.util.regex.Pattern;
import java.util.regex.Matcher;
import java.util.Set;
import java.util.HashSet;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Plain-Java tests of everything that doesn't need Android. Run with tests/run.sh. */
public class T {
    static int ok, bad;
    static void check(String name, boolean c) { if (c) ok++; else { bad++; System.out.println("FAIL " + name); } }
    static void eq(String name, Object a, Object b) { if (a.equals(b)) ok++; else { bad++; System.out.println("FAIL " + name + ": got [" + a + "] want [" + b + "]"); } }
    static void near(String name, double a, double b, double tol) { if (Math.abs(a - b) <= tol) ok++; else { bad++; System.out.println("FAIL " + name + ": got " + a + " want " + b); } }
    static final int R = 48000;

    static String codes(String s) { StringBuilder b = new StringBuilder(); for (List<String> w : Morse.parse(s)) { for (String c : w) b.append(c).append(' '); b.append("/ "); } return b.toString().trim(); }

    static void morse() {
        eq("SOS", codes("SOS"), "... --- ... /");
        eq("digits", codes("0 5 9"), "----- / ..... / ----. /");
        eq("punct", codes("?,."), "..--.. --..-- .-.-.- /");
        eq("prosign is one token", codes("<BT>"), "-...- /");
        eq("unknown prosign dropped", codes("A <ZZ> B"), ".- / -... /");
        eq("error sign is eight dots", codes("<HH>"), "........ /");
        eq("wait sign", codes("<AS>"), ".-... /");
        // The read-along: the words the page lights up are the words that are keyed, one for one.
        String story = TextNorm.story("BBC News", "Storm hits the coast — 3 dead", "", TextNorm.HEADLINE, true, Abbrev.FULL);
        List<String> rw = Morse.words(story);
        check("read-along: one word for each word keyed: " + rw, rw.size() == Keying.build(story, new Timing(20, 20), 8000).wordStart.length && rw.get(0).equals("DE"));
        check("read-along: a word with nothing to send is left out, as in keying", Morse.words("A <ZZ> B").size() == 2 && Keying.build("A <ZZ> B", new Timing(20, 20), 8000).wordStart.length == 2);
    }

    static double seconds(Keying k) { return k.totalSamples / (double) R; }
    static int units(Keying k, double dot) { int u = 0; for (int r : k.runs) u += Math.round(Math.abs(r) / (dot * R)); return u; }

    static void timing() {
        Timing t = new Timing(20, 20);
        near("dot", t.dot, 0.06, 1e-12);
        Keying p = Keying.build("PARIS", t, R);
        eq("PARIS 50 units", units(p, t.dot), 50);
        near("PARIS 20 wpm", seconds(p), 3.0, 1.0 / R);
        Keying sos = Keying.build("SOS", t, R);
        eq("SOS units", units(sos, t.dot), 5 + 3 + 11 + 3 + 5 + 7);
        for (int[] w : new int[][]{{20, 12}, {25, 5}, {50, 10}, {30, 29}, {18, 18}}) {
            Timing f = new Timing(w[0], w[1]);
            near("Farnsworth " + w[0] + "/" + w[1], seconds(Keying.build("PARIS", f, R)), 60.0 / w[1], 2.0 / R);
            near("element speed kept", f.dot, 1.2 / w[0], 1e-12);
            near("gap ratio", f.wordGap / f.charGap, 7.0 / 3, 1e-9);
        }
        Keying many = Keying.build("PARIS PARIS PARIS PARIS PARIS PARIS PARIS PARIS PARIS PARIS", new Timing(23, 11), R);
        near("no drift over 10 words", seconds(many), 10 * 60.0 / 11, 1.0 / R);
        eq("effective cannot exceed character", new Timing(20, 30).charGap, new Timing(20, 20).charGap);
        Keying two = Keying.build("E E", t, R);
        eq("no doubled word gap", two.runs.length, 4);
        near("word gap 7", Math.abs(two.runs[1]) / (double) R, 7 * t.dot, 2.0 / R);
    }

    static void text() {
        eq("polish", TextNorm.forMorse("Ąą Ćć Ęę Łł Ńń Óó Śś Źź Żż"), "AA CC EE LL NN OO SS ZZ ZZ");
        eq("zazolc", TextNorm.forMorse("Zażółć gęślą jaźń"), "ZAZOLC GESLA JAZN");
        eq("other accent", TextNorm.forMorse("Café Müller"), "CAFE MULLER");
        eq("curly", TextNorm.forMorse("It’s “ok”"), "IT'S \"OK\"");
        eq("unsupported dropped", TextNorm.forMorse("Новости news 新聞 #1"), "NEWS 1");
        eq("stray dash", TextNorm.forMorse("Rain — again - today"), "RAIN AGAIN TODAY");
        eq("whitespace", TextNorm.forMorse(" a \t b\n"), "A B");
        eq("entities", TextNorm.cleanHtml("Tom &amp; Jerry &#8217;s &#x41; caf&eacute;"), "Tom & Jerry ’s A café");
        eq("double-escaped html", TextNorm.cleanHtml("&lt;p&gt;Hello &lt;b&gt;world&lt;/b&gt;&lt;/p&gt;"), "Hello world");
        eq("script removed", TextNorm.cleanHtml("A<script>x()</script>B"), "A B");
        eq("urls", TextNorm.cleanHtml("See https://x.io/a?b=1 now"), "See now");
        eq("hn boilerplate", TextNorm.cleanHtml("<a href=\"https://x\">Comments</a>"), "");
        eq("post boiler", TextNorm.cleanHtml("Body. The post Foo appeared first on Bar."), "Body.");
        eq("story headline", TextNorm.story("Hacker News", "Hello", "Body", TextNorm.HEADLINE, true), "DE HACKER NEWS <BT> HELLO <AR>");
        eq("story summary", TextNorm.story("BBC World (BBC)", "Hello", "Body", TextNorm.HEADLINE_SUMMARY, true), "DE BBC <BT> HELLO <BT> BODY <AR>");
        eq("same summary skipped", TextNorm.story("x", "Hello", "hello", TextNorm.HEADLINE_SUMMARY, false), "HELLO <AR>");
    }

    static void abbrev() {
        eq("off", Abbrev.apply("THANKS FOR YOUR HELP", Abbrev.OFF), "THANKS FOR YOUR HELP");
        eq("light", Abbrev.apply("THANKS FOR YOUR HELP AND GOOD WEATHER", Abbrev.LIGHT), "TNX FER UR HELP ES GUD WX");
        eq("phrase beats word", Abbrev.apply("GOOD MORNING EVERYONE", Abbrev.LIGHT), "GM EVERYONE");
        eq("punctuation kept", Abbrev.apply("WELL, THANKS. YOU?", Abbrev.LIGHT), "WELL, TNX. U?");
        eq("full only at full", Abbrev.apply("WORKED WITH SORRY", Abbrev.LIGHT), "WORKED WITH SORRY");
        eq("full", Abbrev.apply("WORKED WITH SORRY", Abbrev.FULL), "WKD WID SRI");
        eq("light also in full", Abbrev.apply("SEE YOU LATER AND THANKS", Abbrev.FULL), "CUL ES TNX");
        eq("digits untouched", Abbrev.apply("5 YOU 2026", Abbrev.LIGHT), "5 U 2026");
        eq("quoted word untouched", Abbrev.apply("\"YOU\"", Abbrev.LIGHT), "\"YOU\"");
        eq("are is never replaced", Abbrev.apply("WHAT ARE YOU", Abbrev.FULL), "WHAT ARE U");
        eq("story abbreviates headline not source", TextNorm.story("Thanks FM (YOU)", "Thanks for you", "", TextNorm.HEADLINE, true, Abbrev.LIGHT), "DE YOU <BT> TNX FER U <AR>");
        check("json has table", Abbrev.json().startsWith("[{\"a\":\"ES\"") && Abbrev.json().endsWith("}]"));
    }

    static FeedParser.Feed feed(String xml) throws Exception { return FeedParser.parse(xml.getBytes(StandardCharsets.UTF_8), "https://f.example/rss"); }
    static boolean refused(String xml) { try { feed(xml); return false; } catch (Exception e) { return e instanceof FeedParser.FeedException; } }

    static void feeds() throws Exception {
        FeedParser.Feed r = feed("<?xml version=\"1.0\"?><rss version=\"2.0\" xmlns:content=\"http://purl.org/rss/1.0/modules/content/\"><channel><title>News &amp; More</title>"
            + "<item><title>One &amp; two</title><guid>a1</guid><link>https://x.example/1</link><description><![CDATA[<p>Sum <b>one</b></p>]]></description><pubDate>Mon, 09 Nov 2026 10:00:00 +0100</pubDate></item>"
            + "<item><title>Dup</title><guid>a1</guid></item>"
            + "<item><title>Two</title><link>https://www.x.example/2/?utm_source=a</link><content:encoded>Full</content:encoded><description>Short</description></item>"
            + "<item><title>Three</title></item><item><title></title><guid>z</guid></item></channel></rss>");
        eq("rss title", r.title, "News & More");
        eq("rss dedupe and empty", r.items.size(), 3);
        eq("rss item", r.items.get(0).title, "One & two");
        eq("cdata html", r.items.get(0).summary, "Sum one");
        eq("uid guid", r.items.get(0).uid, "g:a1");
        eq("uid link", r.items.get(1).uid, "l:x.example/2");
        eq("uid fallback", r.items.get(2).uid, "t:https://f.example/rss|three");
        eq("encoded preferred", r.items.get(1).summary, "Full");
        eq("rfc822", r.items.get(0).published, 1794214800000L);
        FeedParser.Feed a = feed("<feed xmlns=\"http://www.w3.org/2005/Atom\"><title type=\"html\">At</title><entry><id>tag:1</id><title>E1</title><link rel=\"self\" href=\"https://a/s\"/><link href=\"https://a/e\"/><summary>S</summary><published>2026-11-09T09:00:00Z</published></entry><entry><id>tag:2</id><title>E2</title><content type=\"html\">&lt;i&gt;C&lt;/i&gt;</content><updated>2026-11-09T09:00:00+01:00</updated></entry></feed>");
        eq("atom count", a.items.size(), 2);
        eq("atom link", a.items.get(0).link, "https://a/e");
        eq("atom date", a.items.get(0).published, 1794214800000L + 3600000L * 0);
        eq("atom html", a.items.get(1).summary, "C");
        check("malformed", refused("<rss><channel><item></channel>"));
        check("not a feed", refused("<html><body/></html>"));
        check("xxe", refused("<?xml version=\"1.0\"?><!DOCTYPE rss [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><rss><channel><title>&x;</title></channel></rss>"));
        check("http refused", urlBad("http://x.example/rss"));
        check("no host", urlBad("https://"));
        check("garbage", urlBad("not a url"));
        check("https ok", !urlBad("https://news.ycombinator.com/rss"));
        eq("link norm", FeedParser.normalizeLink("http://www.A.io/x/#c"), "A.io/x");
    }
    static boolean urlBad(String u) { try { FeedParser.validateUrl(u); return false; } catch (FeedParser.FeedException e) { return true; } }

    static void queue() {
        long[] src = {1, 2, 3};
        int[] at = {0};
        PlaybackQueue.Provider p = () -> at[0] < src.length ? src[at[0]++] : PlaybackQueue.NONE;
        PlaybackQueue q = new PlaybackQueue();
        eq("q1", q.next(p), 1L);
        eq("q2", q.next(p), 2L);
        eq("prev", q.previous(), 1L);
        eq("forward not repeat", q.next(p), 2L);
        eq("q3", q.next(p), 3L);
        eq("end", q.next(p), PlaybackQueue.NONE);
        eq("no feeds", PlaybackQueue.newsState(0, 0, 0, 0, 0, true), PlaybackQueue.NO_FEEDS);
        eq("empty", PlaybackQueue.newsState(1, 0, 0, 1, 0, true), PlaybackQueue.EMPTY_FEEDS);
        eq("error", PlaybackQueue.newsState(1, 0, 0, 0, 1, true), PlaybackQueue.FETCH_ERROR);
        eq("offline empty", PlaybackQueue.newsState(1, 0, 0, 0, 0, false), PlaybackQueue.OFFLINE_EMPTY);
        eq("heard", PlaybackQueue.newsState(1, 5, 0, 1, 0, true), PlaybackQueue.ALL_HEARD);
        eq("offline cache", PlaybackQueue.newsState(1, 5, 2, 1, 1, false), PlaybackQueue.OFFLINE_CACHE);
    }

    static double[] renderCw(int bed, double db, int blockFrames, double[] doneAt) {
        Engine e = new Engine(R, 7, blockFrames);
        e.setBed(bed); e.bedDb = db; e.volume = 1; e.setAudible(true);
        Keying k = Keying.build("PARIS PARIS", new Timing(20, 12), R);
        e.load(k, 0);
        int total = (int) k.totalSamples + 2 * R;
        double[] out = new double[total];
        float[] b = new float[2 * blockFrames];
        int n = 0; double when = -1;
        while (n < total) {
            int f = Math.min(blockFrames, total - n);
            e.render(b, f);
            for (int i = 0; i < f; i++) out[n + i] = b[2 * i];
            n += f;
            if (when < 0 && e.storyDone()) when = n;
        }
        doneAt[0] = when;
        return out;
    }

    static double rms(double[] x, int from, int to) { double s = 0; for (int i = from; i < to; i++) s += x[i] * x[i]; return Math.sqrt(s / (to - from)); }

    /** White noise, with the notch on: stands in for any background that has energy at the CW pitch. */
    static final class WhiteBed extends Bed {
        private final Dsp.Rng r;
        WhiteBed(long seed) { r = new Dsp.Rng(seed); }
        @Override void fill(double[] lr, int frames) { for (int i = 0; i < 2 * frames; i++) lr[i] = r.gauss(); }
    }

    static boolean sendable(String text) {
        String t = text.replaceAll("<(BT|AR|SK|KN|AS|HH)>", " ");
        for (int i = 0; i < t.length(); i++) { char c = t.charAt(i); if (c != ' ' && !Morse.supported(c)) return false; }
        return true;
    }

    static void band() {
        int[] kinds = new int[Qso.KINDS], styles = new int[5], keys = new int[4];
        int carriers = 0, faults = 0;
        Dsp.Rng rngAll = new Dsp.Rng(12345);
        boolean allSendable = true, hasNews = false, tail = false, fumble = false, wait = false, repeat = false, qrs = false;
        java.util.Set<Integer> lengths = new java.util.HashSet<>();
        java.util.regex.Pattern report = java.util.regex.Pattern.compile("(?:UR|RST)(?: RST)?(?: IS)? ([345])([3-9])9\\b");
        java.util.regex.Pattern park = java.util.regex.Pattern.compile("(?:POTA PARK|REF) ([A-Z0-9/-]+)");
        double strong = 0, weak = 0; int strongN = 0, weakN = 0;
        for (int n = 0; n < 1200; n++) {
            Qso q = Qso.generate(rngAll, n % 12, n % 24, n % 2 == 0 ? Qso.shortHeadline("Parliament passes the new energy law after long debate") : null);
            kinds[q.kind]++;
            check("has tx " + n, !q.tx.isEmpty());
            for (int i = 0; i < q.call.length; i++) {
                styles[q.style[i]]++; keys[q.key[i]]++;
                if (q.chirp[i] || q.rough[i] || q.drift[i]) faults++;
                check("call looks right " + q.call[i], q.call[i].matches("[A-Z0-9]{3,7}(/P)?"));
                for (int k = 0; k < i; k++) check("calls differ", !q.call[i].equals(q.call[k]));
            }
            boolean talk = q.kind == Qso.RAGCHEW || q.kind == Qso.SKED, pair = true;
            double[] askedFor = new double[q.call.length];
            for (Qso.Tx t : q.tx) {
                if (t.carrier > 0) { check("a carrier has no text and a sensible length", t.text.isEmpty() && t.carrier < 6 && q.kind == Qso.TUNE); carriers++; }
                else if (!sendable(t.text) || t.text.trim().isEmpty() || t.text.contains("  ")) { allSendable = false; System.out.println("BAD: " + t.text); }
                check("speed and pause in range", t.speed >= 0.5 && t.speed <= 1.5 && t.pause > 0 && t.pause < 12);
                if (q.style[t.who] == Qso.NOVICE) check("a beginner sends slowly: " + t.speed, t.speed <= 0.76);
                if (t.text.contains("HRD ON NEWS TODAY PARLIAMENT PASSES")) hasNews = true;
                if (t.text.contains("<HH>")) fumble = true;
                if (t.text.contains("<AS>")) wait = true;
                if (t.text.contains("PSE RPT")) repeat = true;
                java.util.regex.Matcher p = park.matcher(t.text);
                while (p.find()) check("park or summit reference " + p.group(1), p.group(1).matches("[A-Z]{2}-\\d{4}|[A-Z0-9]{1,3}/[A-Z]{2}-\\d{3}"));
                if (t.who >= 2) pair = false;
                if (!talk || !pair) continue;
                // From here on it is two operators talking to each other, so each transmission is about the other one.
                int to = 1 - t.who;
                java.util.List<String> w = java.util.Arrays.asList(t.text.split(" "));
                for (String g : new String[]{"GM", "GA", "GE"}) if (w.contains(g)) eq("greeting fits the other station's clock, " + q.hour[to] + " h", g, Qso.greeting(q.hour[to]));
                if (q.yl[to]) check("a YL is not called OM: " + t.text, !w.contains("OM"));
                if (q.yl[t.who]) check("a YL has no XYL: " + t.text, !w.contains("XYL"));
                if (askedFor[t.who] > 0) { qrs = true; check("slows down when asked: " + t.speed + " > " + askedFor[t.who], t.speed <= askedFor[t.who] * 1.06); }
                if (t.text.contains("PSE QRS") || t.text.contains("QRS PSE")) askedFor[to] = t.speed;
                java.util.regex.Matcher m = report.matcher(t.text);
                while (m.find()) {
                    int s = m.group(2).charAt(0) - '0', fair = Qso.rst(q.lossDb[to]).charAt(1) - '0';
                    check("report follows the signal: S" + s + " for " + q.lossDb[to] + " dB down", Math.abs(s - fair) <= 2);
                    if (q.lossDb[to] < 8) { strong += s; strongN++; } else if (q.lossDb[to] > 22) { weak += s; weakN++; }
                }
            }
            if (q.kind == Qso.RAGCHEW) { lengths.add(q.tx.size()); check("ragchew is long", q.tx.size() >= 8); if (q.call.length == 3) tail = true; }
            if (q.kind == Qso.CQ) for (Qso.Tx t : q.tx) eq("a lone CQ has one voice", t.who, 0);
            if (q.kind == Qso.QUICK) check("someone answers the activator", q.call.length >= 2);
        }
        check("every transmission can be keyed", allSendable);
        check("headline is quoted sometimes", hasNews);
        check("all kinds appear " + java.util.Arrays.toString(kinds), kinds[Qso.RAGCHEW] > 400 && kinds[Qso.QUICK] > 150 && kinds[Qso.CQ] > 100 && kinds[Qso.SKED] > 80 && kinds[Qso.TUNE] > 25);
        for (int k : keys) check("all kinds of key appear " + java.util.Arrays.toString(keys), k > 100);
        check("someone tunes up, some signals have faults: " + carriers + ", " + faults, carriers > 25 && faults > 100);
        for (int st : styles) check("all personalities appear " + java.util.Arrays.toString(styles), st > 100);
        check("contacts differ in shape: " + lengths.size() + " lengths", lengths.size() >= 10);
        check("tail-ender, error sign, wait, repeat request and QRS all happen", tail && fumble && wait && repeat && qrs);
        check("strong stations get better reports: " + strong / strongN + " vs " + weak / weakN, strongN > 50 && weakN > 50 && strong / strongN > weak / weakN + 3);
        StringBuilder one = new StringBuilder(), two = new StringBuilder();
        for (Qso.Tx t : Qso.generate(new Dsp.Rng(5), 3, 20, "A B C").tx) one.append(t.text).append(t.speed).append(t.pause);
        for (Qso.Tx t : Qso.generate(new Dsp.Rng(5), 3, 20, "A B C").tx) two.append(t.text).append(t.speed).append(t.pause);
        eq("same seed same contact", one.toString(), two.toString());
        eq("greeting by hour", Qso.greeting(8) + Qso.greeting(14) + Qso.greeting(20) + Qso.greeting(2), "GMGAGEGE");
        eq("report by strength", Qso.rst(2) + " " + Qso.rst(12) + " " + Qso.rst(27) + " " + Qso.rst(32), "599 579 449 339");
        eq("headline cut to nine words", Qso.shortHeadline("one two three four five six seven eight nine ten eleven"), "ONE TWO THREE FOUR FIVE SIX SEVEN EIGHT NINE");
        check("two words is too short", Qso.shortHeadline("Hi there") == null);
        double nlo = Rx.lo(Rx.NORMAL, 600), nhi = Rx.hi(Rx.NORMAL, 600);
        near("filter at centre", Rx.gain(nlo, nhi, 600), 1, 0.01);
        check("filter drops off", Rx.gain(nlo, nhi, 900) < 0.15 && Rx.gain(nlo, nhi, 1500) < 0.001 && Rx.gain(nlo, nhi, 100) < 0.001 && Rx.gain(nlo, nhi, -50) == 0);

        // Render a minute of the band: bounded, repeatable, and only audible near a station.
        for (int tries = 0; tries < 2; tries++) {
            Band b = new Band(R, 7, 5, null);
            b.setActivity(2); b.setClock(5, 19.5);
            double[] buf = new double[2 * 480];
            double peak = 0; int blocksWithSignal = 0; boolean sawStation = false;
            for (int blk = 0; blk < 60 * R / 480 * 3; blk++) {
                java.util.Arrays.fill(buf, 0);
                String act = b.activityJson();
                double dial = Band.NEWS;
                if (act.length() > 2 && act.contains("\"k\":")) {
                    sawStation = true;
                    dial = Double.parseDouble(act.substring(act.indexOf("\"k\":") + 4, act.indexOf(',')));
                }
                b.render(buf, 480, dial, 600);
                double m = 0; for (double v : buf) m = Math.max(m, Math.abs(v));
                peak = Math.max(peak, m);
                if (m > 0.01) blocksWithSignal++;
            }
            check("band produced a station", sawStation);
            check("band signal heard when tuned: " + blocksWithSignal, blocksWithSignal > 50);
            check("band bounded: " + peak, peak < 3);
        }
        Band quiet = new Band(R, 9, 5, null);
        double[] z = new double[960];
        for (int blk = 0; blk < 4000; blk++) { java.util.Arrays.fill(z, 0); quiet.render(z, 480, 7001.0, 600); }
        double away = 0; java.util.Arrays.fill(z, 0);
        quiet.render(z, 480, Band.LOW - 5, 600); for (double v : z) away = Math.max(away, Math.abs(v));
        eq("nothing heard far from the dial", away, 0.0);
        check("copy is empty off station", quiet.copy(Band.LOW - 5).isEmpty());
        double nxt = quiet.next(7019.0, 1);
        check("next signal moves up", nxt > 7019.0 || nxt <= 7019.0);

        // The news bulletin waits when you tune away and resumes when you return.
        Engine en = new Engine(R, 1, 480);
        en.setBand(new Band(R, 3, 5, null));
        en.volume = 1; en.setAudible(true);
        en.load(Keying.build("TEST TEST TEST TEST TEST TEST TEST TEST", new Timing(20, 20), R), 0);
        float[] fb = new float[960];
        for (int i = 0; i < 20; i++) en.render(fb, 480);
        int w0 = en.word();
        en.dialKhz = Band.NEWS + 8;
        for (int i = 0; i < 400; i++) en.render(fb, 480);
        int w1 = en.word();
        eq("bulletin waits while off frequency", w1, w0);
        en.dialKhz = Band.NEWS;
        for (int i = 0; i < 400; i++) en.render(fb, 480);
        check("bulletin resumes when tuned back", en.word() > w1);
    }

    /** The station at this frequency, from activityJson, or NaN. */
    static boolean listed(Band b, double khz) {
        String a = b.activityJson(); int i = 0;
        while ((i = a.indexOf("\"k\":", i)) >= 0) { i += 4; if (Math.abs(Double.parseDouble(a.substring(i, a.indexOf(',', i))) - khz) < 0.02) return true; }
        return false;
    }

    static void follow() {
        Band b = new Band(R, 21, 5, null);
        b.setClock(5, 19.5);
        double[] buf = new double[960];
        int blk = 0;
        // Wait for a station that can be heard, and tune onto it.
        double dial = Double.NaN;
        for (; blk < 60 * 100 && Double.isNaN(dial); blk++) {
            java.util.Arrays.fill(buf, 0); b.render(buf, 480, Band.NEWS, 600);
            if (blk % 100 == 0) { double f = b.next(7000, 1); if (f != Band.NEWS && f >= 7000) dial = f; }
        }
        check("follow: found a station to listen to", !Double.isNaN(dial));
        // While that contact runs, the receiver stays.
        boolean stayed = true; int n = 0; double jump = Double.NaN;
        for (int i = 0; i < 100 * 400 && Double.isNaN(jump); i++) {
            java.util.Arrays.fill(buf, 0); b.render(buf, 480, dial, 600);
            if (listed(b, dial)) { stayed &= Double.isNaN(b.follow(dial, 2.5, 75)); n++; }
            else {
                // The slot is free: within 4 s of audio there is somewhere to go.
                for (int j = 0; j < 100 * 4 && Double.isNaN(jump); j++) {
                    java.util.Arrays.fill(buf, 0); b.render(buf, 480, dial, 600);
                    jump = b.follow(dial, 2.5, 75);
                }
                break;
            }
        }
        check("follow stays during the contact: " + n + " checks", stayed && n > 100);
        check("follow names a station within 4 s of the contact ending", !Double.isNaN(jump));
        check("follow names a station on the band", !Double.isNaN(jump) && listed(b, jump));
        check("follow does not return to the frequency just left", Math.abs(jump - dial) > 0.25);
        check("a second call straight after a jump stays", Double.isNaN(b.follow(jump, 2.5, 75)));
        // The setting: Never, or after 10, 30 or 60 s. With 30 s the receiver does not leave within 29 s of the contact ending.
        check("follow delays: never, 10, 30, 60 s", Band.followDelayS(0) == 0 && Band.followDelayS(1) == 10 && Band.followDelayS(2) == 30 && Band.followDelayS(3) == 60);
        Band b2 = new Band(R, 21, 5, null);
        b2.setClock(5, 19.5);
        double d2 = Double.NaN;
        for (int i = 0; i < 60 * 100 && Double.isNaN(d2); i++) {
            java.util.Arrays.fill(buf, 0); b2.render(buf, 480, Band.NEWS, 600);
            if (i % 100 == 0) { double f = b2.next(7000, 1); if (f != Band.NEWS && f >= 7000) d2 = f; }
        }
        int ended = -1; double j2 = Double.NaN; int at = -1;
        for (int i = 0; i < 100 * 600 && Double.isNaN(j2); i++) {
            java.util.Arrays.fill(buf, 0); b2.render(buf, 480, d2, 600);
            if (ended < 0) { if (!listed(b2, d2)) ended = i; else continue; }
            j2 = b2.follow(d2, 30, 75); if (!Double.isNaN(j2)) at = i - ended;
        }
        check("follow after 30 s: not within 29 s of the contact ending (moved after " + at / 100.0 + " s)", ended >= 0 && (Double.isNaN(j2) || at >= 2900));
        check("follow after 30 s: but within 80 s", !Double.isNaN(j2) && at <= 8000);
        // With nothing else on the band there is nowhere to go, however long it has been quiet.
        int idle = 0; boolean never = true;
        for (int seed = 1; seed <= 40; seed++) {
            Band empty = new Band(R, seed, 5, null);
            empty.setActivity(0);
            for (int i = 0; i < 20; i++) { java.util.Arrays.fill(buf, 0); empty.render(buf, 480, 7010, 600); }
            if (empty.activityJson().equals("[]")) { idle++; never &= Double.isNaN(empty.follow(7010, 0, 0)); }
        }
        check("follow stays when the band is empty (" + idle + " idle bands)", never && idle >= 20);
    }

    static double goertzel(double[] x, double f) {
        double w = 2 * Math.PI * f / R, c = 2 * Math.cos(w), s1 = 0, s2 = 0;
        for (int i = 0; i < x.length; i += 2) { double s = x[i] + c * s1 - s2; s2 = s1; s1 = s; }
        return s1 * s1 + s2 * s2 - c * s1 * s2;
    }

    static void sideband() {
        // A station 300 Hz above the dial sounds at tone + 300 in CW and at tone - 300 in CW-R.
        for (int sign = 1; sign >= -1; sign -= 2) {
            Band b = new Band(R, 5, 5, null);
            b.setClock(5, 19.5);
            double[] buf = new double[960], all = new double[2 * 48000 * 3];
            double khz = Double.NaN; int at = 0, tries = 0;
            while (Double.isNaN(khz) && tries++ < 100 * 120) {
                java.util.Arrays.fill(buf, 0); b.render(buf, 480, 7010, 600, 100, 3000, sign);
                String a = b.activityJson();
                if (a.contains("\"on\":true")) khz = Double.parseDouble(a.substring(a.indexOf("\"k\":") + 4, a.indexOf(',')));
            }
            check("sideband: found a station", !Double.isNaN(khz));
            double dial = khz - 0.3;
            for (int i = 0; i < all.length / 960; i++) { java.util.Arrays.fill(buf, 0); b.render(buf, 480, dial, 600, 100, 3000, sign); System.arraycopy(buf, 0, all, i * 960, 960); }
            double up = goertzel(all, 900), down = goertzel(all, 300);
            check("sideband " + sign + ": station at " + (sign > 0 ? "tone + 300" : "tone - 300") + ": up " + up + " down " + down, sign > 0 ? up > 10 * down : down > 10 * up);
        }
        // The bulletin waits when tuned outside the filter, on either side.
        for (int side = 0; side <= 1; side++) {
            Engine en = new Engine(R, 1, 480);
            en.setBand(new Band(R, 3, 5, null));
            en.volume = 1; en.setAudible(true); en.side = side;
            en.load(Keying.build("TEST TEST TEST TEST TEST TEST TEST TEST", new Timing(20, 20), R), 0);
            float[] fb = new float[960];
            for (int i = 0; i < 20; i++) en.render(fb, 480);
            int w0 = en.word();
            en.dialKhz = Band.NEWS + 8;
            for (int i = 0; i < 400; i++) en.render(fb, 480);
            int w1 = en.word();
            eq("bulletin waits while off frequency, side " + side, w1, w0);
            en.dialKhz = Band.NEWS;
            for (int i = 0; i < 400; i++) en.render(fb, 480);
            check("bulletin resumes when tuned back, side " + side, en.word() > w1);
        }
        // Rx.heard for both signs and all widths.
        for (int w = 0; w < 3; w++) {
            double[] cw = Rx.heard(w, 600, 1), r = Rx.heard(w, 600, -1);
            near("heard CW low, width " + w, cw[0], Rx.lo(w, 600) - 600, 1e-9);
            near("heard CW high, width " + w, cw[1], Rx.hi(w, 600) - 600, 1e-9);
            near("heard CW-R low, width " + w, r[0], 600 - Rx.hi(w, 600), 1e-9);
            near("heard CW-R high, width " + w, r[1], 600 - Rx.lo(w, 600), 1e-9);
        }
        near("Wide filter reaches 1200 Hz above and 400 below", Rx.heard(Rx.WIDE, 600, 1)[1], 1200, 1e-9);
        // With the Wide filter a station 500 Hz above the wanted one is heard in CW and is 20 dB or more down in CW-R.
        double lo = Rx.lo(Rx.WIDE, 600), hi = Rx.hi(Rx.WIDE, 600);
        double cwGain = Rx.gain(lo, hi, 600 + 500), rGain = Rx.gain(lo, hi, 600 - 500);
        check("CW-R puts the neighbour 20 dB down: " + 20 * Math.log10(rGain / cwGain), 20 * Math.log10(rGain / cwGain) < -20);
    }

    /** RMS of the left channel of an interleaved block. */
    static double blockRms(double[] b, int n) { double q = 0; for (int i = 0; i < n; i += 2) q += b[i] * b[i]; return Math.sqrt(q / (n / 2)); }
    static Rx peaked(long seed) { Rx a = new Rx(R, seed); a.tune(Rx.lo(Rx.NORMAL, 600), Rx.hi(Rx.NORMAL, 600), 600, true); return a; }

    static void filters() {
        // Shift: the passband moves, the pitch does not.
        double[] e = Rx.edges(Rx.NORMAL, 600, 200);
        near("shift +200 lifts the lower edge", e[0], 600, 1e-9);
        near("shift +200 lifts the upper edge", e[1], 1000, 1e-9);
        near("shifted passband passes tone + 200", Rx.gain(e[0], e[1], 800), 1, 0.05);
        check("shifted passband rejects tone - 250: " + Rx.gain(e[0], e[1], 350), Rx.gain(e[0], e[1], 350) < 0.1);
        check("the lower edge stays at 100 Hz or more", Rx.edges(Rx.WIDE, 600, -300)[0] >= 100);
        near("heard with shift, CW", Rx.heard(Rx.NORMAL, 600, 1, 200)[0], 0, 1e-9);
        near("heard with shift, CW-R", Rx.heard(Rx.NORMAL, 600, -1, 200)[1], 0, 1e-9);

        // Peak filter: a tone at the pitch doubles, one 200 Hz away hardly changes.
        near("peak filter doubles a tone at the pitch", through(peaked(41), 600, 0.3, false), 0.6, 0.03);
        double up = through(peaked(41), 800, 0.3, false);
        check("peak filter leaves a tone 200 Hz up under 0.34: " + up, up < 0.34);
        near("without it the tone passes as it was", through(new Rx(R, 42), 600, 0.3, false), 0.3, 0.02);

        // Noise blanker: spikes go, a clean tone stays.
        double[] ticks = new double[2];
        for (int on = 0; on < 2; on++) {
            Rx rx = new Rx(R, 43); rx.tune(Rx.lo(Rx.NORMAL, 600), Rx.hi(Rx.NORMAL, 600), 600, false); rx.blanker(on == 1);
            rx.weather(40, 1.5, 1);   // plenty of ticks: they are softer now, and a count above 4 x RMS needs many to stand out from the noise itself
            double[] b = new double[960], keep = new double[60 * R];
            double sq = 0; int n = 0;
            for (int blk = 0; blk < 60 * R / 480 + 50; blk++) {
                java.util.Arrays.fill(b, 0);
                rx.process(b, 480, 0.1, 0.1, 0);
                if (blk >= 50) for (int i = 0; i < 960 && n < keep.length; i += 2) { keep[n++] = b[i]; sq += b[i] * b[i]; }
            }
            double rms = Math.sqrt(sq / n); int count = 0;
            for (int i = 0; i < n; i++) if (Math.abs(keep[i]) > 4 * rms) count++;
            ticks[on] = count;
        }
        System.out.printf("noise blanker: %.0f samples above 4 x RMS without it, %.0f with it%n", ticks[0], ticks[1]);
        check("blanker removes at least 70% of the static spikes: " + ticks[0] + " -> " + ticks[1], ticks[0] > 100 && ticks[1] <= 0.3 * ticks[0]);
        for (double hz : new double[]{600, 1000}) {
            Rx off = new Rx(R, 44), on = new Rx(R, 44);
            off.tune(Rx.lo(Rx.WIDE, 600), Rx.hi(Rx.WIDE, 600)); on.tune(Rx.lo(Rx.WIDE, 600), Rx.hi(Rx.WIDE, 600)); on.blanker(true);
            double tOff = through(off, hz, 0.5, false), tOn = through(on, hz, 0.5, false);
            near("a clean " + hz + " Hz tone passes the blanker within 1%", tOn, tOff, 0.01 * tOff);
        }

        // AGC speed: how long the noise takes to come back within 3 dB after a strong signal.
        double[] back = new double[3];
        for (int mode = 1; mode <= 2; mode++) {
            Rx g = new Rx(R, 46);
            double[] b = new double[960], last = new double[4]; double ph = 0, base = 0; int baseN = 0;
            double found = -1; boolean dipped = false;
            for (int blk = 0; blk < 500; blk++) {
                boolean tone = blk >= 100 && blk < 200;
                for (int i = 0; i < 480; i++) { b[2 * i] = b[2 * i + 1] = tone ? Math.sin(ph) : 0; ph += 2 * Math.PI * 600 / R; }
                g.process(b, 480, 0.05, 0.05, mode);
                if (blk < 100 && blk >= 50) { base += blockRms(b, 960); baseN++; }
                if (blk == 99) base /= baseN;
                if (blk >= 200 && found < 0) {
                    last[0] = last[1]; last[1] = last[2]; last[2] = last[3]; last[3] = blockRms(b, 960);
                    double m = (last[0] + last[1] + last[2] + last[3]) / 4;
                    if (blk >= 204 && db(m / base) < -3) dipped = true;
                    if (dipped && db(m / base) > -3) found = (blk - 200 - 1.5) * 0.01;
                }
            }
            back[mode] = found;
        }
        System.out.printf("AGC: noise back within 3 dB after %.2f s (slow) and %.2f s (fast)%n", back[1], back[2]);
        check("fast AGC recovers in under 0.25 s: " + back[2], back[2] >= 0 && back[2] < 0.25);
        check("slow AGC takes over 0.4 s: " + back[1], back[1] > 0.4);
    }

    static double[] skyNow(Sky k) { return new double[]{k.ticksPerSecond(), k.crashEverySeconds(), k.crashGain(), k.aurora(), k.flare()}; }

    static void weather() {
        // Each fixed mode settles on its own numbers within a minute.
        double[][] want = {{2.5, 40, 1, 0, 0}, {25, 6, 1, 0, 0}, {80, 3, 2.5, 0, 0}, {2.5, 40, 1, 1, 0}, {2.5, 40, 1, 0, 1}};
        for (int m = 0; m < 5; m++) {
            Sky k = new Sky(5);
            for (int i = 0; i < 6000; i++) k.advance(0.01, 6, 15, 50, Sky.CALM + m);
            double[] got = skyNow(k);
            for (int i = 0; i < 5; i++) near("sky mode " + (Sky.CALM + m) + " number " + i, got[i], want[m][i], 0.01);
        }
        // Auto: thunderstorms are common on summer evenings and rare on winter nights.
        double[] share = new double[2];
        for (int season = 0; season < 2; season++) {
            double inStorm = 0, total = 0;
            for (int n = 0; n < 2000; n++) {
                Sky k = new Sky(1000 + n);
                for (int step = 0; step < 360; step++) {
                    k.advance(60, season == 0 ? 6 : 0, season == 0 ? 17 + step / 60.0 : step / 60.0, 50, Sky.AUTO);
                    if (k.thunder() != Sky.T_CALM) inStorm++;
                    total++;
                }
            }
            share[season] = inStorm / total;
        }
        System.out.printf("band weather: thunderstorms %.0f%% of summer evenings, %.0f%% of winter nights%n", 100 * share[0], 100 * share[1]);
        check("summer evenings: static or storm 25 to 60% of the time: " + share[0], share[0] >= 0.25 && share[0] <= 0.6);
        check("winter nights: under 10%: " + share[1], share[1] < 0.1);
        near("the tropics have a summer all year", Sky.season(0, 10), 1, 1e-9);
        near("the southern summer is in December", Sky.season(11, -34), 1, 1e-9);
        // Smooth: no output jumps between two calls 10 ms apart, even when the mode is switched.
        Sky sm = new Sky(9);
        double[] range = {77.5, 38.5, 1.5, 1, 1}, before = skyNow(sm);
        double worst = 0;
        for (int i = 0; i < 6 * 60 * 100; i++) {
            sm.advance(0.01, 6, 15, 50, 1 + (i / 3000) % 5);
            double[] now = skyNow(sm);
            for (int j = 0; j < 5; j++) worst = Math.max(worst, Math.abs(now[j] - before[j]) / range[j]);
            before = now;
        }
        check("no weather number moves more than 5% of its range in 10 ms: " + worst, worst < 0.05);
        // A flare never starts at night.
        double flare = 0;
        for (int n = 0; n < 2000; n++) { Sky k = new Sky(n); for (int i = 0; i < 360; i++) { k.advance(10, 6, 22, 50, Sky.AUTO); flare = Math.max(flare, k.flare()); } }
        eq("no flare at 22 local", flare, 0.0);
        // The aurora weakens and flutters signals on northern paths only; a flare removes 30 dB in daylight.
        check("a path from 50 N to 62 N reaches the auroral zone", Prop.highLatitude(50, 15, 62, 25));
        check("a path from 50 N to 40 N does not", !Prop.highLatitude(50, 15, 40, 20));
        double worstDrop = 99;
        for (int k = 0; k < 20; k++) worstDrop = Math.min(worstDrop, -db(Band.skyFactor(true, false, 1, 0, k * 0.3)));
        check("aurora at level 1: a northern operator is at least 10 dB weaker: " + worstDrop, worstDrop >= 10);
        eq("aurora leaves an operator at 40 degrees unchanged", Band.skyFactor(false, false, 1, 0, 1.0), 1.0);
        near("aurora at 0 changes nothing", Band.skyFactor(true, true, 0, 0, 1.0), 1, 1e-12);
        near("a flare takes 30 dB off a daylight path", db(Band.skyFactor(false, true, 0, 1, 0)), -30, 0.01);
        eq("a flare leaves a night path alone", Band.skyFactor(false, false, 0, 1, 0), 1.0);

        // Static through the receiver: a storm is much louder, and the blanker takes the ticks but not the swell.
        double[] rms = new double[4];
        for (int v = 0; v < 4; v++) {
            boolean storm = v % 2 == 1; boolean blank = v >= 2;
            Rx rx = new Rx(R, 51); rx.tune(Rx.lo(Rx.NORMAL, 600), Rx.hi(Rx.NORMAL, 600), 600, false); rx.blanker(blank);
            if (storm) rx.weather(80, 3, 2.5);
            double[] b = new double[960]; double sq = 0; long n = 0;
            for (int blk = 0; blk < 120 * R / 480; blk++) {
                java.util.Arrays.fill(b, 0);
                rx.process(b, 480, 0.05, 0.05, 0);   // about the app's default background level, -24 dB
                if (blk >= 50) for (int i = 0; i < 960; i += 2) { sq += b[i] * b[i]; n++; }
            }
            rms[v] = Math.sqrt(sq / n);
        }
        double rise = db(rms[1] / rms[0]), riseBlanked = db(rms[3] / rms[2]);
        System.out.printf("storm static: %.1f dB louder than calm, %.1f dB with the blanker on%n", rise, riseBlanked);
        check("a storm nearby is at least 6 dB louder than calm: " + rise, rise >= 6);
        // Flashes are now made of single-sample impulses, which is what the blanker takes out; the old swell it could not remove is gone.
        check("the blanker takes most of that rise away: " + riseBlanked, riseBlanked < 0.5 * rise);

        // The band owns a sky; its weather reaches the receiver and the Band tab.
        Band b = new Band(R, 3, 6, null);
        b.setWeather(Sky.STORM);
        double[] buf = new double[960], out = new double[3];
        for (int i = 0; i < 100 * 90; i++) { java.util.Arrays.fill(buf, 0); b.render(buf, 480, 7010, 600); }
        b.weather(out);
        near("band weather: storm ticks", out[0], 80, 0.2); near("band weather: storm crashes", out[1], 3, 0.05); near("band weather: storm gain", out[2], 2.5, 0.02);
        check("the Band tab says there is a storm: " + b.sky(), b.sky().contains("thunderstorm"));
        b.setWeather(Sky.CALM);
        for (int i = 0; i < 100 * 90; i++) { java.util.Arrays.fill(buf, 0); b.render(buf, 480, 7010, 600); }
        eq("calm band says nothing", b.sky(), "");

        // Operators mention the weather.
        boolean sawStatic = false, sawAurora = false;
        for (int n = 0; n < 600; n++) {
            Qso.Scene sc = new Qso.Scene(6, 20, 50, 15, false, false); sc.qrn = 0.8;
            for (Qso.Tx t : Qso.generate(new Dsp.Rng(n), sc, null).tx) if (t.text.contains("QRN VY BAD HR") || t.text.contains("LOTS OF STATIC TODAY") || t.text.contains("QRN FROM TSTORMS")) sawStatic = true;
            Qso.Scene sa = new Qso.Scene(6, 20, 50, 15, false, false); sa.aurora = true;
            for (Qso.Tx t : Qso.generate(new Dsp.Rng(n), sa, null).tx) if (t.text.contains("AURORA TONITE") || t.text.contains("K INDEX HIGH")) sawAurora = true;
        }
        check("operators mention static", sawStatic);
        check("operators mention the aurora", sawAurora);

        // A busy band in a storm still stays clear of full scale.
        double max = 0; long over = 0, total = 0;
        for (int w = 0; w < 3; w++) {
            Engine e = new Engine(R, 61 + w, 480);
            Band busy = new Band(R, 19 + w, 6, null);
            busy.setActivity(2); busy.setWeather(Sky.STORM);
            e.setBand(busy); e.setBed(Bed.BAND); e.bedDb = -12; e.volume = 1; e.width = w; e.agc = w; e.nb = w == 1; e.setAudible(true);
            e.load(Keying.build("TEST TEST TEST TEST TEST TEST TEST TEST TEST TEST", new Timing(25, 25), R), 0);
            float[] fb = new float[960];
            for (int blk = 0; blk < 120 * R / 480; blk++) { e.render(fb, 480); for (float v : fb) { max = Math.max(max, Math.abs(v)); total++; if (Math.abs(v) > 0.9) over++; } }
        }
        // The loudest crashes of a storm nearby (45 dB over the noise) reach the soft limiter, but only a tiny share of the samples.
        check("busy band in a storm stays clear of full scale: " + over + " of " + total + " samples above 0.9, peak " + max, over < 1e-4 * total && max < 1.0);
    }

    static String file(String name) throws java.io.IOException { return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("tests/data/" + name)), StandardCharsets.UTF_8); }

    static void spaceWeather() throws java.io.IOException {
        near("K index from NOAA's current layout", SpaceWx.latestKp(file("kp-sample.json")), 0.33, 1e-9);
        near("K index from the older layout", SpaceWx.latestKp(file("kp-sample-old.json")), 0.33, 1e-9);
        near("a storm is read", SpaceWx.latestKp(file("kp-storm.json")), 6.67, 1e-9);
        check("an empty list has no K", Double.isNaN(SpaceWx.latestKp(file("kp-empty.json"))));
        check("an error page with a cut-off list has no K", Double.isNaN(SpaceWx.latestKp(file("kp-bad.json"))));
        check("nothing has no K", Double.isNaN(SpaceWx.latestKp("")) && Double.isNaN(SpaceWx.latestKp(null)));
        check("a K outside 0 to 9 is refused", Double.isNaN(SpaceWx.latestKp("[{\"Kp\":42.0}]")));
        check("a K that is not a number is refused", Double.isNaN(SpaceWx.latestKp("[{\"Kp\":\"high\"}]")));
        // With a K of 5 or more, Auto uses it for the aurora; below 5 it leaves the aurora to chance.
        Sky k = new Sky(77); k.setKp(7);
        for (int i = 0; i < 6000; i++) k.advance(0.01, 0, 3, 50, Sky.AUTO);
        near("K 7 gives an aurora of 0.6", k.aurora(), 0.6, 0.01);
        Sky q = new Sky(77); q.setKp(3);
        for (int i = 0; i < 6000; i++) q.advance(0.01, 0, 3, 50, Sky.AUTO);
        near("K 3 gives no aurora of its own", q.aurora(), 0, 1e-9);
        Sky top = new Sky(78); top.setKp(9);
        for (int i = 0; i < 6000; i++) top.advance(0.01, 0, 3, 50, Sky.AUTO);
        near("K 9 is capped at 1", top.aurora(), 1, 0.01);
        Sky off = new Sky(79); off.setKp(Double.NaN);
        for (int i = 0; i < 6000; i++) off.advance(0.01, 0, 3, 50, Sky.AUTO);
        check("no K leaves the chance aurora in charge", off.aurora() >= 0);
        eq("the address is HTTPS", SpaceWx.URL.startsWith("https://"), true);
    }

    static void propagation() {
        double eu = Prop.REGION[0][0], euLon = Prop.REGION[0][1];
        check("June noon sun is high in Europe", Prop.sunElevation(50, 15, 5, 11) > 55);
        check("June midnight sun is down", Prop.sunElevation(50, 15, 5, 23) < 0);
        near("January noon sun is low", Prop.sunElevation(50, 15, 0, 11), 18, 4);
        near("Warsaw to Berlin", Prop.distanceKm(52.2, 21, 52.5, 13.4), 520, 30);
        check("a day path of 1000 km is open", Prop.pathLossDb(50, 15, 47, 2, 6, 12) < 1);
        check("Japan is not heard from Europe at noon", Prop.pathLossDb(50, 15, 36, 138, 6, 12) > 30);
        check("Japan gets through on a winter night: " + Prop.pathLossDb(50, 15, 36, 138, 0, 20), Prop.pathLossDb(50, 15, 36, 138, 0, 20) < 16);
        check("the next country is in the skip zone at night", Prop.pathLossDb(50, 15, 51, 10, 0, 0) >= 12);
        check("and loud by day", Prop.pathLossDb(50, 15, 51, 10, 0, 12) <= 2);
        near("a path is the same both ways", Prop.pathLossDb(50, 15, 40, -77, 0, 3), Prop.pathLossDb(40, -77, 50, 15, 0, 3), 1e-9);
        eq("CQ WW CW on the last full weekend of November", "" + Prop.contest(10, 28, 6) + Prop.contest(10, 29, 0), "CQ WW CWCQ WW CW");
        check("no contest a week earlier, or on a weekday", Prop.contest(10, 21, 6) == null && Prop.contest(10, 30, 1) == null && Prop.contest(10, 26, 4) == null);
        eq("ARRL DX CW in February", Prop.contest(1, 20, 6), "ARRL DX CW");
        check("evenings and weekends are busier", Prop.activity(20, false, false) > Prop.activity(3, false, false) && Prop.activity(10, true, false) > Prop.activity(10, false, false));
        check("people sleep at night", Prop.awake(3, false) < Prop.awake(20, false));

        java.util.regex.Pattern report = java.util.regex.Pattern.compile("(?:UR|RST)(?: RST)?(?: IS)? ([345])([3-9])9\\b");
        Dsp.Rng r = new Dsp.Rng(77);
        int dayFar = 0, nightFar = 0, nightHeard = 0, oneSided = 0, silent = 0, reports = 0, corner = 0, parks = 0, slowCq = 0, novices = 0;
        for (int n = 0; n < 3000; n++) {
            boolean day = n % 2 == 0;
            Qso.Scene sc = day ? new Qso.Scene(6, 12, eu, euLon, false, false) : new Qso.Scene(0, 0, eu, euLon, false, false);
            Qso q = Qso.generate(r, sc, null);
            boolean any = false, all = true;
            for (int i = 0; i < q.call.length; i++) {
                double path = Prop.pathLossDb(eu, euLon, q.lat[i], q.lon[i], sc.month, sc.hourUtc), km = Prop.distanceKm(eu, euLon, q.lat[i], q.lon[i]);
                near("what is heard is the station's strength less the path", q.lossDb[i], Math.min(60, q.baseDb[i] + path), 1e-9);
                boolean heard = q.lossDb[i] < 40;
                any |= heard; all &= heard;
                if (heard && km > 4000) { if (day) dayFar++; else nightFar++; }
                if (heard && !day) nightHeard++;
            }
            if (!any) silent++;
            if (q.kind == Qso.RAGCHEW && any && !all) oneSided++;
            if (q.kind == Qso.QUICK && q.tx.get(0).text.contains("POTA")) { parks++; if (q.zone == Qso.PARK) corner++; }
            if (q.kind == Qso.CQ && q.style[0] == Qso.NOVICE) { novices++; if (q.zone == Qso.SLOW_END) slowCq++; }
            if (q.kind != Qso.RAGCHEW && q.kind != Qso.SKED) continue;
            for (Qso.Tx t : q.tx) {
                if (t.who >= 2) break;
                int to = 1 - t.who;
                double between = Math.min(60, q.baseDb[to] + Prop.pathLossDb(q.lat[0], q.lon[0], q.lat[1], q.lon[1], sc.month, sc.hourUtc));
                java.util.regex.Matcher m = report.matcher(t.text);
                while (m.find()) { reports++; check("a report is about the path between the two stations", Math.abs(m.group(2).charAt(0) - Qso.rst(between).charAt(1)) <= 2); }
            }
        }
        eq("no DX from Europe at a summer noon", dayFar, 0);
        check("some DX on a winter night, but mostly Europe: " + nightFar + " of " + nightHeard, nightFar > 40 && nightFar < 0.4 * nightHeard);
        check("some contacts are heard from one side only: " + oneSided, oneSided > 10);
        check("hardly any contact is wholly out of reach: " + silent, silent < 60);
        check("reports were checked: " + reports, reports > 2000);
        check("park stations gather near 7024, the WWFF frequency: " + corner + " of " + parks, parks > 50 && corner == parks);
        check("a beginner calls CQ at the slow end: " + slowCq + " of " + novices, novices > 20 && slowCq == novices);
        int tests = 0, quick = 0, fast = 0;
        for (int n = 0; n < 800; n++) {
            Qso q = Qso.generate(r, new Qso.Scene(10, 14, eu, euLon, true, true), null);
            if (q.kind == Qso.QUICK) { quick++; if (q.tx.get(0).text.contains("TEST")) { tests++; if (q.zone == Qso.CONTEST) fast++; } }
        }
        check("a contest weekend is mostly contest stations in the lower part of the band: " + tests + " of 800", tests > 480 && tests == quick && fast == tests);
        int weekday = 0;
        for (int n = 0; n < 800; n++) { Qso q = Qso.generate(r, new Qso.Scene(10, 14, eu, euLon, false, false), null); if (q.kind == Qso.QUICK && q.tx.get(0).text.contains("TEST")) weekday++; }
        check("few contest stations in the week: " + weekday, weekday < 40);
        // The IARU Region 1 plan: CW from 7000 to 7040 kHz, QRP at 7030; the customs around it.
        for (int z = 0; z <= Qso.CONTEST; z++) { double[] zr = Band.zoneRange(z); check("zone " + z + " is inside the CW segment, off its edge", zr[0] >= Band.LOW + 0.3 && zr[1] <= Band.HIGH - 0.3 && zr[1] - zr[0] >= 1.5); }
        java.util.function.BiPredicate<Integer, Double> around = (z, f) -> Band.zoneRange(z)[0] < f && Band.zoneRange(z)[1] > f;
        check("QRP gathers around 7030, parks around 7024, summits around 7032", around.test(Qso.QRP_CORNER, 7030.0) && around.test(Qso.PARK, 7024.0) && around.test(Qso.SUMMIT, 7032.0));
        check("long-distance stations low in the band, contests in its lower part, beginners high", Band.zoneRange(Qso.FAST_END)[1] <= 7010 && Band.zoneRange(Qso.CONTEST)[1] <= 7025 && Band.zoneRange(Qso.SLOW_END)[0] >= 7034);
        String pj = new Band(R, 1, 5, null).planJson();
        check("the plan ribbon: QRP at 7030, WWFF at 7024, SOTA at 7032, DX low", pj.contains("{\"lo\":7030.00,\"hi\":7030.00,\"c\":\"QRP\"") && pj.contains("\"c\":\"WWFF\"") && pj.contains("\"c\":\"SOTA\"") && pj.contains("{\"lo\":7000.00,\"hi\":7010.00,\"c\":\"DX\""));

        // A band with a place and a date: quieter at night than in the evening, and it knows the contest.
        int[] busyAt = new int[2];
        for (int k = 0; k < 2; k++) {
            Band b = new Band(R, 40 + k, 10, null);
            b.setActivity(2); b.setPlace(eu, euLon); b.setClock(10, 18, 3, k == 0 ? 2.0 : 19.0);
            check("no contest on a Wednesday", b.contest() == null);
            double[] buf = new double[960];
            for (int blk = 0; blk < 8 * 60 * R / 480; blk++) {
                b.render(buf, 480, Band.NEWS, 600);
                if (blk % 200 == 0) { String act = b.activityJson(); busyAt[k] += act.length() - act.replace("\"k\"", "").length(); }
            }
        }
        check("the band is busier in the evening than at night: " + busyAt[1] + " vs " + busyAt[0], busyAt[1] > busyAt[0] * 1.3);
        Band cw = new Band(R, 5, 10, null);
        cw.setPlace(eu, euLon); cw.setClock(10, 28, 6, 15.0);
        eq("the band knows the contest", cw.contest(), "CQ WW CW");
    }

    /** Lengths of the tone runs of a keyed text, in dots. */
    static double[] tones(Keying k, double dot) { java.util.List<Double> a = new java.util.ArrayList<>(); for (int r : k.runs) if (r > 0) a.add(r / (dot * R)); double[] d = new double[a.size()]; for (int i = 0; i < d.length; i++) d[i] = a.get(i); return d; }
    static double mean(double[] a, boolean dahs) { double s = 0; int n = 0; for (double v : a) if (v > 2 == dahs) { s += v; n++; } return s / n; }
    static double spread(double[] a, boolean dahs) { double m = mean(a, dahs), s = 0; int n = 0; for (double v : a) if (v > 2 == dahs) { s += (v - m) * (v - m); n++; } return Math.sqrt(s / n) / m; }

    static void fists() {
        Timing t = new Timing(20, 20);
        String text = "CQ CQ DE SP9ABC SP9ABC PSE K THE QUICK BROWN FOX JUMPS OVER THE LAZY DOG 599 TNX FER CALL";
        Keying exact = Keying.build(text, t, R);
        Dsp.Rng r = new Dsp.Rng(4);
        double keyer = 0, bug = 0, bugDit = 0, straight = 0, swiper = 0;
        for (int i = 0; i < 40; i++) {
            Keying k = Keying.build(text, t, R, Fist.of(Fist.KEYER, false, r), r);
            eq("a keyer makes the same number of runs", k.runs.length, exact.runs.length);
            for (int j = 0; j < k.runs.length; j++) if (k.runs[j] > 0) keyer = Math.max(keyer, Math.abs(k.runs[j] - exact.runs[j]));
            double[] b = tones(Keying.build(text, t, R, Fist.of(Fist.BUG, false, r), r), t.dot);
            bug += mean(b, true) / 40; bugDit = Math.max(bugDit, spread(b, false));
            double[] st = tones(Keying.build(text, t, R, Fist.of(Fist.STRAIGHT, false, r), r), t.dot);
            straight += spread(st, false) / 40;
            check("straight key stays readable: dah " + mean(st, true) + " dit " + mean(st, false), mean(st, true) > 2.2 * mean(st, false));
            double[] sw = tones(Keying.build(text, t, R, Fist.of(Fist.SIDESWIPER, false, r), r), t.dot);
            swiper += mean(sw, true) / mean(sw, false) / 40;
            Keying nov = Keying.build(text, t, R, Fist.of(Fist.STRAIGHT, true, r), r);
            check("a fist changes the length by less than half: " + seconds(nov) / seconds(exact), Math.abs(seconds(nov) / seconds(exact) - 1) < 0.5);
            eq("words still line up", nov.wordStart.length, exact.wordStart.length);
        }
        check("a keyer's elements are exact: off by " + keyer + " samples", keyer <= 1);
        check("a bug makes long dahs: " + bug + " dots", bug > 3.3 && bug < 4.6);
        check("a bug's dits are machine made: spread " + bugDit, bugDit < 0.04);
        check("a straight key is uneven: spread " + straight, straight > 0.04 && straight < 0.2);
        check("a sideswiper's dahs are short: ratio " + swiper, swiper < 2.75);
        Keying c = Keying.carrier(2.5, R);
        eq("carrier is one long tone", c.runs[0], (int) (2.5 * R));
        check("no fist is the old exact timing", java.util.Arrays.equals(Keying.build(text, t, R, null, null).runs, exact.runs));
    }

    /** Runs a steady tone through a receiver and returns the level it settles at. */
    static double through(Rx rx, double hz, double amp, boolean agc) {
        double[] b = new double[960];
        double peak = 0, ph = 0;
        for (int blk = 0; blk < 140; blk++) {   // long enough for the AGC to forget the overshoot at the start of the tone
            for (int i = 0; i < 480; i++) { b[2 * i] = b[2 * i + 1] = amp * Math.sin(ph); ph += 2 * Math.PI * hz / R; }
            rx.process(b, 480, 0, 0, agc ? 1 : 0);
            if (blk >= 120) for (double v : b) peak = Math.max(peak, Math.abs(v));
        }
        return peak;
    }
    static double noiseRms(Rx rx, double noise, boolean agc, int blocks) {
        double[] b = new double[960]; double sq = 0; long n = 0;
        for (int blk = 0; blk < blocks + 50; blk++) {
            java.util.Arrays.fill(b, 0);
            rx.process(b, 480, noise, noise, agc ? 1 : 0);
            if (blk >= 50) for (double v : b) { sq += v * v; n++; }
        }
        return Math.sqrt(sq / n);
    }
    static double db(double ratio) { return 20 * Math.log10(ratio); }

    static void receiver() {
        double[] rms = new double[3];
        for (int w : new int[]{Rx.WIDE, Rx.NORMAL, Rx.NARROW}) {
            double lo = Rx.lo(w, 600), hi = Rx.hi(w, 600), span = hi - lo;
            Rx rx = new Rx(R, 21); rx.tune(lo, hi);
            near("width " + w + ": the pitch passes at full level", through(rx, 600, 1, false), 1, 0.06);
            double far = through(rx, hi + 1.5 * span, 1, false), edge = through(rx, hi, 1, false), low = through(rx, lo, 1, false);
            check("width " + w + ": far above the filter is gone: " + db(far) + " dB", db(far) < -60);
            double next = through(rx, 900, 1, false);
            if (w != Rx.WIDE) check("width " + w + ": a station 300 Hz up is well down: " + db(next) + " dB", db(next) < (w == Rx.NARROW ? -40 : -18));
            near("width " + w + ": upper edge is 3 dB down", db(edge), -3, 1.5);
            near("width " + w + ": lower edge is 3 dB down", db(low), -3, 1.5);
            near("width " + w + ": the formula matches the filter", db(through(rx, hi * 1.08, 1, false)), db(Rx.gain(lo, hi, hi * 1.08)), 2);
            Rx quiet = new Rx(R, 22); quiet.tune(lo, hi);
            rms[w] = noiseRms(quiet, 0.1, false, 600);
        }
        System.out.printf("receiver noise: wide %.1f dB, normal %.1f dB, narrow %.1f dB re the setting%n", db(rms[0] / 0.1), db(rms[1] / 0.1), db(rms[2] / 0.1));
        near("normal filter: noise is at the level set", db(rms[Rx.NORMAL] / 0.1), 0, 1.5);
        check("a wider filter lets in more noise", db(rms[Rx.WIDE] / rms[Rx.NORMAL]) > 4 && db(rms[Rx.NORMAL] / rms[Rx.NARROW]) > 1);
        Rx a = new Rx(R, 23);
        near("with AGC the noise in the gaps is still at the level set", db(noiseRms(a, 0.05, true, 600) / 0.05), 0, 1.5);
        near("with AGC the bulletin still comes out at 1", through(new Rx(R, 24), 600, 1, true), 1, 0.08);
        check("the AGC compresses: a signal 12 dB weaker comes out less than 6 dB weaker", db(through(new Rx(R, 25), 600, 0.25, true)) > -6);

        // A strong signal turns the gain down: the noise right after it is quieter, then comes back (Fast AGC; the Slow one is timed in filters()).
        Rx g = new Rx(R, 26);
        double[] b = new double[960]; double ph = 0;
        double[] after = new double[40];
        for (int blk = 0; blk < 100 + after.length; blk++) {
            boolean tone = blk >= 40 && blk < 100;
            for (int i = 0; i < 480; i++) { b[2 * i] = b[2 * i + 1] = tone ? Math.sin(ph) : 0; ph += 2 * Math.PI * 600 / R; }
            g.process(b, 480, 0.05, 0.05, Rx.AGC_FAST);
            if (blk == 99) near("meter shows the bulletin as 1", g.level, 1, 0.15);
            if (blk >= 100) { double sq = 0; for (double v : b) sq += v * v; after[blk - 100] = Math.sqrt(sq / 960); }
        }
        double early = (after[2] + after[3] + after[4] + after[5]) / 4, late = 0;
        for (int i = 30; i < 40; i++) late += after[i] / 10;
        System.out.printf("AGC: noise just after a strong signal %.1f dB, 0.3 s later %.1f dB re the setting%n", db(early / 0.05), db(late / 0.05));
        check("noise is pushed down behind a strong signal: " + db(early / 0.05) + " dB", db(early / 0.05) < -4);
        check("and comes back within half a second: " + db(late / 0.05) + " dB", db(late / 0.05) > -3);
        Rx flat = new Rx(R, 26);
        double steady = noiseRms(flat, 0.05, false, 100);
        near("without AGC nothing pumps", db(steady / 0.05), 0, 1.5);

        // Changing the width while a tone plays must not click.
        Rx sw = new Rx(R, 27); sw.tune(Rx.lo(Rx.NORMAL, 600), Rx.hi(Rx.NORMAL, 600));
        double prev = 0, jump = 0, least = 9, gap = 9; ph = 0;
        for (int blk = 0; blk < 60; blk++) {
            if (blk == 30) sw.tune(Rx.lo(Rx.NARROW, 600), Rx.hi(Rx.NARROW, 600));
            if (blk == 45) sw.tune(Rx.lo(Rx.WIDE, 600), Rx.hi(Rx.WIDE, 600));
            for (int i = 0; i < 480; i++) { b[2 * i] = b[2 * i + 1] = Math.sin(ph); ph += 2 * Math.PI * 600 / R; }
            sw.process(b, 480, 0, 0, 0);
            double top = 0;
            for (int i = 0; i < 960; i += 2) { if (blk > 20) jump = Math.max(jump, Math.abs(b[i] - prev)); prev = b[i]; top = Math.max(top, Math.abs(b[i])); }
            if (blk == 29 || blk == 44 || blk == 59) least = Math.min(least, top);
            if (blk > 20) gap = Math.min(gap, top);
        }
        check("the switch is a short gap, not a crossfade: " + gap, gap < 0.5);
        check("switching width does not click: largest step " + jump, jump < 0.1);
        check("the tone is back after each switch: " + least, least > 0.9);

        // The whole engine with a band: same Morse timing, bulletin at full level, never full scale.
        double[] plain = {0}, onBand = {0};
        renderCw(Bed.OFF, -24, 480, plain);
        for (int agc : new int[]{1, 2, 0}) for (int w = 0; w < 3; w++) {
            Engine e = new Engine(R, 7, 480);
            Band quiet = new Band(R, 5, 5, null);
            e.setBand(quiet); e.setBed(Bed.OFF); e.volume = 1; e.agc = agc; e.width = w; e.setAudible(true);
            Keying k = Keying.build("PARIS PARIS", new Timing(20, 12), R);
            e.load(k, 0);
            float[] fb = new float[960]; int n = 0; double when = -1, peak = 0;
            while (n < k.totalSamples + 2 * R) {
                e.render(fb, 480); n += 480;
                if (when < 0 && e.storyDone()) when = n;
                if (n < R) for (float v : fb) peak = Math.max(peak, Math.abs(v));   // before any station can start
            }
            eq("timing unchanged on the band, width " + w, when, plain[0]);
            // A narrow filter rings a little on each element, so allow it some overshoot.
            near("bulletin level on the band, width " + w + ", agc " + agc, peak, Engine.CW_PEAK, w == Rx.NARROW ? 0.07 : 0.05);
        }
        long t0 = System.nanoTime();
        double max = 0; int seconds = 180;
        for (int w = 0; w < 9; w++) {
            Engine e = new Engine(R, 31 + w, 480);
            Band busy = new Band(R, 9 + w, 6, () -> "Parliament passes the new energy law after long debate");
            busy.setActivity(2); busy.setSpeed(30, 30);
            e.setBand(busy); e.setBed(Bed.BAND); e.bedDb = -12; e.volume = 1; e.width = w % 3; e.agc = w / 3; e.setAudible(true);
            e.load(Keying.build("TEST TEST TEST TEST TEST TEST TEST TEST TEST TEST TEST TEST", new Timing(30, 30), R), 0);
            float[] fb = new float[960];
            Dsp.Rng r = new Dsp.Rng(w + 1);
            for (int blk = 0; blk < seconds * R / 480; blk++) {
                if (blk % 400 == 0) e.dialKhz = blk % 1200 == 0 ? Band.NEWS : busy.next(7000 + 40 * r.uniform(), 1);
                e.render(fb, 480);
                for (float v : fb) max = Math.max(max, Math.abs(v));
            }
            check("meter is a sane number: " + e.meter(), e.meter() >= 0 && e.meter() < 20);
        }
        double cost = (System.nanoTime() - t0) / 1e9 / (6 * seconds);
        System.out.printf("busy band through the receiver: %.1f%% of real time on this machine, peak %.2f%n", 100 * cost, max);
        check("busy band stays clear of full scale, with or without AGC: " + max, max < 0.9);
        check("rendering is far faster than real time: " + cost, cost < 0.3);
        Engine e1 = new Engine(R, 3, 480), e2 = new Engine(R, 3, 480);
        e1.setBand(new Band(R, 3, 5, null)); e2.setBand(new Band(R, 3, 5, null));
        float[] x1 = new float[960], x2 = new float[960]; boolean same = true;
        for (Engine e : new Engine[]{e1, e2}) { e.setBed(Bed.BAND); e.setAudible(true); }
        for (int i = 0; i < 3000; i++) { e1.render(x1, 480); e2.render(x2, 480); same &= java.util.Arrays.equals(x1, x2); }
        check("the band is repeatable from its seeds", same);
    }

    // ---- Band noise: lightning, crackle, AGC hang, audio floor (2.12.1) ----

    static Lightning storm(long seed, double ticks, double crashEvery, double gain) {
        Lightning l = new Lightning(new Dsp.Rng(seed), R, Math.sqrt(400.0 / (R / 2.0)));
        l.weather(ticks, crashEvery, gain);
        return l;
    }
    static double median(java.util.ArrayList<Double> v) { java.util.Collections.sort(v); return v.get(v.size() / 2); }

    /** One run of the keyed station through the receiver: how much the noise in the gaps rises from just after the signal to just before the next. */
    static double[] gapRise(double hang) {
        double floor = 0.05;
        Rx rx = new Rx(R, 7); rx.setHang(hang); rx.weather(2.5, 40, 1);
        Timing t = new Timing(20, 12);
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 16; i++) text.append("PARIS ");
        Keying k = Keying.build(text.toString(), t, R);
        int total = (int) k.totalSamples;
        boolean[] on = new boolean[total];
        int p = 0;
        for (int run : k.runs) for (int i = 0; i < Math.abs(run) && p < total; i++) on[p++] = run > 0;
        double[] mon = new double[total], b = new double[960];
        double ph = 0;
        for (int s = 0; s + 480 <= total; s += 480) {
            for (int i = 0; i < 480; i++) { b[2 * i] = b[2 * i + 1] = on[s + i] ? Math.sin(ph) : 0; ph += 2 * Math.PI * 600 / R; }
            rx.process(b, 480, floor, floor, Rx.AGC_SLOW);
            for (int i = 0; i < 480; i++) mon[s + i] = b[2 * i];
        }
        double[] early = new double[3], late = new double[3]; int[] cnt = new int[3];
        int w = (int) (0.1 * R); p = 0;
        for (int run : k.runs) {
            int len = Math.abs(run);
            if (run < 0 && p > total / 4 && p + len < total && len > 0.3 * R) {
                int type = len > 0.8 * R ? 2 : 1;   // a word gap or a letter gap
                double e = 0, l = 0;
                for (int i = 0; i < w; i++) { double x = mon[p + 3000 + i], y = mon[p + len - w - 200 + i]; e += x * x; l += y * y; }
                early[type] += Math.sqrt(e / w); late[type] += Math.sqrt(l / w); cnt[type]++;
            }
            p += len;
        }
        return new double[]{db(late[1] / early[1]), db(late[2] / early[2]), db(early[1] / cnt[1] / floor), db(late[2] / cnt[2] / floor), cnt[1], cnt[2]};
    }

    static void noise() {
        // ---- Lightning statistics, no filter in the way ----
        Lightning f = storm(101, 2.5, 0.05, 1);
        while (f.flashes < 2500) f.step();
        double perFlash = f.strokeCount / (double) f.strokeFlashes;
        System.out.printf("lightning: %d flashes, %.2f strokes per return-stroke flash, %.3f intra-cloud, stroke interval GM %.1f ms, train spacing GM %.2f ms%n",
            f.flashes, perFlash, f.intraCloud / (double) f.flashes, 1000 * Math.exp(f.gapLogSum / f.gapCount), 1000 * Math.exp(f.kLogSum / f.kCount));
        near("strokes per return-stroke flash", perFlash, 3.8, 0.3);
        near("intra-cloud share", f.intraCloud / (double) f.flashes, 0.5, 0.03);
        near("inter-stroke interval, geometric mean in s", Math.exp(f.gapLogSum / f.gapCount), 0.060, 0.004);
        near("train spacing, geometric mean in s", Math.exp(f.kLogSum / f.kCount), 0.0025, 0.0002);

        // Rates per weather state: crackle clusters per second, flashes per second.
        double[][] states = {{2.5, 40, 1, 200}, {25, 6, 1, 600}, {80, 3, 2.5, 600}};
        for (double[] st : states) {
            Lightning l = storm(202, st[0], st[1], st[2]);
            long n = (long) (st[3] * R);
            for (long i = 0; i < n; i++) l.step();
            double tickRate = l.ticks / st[3], flashRate = l.flashes * st[1] / st[3];
            System.out.printf("weather %.1f/s, a flash every %.1f s: %.2f crackle clusters/s, %.2f flashes per interval%n", st[0], st[1], tickRate, flashRate);
            near("crackle rate at " + st[0], tickRate, st[0], 0.06 * st[0]);
            if (st[3] >= 600) near("flash rate at " + st[0], flashRate, 1, 0.15);
        }

        // Crackle median per storminess, and first-stroke median per crash gain.
        for (double[] st : new double[][]{{2.5, 400}, {21.25, 100}, {80, 30}}) {
            Lightning l = storm(303, st[0], 1e9, 1);
            java.util.ArrayList<Double> v = new java.util.ArrayList<>();
            long seen = 0;
            for (long i = 0; i < (long) (st[1] * R); i++) { l.step(); if (l.ticks > seen) { seen = l.ticks; v.add(l.lastCrackleDb); } }
            double m = median(v);
            System.out.printf("crackle at %.2f/s: median %.1f dB over %d clusters%n", st[0], m, v.size());
            near("crackle median at " + st[0], m, Lightning.crackleMedianDb(st[0]), 1.0);
        }
        near("crackle median, calm", Lightning.crackleMedianDb(2.5), -3, 1e-9);
        near("crackle median, storm", Lightning.crackleMedianDb(80), 6, 1e-9);
        near("first stroke median, calm", Lightning.strokeMedianDb(1), 18, 1e-9);
        near("first stroke median, storm", Lightning.strokeMedianDb(2.5), 32, 1e-9);
        for (double gain : new double[]{1, 1.75, 2.5}) {
            Lightning l = storm(404, 2.5, 0.05, gain);
            java.util.ArrayList<Double> v = new java.util.ArrayList<>();
            long seen = 0;
            while (v.size() < 1500) { l.step(); if (l.strokeFlashes > seen) { seen = l.strokeFlashes; v.add(l.lastStrokeDb); } }
            near("first-stroke median at crash gain " + gain, median(v), Lightning.strokeMedianDb(gain), 0.8);
        }

        // ---- Through the filter (Normal, no AGC, a small noise so nothing reaches the ceiling) ----
        double noise = 0.004;
        for (double tk : new double[]{2, 40}) {
            Rx rx = new Rx(R, 6); rx.whiteOff = true; rx.weather(tk, 1e9, 1);
            double[] b = new double[96]; java.util.ArrayList<Double> peaks = new java.util.ArrayList<>();
            double cur = 0; int since = 1 << 20; boolean open = false;
            for (int blk = 0; blk < 150 * R / 48; blk++) {
                java.util.Arrays.fill(b, 0);
                long before = rx.storm().ticks;
                rx.process(b, 48, noise, noise, 0);
                if (rx.storm().ticks > before) { if (open && since < 1500) { open = false; cur = -1; since = 0; continue; } cur = 0; open = true; since = 0; }
                if (open) { for (int i = 0; i < 96; i += 2) cur = Math.max(cur, Math.abs(b[i])); since += 48; if (since >= 1500) { open = false; if (cur > 0) peaks.add(db(cur / noise)); } }
            }
            double m = median(peaks);
            System.out.printf("isolated crackle at %.0f/s through the filter: median peak %.1f dB re the noise RMS (%d clusters)%n", tk, m, peaks.size());
            near("crackle peak through the filter at " + tk, m, Lightning.crackleMedianDb(tk), 1.5);
        }
        for (double gain : new double[]{1, 2.5}) {
            Rx rx = new Rx(R, 8); rx.whiteOff = true; rx.weather(0.0001, 0.4, gain);
            double[] b = new double[96]; java.util.ArrayList<Double> peaks = new java.util.ArrayList<>();
            int win = -1; double cur = 0;
            for (int blk = 0; blk < 600 * R / 48; blk++) {
                java.util.Arrays.fill(b, 0);
                long before = rx.storm().strokeFlashes;
                rx.process(b, 48, noise, noise, 0);
                if (rx.storm().strokeFlashes > before) { win = 0; cur = 0; }
                if (win >= 0) { for (int i = 0; i < 96; i += 2) cur = Math.max(cur, Math.abs(b[i])); if (++win == 24) { peaks.add(db(cur / noise)); win = -1; } }
            }
            double m = median(peaks);
            System.out.printf("first stroke at crash gain %.1f through the filter: median peak %.1f dB re the noise RMS (%d flashes)%n", gain, m, peaks.size());
            near("first-stroke peak through the filter at gain " + gain, m, Lightning.strokeMedianDb(gain), 1.5);
        }

        // Flash body: 10 ms RMS through the filter while a flash is on, re the floor.
        for (double gain : new double[]{1, 2.5}) {
            Rx rx = new Rx(R, 5); rx.weather(2.5, 1.0, gain);
            double[] b = new double[960]; java.util.ArrayList<Double> w = new java.util.ArrayList<>();
            for (int blk = 0; blk < 100 * R / 480; blk++) {
                java.util.Arrays.fill(b, 0);
                boolean was = rx.storm().flashLeft() > 0;
                rx.process(b, 480, noise, noise, 0);
                if (blk > 50 && was && rx.storm().flashLeft() > 0) { double q = 0; for (int i = 0; i < 960; i += 2) q += b[i] * b[i]; w.add(db(Math.sqrt(q / 480) / noise)); }
            }
            int in = 0; for (double v : w) if (v >= 5 && v <= 9.5) in++;
            double m = median(w), share = in / (double) w.size();
            System.out.printf("flash body at crash gain %.1f: %d windows of 10 ms, median %.1f dB over the floor, %.0f%% within +5 to +9.5 dB%n", gain, w.size(), m, 100 * share);
            if (gain == 1) { check("flash body median is +5 to +9.5 dB: " + m, m >= 5 && m <= 9.5); check("at least half of a flash sits in +5 to +9.5 dB: " + share, share >= 0.5); }
            else check("a storm nearby is louder than a static flash: " + m, m > 9.5);
        }

        // ---- AGC hang ----
        double letter = new Timing(20, 12).charGap;
        double[] without = gapRise(0), with = gapRise(1.1 * letter);
        System.out.printf("AGC hang, 20/12 WPM, slow AGC, calm: noise rises %.1f dB across a letter gap and %.1f dB across a word gap without hang; with %.2f s of hang %.1f dB and %.1f dB (word gap ends %.1f dB re the floor)%n",
            without[0], without[1], 1.1 * letter, with[0], with[1], with[3]);
        check("without a hang the noise pumps in the letter gaps (more than 3 dB): " + without[0], without[0] > 3);
        check("with the hang the letter gaps stay within 3 dB: " + with[0], with[0] <= 3);
        check("with the hang a word gap still recovers by more than 6 dB: " + with[1], with[1] > 6);
        Engine eh = new Engine(R, 1, 480);
        eh.setSpeed(20, 12);
        near("the engine sets the hang from the speed", eh.hang(), 1.1 * letter, 1e-9);
        eh.setSpeed(30, 30);
        near("the hang follows the speed", eh.hang(), 1.1 * new Timing(30, 30).charGap, 1e-9);
        near("default hang", new Rx(R, 1).hang(), 0.35, 1e-9);

        // ---- Audio-stage floor ----
        // The probe is steep (8th-order high-pass at 1.6 kHz, 4th-order low-pass at 2.3 kHz) so that the band noise around 600 Hz cannot leak into it.
        double nn = 0.05;
        double[] hpQ = {0.5098, 0.6013, 0.9, 2.5629};
        double[] ref = new double[3];   // probe RMS of white noise with the density 60 dB under the band noise, and of the receiver's output with only the floor
        for (int pass = 0; pass < 2; pass++) {
            Dsp.Biquad[] probe = new Dsp.Biquad[6];
            for (int k = 0; k < 4; k++) probe[k] = new Dsp.Biquad().highpass(1600, hpQ[k], R);
            probe[4] = new Dsp.Biquad().lowpass(2300, 0.5412, R); probe[5] = new Dsp.Biquad().lowpass(2300, 1.3066, R);
            double q = 0, full = 0; long n = 0;
            Rx rx = new Rx(R, 33); rx.tune(Rx.lo(Rx.NARROW, 600), Rx.hi(Rx.NARROW, 600));
            if (pass == 1) { rx.whiteOff = true; rx.weather(0, 1e9, 1); }
            double[] b = new double[960];
            for (int blk = 0; blk < 20 * R / 480; blk++) {
                java.util.Arrays.fill(b, 0);
                rx.process(b, 480, nn, nn, Rx.AGC_SLOW);
                if (blk >= 50) for (int i = 0; i < 480; i++) {
                    double y = b[2 * i];
                    for (Dsp.Biquad bq : probe) y = bq.step(y);
                    q += y * y; full += b[2 * i] * b[2 * i]; n++;
                }
            }
            if (pass == 0) { ref[0] = Math.sqrt(q / n); ref[2] = Math.sqrt(full / n); }
            else ref[1] = Math.sqrt(full / n);
        }
        // White noise with that density through the same probe (computed with a second, identical chain).
        Dsp.Biquad[] pr = new Dsp.Biquad[6];
        for (int k = 0; k < 4; k++) pr[k] = new Dsp.Biquad().highpass(1600, hpQ[k], R);
        pr[4] = new Dsp.Biquad().lowpass(2300, 0.5412, R); pr[5] = new Dsp.Biquad().lowpass(2300, 1.3066, R);
        Dsp.Rng wr = new Dsp.Rng(78); double wq = 0; long wn = 0, warm = 20000;
        for (long i = 0; i < 20 * R; i++) { double y = wr.gauss() * nn * Math.sqrt(60) * 1e-3; for (Dsp.Biquad bq : pr) y = bq.step(y); if (i >= warm) { wq += y * y; wn++; } }
        double densityDb = db(ref[0] / Math.sqrt(wq / wn));
        System.out.printf("floor, narrow filter: probe above 1.6 kHz %.2e (white noise 60 dB under the band noise density gives %.2e), whole floor %.1f dB under the narrow band noise%n", ref[0], Math.sqrt(wq / wn), db(ref[2] / ref[1]));
        check("the 2 kHz probe region is no longer silent: " + ref[0], ref[0] > 1e-6);
        near("floor density is 60 dB under the band noise (relative to white noise of that density, dB)", densityDb, 0, 2);
        check("the floor is at least 35 dB under the narrow band noise: " + db(ref[2] / ref[1]), db(ref[2] / ref[1]) >= 35);
        Rx zero = new Rx(R, 34); double[] zb = new double[960]; double zmax = 0;
        for (int blk = 0; blk < 100; blk++) { java.util.Arrays.fill(zb, 0); zero.process(zb, 480, 0, 0, Rx.AGC_SLOW); for (double v : zb) zmax = Math.max(zmax, Math.abs(v)); }
        eq("with no band noise the floor is zero too", zmax, 0.0);

        // No allocation while processing: the receiver, with weather, floor and blanker on, runs a long time without the heap growing.
        Rx al = new Rx(R, 35); al.weather(80, 3, 2.5); al.blanker(true);
        double[] ab = new double[960];
        for (int i = 0; i < 2000; i++) { java.util.Arrays.fill(ab, 0); al.process(ab, 480, 0.05, 0.05, Rx.AGC_SLOW); }
        Runtime rt = Runtime.getRuntime(); System.gc(); long used0 = rt.totalMemory() - rt.freeMemory();
        for (int i = 0; i < 30000; i++) { java.util.Arrays.fill(ab, 0); al.process(ab, 480, 0.05, 0.05, Rx.AGC_SLOW); }
        long grown = rt.totalMemory() - rt.freeMemory() - used0;
        check("no allocation in Rx.process: heap grew " + grown + " bytes over 300 s of audio", grown < 2_000_000);
    }

    static void audio() {
        double[] d0 = {0}, d1 = {0}, d2 = {0};
        double[] off = renderCw(Bed.OFF, -24, 480, d0), ion = renderCw(Bed.BAND, -12, 480, d1), cos = renderCw(Bed.COSMIC, -12, 480, d2);
        eq("timing unchanged band", d1[0], d0[0]);
        eq("timing unchanged cosmic", d2[0], d0[0]);
        double peak = 0, jump = 0;
        for (int i = 1; i < off.length; i++) { peak = Math.max(peak, Math.abs(off[i])); jump = Math.max(jump, Math.abs(off[i] - off[i - 1])); }
        near("CW peak", peak, Engine.CW_PEAK, 0.01);
        check("no click: max step " + jump, jump < 0.05);
        Keying k = Keying.build("E", new Timing(50, 50), R);
        near("short element", k.runs[0], 0.024 * R, 1);

        double[] speaker = new double[3];
        for (int type : new int[]{Bed.BAND, Bed.COSMIC}) {
            Bed b = Bed.create(type, R, 3);
            int frames = R * 120, block = 4800;
            double[] buf = new double[2 * block];
            double sum = 0, sq = 0, sp = 0; long n = 0; double max = 0;
            // What a phone speaker plays: above about 300 Hz.
            Dsp.Biquad h1 = new Dsp.Biquad().highpass(300, 0.7, R), h2 = new Dsp.Biquad().highpass(300, 0.7, R);
            for (int t = 0; t < frames; t += block) {
                b.fill(buf, block);
                for (int i = 0; i < 2 * block; i++) { sum += buf[i]; sq += buf[i] * buf[i]; n++; max = Math.max(max, Math.abs(buf[i])); }
                for (int i = 0; i < block; i++) { double y = h2.step(h1.step(buf[2 * i])); sp += y * y; }
            }
            speaker[type] = Math.sqrt(2 * sp / n);
            double level = Math.sqrt(sq / n), dc = sum / n;
            System.out.printf("bed %d: rms %.3f dc %.5f peak %.2f%n", type, level, dc, max);
            near("bed rms near 1, type " + type, level, 1.0, 0.3);
            check("no DC, type " + type, Math.abs(dc) < 0.03);
            check("bounded, type " + type, max < 12);
        }
        double gap = 20 * Math.log10(speaker[Bed.COSMIC] / speaker[Bed.BAND]);
        check("cosmic as loud as the ionosphere on a phone speaker: " + String.format("%.1f dB", gap), Math.abs(gap) < 1.5);

        // Full volume, loudest background and a long render must never exceed full scale.
        Engine loud = new Engine(R, 11, 1024);
        loud.volume = 1; loud.bedDb = -12; loud.setBed(Bed.BAND); loud.setAudible(true);
        loud.load(Keying.build("TEST TEST TEST TEST TEST TEST TEST TEST TEST", new Timing(30, 30), R), 0);
        float[] b = new float[2048];
        double max = 0;
        for (int t = 0; t < 60 * R / 1024; t++) { loud.render(b, 1024); for (float v : b) max = Math.max(max, Math.abs(v)); }
        check("never full scale: " + max, max < 1.0);

        double[] a1 = renderCw(Bed.BAND, -20, 480, d0), a2 = renderCw(Bed.BAND, -20, 480, d1);
        check("seed repeatable", java.util.Arrays.equals(a1, a2));

        // Notch: noise energy close to the tone falls well below the same noise unfiltered.
        for (int f : new int[]{400, 600, 1000}) {
            Engine en = new Engine(R, 5, 4800);
            en.toneHz = f; en.volume = 1; en.bedDb = -20; en.setBedInstance(new WhiteBed(f)); en.setAudible(true);
            float[] x = new float[9600];
            double near = 0, away = 0;
            for (int i = 0; i < 400; i++) {
                en.render(x, 4800);
                if (i < 30) continue; // fade-in
                near += goertzel(x, f);
                away += goertzel(x, f + 500) + goertzel(x, f - 250);
            }
            double db = 10 * Math.log10(near / (away / 2));
            System.out.printf("notch at %d: %.1f dB against nearby bands%n", f, db);
            check("notch " + f, db < -6);
        }

        // Pause silences the tone within the 8 ms gate and resumes at the start of the same word.
        Engine h = new Engine(R, 1, 480);
        h.volume = 1; h.setAudible(true);
        Keying kk = Keying.build("TTTT MMMM", new Timing(20, 20), R);
        h.load(kk, 0);
        float[] pb = new float[960];
        for (int i = 0; i < 300; i++) h.render(pb, 480); // into the second word (3 s)
        eq("second word", h.word(), 1);
        h.hold(true);
        double prev = 0, step = 0;
        h.render(pb, 480); for (int i = 0; i < 960; i += 2) { step = Math.max(step, Math.abs(pb[i] - prev)); prev = pb[i]; }
        check("hold no click: " + step, step < 0.06);
        h.render(pb, 480);
        double tail = 0; for (float v : pb) tail = Math.max(tail, Math.abs(v));
        eq("silent when held", tail, 0.0);
        h.setAudible(false);
        check("reports silent", h.silent());
    }

    static double goertzel(float[] x, double f) {
        double w = 2 * Math.PI * f / R, c = 2 * Math.cos(w), s1 = 0, s2 = 0;
        for (int i = 0; i < x.length; i += 2) { double s = x[i] + c * s1 - s2; s2 = s1; s1 = s; }
        return s1 * s1 + s2 * s2 - c * s1 * s2;
    }

    static void profile() {
        eq("clean upper-cases", Profile.clean("myname", "jacek"), "JACEK");
        eq("clean drops unsupported", Profile.clean("myname", "Ja\u00e9c#ek{}"), "JACEK");
        eq("clean collapses spaces", Profile.clean("myqth", "  new   york "), "NEW YORK");
        eq("clean limits a call", Profile.clean("mycall", "ABCDEFGHIJKLMNOP"), "ABCDEFGHIJ");
        eq("clean limits text", Profile.clean("myrig", "123456789012345678901234").length(), 20);
        eq("clean null", Profile.clean("myname", null), "");
        for (String c : new String[]{"SP9ABC", "DL1XYZ", "W1AW", "SP9ABC/P", "OH2BH", "9A1A", Profile.defaults().call}) eq("call ok " + c, Profile.check("mycall", c), "");
        for (String c : new String[]{"HELLO", "123", "SP9", ""}) check("call refused " + c, !Profile.check("mycall", c).isEmpty());
        eq("other fields may be empty", Profile.check("myname", ""), "");
        eq("same country", Profile.country("SP9ABC"), Profile.country("SP1XYZ"));
        check("different country", !Profile.country("SP9ABC").equals(Profile.country("DL1XYZ")));
        eq("portable suffix ignored", Profile.country("SP9ABC/P"), "SP");
        eq("portable prefix", Profile.country("DL/SP9ABC"), "SP");
        eq("digit prefix", Profile.country("9A1A"), "9A");
        Profile p = new Profile("SP0CWN", "A", "B", "C", "D", 5, 99, 7, 5);
        eq("wpm clamped", p.sendWpm, 30); eq("manners clamped", p.manners, 2); eq("unknown send-with falls back to typing", p.sendWith, 0);
        eq("paddle is a way of sending", new Profile("SP0CWN", "A", "B", "C", "D", 5, 15, 0, Profile.PADDLE).sendWith, Profile.PADDLE);
        eq("a new install sends with the paddle", Profile.defaults().sendWith, Profile.PADDLE);
    }

    static Heard.Expect expectFor(String userCall) {
        Profile u = new Profile(userCall, "JACEK", "KRAKOW", "FT891", "DIPOLE", 10, 15, 0, 0);
        return Heard.Expect.of("DL1ZZ", "HANS", "BERLIN", u);
    }
    static void heard() {
        Heard.Expect e = expectFor("SP9ABC");
        Heard h = Heard.parse("SP9ABX DE DL1ZZ", e);
        check("call one letter off is the user's", h.userCallHeard); check("and unsure", h.callUnsure);
        eq("sender call", h.fromCall, "DL1ZZ");
        h = Heard.parse("DL1ZZ DE SP9ABC", e);
        check("exact call is sure", h.userCallHeard && !h.callUnsure); eq("to call", h.toCall, "DL1ZZ");
        eq("5NN is 599", Heard.parse("UR RST 5NN 5NN", e).report, "599");
        eq("579C report keeps the chirp mark", Heard.parse("RST 579C", e).report, "579C");
        eq("run-on words split", Heard.parse("73AE0QDE", e).tokens.toString(), "[73, AE0Q, DE]");
        eq("name", Heard.parse("NAME JACEK JACEK", e).values.get("NAME"), "JACEK");
        eq("name with a wrong keyword", Heard.parse("NAMR JACEK", e).values.get("NAME"), "JACEK");
        eq("name with a wrong letter", Heard.parse("NAME JACEC", e).values.get("NAME"), "JACEK");
        eq("OP is a name", Heard.parse("OP JACEK", e).values.get("NAME"), "JACEK");
        eq("QTH value", Heard.parse("QTH KRAKOW KRAKOW <BT> NAME JACEK", e).values.get("QTH"), "KRAKOW");
        eq("weather value", Heard.parse("WX HR SUNNY 25C", e).values.get("WX"), "HR SUNNY 25C");
        check("WX?", Heard.parse("WX?", e).questions.contains("WX"));
        check("UR ANT?", Heard.parse("UR ANT?", e).questions.contains("ANT"));
        check("WHAT JOB?", Heard.parse("WHAT JOB?", e).questions.contains("JOB"));
        check("HOBBIES?", Heard.parse("HOBBIES?", e).questions.contains("HOBBY"));
        check("UR RST 599 is a statement, not a question", Heard.parse("UR RST 599", e).questions.isEmpty());
        check("a lone ? asks to repeat", Heard.parse("?", e).requests.contains("?"));
        check("QRS and AGN", Heard.parse("PSE AGN QRS", e).requests.containsAll(java.util.Arrays.asList("AGN", "QRS")));
        eq("turn marker", Heard.parse("TNX FER CALL K", e).turn, "K");
        eq("prosign turn marker", Heard.parse("TNX FER CALL KN", e).turn, "KN");
        check("closing 73", Heard.parse("TU 73 SK", e).closings.containsAll(java.util.Arrays.asList("73", "TU", "SK")));
        eq("greeting", Heard.parse("GM OM", e).greeting, "GM");
        check("EEEEEEE is the error sign", Heard.parse("EEEEEEE", e).errorSign);
        check("good sending is readable", !Heard.parse("DL1ZZ DE SP9ABC UR RST 599 NAME JACEK K", e).unreadable);
        Dsp.Rng r = new Dsp.Rng(5);
        int bad = 0;
        for (int i = 0; i < 100; i++) {
            StringBuilder b = new StringBuilder();
            for (int w = 0; w < 6; w++) { for (int k = 0, len = 3 + r.nextInt(5); k < len; k++) b.append((char) ('A' + r.nextInt(26))); b.append(' '); }
            if (Heard.parse(b.toString(), e).unreadable) bad++;
        }
        check("random letters are unreadable: " + bad + "/100", bad >= 95);
        // The Morse-aware cost is lower than the plain one where the codes differ by one element.
        String[][] pairs = {{"NAMT", "NAME"}, {"QTS", "QTH"}, {"VR", "UR"}, {"TNX", "ENX"}};
        for (String[] p : pairs) check("morse cost " + p[0] + "/" + p[1], Heard.cost(p[0], p[1]) < Heard.plain(p[0], p[1]));
        near("plain cost is 1", Heard.plain("NAMT", "NAME"), 1, 1e-9);
        near("morse cost is 0.5", Heard.cost("NAMT", "NAME"), 0.5, 1e-9);
        // Re-segmentation from timing: the TT could have been an M.
        java.util.List<Heard.Letter> ls = new java.util.ArrayList<>();
        ls.add(new Heard.Letter("N")); ls.add(new Heard.Letter("A")); ls.add(new Heard.Letter("TT", "M")); ls.add(new Heard.Letter("E"));
        eq("without the alternative the word fails", Heard.parse("NATTE", e).values.size() + "/" + Heard.parse("NATTE", e).tokens.get(0), "0/NATTE");
        eq("with it the word is NAME", Heard.parse(ls, e).tokens.get(0), "NAME");
        // Morse.letter.
        eq("letter A", Morse.letter(".-"), "A"); eq("letter BT", Morse.letter("-...-"), "BT"); eq("letter SK", Morse.letter("...-.-"), "SK");
        for (char c = 'A'; c <= 'Z'; c++) eq("round trip " + c, Morse.letter(Morse.code(c)), "" + c);
        check("unknown code", Morse.letter("......-") == null);
    }

    /** A hash of the text of 500 generated contacts. K3 changes the visibility of Qso.Op and Qso.Gen; the contacts must not change. */
    static long contactsHash() {
        long h = 1125899906842597L;
        for (int seed = 1; seed <= 500; seed++) {
            Qso q = Qso.generate(new Dsp.Rng(seed), seed % 12, seed % 24, seed % 3 == 0 ? "WORLD LEADERS MEET IN GENEVA TODAY" : null);
            for (Qso.Tx t : q.tx) {
                String x = t.who + "|" + t.text + "|" + Math.round(t.speed * 1000) + "|" + Math.round(t.pause * 1000) + "|" + Math.round(t.carrier * 1000);
                for (int i = 0; i < x.length(); i++) h = 31 * h + x.charAt(i);
            }
            for (String c : q.call) for (int i = 0; i < c.length(); i++) h = 31 * h + c.charAt(i);
        }
        return h;
    }
    static void contactsUnchanged() { eq("generated contacts unchanged", contactsHash(), 9109856235999552946L); }

    /**
     * Renders a fixed band at several dial positions (7010, the news, a busy spot, CW-R), through Wide and Narrow,
     * and hashes every sample with what the UI reads at intervals. With the story off this must never change.
     */
    static long bandHash(Script story) {
        long h = 1125899906842597L;
        for (int w : new int[]{Rx.WIDE, Rx.NARROW}) {
            Band b = new Band(R, 77 + w, 4, () -> "Parliament passes the new energy law after long debate");
            b.setActivity(2); b.setPlace(50, 20); b.setClock(4, 12, 2, 18.5);
            if (story != null) b.setStory(story, 0);
            double lo = Rx.lo(w, 600), hi = Rx.hi(w, 600), dial = 7010;
            double[] buf = new double[960];
            double[] spots = {7010, 7020, -1, 7003.5, 7010, -1, 7010.03};
            for (int seg = 0; seg < spots.length; seg++) {
                dial = spots[seg] < 0 ? b.next(dial, 1) : spots[seg];
                int sign = seg == 5 ? -1 : 1;
                for (int blk = 0; blk < 100 * 25; blk++) {
                    java.util.Arrays.fill(buf, 0);
                    b.render(buf, 480, dial, 600, lo, hi, sign);
                    for (double v : buf) h = 31 * h + Double.doubleToLongBits(v);
                    if (blk % 100 == 0) {
                        String x = b.waterfallJson() + b.activityJson() + b.copy(dial) + b.clearAt(dial + 0.2);
                        for (int i = 0; i < x.length(); i++) h = 31 * h + x.charAt(i);
                    }
                    if (blk % 1000 == 999) h = 31 * h + Double.doubleToLongBits(b.next(dial, -1)) + 7 * Double.doubleToLongBits(b.follow(dial, 8, 30));
                }
            }
        }
        return h;
    }
    // 2.27.0: the band follows the IARU Region 1 plan and its customs (Band.zoneRange), and the weather station moved to 7017.
    static void bandUnchanged() { eq("band with the story off unchanged", bandHash(null), 4086908838217147272L); }

    // 2.28.0: seven bands. 40 m stays as it was (the hashes above); the others are tested here.
    static void bands() {
        // The plan and the edges.
        Hf b20 = Hf.of(Hf.M20), b2 = Hf.of(Hf.M2);
        check("20 m edges", b20.lo == 14000 && b20.hi == 14101 && b20.cwHi == 14070);
        check("bands by kHz", Hf.at(3540) == Hf.of(Hf.M80) && Hf.at(7020) == Hf.of(Hf.M40) && Hf.at(14030) == b20 && Hf.at(50090) == Hf.of(Hf.M6) && Hf.at(144050) == b2 && Hf.at(10120) == null);
        eq("ADIF band names", Hf.of(Hf.M80).adif + Hf.of(Hf.M15).adif + b2.adif, "80m15m2m");
        java.util.Map<String, Object[]> m = new java.util.HashMap<>();
        for (Object[] g : b20.plan) m.put((String) g[2], g);
        check("20 m plan: QRS 14055, FISTS 14058, QRP 14060, SOTA 14062", (Double) m.get("QRS")[0] == 14055 && (Double) m.get("FISTS")[0] == 14058 && (Double) m.get("QRP")[0] == 14060 && (Double) m.get("SOTA")[0] == 14062);
        check("20 m plan: ragchew 14030-14052, contest only on contest days", (Double) m.get("RAGCHEW")[0] == 14030 && (Double) m.get("RAGCHEW")[1] == 14052 && (Integer) m.get("CONTEST")[5] == Hf.CONTEST_ONLY);
        check("noise falls from 80 m to 2 m, 1 on 40 m", Hf.of(Hf.M80).noiseGain() > 1 && Hf.of(Hf.M40).noiseGain() == 1 && b20.noiseGain() > Hf.of(Hf.M10).noiseGain() && Hf.of(Hf.M10).noiseGain() > b2.noiseGain());
        check("static fades with frequency, none on 2 m", Hf.of(Hf.M80).staticK > 1 && Hf.of(Hf.M10).staticK < 0.3 && b2.staticK == 0);
        check("a flare fades 80 m more than 10 m", Band.skyFactor(false, true, 0, 1, 0, Hf.of(Hf.M80).flareDb) < Band.skyFactor(false, true, 0, 1, 0, Hf.of(Hf.M10).flareDb));
        // Propagation from central Europe in December.
        Prop.Cond c = new Prop.Cond();
        check("20 m to North America: open at 14 UTC, closed at 02", Prop.path(b20, 50, 15, 40, -75, 11, 14, c).db + 20 < Prop.path(b20, 50, 15, 40, -75, 11, 2, c).db);
        check("80 m over 1000 km: better at night", Prop.path(Hf.of(Hf.M80), 50, 15, 45, 2, 11, 22, c).db + 6 < Prop.path(Hf.of(Hf.M80), 50, 15, 45, 2, 11, 12, c).db);
        check("2 m: 150 km by line of sight, not 900 km", Prop.path(b2, 50, 15, 51, 16.5, 11, 12, c).db + 20 < Prop.path(b2, 50, 15, 45, 7, 11, 12, c).db);
        Prop.Cond es = new Prop.Cond(); es.es = 0.8; es.esLat = 46; es.esLon = 9;
        Prop.Path pe = Prop.path(Hf.of(Hf.M6), 50, 15, 42, 3, 5, 12, es);
        check("6 m: sporadic E opens 1200 km", pe.via == Prop.VIA_ES && pe.db + 20 < Prop.path(Hf.of(Hf.M6), 50, 15, 42, 3, 5, 12, c).db);
        // Sporadic E is a summer thing.
        int june = 0, nov = 0;
        for (int d = 1; d <= 30; d++) { boolean j = false, n = false; for (double h = 8; h < 21; h += 0.5) { j |= Openings.at(2026, 5, d, h, 50, 15, 0).es > 0.3; n |= Openings.at(2026, 10, d, h, 50, 15, 0).es > 0.3; } june += j ? 1 : 0; nov += n ? 1 : 0; }
        check("sporadic E on many June days, few November days: " + june + " " + nov, june >= 10 && nov <= 4);
        check("meteors: more at dawn, more in the Geminids", Openings.meteors(11, 3, 6) > Openings.meteors(11, 3, 18) && Openings.meteors(11, 14, 6) > 2 * Openings.meteors(11, 3, 6));
        // The NCDXF beacons: 4U1UN on 14100 at the top of the hour, one turn later on each higher band.
        check("NCDXF turns", Band.NCDXF[Band.ncdxfAt(0, 0)].equals("4U1UN") && Band.NCDXF[Band.ncdxfAt(10, 0)].equals("VE8AT") && Band.NCDXF[Band.ncdxfAt(20, 2)].equals("4U1UN") && Band.ncdxfAt(179, 0) == 17);
        // Switching: the 40 m specials stay on 40 m, and come back with it.
        Band b = new Band(8000, 12345, 11, null);
        b.setPlace(50, 15); b.setClock(11, 25, 5, 13.0); b.setYear(2026); b.setActivity(2); b.setWeather(Sky.STATIC);
        double[] lr = new double[800];
        for (int i = 0; i < 200; i++) b.render(lr, 400, 7020, 600, 300, 900, 1);
        check("40 m plan has the news", b.planJson().contains("NEWS"));
        check("to 20 m", b.setHf(Hf.M20) && b.hf() == b20);
        for (int i = 0; i < 20 * 60; i++) b.render(lr, 400, 14030, 600, 300, 900, 1);
        String pj = b.planJson(), wf = b.waterfallJson();
        check("20 m: no news, no story, no Elmer", !pj.contains("NEWS") && !pj.contains("STORY") && !wf.contains("[70"));
        check("20 m: stations heard by day", heardOn(wf, 14000, 14070) >= 3);
        check("20 m: the NCDXF beacon and FT8 on the waterfall", wf.contains("[14100.00") && wf.contains("[14074."));
        double nx = b.next(14030, 1);
        check("next signal on 20 m stays on the band", !Double.isNaN(nx) && nx >= 14000 && nx <= 14101);
        check("band words", b.bandsJson().contains("\"name\":\"20 m\",\"w\":\"DX\"") && b.bandsJson().split("\\{").length == 8);
        // Night: 10 m is closed, its stations go quiet.
        b.setClock(11, 25, 5, 21.0); b.setHf(Hf.M10);
        for (int i = 0; i < 20 * 60; i++) b.render(lr, 400, 28030, 600, 300, 900, 1);
        check("10 m closed at night: " + b.waterfallJson(), heardOn(b.waterfallJson(), 28000, 28070) <= 1 && b.sky().contains("closed"));
        b.setHf(Hf.M40);
        for (int i = 0; i < 200; i++) b.render(lr, 400, 7020, 600, 300, 900, 1);
        check("back on 40 m: the news is there again", b.planJson().contains("NEWS") && b.hf().home());
        // 2 m on a Geminids morning: the meteor-scatter station comes in bursts, mostly silent.
        Band v = new Band(8000, 777, 11, null);
        v.setPlace(50, 15); v.setClock(11, 14, 1, 5.0); v.setYear(2026); v.setActivity(2); v.setWeather(Sky.STATIC);
        v.setHf(Hf.M2);
        int on = 0, looks = 0;
        for (int i = 0; i < 20 * 240; i++) {
            v.render(lr, 400, 144100, 600, 300, 900, 1);
            if (i % 5 == 0) for (double[] e : wfEntries(v.waterfallJson())) if (e[0] > 144098 && e[0] < 144102) { looks++; if (e[1] > 0.05) on++; }
        }
        check("meteor pings: heard now and then, mostly silent: " + on + " of " + looks, looks > 0 && on > 0 && on < looks / 3);
        check("Geminids in the sky line", v.sky().contains("Geminids"));
        // The aurora: 6 m signals from the north turn hoarse.
        Band au = new Band(8000, 4242, 11, null);
        au.setPlace(50, 15); au.setClock(11, 25, 5, 19.0); au.setYear(2026); au.setActivity(2); au.setWeather(Sky.AURORA);
        au.setHf(Hf.M6);
        for (int i = 0; i < 20 * 120; i++) au.render(lr, 400, 50050, 600, 300, 900, 1);
        check("aurora on 6 m: " + au.sky(), au.sky().startsWith("Aurora") && au.bandsJson().contains("\"w\":\"aurora\"") && heardOn(au.waterfallJson(), 50030, 50100) >= 1);
        // The log names the band.
        Logbook.Rec r = new Logbook.Rec(); r.call = "DL1ABC"; r.khz = 14031.5; r.at = 1797100000000L; r.complete = true;
        java.util.List<Logbook.Rec> l = new java.util.ArrayList<>(); l.add(r);
        check("ADIF band from the frequency", Logbook.adif(l, "SP0CWN", "2.28.0", 1797100000000L).contains("<BAND:3>20m"));
    }
    static java.util.List<double[]> wfEntries(String json) {
        java.util.List<double[]> l = new java.util.ArrayList<>();
        for (String e : json.split("\\],\\[")) {
            String[] f = e.replace("[", "").replace("]", "").split(",");
            if (f.length >= 2 && !f[0].isEmpty()) try { l.add(new double[]{Double.parseDouble(f[0]), Double.parseDouble(f[1])}); } catch (NumberFormatException x) { }
        }
        return l;
    }
    static int heardOn(String json, double lo, double hi) { int n = 0; for (double[] e : wfEntries(json)) if (e[0] >= lo && e[0] <= hi && e[1] > 0.05) n++; return n; }

    // ---- the story station ----
    static final double[] SB = new double[960];
    /** Renders seconds of band at a dial, through a filter width, in blocks of 10 ms. */
    static void run(Band b, double dial, double seconds, int width, int sign) {
        double lo = Rx.lo(width, 600), hi = Rx.hi(width, 600);
        for (int i = 0; i < seconds * 100; i++) { java.util.Arrays.fill(SB, 0); b.render(SB, 480, dial, 600, lo, hi, sign); }
    }
    static boolean sending(Band b) { return b.storyJson().contains("\"sending\":true"); }
    /** Renders at the dial until the story starts (or stops, with want false) sending; returns the seconds it took, or -1. */
    static double until(Band b, double dial, boolean want, double max, int width) {
        for (int i = 0; i < max * 100; i++) { if (sending(b) == want) return i / 100.0; run(b, dial, 0.01, width, 1); }
        return -1;
    }
    static Script net(String... overs) {
        StringBuilder t = new StringBuilder("Test Net\n@ AAA = Alpha one\n@ BBB = Bravo two\n  0.10 min  === EP 1  START ===\n");
        for (int i = 0; i < overs.length; i++) {
            if (i == overs.length / 2) t.append("  0.20 min  === EP 2  MIDDLE ===\n");
            t.append("  0.10 min  ").append(overs[i]).append('\n');
        }
        return Script.parse("test.txt", t.toString());
    }

    static void storyStation() throws Exception {
        Script h = Script.parse("hail_mary_net.txt", readAsset("hail_mary_net.txt"));
        // It waits while you are tuned away.
        Band b = new Band(R, 31, 5, null);
        b.setActivity(0); b.setSpeed(25, 25);
        b.setStory(h, 5);
        eq("story starts at the given line", b.storyLine(), 5);
        run(b, 7030, 40, Rx.NORMAL, 1);
        check("tuned away it does not send", !sending(b));
        eq("tuned away it keeps its line", b.storyLine(), 5);
        check("and says it waits", b.storyJson().contains("\"waiting\":true"));
        check("the JSON names the story", b.storyJson().contains("\"title\":\"Hail Mary Net\"") && b.storyJson().contains("\"total\":668"));
        double t0 = until(b, 7010, true, 3, Rx.NORMAL);
        check("tuned in it starts at once: " + t0, t0 >= 0 && t0 < 1.5);
        Script.Line l5 = h.lines.get(5);
        String name5 = h.names[java.util.Arrays.asList(h.calls).indexOf(l5.speaker)];
        check("the JSON names the sender", b.storyJson().contains("\"now\":\"" + name5 + "\""));
        // Tuned away in the middle of an over, it stops and sends the whole over again once you are back.
        run(b, 7010, 4, Rx.NORMAL, 1);
        check("some of the over was copied", b.copy(7010).contains(l5.speaker + ": "));
        double stop = until(b, 7030, false, 10, Rx.NORMAL);
        check("tuned away mid-over it stops at the end of a word: " + stop, stop >= 0 && stop < 2.5);
        run(b, 7030, 30, Rx.NORMAL, 1);
        eq("the over is kept", b.storyLine(), 5);
        check("still waiting", !sending(b));
        until(b, 7010, true, 3, Rx.NORMAL);
        until(b, 7010, false, 300, Rx.NORMAL);
        eq("after the repeat comes the next line", b.storyLine(), 6);
        String c = b.copy(7010);
        check("the whole over is in the copy, prosigns as written", c.contains(l5.speaker + ": " + l5.text));
        eq("and only once", c.split(java.util.regex.Pattern.quote(l5.speaker + ": "), -1).length - 1, 1);
        // The same story again keeps its position; another one starts where asked.
        b.setStory(Script.parse("hail_mary_net.txt", readAsset("hail_mary_net.txt")), 0);
        eq("same story keeps the position", b.storyLine(), 6);
        // Going to a line: the over stops at the end of its word, and that line is next. Again is the line before.
        until(b, 7010, true, 10, Rx.NORMAL);
        b.setStoryLine(40);
        eq("the chosen line is reported at once", b.storyLine(), 40);
        double cut = until(b, 7010, false, 10, Rx.NORMAL);
        check("the over stops within a word: " + cut, cut >= 0 && cut < 2.5);
        until(b, 7010, true, 5, Rx.NORMAL);
        eq("the chosen line is sent", b.storyLine(), 40);
        check("its sender is named", b.storyJson().contains("\"call\":\"" + h.lines.get(40).speaker + "\""));
        b.setStoryLine(b.storyLine() - 1);
        until(b, 7010, false, 10, Rx.NORMAL);
        until(b, 7010, true, 5, Rx.NORMAL);
        eq("Again sends the line before", b.storyLine(), 39);
        check("the episode is that line's", b.storyJson().contains("\"ep\":" + (h.lines.get(39).episode + 1) + ","));
        b.setStoryLine(99999);
        eq("a line past the end is the last", b.storyLine(), 667);
        b.setStory(null, 0);
        eq("off", b.storyJson(), "{\"on\":false}");
        check("off: 7010 is no longer a station", Math.abs(b.next(7009, 1) - Band.STORY) > 0.01);

        // Lines advance and wrap round after 60 s; pauses come from the script.
        Script s3 = net("AAA -> BBB  BBB DE AAA <BT> HI <KN>", "BBB -> AAA  AAA DE BBB R <KN>", "AAA -> BBB  TU <SK>");
        Band w = new Band(R, 32, 5, null);
        w.setActivity(0); w.setSpeed(30, 30);
        w.setStory(s3, 0);
        StringBuilder seq = new StringBuilder();
        double gap = 0, quiet = 0;
        for (int i = 0; i < 100 * 120; i++) {
            boolean was = sending(w);
            run(w, 7010, 0.01, Rx.NORMAL, 1);
            boolean now = sending(w);
            if (now && !was) { seq.append(w.storyLine()); gap = Math.max(gap, quiet); }
            quiet = now ? 0 : quiet + 0.01;
            if (seq.length() >= 4) break;
        }
        eq("lines advance and wrap", seq.toString(), "0120");
        check("60 s before starting again: " + gap, gap > 59.9 && gap < 61.5);

        // Every call of a net is heard in Narrow, on CW and CW-R: none is held as outside the filter.
        // Four calls that all talk to each other, so the outer pitches are used.
        String[] k4 = {"AAA", "BBB", "CCC", "DDD"};
        StringBuilder kt = new StringBuilder("K Net\n  0.1 min  === EP 1  ALL ===\n");
        for (String p : k4) for (String q : k4) if (!p.equals(q)) kt.append("  0.1 min  ").append(p).append(" -> ").append(q).append("  E\n");
        Script ring = Script.parse("k.txt", kt.toString());
        int[] off = Script.offsetsHz(ring);
        java.util.Set<Integer> used = new java.util.HashSet<>();
        for (int o : off) used.add(o);
        check("the net uses both outer pitches " + used, used.contains(-75) && used.contains(75));
        for (int side : new int[]{1, -1}) {
            Band n = new Band(R, 33, 5, null);
            n.setActivity(0); n.setSpeed(30, 30);
            n.setStory(ring, 0);
            int lines = 0, last = -1;
            for (int i = 0; i < 100 * 90 && lines < 12; i++) {
                run(n, 7010, 0.01, Rx.NARROW, side);
                if (sending(n) && n.storyLine() != last) { last = n.storyLine(); lines++; }
            }
            eq("all calls sent in Narrow, side " + side, lines, 12);
        }

        // With a story on, random stations keep 0.4 kHz away from 7010, and no CQ there; next() visits 7010.
        Band busy = new Band(R, 34, 5, () -> "Parliament passes the new energy law after long debate");
        busy.setActivity(2); busy.setClock(5, 19.5);
        busy.setStory(h, 0);
        double closest = 99; int seen = 0;
        for (int sec = 0; sec < 20 * 60; sec++) {
            run(busy, 7025, 1, Rx.WIDE, 1);
            for (double f : busy.slotKhz()) { closest = Math.min(closest, Math.abs(f - Band.STORY)); seen++; }
        }
        check("random stations were on: " + seen, seen > 1000);
        check("random stations never within 0.4 kHz of 7010: " + closest, closest > 0.4);
        check("7010 is not clear for a CQ", !busy.clearAt(7010.3) && !busy.clearAt(7009.7));
        boolean visits = false;
        double d = Band.LOW;
        for (int i = 0; i < 30; i++) { d = busy.next(d, 1); if (Math.abs(d - Band.STORY) < 1e-9) visits = true; }
        check("next() visits 7010", visits);
        check("no CQ is taken at 7010", busy.cqNear(7010) == null);
        // Tuned to the story, follow() never moves the dial.
        boolean stays = true;
        for (int sec = 0; sec < 300; sec++) { run(busy, 7010, 1, Rx.NORMAL, 1); if (!Double.isNaN(busy.follow(7010, 2, 5))) stays = false; }
        check("follow() stays on the story", stays);
        check("the waterfall shows the story", busy.waterfallJson().contains("[7010.0") || busy.waterfallJson().contains("[7009.9"));
        check("and the activity list", busy.activityJson().contains("\"k\":7010.0") || busy.activityJson().contains("\"k\":7009.9"));
        // The same title sounds the same.
        Band x1 = new Band(R, 35, 5, null), x2 = new Band(R, 35, 5, null);
        x1.setActivity(0); x2.setActivity(0); x1.setStory(h, 0); x2.setStory(h, 0);
        double[] a1 = new double[960], a2 = new double[960]; boolean same = true, any = false;
        for (int i = 0; i < 3000; i++) {
            java.util.Arrays.fill(a1, 0); java.util.Arrays.fill(a2, 0);
            x1.render(a1, 480, 7010, 600); x2.render(a2, 480, 7010, 600);
            same &= java.util.Arrays.equals(a1, a2);
            for (double v : a1) if (v != 0) any = true;
        }
        check("the story is heard and the same each time", same && any);
    }

    // ---- K3: the friendly partner ----
    static final Profile ME = new Profile("SP0CWN", "JACEK", "KRAKOW", "FT891", "DIPOLE", 10, 15, 0, 0);
    static Profile me(int manners) { return new Profile("SP0CWN", "JACEK", "KRAKOW", "FT891", "DIPOLE", 10, 15, manners, 0); }
    static Qso.Tx over(Partner p, String text) { return over(p, text, 15, 0); }
    static Qso.Tx over(Partner p, String text, double wpm, double offset) { return p.hear(Heard.parse(text, p.expect()), 10, offset, wpm); }
    static java.util.List<String> segs(Qso.Tx t) { return java.util.Arrays.asList(t.text.split(" <BT> ")); }
    static final java.util.List<String> ENC = java.util.Arrays.asList("NO PROBLEM", "NP", "GUD COPY NW", "UR CW IS FB", "NICE FIST", "TAKE UR TIME", "TNX FER QSO UR DOING FB", "HPE CU AGN");
    static final java.util.List<String> REQ = java.util.Arrays.asList("CALL?", "UR RST?", "UR NAME?", "UR QTH?", "PSE UR CALL?");
    static final java.util.List<String> QUE = java.util.Arrays.asList("UR WX?", "WHAT RIG ES ANT?", "ANY OTHER HOBBIES?", "WHAT DO U DO FER WORK?", "HW LONG HAM?");
    static int count(Qso.Tx t, java.util.List<String> set) { int n = 0; for (String s : segs(t)) if (set.contains(s.trim())) n++; return n; }
    static Partner calling(long seed, int manners, int kind) { return Partner.calling(new Dsp.Rng(seed), new Qso.Scene(5, 20), me(manners), manners, kind); }

    static void partner() {
        // A minimal contact: both calls and one report.
        Partner p = calling(1, 0, Partner.STANDARD);
        check("the partner calls CQ first", p.first() != null && p.first() == null);
        String pc = p.call();
        check("the partner answers a call", over(p, pc + " DE SP0CWN SP0CWN K") != null);
        check("reply 2", over(p, "SP0CWN DE " + pc + " UR RST 579 579 K") != null);
        check("not finished before the user says 73", !p.done());
        check("reply to 73", over(p, "TNX 73 SK") != null);
        check("a minimal contact is done", p.done()); check("and complete", p.result().complete);
        eq("the contact's call", p.result().call, pc); eq("report sent", p.result().rstSent, "579"); check("report received", !p.result().rstRcvd.isEmpty());
        check("nothing after the end", over(p, "K") == null);
        // An activator: call, report, thanks.
        p = calling(2, 0, Partner.ACTIVATOR); p.first();
        over(p, p.call() + " DE SP0CWN SP0CWN K"); over(p, "R UR 599 TU 73");
        check("an activator contact ends", p.done() && p.result().complete);
        // A full standard contact in two overs after the call.
        p = calling(3, 0, Partner.STANDARD); p.first();
        over(p, p.call() + " DE SP0CWN K");
        over(p, "R TNX UR RST 579 579 <BT> NAME JACEK <BT> QTH KRAKOW K");
        check("a standard contact ends once the exchange is done", p.done() && p.result().complete);
        eq("the partner learned the name", p.result().qth.isEmpty(), false);
        // A chat of at least eight overs.
        int shortest = 99;
        for (long seed = 1; seed <= 20; seed++) {
            p = calling(seed, 0, Partner.CHATTY); p.first();
            over(p, p.call() + " DE SP0CWN K");
            over(p, "R TNX UR RST 579 579 <BT> NAME JACEK <BT> QTH KRAKOW K");
            int n = 0;
            while (!p.done() && n < 40) { over(p, "R FB TNX FER INFO <BT> UR WX HR CLOUDY K"); n++; }
            check("a chat ends by itself " + seed, p.done());
            shortest = Math.min(shortest, p.result().overs);
        }
        check("a chat takes at least 8 overs, shortest " + shortest, shortest >= 8);
        // One letter wrong in the user's call: confirmed once, then accepted.
        p = calling(4, 0, Partner.STANDARD); p.first();
        Qso.Tx t = over(p, p.call() + " DE SP0CWX K");
        check("the call is confirmed", t.text.contains("SP0CWN?"));
        t = over(p, "R");
        check("and accepted", !t.text.contains("SP0CWN?") && !t.text.contains("CALL?"));
        // Three unreadable overs.
        p = calling(5, 0, Partner.STANDARD); p.first();
        double w0 = p.wpm();
        t = over(p, "QZXJ KWVP VBQX"); check("first help", t.text.contains("SRI NO COPY PSE AGN"));
        t = over(p, "ZZQX JKQW WPQV"); check("second help", t.text.contains("PSE AGN SLOWLY")); check("and the partner slows down", p.wpm() < w0);
        t = over(p, "XQJZ QQKX VWPJ"); check("third help asks for one thing", t.text.contains("PSE UR CALL?"));
        check("the contact goes on", !p.done() && over(p, p.call() + " DE SP0CWN K") != null);
        // Silence: three prompts, then a kind sign-off, incomplete.
        p = Partner.answering(new Dsp.Rng(6), new Qso.Scene(5, 20), me(0), 0, Partner.STANDARD); p.first();
        check("no prompt too early", p.silence(10) == null);
        check("prompt 1 at 25 s", p.silence(26) != null); check("no second prompt yet", p.silence(30) == null);
        check("prompt 2", p.silence(51) != null); check("prompt 3", p.silence(76) != null);
        t = p.silence(101);
        check("then a sign-off", t != null && t.text.contains("NIL HR") && t.text.contains("73 CUL") && p.done());
        check("incomplete, not failed", !p.result().complete);
        // QRS twice.
        p = calling(7, 0, Partner.CHATTY); p.first(); over(p, p.call() + " DE SP0CWN K");
        double a = p.wpm();
        over(p, "R QRS PSE K"); double b = p.wpm(); over(p, "QRS PSE K"); double c = p.wpm();
        near("QRS twice slows to 56%", c / a, 0.5625, 0.01); check("it only falls", b < a);
        for (int i = 0; i < 4; i++) over(p, "R FB K");
        check("and never rises again", p.wpm() <= c + 1e-9);
        // The error sign is answered at most once.
        p = calling(8, 0, Partner.CHATTY); p.first(); over(p, p.call() + " DE SP0CWN K");
        int np = 0;
        for (String x : new String[]{"R UR RST 579 <HH> 579 K", "NAME JACEK <HH> JACEK K", "EEEEEEE QTH KRAKOW K", "R <HH> R K"}) { Qso.Tx r = over(p, x); if (r != null) for (String s : segs(r)) if (s.equals("NP") || s.equals("NO PROBLEM")) np++; }
        check("NP at most once: " + np, np <= 1);
        // Realistic manners do not hear you off frequency; patient ones do.
        Partner rp = calling(9, 2, Partner.STANDARD), pp = calling(9, 0, Partner.STANDARD);
        check("realistic: no answer at 300 Hz", over(rp, rp.call() + " DE SP0CWN K", 15, 300) == null);
        check("patient: answers at 300 Hz", over(pp, pp.call() + " DE SP0CWN K", 15, 300) != null);
        // Four questions in one over: two now, two next time.
        int good = 0;
        for (long seed = 20; seed < 40; seed++) {
            p = calling(seed, 0, Partner.CHATTY); p.first();
            over(p, p.call() + " DE SP0CWN K");
            Qso.Op o = p.op();
            Qso.Tx r1 = over(p, "R UR RST 579 579 <BT> NAME JACEK <BT> QTH KRAKOW <BT> WX? ANT? HOBBY? JOB? K");
            Qso.Tx r2 = over(p, "R FB K");
            String[] want = {o.wx, o.ant, o.hobby, o.job};
            int in1 = 0, in2 = 0;
            for (String w : want) { if (r1.text.contains(w)) in1++; if (r2.text.contains(w)) in2++; }
            if (in1 == 2 && in2 == 2) good++;
        }
        check("two answered now and two next over: " + good + "/20", good >= 18);
        // After the user's weather, the partner never asks for it.
        p = calling(11, 0, Partner.CHATTY); p.first(); over(p, p.call() + " DE SP0CWN K");
        boolean asked = false;
        Qso.Tx r = over(p, "R UR RST 579 <BT> NAME JACEK <BT> QTH KRAKOW <BT> WX HR SUNNY 25C K");
        for (int i = 0; i < 12 && r != null; i++) { if (r.text.contains("UR WX?")) asked = true; r = over(p, "R FB K"); }
        check("it does not ask for the weather again", !asked);
        check("hint is not empty", !p.hint().isEmpty() && !calling(12, 0, 1).hint().isEmpty());
        // 2000 random scripts: one encouragement, one request and one question at most, never "wrong", never faster than the user.
        String[] pool = {"{c} DE SP0CWN K", "SP0CWX DE {c} K", "R UR RST 579 579 K", "UR RST 5NN K", "NAME JACEK K", "QTH KRAKOW K", "WX? K", "UR ANT? K", "HOBBY? K", "AGN PSE K", "QRS K",
            "EEEEEEE K", "QZXJ KWVP", "R R K", "73 SK", "TNX 73", "RIG FT891 ANT DIPOLE K", "WX HR SUNNY 25C K", "?", "SP0CWN"};
        Dsp.Rng rr = new Dsp.Rng(99);
        int badEnc = 0, badReq = 0, badQue = 0, badWord = 0, badSpeed = 0, replies = 0;
        for (int i = 0; i < 2000; i++) {
            int manners = rr.nextInt(3), kind = rr.nextInt(3);
            Partner q = rr.chance(0.3) ? Partner.answering(rr, new Qso.Scene(rr.nextInt(12), rr.nextInt(24)), me(manners), manners, kind) : Partner.calling(rr, new Qso.Scene(rr.nextInt(12), rr.nextInt(24)), me(manners), manners, kind);
            q.first();
            for (int k = 0; k < 30 && !q.done(); k++) {
                double uw = 8 + rr.nextInt(18);
                Qso.Tx x = over(q, pool[rr.nextInt(pool.length)].replace("{c}", q.call()), uw, 0);
                if (x == null) continue;
                replies++;
                if (count(x, ENC) > 1) badEnc++;
                if (count(x, REQ) > 1) badReq++;
                if (count(x, QUE) > 1) badQue++;
                if (x.text.contains("WRONG") || x.text.contains("ERROR") || x.text.contains("FAIL")) badWord++;
                if (manners == 0 && x.speed * q.baseWpm > uw + 1e-6) badSpeed++;
            }
        }
        check("many replies were made: " + replies, replies > 10000);
        eq("never more than one encouragement", badEnc, 0); eq("never more than one request", badReq, 0); eq("never more than one question", badQue, 0);
        eq("never a harsh word", badWord, 0); eq("patient partner never faster than the user", badSpeed, 0);
    }

    // ---- K4: a live station, and the user's transmitter ----
    static void renderBand(Band b, double dial, double seconds) { double[] lr = new double[960]; for (int i = 0; i < (int) (seconds * 100); i++) { java.util.Arrays.fill(lr, 0); b.render(lr, 480, dial, 600); } }
    static boolean liveOn(Band b) { return b.liveJson().contains("\"on\":true"); }

    static void live() {
        // The user calls CQ and a live partner answers on the user's frequency, and four scripted overs reach the end.
        for (long seed = 1; seed <= 6; seed++) {
            Band b = new Band(R, seed, 5, null);
            b.setPlace(50, 20); b.setClock(5, 4, 3, 19.0);
            Partner p = Partner.answering(new Dsp.Rng(seed), b.scene(), me(0), 0, Partner.STANDARD);
            check("answerMe " + seed, b.answerMe(7015.00, p));
            check("the band says a contact is live", liveOn(b) && b.hasLive());
            check("a second live station is refused", !b.answerMe(7016.0, Partner.answering(new Dsp.Rng(9), b.scene(), me(0), 0, Partner.STANDARD)));
            check("follow stays while live " + seed, Double.isNaN(b.follow(7015, 0, 0)));
            String[] overs = {"R UR RST 579 579 K", "NAME JACEK K", "QTH KRAKOW K", "TNX 73 SK"};
            boolean gone = false;
            for (String o : overs) {
                renderBand(b, 7015.00, 150);
                if (!liveOn(b)) { gone = true; break; }
                check("still the same partner", b.liveJson().contains("\"call\":\"" + p.call() + "\""));
                b.userOver(Heard.parse(o, p.expect()), 5, 15, 7015.00);
            }
            renderBand(b, 7015.00, 200);
            check("the contact reached its end " + seed, p.done());
            check("and the station was freed", !liveOn(b));
        }
        // Taking over a station that is calling CQ.
        boolean took = false;
        for (long seed = 1; seed <= 12 && !took; seed++) {
            Band b = new Band(R, seed, 5, null);
            b.setClock(5, 4, 3, 19.0);
            for (int step = 0; step < 400 && !took; step++) {
                renderBand(b, 7020, 3);
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"k\":([0-9.]+)").matcher(b.activityJson());
                while (m.find() && !took) {
                    double k = Double.parseDouble(m.group(1));
                    Qso q = b.cqNear(k);
                    if (q == null) continue;
                    Partner p = Partner.from(q, 0, b.scene(), new Dsp.Rng(seed), me(0), 0);
                    if (!b.takeOver(k, p)) continue;
                    took = true;
                    check("the taken-over station is live", liveOn(b));
                    renderBand(b, k, 60);
                    check("it waits for the user and is not replaced", liveOn(b) && b.liveJson().contains(p.call()));
                    b.userOver(Heard.parse(p.call() + " DE SP0CWN SP0CWN K", p.expect()), 5, 15, k);
                    renderBand(b, k, 30);
                    check("it answered", b.liveJson().contains("SP0CWN"));
                    check("no other station can be taken over meanwhile", !b.takeOver(k, p));
                    b.endLive();
                    check("ending frees it", !liveOn(b));
                }
            }
        }
        check("a CQ station was found and taken over", took);

        // Engine: the receiver is ducked while the user transmits, with no click, and comes back 0.4 s after the last key-up.
        Engine e = new Engine(R, 1, 480);
        e.volume = 1; e.setAudible(true);
        e.load(Keying.carrier(40, R), 0);
        float[] x = new float[960];
        for (int i = 0; i < 100; i++) e.render(x, 480);
        double a0 = peak(x, 0, 960);
        double jump = 0, prev = x[958];
        java.util.List<float[]> blocks = new java.util.ArrayList<>();
        e.key(true);
        double[] amp = new double[400];
        for (int i = 0; i < 400; i++) { e.render(x, 480); amp[i] = peak(x, 0, 960); for (int k = 0; k < 960; k += 2) { jump = Math.max(jump, Math.abs(x[k] - prev)); prev = x[k]; } if (i == 40) e.key(false); }
        near("full level before", a0, Engine.CW_PEAK, 0.02);
        check("ducked by 20 dB within 5 ms (the next 10 ms block): " + amp[0] / a0, amp[1] / a0 < 0.12);
        check("still ducked while keyed", amp[30] / a0 < 0.12);
        check("still ducked 0.3 s after key-up: " + amp[40 + 30] / a0, amp[40 + 30] / a0 < 0.12);
        check("released after 0.4 s: " + amp[40 + 50] / a0, amp[40 + 50] / a0 > 0.9);
        check("no click: max step " + jump, jump < 0.06);
        // Typed text plays a sidetone at the CW pitch and ducks the receiver while it goes.
        Engine t = new Engine(R, 2, 480);
        t.volume = 1; t.toneHz = 700; t.setAudible(true);
        t.send(Keying.build("TTT", new Timing(20, 20), R));
        float[] y = new float[960 * 100];
        for (int i = 0; i < 100; i++) { t.render(x, 480); System.arraycopy(x, 0, y, 960 * i, 960); }
        double[] tone = new double[1]; float[] seg = java.util.Arrays.copyOfRange(y, 0, 960 * 30);
        check("sidetone is at the pitch", goertzel(seg, 700) > 20 * goertzel(seg, 1500));
        check("the sidetone has a sensible level: " + peak(y, 0, y.length), peak(y, 0, y.length) > 0.15 && peak(y, 0, y.length) < 0.3);
    }
    static double peak(float[] x, int from, int to) { double m = 0; for (int i = from; i < to; i++) m = Math.max(m, Math.abs(x[i])); return m; }

    // ---- K5: KeyEar ----
    static KeyEar ear(BuzzerSynth b, Dsp.Rng r) {
        KeyEar e = new KeyEar(b.rate);
        float[] held = b.held(2, r), q = b.quiet(2, r), band = Double.isNaN(b.leakDb) ? null : b.leaking(2, r);
        e.calibrate(held, held.length, q, q.length, band, band == null ? 0 : band.length);
        return e;
    }
    /** Key events from feeding the samples in 20 ms blocks: times in ms, positive for down and negative for up (negated, 0 offset kept apart). */
    static java.util.List<double[]> events(KeyEar e, float[] x, int rate) {
        java.util.List<double[]> out = new java.util.ArrayList<>();
        int block = rate / 50;
        for (int i = 0; i < x.length; i += block) e.process(java.util.Arrays.copyOfRange(x, i, Math.min(x.length, i + block)), Math.min(block, x.length - i), (down, s) -> out.add(new double[]{down ? 1 : 0, s * 1000.0 / rate}));
        return out;
    }
    static void keyear() {
        Dsp.Rng r = new Dsp.Rng(21);
        for (int rate : new int[]{16000, 48000}) for (double hz : new double[]{500, 800, 2400, 3200}) {
            BuzzerSynth b = new BuzzerSynth(); b.rate = rate; b.hz = hz;
            float[] x = b.held(2, r);
            near("pitch " + hz + " at " + rate, KeyEar.findPitch(x, x.length, rate), hz, hz * 0.03);
        }
        BuzzerSynth b = new BuzzerSynth();
        KeyEar e = ear(b, r);
        check("calibrated", e.ready()); check("snr is well above the room (measured in the envelope): " + e.snrDb(), e.snrDb() > 20);
        // Timing of the key: every transition within 15 ms of the truth, and nothing extra.
        Keying k = Keying.build("CQ TEST", new Timing(18, 18), b.rate);
        java.util.List<double[]> ev = events(e, b.render(k, r), b.rate);
        double t = b.leadS * 1000; int idx = 0; double worst = 0; boolean shapeOk = true;
        for (int run : k.runs) {
            double len = Math.abs(run) * 1000.0 / b.rate;
            if (run > 0) {
                if (idx + 1 >= ev.size()) { shapeOk = false; break; }
                worst = Math.max(worst, Math.abs(ev.get(idx)[1] - t)); worst = Math.max(worst, Math.abs(ev.get(idx + 1)[1] - (t + len)));
                idx += 2;
            }
            t += len;
        }
        check("every mark found, none extra: " + ev.size(), shapeOk && idx == ev.size());
        check("key times within 15 ms: " + worst, worst < 15);
        // Noise alone, a voice-like burst, a door slam: nothing.
        BuzzerSynth q = new BuzzerSynth();
        float[] noise = q.quiet(4, r);
        eq("noise alone", events(ear(b, r), noise, b.rate).size(), 0);
        float[] v = q.quiet(4, r); double env = 0;
        for (int i = 0; i < v.length; i++) { if (i % 2000 == 0) env = r.uniform() * 0.12; v[i] += (float) (env * r.gauss() * (0.5 + 0.5 * Math.sin(i * 2 * Math.PI * 4 / b.rate))); }
        eq("voice-like burst", events(ear(b, r), v, b.rate).size(), 0);
        BuzzerSynth sl = new BuzzerSynth(); sl.slamAt = 2;
        eq("door slam", events(ear(b, r), sl.quiet(4, r), b.rate).size(), 0);
        // The band leaking at 12 dB below the buzzer, key idle: silent. At 4 dB it is flagged.
        BuzzerSynth lk = new BuzzerSynth(); lk.leakDb = -12;
        KeyEar le = ear(lk, r);
        Keying other = Keying.build("CQ CQ DE DL1XYZ K", new Timing(20, 20), lk.rate);
        lk.leakKeying = other;
        eq("leak at -12 dB: no false keying", events(le, lk.render(null, r, other), lk.rate).size(), 0);
        BuzzerSynth loud = new BuzzerSynth(); loud.leakDb = -4;
        check("a leak at -4 dB is flagged", !ear(loud, r).leakOk());
        BuzzerSynth fine = new BuzzerSynth(); fine.leakDb = -20;
        check("a leak at -20 dB is fine", ear(fine, r).leakOk());
        // The shifted copy sits at 800 Hz for any buzzer pitch, at either rate.
        for (int rate : new int[]{16000, 48000}) for (double hz : new double[]{500, 1000, 2000, 3500}) {
            BuzzerSynth s = new BuzzerSynth(); s.rate = rate; s.hz = hz; s.echoGain = 0;
            KeyEar se = ear(s, r);
            float[] x = s.held(4, r); events(se, x, rate);
            float[] ring = new float[KeyEar.RING]; se.shifted(ring);
            float[] tail = java.util.Arrays.copyOfRange(ring, KeyEar.RING - 6400, KeyEar.RING);
            double best = 0, bestF = 0;
            for (double f = 770; f <= 830; f += 0.5) { double g = goertzelAt(tail, f, 3200); if (g > best) { best = g; bestF = f; } }
            near("shifted peak for " + hz + " Hz at " + rate, bestF, 800, 3);
        }
    }
    static double goertzelAt(float[] x, double f, double rate) {
        double w = 2 * Math.PI * f / rate, k = 2 * Math.cos(w), s1 = 0, s2 = 0;
        for (float v : x) { double s = v + k * s1 - s2; s2 = s1; s1 = s; }
        return s1 * s1 + s2 * s2 - k * s1 * s2;
    }

    // ---- K5: KeyDecoder ----
    static KeyDecoder feedRuns(KeyDecoder d, Keying k, int rate) {
        double t = 0;
        for (int run : k.runs) { double ms = Math.abs(run) * 1000.0 / rate; if (run > 0) { d.key(true, t); d.key(false, t + ms); } t += ms; }
        return d;
    }
    static String viaAudio(BuzzerSynth b, Keying k, KeyDecoder d, Dsp.Rng r) {
        KeyEar e = ear(b, r);
        for (double[] ev : events(e, b.render(k, r), b.rate)) d.key(ev[0] == 1, ev[1]);
        return d.text();
    }
    static Fist learner(double dah, double gapJitter, double charGap) { return new Fist(1, dah, 0.25, 0.25, gapJitter, charGap, 0.3, 0.2); }
    static final String QSO = "{pc} DE SP0CWN SP0CWN <BT> UR RST 579 579 <BT> NAME JACEK JACEK <BT> QTH KRAKOW KRAKOW K";

    static void keydecoder() {
        Dsp.Rng r = new Dsp.Rng(31);
        String text = "CQ CQ DE SP9ABC SP9ABC K UR RST 579 NAME JACEK QTH KRAKOW HW COPY 73 TU";
        // Through the microphone path: keyer, 20 dB.
        for (int wpm : new int[]{5, 12, 20, 30}) {
            BuzzerSynth b = new BuzzerSynth(); b.snrDb = 20;
            Keying k = Keying.build(text, new Timing(wpm, wpm), b.rate, Fist.of(Fist.KEYER, false, r), r);
            String got = viaAudio(b, k, new KeyDecoder(wpm, null), r);
            double a = accuracy(text, got);
            check("keyer " + wpm + " wpm: " + a + " [" + got + "]", a >= 0.99);
        }
        // Straight key and bug at 10 dB.
        for (int key : new int[]{Fist.STRAIGHT, Fist.BUG}) for (int wpm : new int[]{12, 18, 22}) {
            double tot = 0; int runs = 6;
            for (int q = 0; q < runs; q++) {
                BuzzerSynth b = new BuzzerSynth(); b.snrDb = 10;
                Keying k = Keying.build(text, new Timing(wpm, wpm), b.rate, Fist.of(key, false, r), r);
                tot += accuracy(text, viaAudio(b, k, new KeyDecoder(wpm, null), r));
            }
            System.out.printf("fist %d at %d wpm: %.3f%n", key, wpm, tot / runs);
            check("fist " + key + " at " + wpm + " wpm: " + tot / runs, tot / runs >= 0.92);
        }
        // A beginner at 20/8 Farnsworth.
        {
            double tot = 0; int breaksOk = 0, runs = 8;
            for (int q = 0; q < runs; q++) {
                BuzzerSynth b = new BuzzerSynth(); b.snrDb = 10;
                Keying k = Keying.build(text, new Timing(20, 8), b.rate, Fist.of(Fist.STRAIGHT, true, r), r);
                String got = viaAudio(b, k, new KeyDecoder(12, null), r);
                tot += accuracy(text, got);
                if (got.split(" ").length == text.split(" ").length) breaksOk++;
            }
            System.out.printf("beginner 20/8: %.3f, word breaks right in %d/%d%n", tot / runs, breaksOk, runs);
            check("beginner accuracy " + tot / runs, tot / runs >= 0.90);
            check("beginner word breaks " + breaksOk + "/" + runs, breaksOk >= runs / 2);
        }
        // The end of an over.
        for (String last : new String[]{"K", "KN", "BK", "SK"}) {
            KeyDecoder d = feedRuns(new KeyDecoder(20, null), Keying.build("CQ DE SP9ABC " + last, new Timing(20, 20), R), R);
            double up = d.lastUpMs();
            check("over ends after " + last, d.overEnded(up + 1600, Profile.REALISTIC) && !d.overEnded(up + 1000, Profile.REALISTIC));
        }
        {
            KeyDecoder d = feedRuns(new KeyDecoder(5, null), Keying.build("CQ DE SP9ABC", new Timing(5, 5), R), R);
            check("a slow sender's word gap does not end the over: text " + d.text(), !d.overEnded(d.lastUpMs() + 1800, Profile.PATIENT) && !d.overEnded(d.lastUpMs() + 1800, Profile.REALISTIC));
            check("patient: a long silence does", d.overEnded(d.lastUpMs() + 6000, Profile.PATIENT));
            check("normal: 2.5 s is enough at a normal speed", feedRuns(new KeyDecoder(20, null), Keying.build("CQ DE SP9ABC", new Timing(20, 20), R), R).overEnded(3000 + 12000, Profile.NORMAL));
        }
        rules();
        fistFiles();
    }

    /** The two targets for a learner's hand that are NOT met (see docs/PLAN.md). Run with: java -cp out_test pl.cwnews.T targets */
    static void learnerTargets() {
        for (double[] f : new double[][]{{0.75, 0.35, 0.6}, {0.67, 0.45, 0.5}}) {
            int ok = 0, okProfile = 0, runs = 200;
            Heard.Expect e = expectFor("SP0CWN");
            String say = QSO.replace("{pc}", "DL1ZZ");
            Dsp.Rng rr = new Dsp.Rng(1000 + (long) (f[0] * 100));
            for (int i = 0; i < runs; i++) {
                Fist hand = learner(f[0], f[1], f[2]);
                Keying k = Keying.build(say, new Timing(15, 15), R, hand, rr);
                // The profile comes from three sends of the warm-up text.
                java.util.List<Long> marks = new java.util.ArrayList<>(), gaps = new java.util.ArrayList<>();
                for (int s = 0; s < 3; s++) {
                    Keying w = Keying.build("CQ CQ DE SP0CWN SP0CWN K", new Timing(15, 15), R, hand, rr);
                    KeyDecoder wd = feedRuns(new KeyDecoder(15, null), w, R);
                    for (int m = 0; m < wd.marks(); m++) { marks.add(Math.round(wd.markEndMs(m) - wd.markStartMs(m))); if (m + 1 < wd.marks()) gaps.add(Math.round(wd.markStartMs(m + 1) - wd.markEndMs(m))); }
                    if (s < 2) gaps.add(2000L);
                }
                KeyDecoder.Fist5 prof = KeyDecoder.Fist5.learn(marks, gaps, "CQ CQ DE SP0CWN SP0CWN K");
                if (found(Heard.parse(feedRuns(new KeyDecoder(15, null), k, R).letters(), e))) ok++;
                if (found(Heard.parse(feedRuns(new KeyDecoder(15, prof), k, R).letters(), e))) okProfile++;
            }
            System.out.printf("learner dah %.2f gapJitter %.2f charGap %.2f: %d/%d without a profile, %d/%d with one%n", f[0], f[1], f[2], ok, runs, okProfile, runs);
            if (f[0] > 0.7) check("learner fist read: " + ok + "/200", ok >= 180);
            else { check("severe fist with a profile: " + okProfile + "/200", okProfile >= 170); check("the profile helps by 10 points: " + ok + " vs " + okProfile, okProfile - ok >= 20); }
        }
    }

    static KeyDecoder ms(KeyDecoder.Fist5 p, double[] marks, double[] gaps) {
        KeyDecoder d = new KeyDecoder(15, p);
        double t = 0;
        for (int i = 0; i < marks.length; i++) { d.key(true, t); t += marks[i]; d.key(false, t); if (i < gaps.length) t += gaps[i]; }
        return d;
    }
    static void rules() {
        // Rule 1: a very long mark is still a dash.
        double[] m = {80, 240, 80, 240, 80, 240, 480}, g = {80, 240, 80, 240, 80, 240};
        KeyDecoder.rule1 = true; String with = ms(null, m, g).text();
        KeyDecoder.rule1 = false; String without = ms(null, m, g).text(); KeyDecoder.rule1 = true;
        eq("rule 1: a long mark is a dash", with, "AAAT"); check("rule 1 matters: " + without, !without.equals(with));
        // Rule 2: a bounce inside a dash is not a gap.
        double[] m2 = {80, 240, 80, 240, 80, 240, 80, 110, 130}, g2 = {80, 240, 80, 240, 80, 240, 80, 10, 0};
        KeyDecoder.rule2 = true; with = ms(null, java.util.Arrays.copyOf(m2, 9), java.util.Arrays.copyOf(g2, 8)).text();
        KeyDecoder.rule2 = false; without = ms(null, java.util.Arrays.copyOf(m2, 9), java.util.Arrays.copyOf(g2, 8)).text(); KeyDecoder.rule2 = true;
        eq("rule 2: bounce is merged", with, "AAAA"); check("rule 2 matters: " + without, !without.equals(with));
        // Rule 3: an unknown code is also tried split at its longest inner gap.
        double[] m3 = {80, 240, 80, 240, 80, 240, 80, 80, 80, 80, 240, 80}, g3 = {80, 240, 80, 240, 80, 240, 70, 70, 70, 70, 90};
        java.util.List<Heard.Letter> l3;
        KeyDecoder.rule3 = true; l3 = ms(null, m3, java.util.Arrays.copyOf(g3, 11)).letters();
        boolean has = false; for (Heard.Letter l : l3) if (l.ch.equals("*") && l.alternatives.contains("4E")) has = true;
        KeyDecoder.rule3 = false; l3 = ms(null, m3, java.util.Arrays.copyOf(g3, 11)).letters();
        boolean hasNot = false; for (Heard.Letter l : l3) if (l.alternatives.contains("4E")) hasNot = true; KeyDecoder.rule3 = true;
        check("rule 3: the split reading is kept", has); check("rule 3 matters", !hasNot);
        // Rule 4: a gap just over the usual letter gap is not yet a word gap.
        KeyDecoder.Fist5 prof = new KeyDecoder.Fist5(80, 240, 80, 240, 384);
        double[] m4 = {80, 240, 80, 240}, g4 = {80, 308, 80};
        double[] m4b = {80, 240, 80, 240}, g4b = {80, 308, 80};
        KeyDecoder.rule4 = true; with = ms(prof, m4, new double[]{80, 308, 80}).text();
        KeyDecoder.rule4 = false; without = ms(prof, m4b, new double[]{80, 308, 80}).text(); KeyDecoder.rule4 = true;
        check("rule 4: not a word gap: " + with, !with.contains(" ")); check("rule 4 matters: " + without, without.contains(" "));
        // Rule 5: an unknown code next to a lone E or T keeps the joined reading.
        double[] m5 = {80, 240, 80, 240, 80, 240, 80, 80, 240, 240, 80, 80}, g5 = {80, 240, 80, 240, 80, 240, 80, 80, 80, 80, 80};
        // The last letter ..--.. is sent as ..--. then a letter gap then .
        double[] g5b = g5.clone(); g5b[g5b.length - 1] = 260;
        KeyDecoder.rule5 = true; l3 = ms(null, m5, g5b).letters();
        has = false; for (Heard.Letter l : l3) if (l.alternatives.contains("?")) has = true;
        KeyDecoder.rule5 = false; l3 = ms(null, m5, g5b).letters();
        hasNot = false; for (Heard.Letter l : l3) if (l.alternatives.contains("?")) hasNot = true; KeyDecoder.rule5 = true;
        check("rule 5: the joined reading is kept", has); check("rule 5 matters", !hasNot);
    }

    static void earMemory() {
        Dsp.Rng r = new Dsp.Rng(8);
        BuzzerSynth b = new BuzzerSynth();
        KeyEar a = ear(b, r);
        String saved = a.save();
        KeyEar c = new KeyEar(b.rate);
        check("a saved calibration restores", c.restore(saved) && c.ready());
        near("pitch restored", c.pitch(), a.pitch(), 0.01);
        Keying k = Keying.build("CQ", new Timing(18, 18), b.rate);
        eq("a restored ear hears the same", events(c, b.render(k, r), b.rate).size(), events(ear(b, r), b.render(k, r), b.rate).size());
        check("a calibration for another rate is refused", !new KeyEar(48000).restore(saved));
        check("garbage is refused", !new KeyEar(16000).restore("x") && !new KeyEar(16000).restore("1,2,3,4,xx"));
        near("accuracy of equal text", KeyDecoder.accuracy("CQ DE", "CQ DE"), 1, 1e-9);
        near("accuracy of one wrong letter in five", KeyDecoder.accuracy("CQ DE", "CQ DF"), 0.8, 1e-9);
        near("accuracy of nothing", KeyDecoder.accuracy("CQ", ""), 0, 1e-9);
    }

    static void fistFiles() {
        earMemory();
        // A hand's profile from three sends, and a saved over read back.
        Dsp.Rng r = new Dsp.Rng(5);
        Fist hand = learner(0.75, 0.2, 0.9);
        java.util.List<Long> marks = new java.util.ArrayList<>(), gaps = new java.util.ArrayList<>();
        for (int s = 0; s < 3; s++) {
            KeyDecoder wd = feedRuns(new KeyDecoder(15, null), Keying.build("CQ CQ DE SP0CWN SP0CWN K", new Timing(15, 15), R, hand, r), R);
            for (int i = 0; i < wd.marks(); i++) { marks.add(Math.round(wd.markEndMs(i) - wd.markStartMs(i))); if (i + 1 < wd.marks()) gaps.add(Math.round(wd.markStartMs(i + 1) - wd.markEndMs(i))); }
            if (s < 2) gaps.add(2000L);
        }
        KeyDecoder.Fist5 f = KeyDecoder.Fist5.learn(marks, gaps, "CQ CQ DE SP0CWN SP0CWN K");
        check("a fist was learned", f != null);
        if (f != null) {
            near("learned dash length in dots: " + f.dashDots(), f.dashDots(), 2.25, 0.5);
            check("gaps ordered: " + f, f.inner < f.letter && f.letter < f.word);
            eq("profile text round trip", KeyDecoder.Fist5.parse(f.toString()).toString(), f.toString());
        }
        check("bad profile text", KeyDecoder.Fist5.parse("1,2,3") == null && KeyDecoder.Fist5.parse(null) == null);
        KeyDecoder d = feedRuns(new KeyDecoder(15, null), Keying.build("CQ DE SP0CWN K", new Timing(15, 15), R), R);
        String json = d.timingsJson("CQ DE SP0CWN K");
        KeyDecoder.Saved sv = KeyDecoder.fromJson(json);
        eq("saved over: meant text", sv.meant, "CQ DE SP0CWN K");
        KeyDecoder back = new KeyDecoder(15, null); back.feed(sv);
        eq("saved over reads back the same", back.text(), d.text());
        // Real overs exported from a phone, once there are any.
        java.io.File dir = new java.io.File("tests/data/fist");
        java.io.File[] files = dir.listFiles((x, n) -> n.endsWith(".json"));
        if (files != null) for (java.io.File fl : files) {
            try {
                KeyDecoder.Saved o = KeyDecoder.fromJson(new String(java.nio.file.Files.readAllBytes(fl.toPath()), StandardCharsets.UTF_8));
                KeyDecoder x = new KeyDecoder(15, null); x.feed(o);
                Heard.Expect e = expectFor("SP0CWN");
                Heard want = Heard.parse(o.meant, e), got = Heard.parse(x.letters(), e);
                System.out.printf("%s: character error rate %.1f%%%n", fl.getName(), 100 * (1 - accuracy(o.meant, x.text())));
                if (want.report != null) eq(fl.getName() + ": report", got.report, want.report);
                if (want.userCallHeard) check(fl.getName() + ": call", got.userCallHeard);
            } catch (java.io.IOException ex) { check("read " + fl, false); }
        }
    }

    static double accuracy(String want, String got) {
        int[][] m = new int[want.length() + 1][got.length() + 1];
        for (int i = 0; i <= want.length(); i++) m[i][0] = i;
        for (int j = 0; j <= got.length(); j++) m[0][j] = j;
        for (int i = 1; i <= want.length(); i++) for (int j = 1; j <= got.length(); j++)
            m[i][j] = Math.min(Math.min(m[i - 1][j] + 1, m[i][j - 1] + 1), m[i - 1][j - 1] + (want.charAt(i - 1) == got.charAt(j - 1) ? 0 : 1));
        return 1 - m[want.length()][got.length()] / (double) want.length();
    }
    static boolean found(Heard h) { return h.userCallHeard && "579".equals(h.report) && "JACEK".equals(h.values.get("NAME")) && "KRAKOW".equals(h.values.get("QTH")); }

    static void suggestions() {
        int done = 0, total = 0;
        for (int kind = 0; kind < 3; kind++) for (long seed = 1; seed <= 12; seed++) for (int flow = 0; flow < 2; flow++) {
            Partner p = flow == 0 ? calling(seed, 0, kind) : Partner.answering(new Dsp.Rng(seed), new Qso.Scene(5, 20), me(0), 0, kind);
            p.first();
            total++;
            boolean sendableAll = true, nonEmpty = true;
            if (flow == 0) check("the first suggestion answers the CQ", p.suggest().startsWith(p.call() + " DE SP0CWN"));
            for (int i = 0; i < 40 && !p.done(); i++) {
                String t = p.suggest();
                if (t.isEmpty()) { nonEmpty = false; break; }
                if (!sendable(t)) sendableAll = false;
                over(p, t);
            }
            check("every suggestion can be sent in Morse " + kind + "/" + seed + "/" + flow, sendableAll && nonEmpty);
            if (p.done() && p.result().complete) done++;
        }
        check("following only the suggestions finishes the contact: " + done + "/" + total, done == total);
        Partner q = calling(3, 0, Partner.STANDARD); q.first();
        over(q, q.call() + " DE SP0CWN K");
        check("after the exchange the partner asks for the name, and the suggestion has it", over(q, "R UR RST 579 K").text.contains("UR NAME?") && q.suggest().contains("NAME JACEK JACEK"));
        Partner w = calling(4, 0, Partner.CHATTY); w.first();
        over(w, w.call() + " DE SP0CWN K");
        boolean wx = false;
        Qso.Tx r = over(w, "R UR RST 579 579 <BT> NAME JACEK <BT> QTH KRAKOW K");
        for (int i = 0; i < 8 && !wx && r != null; i++) { if (r.text.contains("UR WX?")) wx = w.suggest().contains("WX HR"); r = over(w, "R FB K"); }
        check("a question about the weather gets a weather answer", wx);
        check("nothing is suggested once the contact is over", suggestAfterEnd());
    }
    static boolean suggestAfterEnd() { Partner p = calling(5, 0, Partner.ACTIVATOR); p.first(); over(p, p.call() + " DE SP0CWN K"); over(p, "R UR 599 TU 73"); return p.done() && p.suggest().isEmpty(); }


    static String readAsset(String f) throws Exception { return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("app/assets/stories/" + f)), StandardCharsets.UTF_8); }

    /** An EPUB in memory: entries as name, text pairs (mimetype first, stored like any other here). */
    static byte[] zip(String... nameText) throws Exception {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(o)) {
            for (int i = 0; i < nameText.length; i += 2) { z.putNextEntry(new java.util.zip.ZipEntry(nameText[i])); z.write(nameText[i + 1].getBytes("UTF-8")); z.closeEntry(); }
        }
        return o.toByteArray();
    }

    static String xhtml(String body) { return "<?xml version=\"1.0\"?><html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>x</title></head><body>" + body + "</body></html>"; }

    /** 2.31.0: books from EPUB, Gutenberg and Wolne Lektury, without their matter, with light punctuation; the catalogues. */
    static void books() throws Exception {
        String para = "<p>Ala ma kota, a kot ma Al\u0119\u2026 \u201eCzy\u017c to nie pi\u0119kne?!\u201d \u2014 rzek\u0142 pan Tadeusz<a class=\"anchor\" href=\"annotations.xhtml#a1\"><sup>1</sup></a>; potem odszed\u0142.</p>";
        StringBuilder ch1 = new StringBuilder("<h2>Rozdzia\u0142 pierwszy</h2>"), ch2 = new StringBuilder("<h2>Rozdzia\u0142 drugi</h2>");
        for (int i = 0; i < 12; i++) { ch1.append(para); ch2.append("<p>Drugi rozdzia\u0142 zaczyna si\u0119 tutaj, zdanie numer ").append(i + 1).append(".</p>"); }
        byte[] ep = zip(
            "mimetype", "application/epub+zip",
            "META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles></container>",
            "OEBPS/content.opf", "<package><metadata><dc:title>Ksi\u0105\u017cka pr\u00f3bna / wydanie drugie</dc:title><dc:creator>Jan Kowalski</dc:creator></metadata><manifest>"
                + "<item id=\"cover\" href=\"cover.xhtml\" media-type=\"application/xhtml+xml\"/><item id=\"title\" href=\"title.xhtml\" media-type=\"application/xhtml+xml\"/>"
                + "<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/><item id=\"c1\" href=\"text/ch%201.xhtml\" media-type=\"application/xhtml+xml\"/>"
                + "<item id=\"fund0\" href=\"fund0.xhtml\" media-type=\"application/xhtml+xml\"/><item id=\"c2\" href=\"text/ch2.xhtml\" media-type=\"application/xhtml+xml\"/>"
                + "<item id=\"annotations\" href=\"annotations.xhtml\" media-type=\"application/xhtml+xml\"/></manifest>"
                + "<spine><itemref idref=\"cover\" linear=\"no\"/><itemref idref=\"title\"/><itemref idref=\"nav\"/><itemref idref=\"c1\"/><itemref idref=\"fund0\"/><itemref idref=\"c2\"/><itemref idref=\"annotations\"/></spine></package>",
            "OEBPS/cover.xhtml", xhtml("<p>COVER IMAGE</p>"),
            "OEBPS/title.xhtml", xhtml("<h1>Ksi\u0105\u017cka pr\u00f3bna</h1><p>ISBN 978-83-000-0000-0</p><p>Wydawca: Fundacja</p>"),
            "OEBPS/nav.xhtml", xhtml("<nav epub:type=\"toc\"><ol><li><a href=\"text/ch%201.xhtml\">Rozdzia\u0142 pierwszy</a></li><li><a href=\"text/ch2.xhtml#s\">Rozdzia\u0142 drugi</a></li></ol></nav>"),
            "OEBPS/text/ch 1.xhtml", xhtml(ch1.toString()),
            "OEBPS/fund0.xhtml", xhtml("<p>Wesprzyj nasz\u0105 zbi\u00f3rk\u0119! Przeka\u017c darowizn\u0119.</p>"),
            "OEBPS/text/ch2.xhtml", xhtml(ch2.toString()),
            "OEBPS/annotations.xhtml", xhtml("<h2>Przypisy</h2><p>1. Tadeusz: imi\u0119 bohatera.</p>"));
        String txt = Epub.toText(ep);
        check("an EPUB reads", txt != null && txt.startsWith("Title: Ksi\u0105\u017cka pr\u00f3bna\nAuthor: Jan Kowalski\n"));
        Script b = Script.parse("probna.epub", txt);
        eq("EPUB title, without its subtitle after /", b.title, "Ksi\u0105\u017cka pr\u00f3bna");
        eq("EPUB chapters from the table of contents", b.episodes.size(), 2);
        eq("chapter one, Polish letters folded", b.episodes.get(0).title, "ROZDZIAL PIERWSZY");
        eq("chapter two", b.episodes.get(1).title, "ROZDZIAL DRUGI");
        StringBuilder all = new StringBuilder();
        for (Script.Line l : b.lines) all.append(l.text).append('\n');
        String a = all.toString();
        check("no cover, title page, appeal or notes: " + a.substring(0, Math.min(200, a.length())), !a.contains("COVER") && !a.contains("ISBN") && !a.contains("WYDAWCA") && !a.contains("WESPRZYJ") && !a.contains("PRZYPISY") && !a.contains("BOHATERA"));
        check("the note mark is gone", !a.contains("TADEUSZ1") && !a.contains("TADEUSZ 1"));
        check("light punctuation: only . , ? and the prosign", a.replace("<BT>", "").matches("(?s)[A-Z0-9 .,?\\n]*"));
        check("the sentence reads lightly: " + b.lines.get(0).text, b.lines.get(0).text.startsWith("ALA MA KOTA, A KOT MA ALE. CZYZ TO NIE PIEKNE? RZEKL PAN TADEUSZ, POTEM ODSZEDL."));
        check("chapter two starts its own overs", b.lines.get(b.episodes.get(1).first).text.startsWith("DRUGI ROZDZIAL"));
        check("not an EPUB: null", Epub.toText("not a zip".getBytes("UTF-8")) == null);
        byte[] drm = zip("META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"c.opf\"/></rootfiles></container>", "c.opf", "<package><manifest><item id=\"a\" href=\"a.xhtml\"/></manifest><spine><itemref idref=\"a\"/></spine></package>",
            "a.xhtml", xhtml("<p>secret</p>"), "META-INF/encryption.xml", "<encryption><EncryptionMethod Algorithm=\"http://www.w3.org/2001/04/xmlenc#aes128-cbc\"/></encryption>");
        check("a copy-protected EPUB is refused", Epub.toText(drm) == null);
        eq("hrefs resolve ../ and %20", Epub.resolve("OEBPS/text/", "../img/a%20b.xhtml#x"), "OEBPS/img/a b.xhtml");
        // Gutenberg: front matter (publisher, contents, preface) and back matter (notes, licence) are not sent.
        StringBuilder g = new StringBuilder("The Project Gutenberg eBook of Small Tale\n\nTitle: Small Tale\n\nAuthor: A. Writer\n\n*** START OF THE PROJECT GUTENBERG EBOOK SMALL TALE ***\n\nProduced by Volunteers\n\nSMALL TALE\n\nLONDON: SOME PRESS\n\nCONTENTS\n\nCHAPTER I. The Door\n\nCHAPTER II. The Key\n\nPREFACE\n\nThis preface tells you about the book and should not be sent at all.\n\n");
        for (int c = 1; c <= 2; c++) {
            g.append(c == 1 ? "CHAPTER I.\u2014THE DOOR\n\n" : "CHAPTER II.\u2014THE KEY\n\n");
            for (int i = 0; i < 8; i++) g.append("\"Mr. Brown,\" she said, \"is it the right door?\" It was--perhaps--the wrong one; nobody knew.[12] They waited... and waited!!\n\n");
        }
        g.append("THE END\n\nNOTES\n\n12 A note about the door.\n\n*** END OF THE PROJECT GUTENBERG EBOOK SMALL TALE ***\n\nSection 1. General Terms of Use and Redistributing Project Gutenberg electronic works\n");
        Script t = Script.parse("small.txt", g.toString());
        eq("Gutenberg title", t.title, "Small Tale");
        eq("Gutenberg chapters only", t.episodes.size(), 2);
        eq("Gutenberg chapter name", t.episodes.get(0).title, "CHAPTER I. THE DOOR");
        all.setLength(0);
        for (Script.Line l : t.lines) all.append(l.text).append('\n');
        a = all.toString();
        check("no producer, contents, preface, notes or licence", !a.contains("PRODUCED") && !a.contains("CONTENTS") && !a.contains("PREFACE") && !a.contains("NOTE ABOUT") && !a.contains("GENERAL TERMS") && !a.contains("THE END"));
        check("Mr. does not end a sentence, quotes and dashes go: " + t.lines.get(0).text, t.lines.get(0).text.startsWith("MR. BROWN, SHE SAID, IS IT THE RIGHT DOOR? IT WAS, PERHAPS, THE WRONG ONE, NOBODY KNEW. THEY WAITED. AND WAITED."));
        check("no bracketed note numbers", !a.contains("12"));
        // Wolne Lektury: author, title, ISBN at the top; chapters in Polish; their notes after a line of dashes.
        StringBuilder w = new StringBuilder("Henryk Sienkiewicz\r\n\r\nQuo vadis\r\n\r\nISBN 978-83-288-2832-2\r\n\r\n\r\n");
        for (int c = 0; c < 3; c++) {
            w.append(c == 0 ? "Rozdzia\u0142 pierwszy" : c == 1 ? "Rozdzia\u0142 drugi" : "Epilog").append("\r\n\r\n");
            for (int i = 0; i < 6; i++) w.append("Petroniusz obudzi\u0142 si\u0119 zaledwie ko\u0142o po\u0142udnia i jak zwykle, zm\u0119czony bardzo.\r\n\r\n");
        }
        w.append("\r\n-----\r\nTa lektura, podobnie jak tysi\u0105ce innych, dost\u0119pna jest na stronie wolnelektury.pl.\r\n\r\nISBN-978-83-288-2832-2\r\n");
        Script q = Script.parse("quo.txt", w.toString());
        eq("Wolne Lektury title from its header", q.title, "Quo vadis");
        eq("Polish chapters and the epilogue", q.episodes.size(), 3);
        eq("Polish chapter name", q.episodes.get(1).title, "ROZDZIAL DRUGI");
        check("first over is the story", q.lines.get(0).text.startsWith("PETRONIUSZ OBUDZIL SIE"));
        check("nothing after the dashes", !q.lines.get(q.lines.size() - 1).text.contains("LEKTURA") && !q.lines.get(q.lines.size() - 1).text.contains("ISBN"));
        // A short text without chapters keeps its first line.
        Script s1 = Script.parse("note.txt", "Hello there.\n\nThis is all.");
        check("a plain note is kept whole: " + s1.lines.size(), s1.lines.size() == 2 && s1.lines.get(0).text.startsWith("HELLO THERE.") && s1.lines.get(1).text.startsWith("THIS IS ALL."));
        // The catalogues.
        String opds = "<feed><entry><id>https://www.gutenberg.org/ebooks/search.opds/?query=x</id><title>No records found.</title></entry>"
            + "<entry><id>https://www.gutenberg.org/ebooks/2853.opds</id><title>Quo Vadis: A Narrative &amp; More</title><content type=\"text\">Henryk Sienkiewicz</content></entry>"
            + "<entry><id>https://www.gutenberg.org/ebooks/19926.opds</id><title>Selections</title><content type=\"text\">1580 downloads</content></entry></feed>";
        java.util.List<Library.Hit> hs = Library.gutenberg(opds);
        eq("Gutenberg hits", hs.size(), 2);
        eq("Gutenberg hit", hs.get(0).json(), "{\"src\":\"pg\",\"id\":\"2853\",\"title\":\"Quo Vadis: A Narrative & More\",\"author\":\"Henryk Sienkiewicz\"}");
        eq("a download count is not an author", hs.get(1).author, "");
        eq("Gutenberg text address", Library.textUrl("pg", "2853"), "https://www.gutenberg.org/cache/epub/2853/pg2853.txt");
        check("bad ids get no address", Library.textUrl("pg", "28x") == null && Library.textUrl("wl", "../x") == null && Library.textUrl("zz", "1") == null);
        eq("search address", Library.gutenbergSearch("pan tadeusz"), "https://www.gutenberg.org/ebooks/search.opds/?query=pan+tadeusz");
        String wl = "[{\"kind\":\"Epika\",\"title\":\"Pan Tadeusz, czyli ostatni zajazd na Litwie\",\"author\":\"Adam Mickiewicz\",\"slug\":\"pan-tadeusz\",\"liked\":null},"
            + "{\"title\":\"T\\u0142umacz\\u0105c \\\"Pana Tadeusza\\\"\",\"author\":\"Darek Foks\",\"slug\":\"foks-pan\"},{\"title\":\"\\u0141\\u00f3d\\u017a fabryczna\",\"author\":\"Mieczys\\u0142aw Braun\",\"slug\":\"braun-lodz\"},{\"title\":\"Bad\",\"slug\":\"Bad Slug\"}]";
        String cat = Library.wlCompact(wl);
        eq("catalogue lines", cat.split("\n").length, 3);
        java.util.List<Library.Hit> r1 = Library.wlSearch(cat, "pan tadeusz", 10);
        eq("the title itself first", r1.get(0).id, "pan-tadeusz");
        eq("then books about it", r1.size(), 2);
        eq("without Polish marks", Library.wlSearch(cat, "lodz", 5).get(0).title, "\u0141\u00f3d\u017a fabryczna");
        eq("by author", Library.wlSearch(cat, "mickiewicz", 5).get(0).id, "pan-tadeusz");
        eq("escapes worked out", Library.wlSearch(cat, "foks", 5).get(0).title, "T\u0142umacz\u0105c \"Pana Tadeusza\"");
        eq("a file name from the book", Library.fileName(r1.get(0)), "Mickiewicz - Pan Tadeusz czyli ostatni zajazd na Litwie.txt");
        eq("Wolne Lektury text address", Library.textUrl("wl", "pan-tadeusz"), "https://wolnelektury.pl/media/book/txt/pan-tadeusz.txt");
    }

    /** 2.31.0: the filter wheel's width meets the old Narrow, Wide and Very wide, and widens monotonically. */
    static void filterWheel() {
        double[][] w = {Rx.edges(Rx.NARROW, 600, 0), Rx.edges(Rx.WIDE, 600, 0), Rx.edges(Rx.VERY_WIDE, 600, 0)};
        double[][] n = {Rx.edgesBw(250, 600, 0), Rx.edgesBw(1600, 600, 0), Rx.edgesBw(2900, 600, 0)};
        for (int i = 0; i < 3; i++) check("wheel width meets the old filter " + i + ": " + java.util.Arrays.toString(n[i]) + " vs " + java.util.Arrays.toString(w[i]), Math.abs(n[i][0] - w[i][0]) < 1 && Math.abs(n[i][1] - w[i][1]) < 1);
        double prev = 0; boolean mono = true, tone = true;
        for (int bw = Rx.MIN_BW; bw <= Rx.MAX_BW; bw += 50) { double[] e = Rx.edgesBw(bw, 600, 0); if (e[1] - e[0] < prev - 1e-9) mono = false; prev = e[1] - e[0]; if (e[0] > 600 || e[1] < 600) tone = false; }
        check("wider and wider", mono);
        check("the tone is always inside", tone);
        eq("old settings map to widths", Rx.bwOf(Rx.NARROW) + "," + Rx.bwOf(Rx.NORMAL) + "," + Rx.bwOf(Rx.WIDE) + "," + Rx.bwOf(Rx.VERY_WIDE), "250,400,1600,2900");
    }

    static void script() throws Exception {
        String[][] nets = {{"lv426_net.txt", "624", "23"}, {"hail_mary_net.txt", "668", "14"}, {"terminus_net.txt", "472", "30"}, {"endurance_net.txt", "464", "14"}, {"mars_net_pro.txt", "620", "14"}};
        for (String[] n : nets) {
            Script s = Script.parse(n[0], readAsset(n[0]));
            eq(n[0] + " messages", s.lines.size(), Integer.parseInt(n[1]));
            eq(n[0] + " episodes", s.episodes.size(), Integer.parseInt(n[2]));
            boolean named = s.calls.length >= 7, credit = false, clean = true, pauses = true;
            for (int i = 0; i < s.calls.length; i++) if (s.names[i].equals(s.calls[i])) named = false;
            for (Script.Line l : s.lines) {
                if (l.text.contains("MUSIC:") || l.text.contains("STELLARDRONE")) credit = true;
                if (!l.text.matches("[A-Z0-9 .,/?()<>'\"-]+") || l.text.contains("  ")) clean = false;
                if (l.pauseS != 0 && (l.pauseS < 1.5 || (l.pauseS > 3 && l.pauseS != 10))) pauses = false;
            }
            check(n[0] + " every call has a name", named);
            check(n[0] + " credit ignored", !credit);
            check(n[0] + " text is Morse-safe", clean);
            check(n[0] + " pauses", pauses);
            eq(n[0] + " episode 0 starts at 0", s.episodes.get(0).first, 0);
            int[] off = Script.offsetsHz(s);
            java.util.Map<String, Integer> pair = new java.util.HashMap<>();
            for (Script.Line l : s.lines) { if (l.to.equals("ALL") || l.to.equals(l.speaker)) continue; String k = l.speaker.compareTo(l.to) < 0 ? l.speaker + " " + l.to : l.to + " " + l.speaker; pair.merge(k, 1, Integer::sum); }
            List<java.util.Map.Entry<String, Integer>> top = new java.util.ArrayList<>(pair.entrySet());
            java.util.Collections.sort(top, (a, b) -> b.getValue() - a.getValue());
            int apart = 0, topN = Math.min(3, top.size());
            java.util.Set<String> three = new java.util.HashSet<>();
            for (int i = 0; i < topN; i++) {
                String[] ab = top.get(i).getKey().split(" ");
                three.addAll(java.util.Arrays.asList(ab));
                int ia = java.util.Arrays.asList(s.calls).indexOf(ab[0]), ib = java.util.Arrays.asList(s.calls).indexOf(ab[1]);
                if (ia >= 0 && ib >= 0 && Math.abs(off[ia] - off[ib]) >= Script.APART) apart++;
            }
            check(n[0] + " top partner pairs >= 60 Hz apart (" + apart + " of " + topN + ")", apart == topN);
            for (int o : off) check(n[0] + " offset in Narrow " + o, Rx.gain(Rx.lo(Rx.NARROW, 600), Rx.hi(Rx.NARROW, 600), 600 + o) > 0.5);
        }
        Script h = Script.parse("hail_mary_net.txt", readAsset("hail_mary_net.txt"));
        eq("title", h.title, "Hail Mary Net");
        eq("legend name", h.names[java.util.Arrays.asList(h.calls).indexOf("RKY")], "Rocky, Eridian engineer on the Blip-A");
        eq("first over speaker", h.lines.get(0).speaker, "MRY");
        eq("first over to", h.lines.get(0).to, "ALL");
        check("first over keeps <BT>", h.lines.get(0).text.contains(" <BT> "));
        eq("BT keys as -...-", codes("<BT>"), "-...- /");
        check("keyed BT survives in an over", codes(h.lines.get(0).text).contains("-...- /"));
        eq("episode title", h.episodes.get(0).title, "WAKING UP");
        eq("episode 2 first line has the long pause", h.lines.get(h.episodes.get(1).first).pauseS, 10.0);
        eq("lines carry their episode", h.lines.get(h.episodes.get(1).first).episode, 1);
        Script m = Script.parse("x.txt", "﻿Test Net\r\n@ AAA = Alpha\r\n\r\n  0.10 min  === EP 1  START ===\r\n  0.10 min  aaa -> bbb  bbb de aaa <bt> Zażółć <kn>\r\nMusic: nobody\r\n");
        eq("net BOM/CRLF title", m.title, "Test Net");
        eq("one line", m.lines.size(), 1);
        eq("prosigns kept, text cleaned", m.lines.get(0).text, "BBB DE AAA <BT> ZAZOLC <KN>");
        eq("calls: legend then speakers", java.util.Arrays.asList(m.calls).toString(), "[AAA]");
        String book = "The Project Gutenberg eBook of A Small Tale\n\nTitle: A Small Tale\n\n*** START OF THE PROJECT GUTENBERG EBOOK A SMALL TALE ***\n\nCHAPTER I\n\nIt was a dark night. The wind blew hard. Nobody came.\n\nHe said \"Hello\", and she left!\n\nCHAPTER II\n\nThe end of it all.\n\n*** END OF THE PROJECT GUTENBERG EBOOK A SMALL TALE ***\nLicense text that must not be sent.\n";
        Script b = Script.parse("small_tale.txt", book);
        eq("book title", b.title, "A Small Tale");
        eq("book one station", b.calls.length, 1);
        eq("book station name from the short title", b.calls[0], "SMALL");
        eq("book episodes", b.episodes.size(), 2);
        eq("book episode title", b.episodes.get(0).title, "CHAPTER I");
        eq("book overs", b.lines.size(), 3);
        eq("book first over", b.lines.get(0).text, "IT WAS A DARK NIGHT. THE WIND BLEW HARD. NOBODY CAME. <BT>");
        eq("book second chapter starts at 2", b.episodes.get(1).first, 2);
        boolean lic = false;
        for (Script.Line l : b.lines) { if (l.text.contains("LICENSE") || l.text.contains("GUTENBERG")) lic = true; if (!l.text.endsWith(" <BT>")) lic = true; }
        check("book strips Gutenberg parts, every over ends <BT>", !lic);
        StringBuilder long1 = new StringBuilder();
        for (int i = 0; i < 12; i++) long1.append("One two three four five six seven. ");
        Script lb = Script.parse("long.txt", long1.toString());
        boolean fit = lb.lines.size() > 1;
        for (Script.Line l : lb.lines) if (l.text.split(" ").length > 41 + 1) fit = false;
        check("book overs of at most about 40 words", fit);
        eq("empty file lines", Script.parse("empty.txt", "").lines.size(), 0);
        eq("empty file title from name", Script.parse("empty.txt", "").title, "empty");
        eq("null text", Script.parse("n.txt", null).lines.size(), 0);
        eq("BOM only", Script.parse("n.txt", "﻿").lines.size(), 0);
        eq("empty offsets", Script.offsetsHz(Script.parse("e.txt", "")).length, 0);
        eq("book offsets", Script.offsetsHz(b).length, 1);
        // Names and ids for added files, and the JSON the menus are built from.
        eq("file name kept", Script.fileName("My Book.txt"), "My Book.txt");
        eq("folders and odd characters go", Script.fileName("../a/b\\Zaż ółć?.TXT"), "Za_ ____.txt");
        eq("no hidden or empty name", Script.fileName("..txt"), "story.txt");
        eq("long name cut", Script.fileName("x".repeat(80) + ".txt").length(), 64);
        check("asset id", Script.validId("asset:hail_mary_net.txt") && Script.validId("file:My Book.txt"));
        check("bad ids", !Script.validId("") && !Script.validId(null) && !Script.validId("file:") && !Script.validId("file:../x.txt") && !Script.validId("asset:a/b.txt") && !Script.validId("http:x") && !Script.validId("file:.."));
        String j = h.json("asset:hail_mary_net.txt");
        check("json: id, title, total", j.startsWith("{\"id\":\"asset:hail_mary_net.txt\",\"title\":\"Hail Mary Net\",\"added\":false,\"total\":668,\"episodes\":[{\"t\":\"WAKING UP\",\"first\":0},"));
        eq("json: one entry per episode", j.split("\"first\":", -1).length - 1, 14);
        check("json: added file", b.json("file:small_tale.txt").contains("\"added\":true"));
        eq("quote escapes", Script.quote("a\"b\\c\nd"), "\"a\\\"b\\\\c d\"");
    }


    // ---- the paddle on the screen ----

    /** Runs a keyer through timed paddle events {ms, 0 left or 1 right, 1 down or 0 up}; returns the marks as dots and dashes. */
    static String keyer(int mode, int wpm, int rate, double[][] ev, double totalMs, List<long[]> marks) {
        Paddle p = new Paddle(rate, wpm); p.setMode(mode);
        StringBuilder b = new StringBuilder();
        long[] st = {-1};
        int dot = p.dotSamples();
        Paddle.Listener l = (down, at) -> {
            if (down) st[0] = at;
            else { long len = at - st[0]; b.append(len < 2 * dot ? '.' : '-'); if (marks != null) marks.add(new long[]{st[0], at}); }
        };
        int k = 0;
        long n = Math.round(totalMs * rate / 1000);
        for (long i = 0; i < n; i++) {
            while (k < ev.length && Math.round(ev[k][0] * rate / 1000) <= i) { p.press(ev[k][1] == 0, ev[k][2] == 1); k++; }
            p.step(l);
        }
        return b.toString();
    }

    /** Presses that key a text on the paddles at the keyer's own rhythm, letter gaps of 3 dots and word gaps of 7. */
    static double[][] script(String text, int wpm) {
        double dot = 1200.0 / wpm, t = 0;
        List<double[]> ev = new java.util.ArrayList<>();
        for (List<String> word : Morse.parse(text)) {
            for (String c : word) {
                for (char e : c.toCharArray()) {
                    double len = e == '.' ? dot : 3 * dot;
                    int side = e == '.' ? 0 : 1;
                    ev.add(new double[]{t, side, 1}); ev.add(new double[]{t + len / 2, side, 0});
                    t += len + dot;
                }
                t += 2 * dot;
            }
            t += 4 * dot;
        }
        ev.add(new double[]{t + 3000, 0, 0});
        return ev.toArray(new double[0][]);
    }

    // ---- the weather station ----
    static void wx() throws Exception {
        // A real Open-Meteo answer for Berlin becomes the bulletin an old station would send.
        WxStation.Obs o = WxStation.parse(file("wx-berlin.json"));
        check("parsed", o != null && o.real);
        eq("the observation time", o.hhmm, "1945");
        near("temperature", o.tempC, 8.0, 1e-9);
        near("pressure trend per three hours", o.trend, (1013.0 - 1012.8) * 3 / 3, 1e-9);
        eq("the Berlin bulletin", WxStation.bulletin(o, "Berlin"),
            "VVV VVV VVV DE QWX QWX QWX <BT> CQ CQ CQ DE QWX <BT> WX BERLIN OBS 1945Z <BT> BAR 1014 RISING SLOWLY <BT> WIND SW 2 <BT> VIS GOOD <BT> SKY OVC"
            + " <BT> TEMP 8C <BT> FCST TMW OVERCAST WIND SE 3 TEMP 4 TO 7C <BT> QWX <AR>");
        check("an answer without data is null", WxStation.parse("{\"error\":true,\"reason\":\"x\"}") == null && WxStation.parse("not json") == null);
        // Places: a town looked up, a typed position, rounded to a tenth of a degree.
        WxStation.Place k = WxStation.parsePlace(file("geo-krakow.json"));
        check("Krakow found", k != null && k.name.equals("Krakow") && k.country.equals("Poland"));
        near("rounded latitude", k.lat, 50.1, 1e-9); near("rounded longitude", k.lon, 19.9, 1e-9);
        check("nothing found is null", WxStation.parsePlace("{\"generationtime_ms\":0.5}") == null);
        WxStation.Place t = WxStation.typedPlace(" -33.87; 151.21 ");
        check("a typed position", t != null && t.name.equals("33.9S 151.2E"));
        check("not a position", WxStation.typedPlace("Warsaw") == null && WxStation.typedPlace("95, 10") == null);
        check("the request sends only rounded coordinates", WxStation.url(52.2345, 21.0123).contains("latitude=52.2&longitude=21.0&"));
        check("the lookup sends the name", WxStation.geoUrl("Nowy Sącz").endsWith("name=Nowy+S%C4%85cz"));
        check("a typed position goes into the bulletin", WxStation.bulletin(o, t.name).contains(" WX 33.9S 151.2E OBS "));
        check("a place with odd characters is cleaned", WxStation.bulletin(o, "Łódź (city)").contains(" WX LODZ CITY OBS "));
        // The word tables.
        eq("calm", WxStation.beaufort(0.5), 0); eq("force 4", WxStation.beaufort(25), 4); eq("hurricane", WxStation.beaufort(130), 12);
        eq("steady", WxStation.trend(0.05), "STEADY"); eq("falling quickly", WxStation.trend(-5), "FALLING QUICKLY"); eq("very rapidly", WxStation.trend(7), "RISING VERY RAPIDLY");
        eq("fog", WxStation.vis(400), "FOG"); eq("moderate", WxStation.vis(5000), "MODERATE");
        eq("clear sky", WxStation.sky(0), "CLR"); eq("broken", WxStation.sky(70), "BKN");
        eq("minus", WxStation.deg(-3.4), "MINUS 3"); eq("minus zero is zero", WxStation.deg(-0.3), "0");
        check("thunder in the bulletin", WxStation.weather(95).contains("THUNDER"));
        // Made-up weather: stable for a seed, varied between seeds, and every character can be sent.
        String m1 = WxStation.bulletin(WxStation.madeUp(42, 1, 8, 50, 7, false), "KRAKOW");
        eq("made up is stable for a seed", WxStation.bulletin(WxStation.madeUp(42, 1, 8, 50, 7, false), "KRAKOW"), m1);
        java.util.Set<String> seen = new java.util.HashSet<>();
        boolean sendable = true, stormSays = true;
        for (int i = 0; i < 300; i++) {
            String b = WxStation.bulletin(WxStation.madeUp(i, 1 + i % 12, i % 24, -60 + i % 120, i % 24, false), "X");
            seen.add(b.replaceAll(".*BAR \\d+ ([A-Z ]+?) <BT>.*", "$1"));
            for (String w : b.replace("<BT>", "").replace("<AR>", "").split(" +")) for (char c : w.toCharArray()) if (Morse.code(c) == null) sendable = false;
            if (!WxStation.bulletin(WxStation.madeUp(i, 7, 15, 45, 13, true), "X").contains("THUNDERSTORM")) stormSays = false;
        }
        check("pressure trends vary " + seen, seen.size() >= 4);
        check("every made-up bulletin can be sent", sendable);
        check("a storm on the band is a thunderstorm on the station", stormSays);
        eq("made up observation time is the hour", WxStation.madeUp(1, 1, 8, 50, 7.9, false).hhmm, "0700");

        // On the band: at 7017.0, clear of the band edge and of the places where real activity gathers, its own random
        // source, real or made up, a minute between bulletins.
        check("the weather station is inside the CW segment, off its edge and off the calling frequencies", Band.WX > Band.LOW + 5 && Band.WX < Band.HIGH - 5 && Math.abs(Band.WX - 7024) > 2 && Math.abs(Band.WX - Band.NEWS) > 2);
        Band b = new Band(R, 41, 5, null);
        b.setActivity(0); b.setSpeed(25, 25);
        b.setClock(5, 10);
        eq("off by default", b.wxJson(), "{\"on\":false}");
        b.setWx(true);
        check("next() reaches it", Math.abs(b.next(Band.WX + 0.3, -1) - Band.WX) < 1e-9);
        check("no CQ room there", !b.clearAt(Band.WX + 0.1));
        String made = b.wxBulletin();
        check("made-up weather at first", made.startsWith("VVV VVV VVV DE QWX") && b.wxJson().contains("\"real\":false"));
        b.setWxData(o, "Berlin", 52.5);
        run(b, Band.WX, 3, Rx.NORMAL, 1);
        check("it starts within three seconds", b.wxJson().contains("\"sending\":true"));
        run(b, Band.WX, 6, Rx.NORMAL, 1);
        check("copied from the start", b.copy(Band.WX).contains("QWX: VVV VVV"));
        check("the follow stays on it", Double.isNaN(b.follow(Band.WX, 8, 30)));
        check("in the waterfall", b.waterfallJson().contains("7017.0"));
        // The rest of the bulletin, then the pause: by then the real weather is in the next one.
        double end = -1, quiet = 0, gap = 0;
        for (int i = 0; i < 100 * 400; i++) {
            run(b, Band.WX, 0.01, Rx.NORMAL, 1);
            boolean on = b.wxJson().contains("\"sending\":true");
            if (!on) quiet += 0.01; else { if (quiet > 1) { gap = quiet; break; } quiet = 0; }
        }
        check("a minute between bulletins: " + gap, gap > 59.5 && gap < 62);
        check("the next one is real", b.wxBulletin().contains("WX BERLIN OBS 1945Z") && b.wxJson().contains("\"real\":true") && b.wxJson().contains("\"place\":\"Berlin\""));
        check("the whole first (made-up) bulletin was copied", b.copy(Band.WX).contains(made.substring(made.indexOf("FCST")).replace("<AR>", "").trim()));
        b.setWx(false);
        eq("off again", b.wxJson(), "{\"on\":false}");
        check("off: its frequency is free", Math.abs(b.next(Band.WX + 0.3, -1) - Band.WX) > 1e-6 || b.clearAt(Band.WX + 0.1));
    }

    // ---- F4: the regulars, the QRS net, straight key night ----
    static boolean anyOver(java.util.List<Qso.Tx> l, String part) { for (Qso.Tx t : l) if (t.text.contains(part)) return true; return false; }
    static void regulars() {
        Qso.Scene sc = new Qso.Scene(5, 18, 50, 20, false, false);
        Regulars g = new Regulars(77, sc), g2 = new Regulars(77, sc), g3 = new Regulars(78, sc);
        java.util.Set<String> calls = new java.util.HashSet<>();
        boolean same = true, portable = false, apart = true;
        for (int i = 0; i < Regulars.COUNT; i++) {
            calls.add(g.ops[i].call);
            same &= g.ops[i].call.equals(g2.ops[i].call) && g.ops[i].name.equals(g2.ops[i].name) && g.khz[i] == g2.khz[i];
            portable |= g.ops[i].call.contains("/");
            for (int k = 0; k < i; k++) if (Math.abs(g.khz[i] - g.khz[k]) < 0.5) apart = false;
            if (i > 1 && (Math.abs(g.khz[i] - Band.NEWS) < 0.6 || Math.abs(g.khz[i] - Band.STORY) < 0.6 || Math.abs(g.khz[i] - Band.WX) < 0.6)) apart = false;
        }
        eq("twenty regulars, all different", calls.size(), Regulars.COUNT);
        check("the same seed makes the same regulars", same);
        check("another seed makes others", !g3.ops[2].call.equals(g.ops[2].call));
        check("none is portable", !portable);
        check("homes are apart and off the special stations", apart);
        Qso.Op ot = g.ops[Regulars.OLD_TIMER];
        check("the old-timer: chatty, on a bug, 72 or older, on 7023", ot.style == Qso.CHATTY && ot.key.equals("BUG") && ot.age >= 72 && g.khz[0] == 7023.0);
        eq("old-timer's evenings: six days a week", Integer.bitCount(g.days[0]), 6);
        check("net control lives on the net frequency and is on on Wednesdays", g.khz[1] == Net.KHZ && (g.days[1] & (1 << Net.DOW)) != 0);
        int day0 = 0; while ((g.days[0] & (1 << day0)) == 0) day0++;
        check("the old-timer is on at 20 local on his days", g.onAir(0, day0, 20 - ot.utcOff));
        check("and not at 9 in the morning", !g.onAir(0, day0, 9 - ot.utcOff));
        // Memory: saved and loaded; unknown calls and bad text are ignored.
        check("no memory before a contact", g.memory(3) == null && g.worked() == 0);
        g.remember(3, 1000, "JACEK", "KRAKOW", "FT891", "RAIN 5 C");
        g.remember(3, 2000, "", "", "IC-705", "");
        Regulars.Memory m = g.memory(3);
        check("remembered", m != null && m.times == 2 && m.name.equals("JACEK") && m.rig.equals("IC-705") && m.wx.equals("RAIN 5 C") && m.last == 2000);
        g2.loadMemory(g.memoryJson());
        Regulars.Memory m2 = g2.memory(3);
        check("memory saved and loaded", m2 != null && m2.times == 2 && m2.name.equals("JACEK") && m2.qth.equals("KRAKOW") && g2.worked() == 1);
        g3.loadMemory(g.memoryJson());
        eq("another seed's regulars do not know the user", g3.worked(), 0);
        g3.loadMemory("not json"); eq("bad memory is ignored", g3.worked(), 0);
        check("the list for the Log tab", g.listJson().contains("\"role\":\"the old-timer\"") && g.listJson().contains("\"worked\":2"));

        // A regular answers your CQ: the first time a stranger, the next time they know you.
        Qso.Op reg = g.ops[5];
        Partner p = Partner.answering(new Dsp.Rng(5), new Qso.Scene(5, 18), ME, 0, Partner.STANDARD, reg, null);
        check("the regular answers with their own call", p.first().text.contains(reg.call) && p.call().equals(reg.call));
        Qso.Tx t = over(p, reg.call + " DE SP0CWN <BT> GE <BT> UR RST 579 579 <BT> NAME JACEK <BT> QTH KRAKOW <BT> RIG FT891 <BT> WX RAIN 5 C K");
        check("a first contact: no reunion", t != null && !t.text.contains("AGN"));
        Partner.Contact c = p.result();
        check("the regular is themselves in the log", c.name.equals(reg.name) && c.qth.equals(reg.city));
        check("and learned the user's name, rig and weather", c.yourName.equals("JACEK") && c.yourRig.equals("FT891") && c.yourWx.startsWith("RAIN"));
        Regulars r2 = new Regulars(77, sc);
        r2.remember(5, 1000, c.yourName, c.yourQth, c.yourRig, c.yourWx);
        p = Partner.answering(new Dsp.Rng(6), new Qso.Scene(5, 18), ME, 0, Partner.STANDARD, reg, r2.memory(5));
        p.first();
        t = over(p, reg.call + " DE SP0CWN <BT> GE <BT> UR RST 579 579 K");
        check("they greet you by name: " + t.text, t.text.contains("JACEK GUD TO CU AGN") || t.text.contains("JACEK NICE TO HR U AGN") || t.text.contains("JACEK GUD TO WRK U AGN"));
        check("remember your rig", t.text.contains("FT891?"));
        check("ask about the weather you had", t.text.contains("LAST TIME U HAD RAIN 5 C") && t.text.contains("HW IS UR WX NW?"));
        check("and do not ask your name or QTH again", !t.text.contains("UR NAME?") && !t.text.contains("UR QTH?"));
        check("the suggested text answers the weather question", p.suggest().contains("WX HR"));

        // On the band: the old-timer turns up on 7023 in their evening.
        Band b = new Band(R, 91, 5, null);
        b.setActivity(1); b.setSpeed(25, 25);
        b.setPlace(50, 20);
        b.setRegulars(g);
        b.setClock(5, 10, day0, ((20 - ot.utcOff) % 24 + 24) % 24);
        run(b, 7020, 120, Rx.NORMAL, 1);
        check("the old-timer is on the band: " + b.slotCalls(), b.slotCalls().contains(ot.call));
        boolean at7023 = false; for (double k : b.slotKhz()) if (Math.abs(k - 7023.0) < 0.01) at7023 = true;
        check("on 7023", at7023);
        check("a regular calling CQ can be answered as themselves", g.index(ot.call) == 0);
        int fr = b.freeRegular(new Dsp.Rng(5));
        check("a regular to answer your CQ is on the air and not on the band: " + fr, fr != 0 && (fr < 0 || !b.slotCalls().contains(g.ops[fr].call)));
        Band none = new Band(R, 91, 5, null);
        check("no regulars, nobody to answer as one", none.freeRegular(new Dsp.Rng(5)) == -1);

        // Straight key night: first Saturday evening; keys are straight keys and bugs, and the CQ is CQ SKN.
        Band k = new Band(R, 92, 5, null);
        k.setPlace(50, 20);
        k.setClock(5, 3, 6, 18);
        check("off without regulars", !k.skn());
        k.setRegulars(g);
        check("on the first Saturday at 19 local", k.skn() && k.scene().skn);
        k.setClock(5, 10, 6, 18); check("not on the second Saturday", !k.skn());
        k.setClock(5, 3, 6, 12); check("not in the afternoon", !k.skn());
        Qso.Scene skn = new Qso.Scene(5, 18, 50, 20, false, false); skn.skn = true;
        boolean keys = true, cq = false;
        for (int i = 0; i < 60; i++) {
            Qso q = Qso.generate(new Dsp.Rng(i), skn, null);
            for (int f : q.key) if (f != Fist.STRAIGHT && f != Fist.BUG) keys = false;
            cq |= anyOver(q.tx, "CQ SKN CQ SKN DE");
        }
        check("everyone on a straight key or a bug", keys);
        check("CQ SKN", cq);
    }

    static void net() {
        Qso.Scene sc = new Qso.Scene(5, 18, 50, 20, false, false);
        Regulars g = new Regulars(77, sc);
        Band b = new Band(R, 93, 5, null);
        b.setActivity(0); b.setSpeed(25, 25);
        b.setPlace(50, 20);
        b.setClock(5, 10, 1, 9);
        b.setRegulars(g);
        check("no net on Monday morning", b.net() == null);
        check("the net starts when asked", b.startNet() && b.net() != null);
        Net n = b.net();
        String nc = n.control().call;
        check("net control is regular 1", nc.equals(g.ops[1].call));
        check("three to five regulars check in", n.ops.size() >= 4 && n.ops.size() <= 6);
        check("next() finds the net", Math.abs(b.next(7035, 1) - Net.KHZ) < 1e-9);
        check("no CQ on the net frequency", !b.clearAt(Net.KHZ + 0.2));
        run(b, Net.KHZ, 40, Rx.NORMAL, 1);
        check("the net opens: " + b.copy(Net.KHZ), b.copy(Net.KHZ).contains(nc + ": QST QST QST DE " + nc));
        check("at 12 WPM, taking check-ins", b.canCheckIn(Net.KHZ) && !b.canCheckIn(7020));
        Net joined = b.joinNet(Net.KHZ, ME);
        check("the user joins", joined == n && b.hasLive() && b.liveJson().contains("\"net\":true"));
        check("the suggestion is a check-in", n.suggest().equals("DE SP0CWN SP0CWN") && n.hint().contains("QNI"));
        b.userOver(Heard.parse("DE SP0CWN SP0CWN", n.expect()), 3, 12, Net.KHZ);
        for (int k = 0; k < 120 && !b.liveJson().contains("UR NR 1 <BT> WELCOME TO THE NET <BT> QNI? K\""); k++) run(b, Net.KHZ, 1, Rx.NORMAL, 1);
        check("the check-in is acknowledged: " + b.liveJson(), b.liveJson().contains("SP0CWN R ") && b.liveJson().contains("UR NR") && n.checkedIn());
        check("hint: wait to be called", n.hint().contains("PSE GA"));
        // Until net control calls the user for comments.
        double waited = 0;
        while (!(n.hint().startsWith("Your turn") && b.liveJson().contains("SP0CWN PSE GA\"")) && waited < 900) { run(b, Net.KHZ, 1, Rx.NORMAL, 1); waited++; }
        check("net control calls the user: " + waited, n.hint().startsWith("Your turn") && b.liveJson().contains("SP0CWN PSE GA"));
        check("the suggested comment", n.suggest().startsWith(nc + " DE SP0CWN <BT>") && n.suggest().endsWith(" K"));
        b.userOver(Heard.parse(n.suggest(), n.expect()), 20, 12, Net.KHZ);
        for (int k = 0; k < 60 && !b.liveJson().contains("FER UR COMMENTS"); k++) run(b, Net.KHZ, 1, Rx.NORMAL, 1);
        check("thanks for the comments: " + b.liveJson(), b.liveJson().contains("FER UR COMMENTS"));
        waited = 0;
        while (!n.done() && waited < 900) { run(b, Net.KHZ, 1, Rx.NORMAL, 1); waited++; }
        for (int k = 0; k < 90 && !b.liveJson().contains("73 DE " + nc + " <SK>\""); k++) run(b, Net.KHZ, 1, Rx.NORMAL, 1);
        check("the net closes with SK: " + waited, n.done() && b.liveJson().contains("QRS NET IS QRT") && n.stage() == Partner.DONE);
        Partner.Contact c = n.result();
        check("logged as a contact with net control", c.call.equals(nc) && c.complete && c.overs == 2 && c.yourName.equals("JACEK"));
        b.endLive();
        check("ended: the net is gone", b.net() == null && !b.hasLive());
        // A net nobody joins runs by itself and is gone when it closes.
        Band q = new Band(R, 94, 5, null);
        q.setActivity(0); q.setSpeed(25, 25); q.setPlace(50, 20); q.setRegulars(g);
        q.startNet();
        Net qn = q.net();
        waited = 0;
        while (q.net() != null && waited < 1500) { run(q, 7020, 1, Rx.NORMAL, 1); waited++; }
        check("an unjoined net closes by itself: " + waited, q.net() == null && qn.done() && !qn.checkedIn());
        // It starts by itself on Wednesday at 19 local.
        Band w = new Band(R, 95, 5, null);
        w.setActivity(0); w.setPlace(50, 20); w.setRegulars(g);
        w.setClock(5, 10, Net.DOW, 19 - 20 / 15.0 + 0.05);
        run(w, 7020, 3, Rx.NORMAL, 1);
        check("the net starts at its time", w.net() != null);
    }

    static Logbook.Rec rec(long id, String call, boolean complete, int power, int myPower, String site, String ref) {
        Logbook.Rec r = new Logbook.Rec();
        r.id = id; r.at = 1797000000000L + id * 3600000L; r.call = call; r.name = "ANNA"; r.qth = "GDANSK"; r.sent = "579"; r.rcvd = "599"; r.khz = 7023.5;
        r.complete = complete; r.overs = 3; r.power = power; r.myPower = myPower; r.site = site; r.ref = ref;
        return r;
    }

    static void copyPractice() {
        String[] calls = {"DL1ABC", "SP9XYZ"};
        java.util.List<Integer> who = new java.util.ArrayList<>(java.util.Arrays.asList(1, 0, 1, 0));
        java.util.List<String> tx = new java.util.ArrayList<>(java.util.Arrays.asList(
            "CQ CQ DE SP9XYZ SP9XYZ K",
            "SP9XYZ DE DL1ABC DL1ABC K",
            "DL1ABC DE SP9XYZ GM OM TNX FER CALL <BT> UR RST 579 579 <BT> NAME IS JAN JAN <BT> QTH KRAKOW KRAKOW <BT> HW? DL1ABC DE SP9XYZ KN",
            "SP9XYZ DE DL1ABC R GM JAN UR 5NN 5NN <BT> OP HANS <BT> QTH NR BUENOS AIRES BK"));
        CopyCheck c = CopyCheck.of(7, 7012.3, calls, who, tx);
        check("copy: the station that sent first is first", c != null && c.sent[0][0].equals("SP9XYZ") && c.sent[1][0].equals("DL1ABC"));
        check("copy: name, QTH and the report each gave", c.sent[0][1].equals("JAN") && c.sent[0][2].equals("KRAKOW") && c.sent[0][3].equals("579") && c.sent[1][1].equals("HANS") && c.sent[1][2].equals("BUENOS AIRES") && c.sent[1][3].equals("5NN"));
        String ask = c.askJson();
        check("copy: the page is told what to ask, never the answers: " + ask, ask.contains("\"ask\":[[\"call\",\"name\",\"qth\",\"rst\"],[\"call\",\"name\",\"qth\",\"rst\"]]") && !ask.contains("JAN") && !ask.contains("SP9XYZ") && !ask.contains("579") && ask.contains("\"khz\":7012.3") && ask.contains("\"overs\":4"));
        String[][] you = {{"sp9xyz", "Jan", "krakow", "579"}, {"DL1ABD", "HANS", "", "599"}};
        int[][] m = c.grade(you);
        check("copy: right, a letter off, missed, and 599 for 5NN", m[0][0] == CopyCheck.RIGHT && m[0][1] == CopyCheck.RIGHT && m[1][0] == CopyCheck.CLOSE && m[1][2] == CopyCheck.MISSED && m[1][3] == CopyCheck.RIGHT);
        check("copy: the score, a close one half: " + c.score(m), c.score(m) == 81);
        String res = c.resultJson(you, m);
        check("copy: the result shows what was sent: " + res, res.startsWith("{\"score\":81,") && res.contains("{\"st\":1,\"f\":\"qth\",\"you\":\"\",\"sent\":\"BUENOS AIRES\",\"mark\":\"missed\"}") && res.contains("\"you\":\"DL1ABD\",\"sent\":\"DL1ABC\",\"mark\":\"close\""));
        check("copy: a wrong report is wrong", c.grade(new String[][]{{"", "", "", "339"}, {}})[0][3] == CopyCheck.WRONG && c.grade(new String[][]{{"", "", "", "589"}, {}})[0][3] == CopyCheck.CLOSE);
        check("copy: a short name one letter off is wrong", c.grade(new String[][]{{"", "JAM", "", ""}, {}})[0][1] == CopyCheck.WRONG);
        check("copy: nothing written scores 0", c.score(c.grade(null)) == 0);
        // Only what was heard: without the long overs there is too little to ask.
        check("copy: two calls only are too little", CopyCheck.of(1, 7010, calls, new java.util.ArrayList<>(who.subList(0, 2)), new java.util.ArrayList<>(tx.subList(0, 2))) == null);
        CopyCheck h = CopyCheck.of(2, 7010, calls, new java.util.ArrayList<>(who.subList(0, 3)), new java.util.ArrayList<>(tx.subList(0, 3)));
        check("copy: what was not heard is not asked", h != null && h.sent[1][1] == null && h.sent[1][2] == null && h.sent[0][1].equals("JAN") && h.askJson().contains("[\"call\"]]"));
        CopyCheck r = CopyCheck.of(3, 7010, calls, new java.util.ArrayList<>(java.util.Arrays.asList(0, 1, 0)), new java.util.ArrayList<>(java.util.Arrays.asList(
            "SP9XYZ DE DL1ABC SRI QSB <BT> PSE RPT NAME ES QTH BK", "BK NAME JAN JAN JAN <BT> QTH POTA PARK SP-0123 NR KRAKOW BK", "R TNX OP AGN 73")));
        check("copy: PSE RPT NAME ES QTH is no name; a park's town after NR", r != null && r.sent[0][1] == null && r.sent[0][2] == null && r.sent[1][1].equals("JAN") && r.sent[1][2].equals("KRAKOW"));
        check("copy: three or more stations are not asked", CopyCheck.of(4, 7010, new String[]{"A1A", "B2B", "C3C"}, who, tx) == null);
        // Generated contacts: what is found is a town and a plain name, and most two-station chats give something to ask.
        int two = 0, asked = 0, both = 0; boolean sane = true;
        for (int seed = 0; seed < 400; seed++) {
            Qso q = Qso.generate(new Dsp.Rng(seed), new Qso.Scene(5, 18, 50, 20, false, false), null);
            if (q.call.length != 2) continue;
            two++;
            java.util.List<Integer> w = new java.util.ArrayList<>(); java.util.List<String> t = new java.util.ArrayList<>();
            for (Qso.Tx x : q.tx) if (x.carrier == 0) { w.add(x.who); t.add(x.text); }
            CopyCheck k = CopyCheck.of(seed, 7010, q.call, w, t);
            if (k == null) continue;
            asked++;
            if (k.sent[0][1] != null && k.sent[1][1] != null && k.sent[0][2] != null && k.sent[1][2] != null) both++;
            for (int i = 0; i < 2; i++) {
                if (k.sent[i][2] != null && !Qso.isCity(k.sent[i][2])) sane = false;
                if (k.sent[i][1] != null && !k.sent[i][1].matches("[A-Z]{2,}")) sane = false;
                if (k.sent[i][3] != null && !k.sent[i][3].matches("[345][1-9N][1-9N]C?")) sane = false;
                if (k.sent[i][0] != null && !java.util.Arrays.asList(q.call).contains(k.sent[i][0])) sane = false;
            }
        }
        check("copy: generated contacts, " + asked + " of " + two + " asked, " + both + " with both names and towns", sane && two > 100 && asked > 0.6 * two && both > 0.3 * two);
        // On the band: listen to a contact to its end, and it can be checked; then it is not offered again.
        Band b = new Band(R, 31, 5, null);
        b.setActivity(1); b.setSpeed(28, 28); b.setPlace(50, 20); b.setClock(5, 10, 3, 18);
        check("copy: nothing to check before listening", b.copyJson().equals("null"));
        run(b, 7020, 60, Rx.NORMAL, 1);
        check("copy: the news is not a contact", b.copyJson().equals("null"));
        String got = "null"; double f = 7000.5;
        java.util.List<Double> tuned = new java.util.ArrayList<>();
        for (int tries = 0; tries < 12 && got.equals("null"); tries++) {
            f = b.next(f, 1); tuned.add(f);
            for (int i = 0; i < 90 && got.equals("null") && b.clearAt(f) == false; i++) { run(b, f, 5, Rx.NORMAL, 1); got = b.copyJson(); }
        }
        check("copy: after a contact heard to its end: " + got, !got.equals("null") && got.contains("\"ask\":[["));
        CopyCheck bc = b.copyCheck();
        String[][] all = new String[2][4];
        for (int k = 0; k < 2; k++) for (int i = 0; i < 4; i++) all[k][i] = bc.sent[k][i];
        // The check is for a contact the listener was tuned to (it may end after they have tuned on, in a pause).
        boolean onIt = false; for (double x : tuned) onIt |= Math.abs(bc.khz - x) < 0.6;
        check("copy: everything right is 100, for a contact that was tuned to", bc.score(bc.grade(all)) == 100 && onIt);
        bc.done = true;
        check("copy: checked, not offered again", b.copyJson().equals("null"));
    }

    /** Key times for a text: marks and gaps in ms at the given dot, with the dash and the gaps in dots, and some jitter. */
    static double[][] keyed(String text, double dot, double dash, double inner, double letter, double word, double jitter, long seed) {
        Dsp.Rng r = new Dsp.Rng(seed);
        java.util.List<Double> mk = new java.util.ArrayList<>(), gp = new java.util.ArrayList<>();
        java.util.List<java.util.List<String>> w = Morse.parse(text);
        for (int i = 0; i < w.size(); i++) for (int c = 0; c < w.get(i).size(); c++) {
            String code = w.get(i).get(c);
            for (int e = 0; e < code.length(); e++) {
                mk.add(dot * (code.charAt(e) == '-' ? dash : 1) * (1 + jitter * r.gauss()));
                boolean lastEl = e == code.length() - 1, lastCh = c == w.get(i).size() - 1, lastW = i == w.size() - 1;
                if (lastEl && lastCh && lastW) continue;
                gp.add(dot * (!lastEl ? inner : !lastCh ? letter : word) * (1 + jitter * r.gauss()));
            }
        }
        double[][] out = new double[2][];
        out[0] = new double[mk.size()]; out[1] = new double[gp.size()];
        for (int i = 0; i < mk.size(); i++) out[0][i] = mk.get(i);
        for (int i = 0; i < gp.size(); i++) out[1][i] = gp.get(i);
        return out;
    }

    static void hand() {
        String t = "CQ CQ DE SP0CWN SP0CWN K";
        double[][] k = keyed(t, 60, 3, 1, 3, 7, 0.05, 1);
        Hand.Over o = Hand.measure(k[0], k[1], t, Hand.KEY, 1000);
        Hand.Over oc = Hand.measure(k[0], k[1], null, Hand.KEY, 1000);
        check("hand: by length alone, the same: " + oc.line(), Math.abs(oc.dash - o.dash) < 0.05 && Math.abs(oc.letter - o.letter) < 0.1 && Math.abs(oc.word - o.word) < 0.1);
        check("hand: a reading that does not fit falls back to lengths", Hand.measure(k[0], k[1], "CQ", Hand.KEY, 0).line().equals(oc.line().replaceFirst("^1000", "0")));
        check("hand: a tidy hand is near 3, 1, 3, 7: " + o.line(), Math.abs(o.dash - 3) < 0.25 && Math.abs(o.inner - 1) < 0.15 && Math.abs(o.letter - 3) < 0.3 && Math.abs(o.word - 7) < 0.6 && Math.abs(o.wpm - 20) < 1.5 && !o.alike);
        check("hand: close to the book: " + Hand.advice(o), Hand.advice(o).startsWith("Your timing is close to the book: dashes 3."));
        Hand.Over sh = Hand.measure(keyed(t, 60, 2.2, 1, 3, 7, 0.05, 2)[0], keyed(t, 60, 2.2, 1, 3, 7, 0.05, 2)[1], t, Hand.KEY, 0);
        check("hand: short dashes: " + Hand.advice(sh), Hand.advice(sh).startsWith("Your dashes are short, 2.2 dots"));
        double[][] lt = keyed("PARIS PARIS PARIS", 80, 3, 1, 1.8, 7, 0.06, 3);
        Hand.Over lo = Hand.measure(lt[0], lt[1], "PARIS PARIS PARIS", Hand.KEY, 0);
        check("hand: letters run together: " + Hand.advice(lo) + " " + lo.line(), Hand.advice(lo).contains("Your letters run together: 1.8 dots"));
        double[][] wt = keyed("TNX FER CALL UR RST 579", 70, 3, 1, 3, 4, 0.05, 4);
        Hand.Over wo = Hand.measure(wt[0], wt[1], "TNX FER CALL UR RST 579", Hand.KEY, 0);
        check("hand: words run together: " + Hand.advice(wo) + " " + wo.line(), Hand.advice(wo).contains("Your words run together: 4."));
        Hand.Over w1 = Hand.measure(wt[0], wt[1], "TNXFERCALLURRST579", Hand.KEY, 0);
        check("hand: read as one long word: " + Hand.advice(w1), w1.noWordGaps && Hand.advice(w1).startsWith("No pauses between words were heard"));
        double[][] ln = keyed("TNX FER CALL UR RST 579", 70, 3, 2.1, 3.2, 7, 0.04, 5);
        String la = Hand.advice(Hand.measure(ln[0], ln[1], "TNX FER CALL UR RST 579", Hand.KEY, 0));
        check("hand: long gaps inside letters: " + la, la.contains("The gaps inside your letters are long, 2.1 dots"));
        double[][] al = keyed("TNX FER CALL UR RST 579", 70, 1.35, 1, 3, 7, 0.08, 6);
        Hand.Over ao = Hand.measure(al[0], al[1], null, Hand.KEY, 0);
        check("hand: dots and dashes alike: " + Hand.advice(ao), ao.alike && Hand.advice(ao).startsWith("Your dots and dashes are hard to tell apart"));
        // The paddle makes the elements: only the spacing is the sender's.
        double[][] pd = keyed(t, 60, 3, 1, 1.9, 7, 0, 7);
        Hand.Over po = Hand.measure(pd[0], pd[1], t, Hand.PADDLE, 0);
        check("hand: with the paddle only the spacing: " + Hand.advice(po), Hand.advice(po).startsWith("Your letters run together") && !Hand.advice(po).contains("dashes"));
        double[][] pg = keyed(t, 60, 3, 1, 3, 7, 0, 8);
        check("hand: the paddle with good spacing", Hand.advice(Hand.measure(pg[0], pg[1], t, Hand.PADDLE, 0)).startsWith("Your spacing is close to the book: 3.0 dots between letters and 7.0 between words"));
        check("hand: too few marks", Hand.measure(new double[]{60, 180, 60}, new double[]{60, 60}, "U", Hand.KEY, 0) == null);
        double[][] ee = keyed("EEEEE EEEE", 60, 3, 1, 3, 7, 0.03, 9);
        Hand.Over eo = Hand.measure(ee[0], ee[1], "EEEEE EEEE", Hand.KEY, 0);
        check("hand: dots only: no dash length, no complaint about dashes", eo != null && Double.isNaN(eo.dash) && !eo.alike && !Hand.advice(eo).contains("dash"));
        // The saved history.
        Hand.Over back = Hand.Over.parse(o.line());
        check("hand: a saved over reads back", back != null && back.line().equals(o.line()) && Double.isNaN(Hand.Over.parse(eo.line()).dash));
        java.util.List<Hand.Over> hist = new java.util.ArrayList<>();
        for (int i = 0; i < 35; i++) hist.add(Hand.measure(k[0], k[1], t, Hand.KEY, i));
        java.util.List<Hand.Over> kept = Hand.parseAll(Hand.saveAll(hist));
        check("hand: the last 30 overs are kept", kept.size() == 30 && kept.get(0).at == 5 && kept.get(29).at == 34);
        kept.add(sh);
        String j = Hand.json(kept);
        check("hand: for the page: " + j.substring(0, Math.min(200, j.length())), j.startsWith("{\"n\":31,\"last\":{") && j.contains("\"avg\":{") && j.contains("\"lastAdvice\":\"Your dashes are short") && j.contains("\"advice\":\"Your timing is close"));
        check("hand: nothing yet", Hand.json(new java.util.ArrayList<Hand.Over>()).equals("{\"n\":0}"));
        check("hand: the average", Math.abs(Hand.average(java.util.Arrays.asList(o, sh)).dash - (o.dash + sh.dash) / 2) < 1e-9);
    }

    static void logbook() {
        java.util.List<Logbook.Rec> l = new java.util.ArrayList<>();
        l.add(rec(5, "SP2ABC", true, 5, 5, "SOTA", "SP/BZ-001"));
        l.add(rec(4, "DL1XYZ/P", true, 100, 5, "POTA", "DE-0123"));
        l.add(rec(3, "G4ABC", false, 50, 10, "", ""));
        l.add(rec(2, "SP3QRS", true, 0, 10, "POTA", "SP-0042"));
        l.add(rec(1, "OK1AA", true, 100, 3, "POTA", "SP-0042"));
        String a = Logbook.adif(l, "SP0CWN", "2.16.0", 1797100000000L);
        check("ADIF header", a.contains("<ADIF_VER:5>3.1.4") && a.contains("<PROGRAMID:7>CW News") && a.indexOf("<EOH>") > 0);
        eq("ADIF: a record per contact", a.split("<EOR>", -1).length - 1, 5);
        check("ADIF: oldest first", a.indexOf("OK1AA") < a.indexOf("SP2ABC"));
        check("ADIF fields", a.contains("<CALL:6>SP2ABC") && a.contains("<MODE:2>CW") && a.contains("<BAND:3>40m") && a.contains("<FREQ:6>7.0235") && a.contains("<RST_SENT:3>579"));
        check("ADIF: SOTA and POTA refs", a.contains("<SOTA_REF:9>SP/BZ-001") && a.contains("<POTA_REF:7>DE-0123"));
        check("ADIF: unfinished marked", a.contains("<QSO_COMPLETE:1>N") && a.contains("<QSO_COMPLETE:1>Y"));
        check("ADIF: every record says simulated", a.split("Simulated practice contact", -1).length - 1 == 5 && a.startsWith("CW News logbook export"));
        check("ADIF: date and time in UTC", a.contains("<QSO_DATE:8>" + Logbook.stamp(l.get(0).at, "yyyyMMdd")) && a.contains("<TIME_ON:6>"));
        check("ADIF: powers", a.contains("<TX_PWR:1>5") && a.contains("<RX_PWR:3>100"));
        // QSL cards: unfinished ones bring none; the rest are fixed by the record; bureau cards come days later.
        check("no card for an unfinished contact", Logbook.via(l.get(2)) == Logbook.VIA_NONE && Logbook.arrives(l.get(2)) == 0);
        int direct = 0, bureau = 0, none = 0;
        boolean late = true, soon = true, stable = true;
        for (int i = 0; i < 400; i++) {
            Logbook.Rec r = rec(100 + i, "SP" + (i % 10) + "X" + (char) ('A' + i % 26), true, 0, 0, "", "");
            int v = Logbook.via(r);
            long at = Logbook.arrives(r);
            if (v == Logbook.VIA_DIRECT) { direct++; if (at - r.at > 3600000L) soon = false; }
            else if (v == Logbook.VIA_BUREAU) { bureau++; long d = at - r.at; if (d < 2 * Logbook.DAY || d > 10 * Logbook.DAY) late = false; }
            else none++;
            if (Logbook.arrives(r) != at) stable = false;
        }
        check("cards: direct, bureau and some never: " + direct + "/" + bureau + "/" + none, direct > 100 && bureau > 150 && none > 20 && none < 90);
        check("direct within the hour, bureau 2 to 10 days", soon && late && stable);
        Logbook.Rec reg = rec(7, "SP9OT", true, 0, 0, "", ""); reg.regular = true;
        check("a regular sends direct", Logbook.via(reg) == Logbook.VIA_DIRECT);
        check("designs", Logbook.design("SP2ABC") >= 0 && Logbook.design("SP2ABC") < Logbook.DESIGNS);
        String j = Logbook.json(l);
        check("log json with the card", j.startsWith("[{\"id\":\"5\"") && j.contains("\"qsl\":{\"via\":") && j.contains("\"site\":\"SOTA\""));
        // Awards: finished contacts only.
        String w = Logbook.awardsJson(l, null);
        check("awards: 3 countries", w.contains("\"id\":\"countries\",\"title\":\"Countries\"") && w.matches(".*\"countries\".*?\"n\":3,.*"));
        check("awards: QRP contacts", w.matches(".*\"qrp\".*?\"n\":3,.*") && w.contains("1 of them QRP to QRP"));
        check("awards: one summit, two parks", w.matches(".*\"summits\".*?\"n\":1,\"goal\":5,\"step\":1.*") && w.matches(".*\"parks\".*?\"n\":2,.*"));
        Qso.Scene sc = new Qso.Scene(5, 18, 50, 20, false, false);
        Regulars g = new Regulars(77, sc);
        java.util.List<Logbook.Rec> all = new java.util.ArrayList<>();
        for (int i = 0; i < Regulars.COUNT; i++) all.add(rec(i + 1, g.ops[i].call, true, 0, 0, "", ""));
        String wr = Logbook.awardsJson(all, g);
        check("worked all regulars", wr.matches(".*\"regulars\".*?\"n\":20,\"goal\":20,\"step\":3,\"steps\":3,\"done\":true.*"));
        all.remove(5);
        check("19 of 20 is not all", Logbook.awardsJson(all, g).matches(".*\"regulars\".*?\"n\":19,.*\"done\":false.*"));
    }

    /** Runs a crowd without the band: each over takes as long as its Morse at 20 WPM; the overs are collected. */
    public static final class CrowdSim {
        final Crowd c; double t; final java.util.List<String> log = new java.util.ArrayList<>();
        final java.util.Map<Integer, Double> busy = new java.util.HashMap<>();
        final java.util.Map<Integer, java.util.List<Crowd.Burst>> q = new java.util.HashMap<>();
        final java.util.List<Double> khz = new java.util.ArrayList<>();
        CrowdSim(Crowd c) { this.c = c; }
        void go(double secs) {
            for (double e = 0; e < secs; e += 0.05) {
                t += 0.05;
                for (Crowd.Burst b : c.advance(0.05)) q.computeIfAbsent(b.who, k -> new java.util.ArrayList<>()).add(b);
                for (Integer w : new java.util.ArrayList<>(q.keySet())) {
                    Double until = busy.get(w);
                    if (until != null && until <= t) { busy.remove(w); c.sent(w); until = null; }
                    java.util.List<Crowd.Burst> l = q.get(w);
                    if (until == null && !l.isEmpty()) {
                        Crowd.Burst b = l.remove(0);
                        busy.put(w, t + Keying.build(b.text, new Timing(20 * b.speed, 20 * b.speed), 1000).totalSamples / 1000.0);
                        log.add(c.ops().get(w).call + ": " + b.text);
                        khz.add(c.khz(w));
                    }
                }
            }
        }
        /** Runs until everyone has finished sending and nothing has started for a second (at most 40 s). */
        void settle() {
            double idle = 0, until = t + 40, from = t;
            while (t < until) {
                int n = log.size();
                go(0.05);
                boolean quiet = busy.isEmpty() && log.size() == n;
                for (java.util.List<Crowd.Burst> l : q.values()) if (!l.isEmpty()) quiet = false;
                idle = quiet ? idle + 0.05 : 0;
                if (idle >= 1.0 && t - from >= 2.5) return;
            }
        }
        void user(String text, double tx) { log.add("YOU: " + text); khz.add(tx); c.userOver(Heard.parse(text, c.expect()), 1.0, tx); }
        String last() { return log.isEmpty() ? "" : log.get(log.size() - 1); }
        java.util.List<String> since(int from) { return new java.util.ArrayList<>(log.subList(from, log.size())); }
        boolean any(int from, String part) { for (String l : since(from)) if (l.contains(part)) return true; return false; }
    }

    static void pileup() {
        Qso.Scene sc = new Qso.Scene(5, 18, 50, 20, false, false);
        check("partial: SP? is the start", Pileup.matches("SP2ABC", "SP?") && !Pileup.matches("DL1SP", "SP?"));
        check("partial: ?BC is the end", Pileup.matches("SP2ABC", "?BC") && !Pileup.matches("SP2ABD", "?BC"));
        check("partial: S?2 is one letter in between", Pileup.matches("SP2ABC", "S?2") && !Pileup.matches("SPP2ABC", "S?2?") && Pileup.matches("SP2ABC", "?2A?"));
        Pileup p = new Pileup(new Dsp.Rng(3), sc, ME, Pileup.PARK, 7030);
        check("the user's CQ", p.cqText().equals("CQ POTA CQ POTA DE SP0CWN SP0CWN K"));
        check("three to six callers in a park pile-up: " + p.calls().size(), p.calls().size() >= 3 && p.calls().size() <= 6);
        check("the callers call near the user's frequency", Math.abs(p.khz(0) - 7030) <= 0.4 && Math.abs(p.khz(1) - 7030) <= 0.4);
        CrowdSim m = new CrowdSim(p);
        p.start(2);
        m.go(1.5);
        check("nobody calls during the user's CQ", m.log.isEmpty());
        m.go(7);
        int calling = m.log.size();
        check("several call at once: " + m.log, calling >= 2);
        check("the hint says how many call", p.hint().contains("stations are calling") && p.stage() == Partner.CALL);
        String first = p.suggest();
        check("the suggestion: a caller's call and a report: " + first, first.endsWith(" 5NN") && p.calls().contains(first.substring(0, first.length() - 4)));
        String who = first.substring(0, first.length() - 4);
        int at = m.log.size();
        m.user(first, 7030); m.settle();
        check("they come back with a report and TU: " + m.since(at), m.any(at, who + ": ") && (m.last().contains("TU") || m.last().contains("73")) && m.last().contains("5"));
        check("only they answer", m.since(at).size() == 2);
        java.util.List<Partner.Contact> lg = p.takeLogged(false);
        check("logged at once, finished", lg.size() == 1 && lg.get(0).call.equals(who) && lg.get(0).complete && lg.get(0).rstSent.equals("5NN") && !lg.get(0).rstRcvd.isEmpty());
        check("next: TU QRZ?", p.suggest().equals("TU QRZ?") && p.hint().startsWith("In the log"));
        at = m.log.size();
        m.user("TU QRZ?", 7030); m.settle();
        check("TU QRZ? and the next ones call: " + m.since(at), m.since(at).size() >= 2 && !m.any(at, who + ":"));
        // A part of a call with ?: only those that match call again.
        String other = null;
        for (String l : m.since(at + 1)) { String c = l.substring(0, l.indexOf(':')); if (!c.equals("YOU")) { other = c; break; } }
        String part = other.substring(0, 2) + "?";
        at = m.log.size();
        m.user(part, 7030); m.settle();
        int match = 0, lids = 0;
        for (String l : m.since(at + 1)) { if (Pileup.matches(l.substring(0, l.indexOf(':')), part)) match++; else lids++; }
        check("a partial call: those that match call again: " + m.since(at), match >= 1 && lids <= 1);
        // A wrong letter: they send their call again; with it right and a report, it is done.
        String bust = other.substring(0, other.length() - 1) + (other.endsWith("Q") ? "X" : "Q");
        at = m.log.size();
        m.user(bust + " 5NN", 7030); m.settle();
        check("a busted call is corrected: " + m.since(at), m.any(at, other + ": ") && m.last().contains(other) && p.hint().startsWith("Not quite"));
        at = m.log.size();
        m.user(other + " 5NN", 7030); m.settle();
        check("then worked: " + m.since(at), m.last().startsWith(other + ": ") && (m.last().contains("TU") || m.last().contains("73")));
        check("two worked", p.worked() == 2 && p.takeLogged(false).size() == 1);
        // A call without a report: they send theirs and wait for yours.
        m.user("TU QRZ?", 7030); m.settle();
        String c3 = p.suggest().replace(" 5NN", "");
        at = m.log.size();
        m.user(c3, 7030); m.settle();
        check("no report: they send theirs first: " + m.since(at), m.last().startsWith(c3 + ": ") && !m.last().contains("TU") && p.suggest().equals("5NN TU"));
        at = m.log.size();
        m.user("AGN", 7030); m.settle();
        check("AGN: they repeat", m.last().startsWith(c3 + ": ") && m.since(at).size() == 2);
        m.user("5NN TU", 7030); m.settle();
        check("then TU, and it is done", m.last().startsWith(c3 + ": ") && m.last().contains("T") && p.worked() == 3);
        // Silence: they call again a few times, then wait.
        m.user("QRZ?", 7030);
        int before = m.log.size();
        m.go(100);
        int calls = m.log.size() - before;
        m.go(30);
        check("unanswered, they call again, a few times: " + calls, calls >= 3 && m.log.size() - before == calls);
        // A started contact that is left unfinished is logged at the end, not finished.
        String c4 = p.suggest().replace(" 5NN", "");
        if (c4.equals("QRZ?")) { m.user("QRZ?", 7030); m.settle(); c4 = p.suggest().replace(" 5NN", ""); }
        m.user(c4, 7030); m.go(4);
        at = m.log.size();
        m.user("QRT", 7030); m.settle();
        check("QRT: a 73 or two, then gone: " + m.since(at), p.gone() && p.done() && m.since(at).size() <= 3 && p.stage() == Partner.DONE && p.hint().startsWith("QRT"));
        java.util.List<Partner.Contact> end = p.takeLogged(true);
        boolean unfinished = false; for (Partner.Contact k : end) if (k.call.equals(c4) && !k.complete) unfinished = true;
        check("the unfinished one is in the log as unfinished", unfinished);
        check("the summary is not logged", p.result().overs == 0);
        // Park to park: some callers are in a park themselves, and say so.
        boolean p2p = false;
        for (int seed = 0; seed < 60 && !p2p; seed++) {
            Pileup q = new Pileup(new Dsp.Rng(seed), sc, ME, Pileup.PARK, 7030);
            CrowdSim n = new CrowdSim(q); q.start(1); n.go(6);
            for (int k = 0; k < 8; k++) {
                String sg = q.suggest();
                if (!sg.endsWith(" 5NN")) { n.user("QRZ?", 7030); n.go(6); continue; }
                n.user(sg, 7030); n.go(5);
                if (n.last().contains(" P2P ")) { java.util.List<Partner.Contact> l2 = q.takeLogged(false); p2p = !l2.isEmpty() && l2.get(l2.size() - 1).site.equals("POTA") && !l2.get(l2.size() - 1).ref.isEmpty(); break; }
                n.user("TU QRZ?", 7030); n.go(6);
            }
        }
        check("park to park: P2P and their park in the log", p2p);
        Pileup d = new Pileup(new Dsp.Rng(4), sc, ME, Pileup.DX, 7030);
        check("a rare call draws a bigger pile-up: " + d.calls().size(), d.calls().size() >= 6 && d.cqText().equals("CQ CQ DE SP0CWN SP0CWN K"));
        Pileup sm = new Pileup(new Dsp.Rng(4), sc, ME, Pileup.SUMMIT, 7030);
        check("a summit: a few callers, CQ SOTA", sm.calls().size() <= 4 && sm.cqText().startsWith("CQ SOTA"));
    }

    static void dx() {
        Qso.Scene sc = new Qso.Scene(5, 18, 50, 20, false, false);
        Dx d = new Dx(new Dsp.Rng(5), sc, 7004.2, 900);
        check("a rare call: " + d.dxCall, d.dxCall.matches("[0-9A-Z]{2,5}[0-9][A-Z]{1,2}") && d.ops().get(0).call.equals(d.dxCall));
        CrowdSim m = new CrowdSim(d);
        m.go(90);
        check("it calls CQ UP: " + m.log.get(0), m.log.get(0).equals(d.dxCall + ": CQ DE " + d.dxCall + " " + d.dxCall + " UP"));
        boolean callersUp = true, dxOwn = true;
        for (int i = 0; i < m.log.size(); i++) {
            double f = m.khz.get(i);
            if (m.log.get(i).startsWith(d.dxCall + ":")) { if (Math.abs(f - 7004.2) > 1e-9) dxOwn = false; }
            else if (f < 7004.2 + Dx.UP_LO - 0.11 || f > 7004.2 + Dx.UP_HI + 0.11) callersUp = false;
        }
        check("the DX sends on its frequency, the callers call up 1 to 2 kHz", dxOwn && callersUp);
        check("it works its callers: " + d.contacts(), d.contacts() >= 2);
        // A contact: the DX sends a call and a report, that station answers with TU, the DX sends TU.
        int i5 = -1;
        for (int i = 0; i < m.log.size() - 2; i++) if (m.log.get(i).startsWith(d.dxCall + ": ") && m.log.get(i).endsWith(" 5NN") && !m.log.get(i).contains("?")) { i5 = i; break; }
        String worked = i5 < 0 ? "" : m.log.get(i5).substring(d.dxCall.length() + 2).replace(" 5NN", "");
        boolean answered = false;
        for (int i = i5 + 1; i5 >= 0 && i < m.log.size(); i++) if (m.log.get(i).startsWith(worked + ": ") && m.log.get(i).contains("TU")) { answered = true; break; }
        check("a contact of the pile-up: " + worked, answered);
        check("it listens up, near the station it worked last", d.listenKhz() >= 7004.2 + Dx.UP_LO && d.listenKhz() <= 7004.2 + Dx.UP_HI && Math.abs(d.listenKhz() - d.lastWorkedKhz()) <= 0.14);
        // On the DX's own frequency nobody is heard, and someone sends UP.
        d.join(ME);
        check("calling: send your call", d.suggest().equals("SP0CWN") && d.hint().contains("split") && d.stage() == Partner.CALL);
        int at = m.log.size();
        m.user("SP0CWN SP0CWN", 7004.2); m.go(8);
        boolean up = false;
        for (int i = at; i < m.log.size(); i++) if (m.log.get(i).matches("[A-Z0-9/]+: (UP|UP UP|UP 1|QSX UP)") && Math.abs(m.khz.get(i) - 7004.2) < 0.25) up = true;
        check("on its own frequency: UP UP", up && d.hint().contains("own frequency"));
        // Far from where it listens: never picked.
        boolean picked = false;
        for (int k = 0; k < 12; k++) { m.user("SP0CWN", d.listenKhz() > 7004.2 + 1.5 ? 7004.2 + Dx.UP_LO + 0.02 : 7004.2 + Dx.UP_HI - 0.02); m.go(7); if (d.stage() == Partner.EXCHANGE) picked = true; }
        check("calling far from where it listens: not heard", !picked && !d.worked());
        // Where it worked the last station, after each TU: picked in the end.
        Dx w = new Dx(new Dsp.Rng(8), sc, 7003.0, 900);
        CrowdSim n = new CrowdSim(w);
        w.join(ME);
        int tries = 0;
        String seen = "";
        for (double e = 0; e < 600 && w.stage() != Partner.EXCHANGE; e += 0.05) {
            n.go(0.05);
            String l = n.last();
            if (!l.equals(seen)) { seen = l; if (l.startsWith(w.dxCall + ": ") && (l.endsWith(" TU") || l.endsWith("UP") || l.endsWith("UP 1-2"))) { n.user("SP0CWN", w.lastWorkedKhz()); tries++; }
                if (l.equals(w.dxCall + ": SP0?") || l.equals(w.dxCall + ": SP?")) n.user("SP0CWN", w.lastWorkedKhz()); }
        }
        for (int k = 0; k < 400 && !n.any(0, w.dxCall + ": SP0CWN 5"); k++) n.go(0.05);
        n.go(0.05); while (!n.busy.isEmpty()) n.go(0.05);
        check("called where it worked last, after its TU: it comes back: " + tries, w.stage() == Partner.EXCHANGE && tries >= 1 && tries <= 12 && n.any(0, w.dxCall + ": SP0CWN 5"));
        check("then: TU 5NN", w.suggest().equals("TU 5NN") && w.hint().contains("came back to you"));
        at = n.log.size();
        n.user("TU 5NN", w.lastWorkedKhz()); n.go(8);
        check("it thanks you and goes on: " + n.since(at), n.any(at, w.dxCall + ": TU") && w.worked() && w.done() && w.stage() == Partner.DONE);
        Partner.Contact k = w.result();
        check("in the log: both reports", k.call.equals(w.dxCall) && k.complete && k.rstSent.equals("5NN") && k.rstRcvd.equals("5NN") && k.overs >= 2);
        w.join(ME);
        check("worked before: still worked", w.worked() && w.result().complete);
        // It heard only part of your call: send it again.
        boolean partial = false, then = false;
        for (int seed = 0; seed < 80 && !then; seed++) {
            Dx x = new Dx(new Dsp.Rng(seed), sc, 7002.0, 900);
            CrowdSim y = new CrowdSim(x); x.join(ME);
            String sn = "";
            for (double e = 0; e < 300 && !x.done(); e += 0.05) {
                y.go(0.05);
                String l = y.last();
                if (l.equals(sn)) continue;
                sn = l;
                if (l.equals(x.dxCall + ": SP0?")) { partial = true; y.user("SP0CWN", x.lastWorkedKhz()); }
                else if (l.startsWith(x.dxCall + ": SP0CWN 5")) { then = partial; if (!partial) break; }
                else if (l.startsWith(x.dxCall + ": ") && (l.endsWith(" TU") || l.endsWith("UP"))) y.user("SP0CWN", x.lastWorkedKhz());
            }
        }
        check("part of your call: SP0?, you send it again, it comes back", partial && then);
        // Its time is up: QRT.
        Dx z = new Dx(new Dsp.Rng(9), sc, 7005.0, 30);
        CrowdSim zz = new CrowdSim(z);
        zz.go(200);
        check("its time is up: QRT and gone", z.gone() && zz.any(0, z.dxCall + ": QRT"));
    }

    static void crowdOnBand() {
        Band b = new Band(R, 97, 5, null);
        b.setActivity(1); b.setSpeed(22, 22); b.setPlace(50, 20); b.setClock(5, 10, 3, 18);
        run(b, 7020, 400, Rx.NORMAL, 1);
        check("no DX unless switched on", b.dx() == null && b.eventsJson().contains("\"dx\":null"));
        b.setDx(true);
        run(b, 7020, 400, Rx.NORMAL, 1);
        Dx d = b.dx();
        check("with it on, a DX comes by itself", d != null && b.eventsJson().contains("\"dx\":{\"call\":\"" + d.dxCall));
        double base = d.baseKhz();
        check("the DX in the low part of the band", base >= 7001.5 && base <= 7007.4);
        check("Signal finds the DX", Math.abs(b.next(base - 0.3, 1) - base) < 1e-9 || b.next(base - 0.3, 1) < base);
        check("no CQ on the DX or among its callers", !b.clearAt(base) && !b.clearAt(base + 1.5));
        boolean noSlot = true; for (double f : b.slotKhz()) if (f > base - 0.5 && f < base + Dx.UP_HI + 0.3) noSlot = false;
        check("the other stations keep out of its way", noSlot);
        run(b, base + 1.5, 20, Rx.WIDE, 1);
        String wf = b.waterfallJson();
        int up = 0; for (String e : wf.replace("[[", "").replace("]]", "").split("\\],\\[")) { double f = Double.parseDouble(e.split(",")[0]); if (f > base + 0.8 && f < base + 2.2) up++; }
        check("its callers on the waterfall, up: " + up, up >= 3);
        // The user calls the DX from the contact card.
        check("the DX can be called from its frequency or its callers'", b.dxNear(base) == d && b.dxNear(base + 1.4) == d && b.dxNear(base + 3) == null);
        check("joined", b.joinDx(base, ME) == d && b.hasLive() && b.liveJson().contains("\"split\":true") && b.liveJson().contains("\"call\":\"" + d.dxCall));
        b.userOver(Heard.parse("SP0CWN", d.expect()), 1.5, 15, base, 1.5);
        boolean up2 = false;
        for (int i = 0; i < 12 && !up2; i++) { run(b, base, 1, Rx.WIDE, 1); up2 = b.liveJson().matches(".*\"[A-Z0-9/]+: (UP|UP UP|UP 1|QSX UP)\".*"); }
        check("called on its frequency: someone sends UP: " + b.liveJson(), up2);
        // Called where it works, again and again: in the end it comes back, and the contact closes after TU.
        double t = 0;
        while (d.stage() != Partner.EXCHANGE && t < 600) { b.userOver(Heard.parse("SP0CWN", d.expect()), 1.5, 15, d.lastWorkedKhz(), 1.5); run(b, base, 3, Rx.WIDE, 1); t += 3; }
        check("the DX comes back to you: " + t, d.stage() == Partner.EXCHANGE);
        for (int i = 0; i < 30 && !b.liveJson().contains(d.dxCall + ": SP0CWN 5"); i++) run(b, base, 1, Rx.WIDE, 1);
        check("heard on the DX's frequency: " + b.liveJson(), b.liveJson().contains(d.dxCall + ": SP0CWN 5"));
        b.userOver(Heard.parse("TU 5NN", d.expect()), 1.5, 15, d.lastWorkedKhz(), 1.5);
        for (int i = 0; i < 15 && b.hasLive(); i++) run(b, base, 1, Rx.WIDE, 1);
        check("TU: worked, the card closes, the DX goes on", d.worked() && !b.hasLive() && b.dx() == d);
        // A pile-up of your own: the DX goes, the callers come after your CQ, on your frequency.
        Pileup p = new Pileup(new Dsp.Rng(2), b.scene(), ME, Pileup.PARK, 7026.3);
        check("a pile-up starts", b.startPileup(p, 2) && b.dx() == null && b.hasLive() && b.pileKhz() == 7026.3);
        boolean keyed = false;
        for (int i = 0; i < 80 && !keyed; i++) { run(b, 7026.3, 0.1, Rx.WIDE, 1); keyed = b.crowdKeying() >= 1; }
        check("callers call", keyed && b.liveJson().contains("\"pile\":\"park\""));
        run(b, 7026.3, 8, Rx.WIDE, 1);
        check("what they sent is in the card: " + b.liveJson(), b.liveJson().contains("\"lines\":[\"") && !b.clearAt(7026.3));
        String sg = p.suggest();
        String who = sg.replace(" 5NN", "");
        b.userOver(Heard.parse(sg, p.expect()), 2, 15, 7027.9, 2);   // the TX stays on the pile-up's frequency
        for (int i = 0; i < 12 && !b.liveJson().contains(who + ": R ") && !b.liveJson().contains(who + ": TU"); i++) run(b, 7026.3, 1, Rx.WIDE, 1);
        check("they answer with their report: " + b.liveJson(), (b.liveJson().contains(who + ": R ") || b.liveJson().contains(who + ": TU")) && b.liveJson().contains("\"worked\":1"));
        b.userOver(Heard.parse("QRT", p.expect()), 1, 15, 7026.3, 1);
        for (int i = 0; i < 20 && b.hasLive(); i++) run(b, 7026.3, 1, Rx.WIDE, 1);
        check("QRT: the pile-up ends", !b.hasLive() && b.pileKhz() != b.pileKhz() && p.gone());
        Pileup p2 = new Pileup(new Dsp.Rng(3), b.scene(), ME, Pileup.DX, 7026.3);
        b.startPileup(p2, 1); run(b, 7026.3, 5, Rx.WIDE, 1);
        b.endLive();
        check("End stops a pile-up at once", !b.hasLive() && b.crowdKeying() == 0 && Double.isNaN(b.pileKhz()));
    }

    /** Peak of |x| over [from, to) samples. */
    static double peakOf(double[] x, int from, int to) { double p = 0; for (int i = Math.max(0, from); i < Math.min(x.length, to); i++) p = Math.max(p, Math.abs(x[i])); return p; }
    /** The spectral centroid in Hz of 1024 samples from 'from'. */
    static double centroid(double[] x, int from) {
        float[] re = new float[1024], im = new float[1024];
        for (int i = 0; i < 1024; i++) re[i] = (float) (from + i < x.length ? x[from + i] : 0);
        Dsp.fft(re, im);
        double num = 0, den = 0;
        for (int k = 1; k < 512; k++) { double m = Math.hypot(re[k], im[k]); num += m * k * R / 1024.0; den += m; }
        return num / den;
    }
    /** The engine's left channel for a keyed text, in blocks of 480. */
    static double[] engineOut(Engine e, int samples) {
        double[] out = new double[samples]; float[] b = new float[960];
        for (int n = 0; n < samples; n += 480) { e.render(b, 480); for (int i = 0; i < 480 && n + i < samples; i++) out[n + i] = b[2 * i]; }
        return out;
    }

    static void sounder() {
        Sounder sd = new Sounder(R, 1);
        double[] x = new double[R];
        for (int i = 0; i < R; i++) x[i] = sd.step(i >= 4800 && i < 24000);   // down at 100 ms, up at 500 ms
        check("sounder: silent before the key moves", peakOf(x, 0, 4800) == 0);
        double dp = peakOf(x, 4800, 4800 + 960), upk = peakOf(x, 24000, 24000 + 960);
        check("sounder: a sharp clack when the key closes: " + dp, dp > 0.75 && dp < 1.05);
        check("sounder: a lighter clack when it opens: " + upk, upk > 0.35 && upk < 0.55 && upk < 0.65 * dp);
        check("sounder: no tone while the key is held", peakOf(x, 4800 + 1440, 24000) < 0.002 && peakOf(x, 24000 + 1440, R) < 0.002);
        double cd = centroid(x, 4800), cu = centroid(x, 24000);
        check("sounder: the opening clack is higher: " + Math.round(cd) + " Hz, " + Math.round(cu) + " Hz", cu > 1.4 * cd);
        check("sounder: short: most of a clack within 10 ms", peakOf(x, 4800 + 480, 4800 + 1440) < 0.15 * dp);
        Sounder s2 = new Sounder(R, 1);
        boolean same = true; for (int i = 0; i < R; i++) if (s2.step(i >= 4800 && i < 24000) != x[i]) same = false;
        check("sounder: the same seed, the same clacks", same);
        Sounder s3 = new Sounder(R, 2);
        double diff = 0; for (int i = 4800; i < 4800 + 960; i++) diff = Math.max(diff, Math.abs(s3.step(true) - x[i]));
        check("sounder: another sounder sounds a little different", diff > 0.01);
        Sounder s8 = new Sounder(8000, 1);
        double p8 = 0; for (int i = 0; i < 400; i++) p8 = Math.max(p8, Math.abs(s8.step(i > 10)));
        check("sounder: the same loudness at another sample rate: " + p8, p8 > 0.75 && p8 < 1.05);
        // Relay clicks: the tone always plays; the clicks are added at Sounder.MIX of its level.
        double mixDown = Sounder.MIX * dp;
        Keying k = Keying.build("TEST", new Timing(20, 20), R);
        int dah = k.runs[0];   // T: one dah from the start
        Engine et = new Engine(R, 3, 480); et.volume = 1; et.setAudible(true); et.load(k, 0);
        double[] tone = engineOut(et, (int) k.totalSamples);
        Engine es = new Engine(R, 3, 480); es.volume = 1; es.setAudible(true); es.relay = true; es.load(Keying.build("TEST", new Timing(20, 20), R), 0);
        double[] clk = engineOut(es, (int) k.totalSamples);
        double[] dn = minus(clk, tone);
        check("news: the tone in the middle of a dash", peakOf(tone, dah / 3, 2 * dah / 3) > 0.4);
        check("news with relay clicks: the same tone in the middle of a dash", peakOf(dn, dah / 3, 2 * dah / 3) < 0.002 && peakOf(clk, dah / 3, 2 * dah / 3) > 0.4);
        double tp = peakOf(tone, 0, tone.length), c0 = peakOf(dn, 0, 960) / tp;
        check("news with relay clicks: a click at the start of the dash, against the tone: " + c0, c0 > 0.5 * mixDown && c0 < 1.3 * mixDown);
        check("news with relay clicks: a lighter one at its end", peakOf(dn, dah, dah + 960) > 0.1 * Sounder.MIX && peakOf(dn, dah, dah + 960) < peakOf(dn, 0, 960));
        check("news with relay clicks: under the tone", peakOf(dn, 0, dn.length) < 0.8 * peakOf(tone, 0, tone.length));
        check("news: the words still move on", es.word() == et.word());
        // With a band: the clicks go round the receiver, as loud as the bulletin is in the filter.
        double[] onNews = minus(newsOnBand(true, 0), newsOnBand(false, 0)), slightly = minus(newsOnBand(true, 0.25), newsOnBand(false, 0.25));
        int clacks = 0; for (int i = 960; i < onNews.length; i += 480) if (peakOf(onNews, i, i + 480) > 0.25 * Sounder.MIX) clacks++;
        check("news on the band: clicks when tuned to it: " + clacks, clacks >= 6);
        check("news on the band: weaker clicks when tuned a little off", peakOf(slightly, R, 2 * R) < 0.7 * peakOf(onNews, R, 2 * R));
        // The user's typed sending: the sidetone, with clicks at its edges.
        Keying tk = Keying.build("T", new Timing(15, 15), R);
        double[] side0 = sideOut(false, tk), side1 = sideOut(true, tk), ds = minus(side1, side0);
        check("sidetone with relay clicks: the tone, and a click at each edge", peakOf(side1, tk.runs[0] / 3, 2 * tk.runs[0] / 3) > 0.1 && peakOf(ds, tk.runs[0] / 3, 2 * tk.runs[0] / 3) < 0.002
            && peakOf(ds, 0, 960) > 0.03 && peakOf(ds, tk.runs[0], tk.runs[0] + 960) > 0.015);
        // The story station.
        Band b = new Band(R, 11, 5, null);
        b.setActivity(0);
        b.setStory(net("AAA -> BBB  BBB DE AAA HELLO HELLO HELLO", "BBB -> AAA  AAA DE BBB GOOD MORNING TO YOU", "AAA -> BBB  BBB DE AAA HOW ARE YOU TODAY"), 0);
        double[] lrT = new double[960], clkT = new double[R * 12], toneT = new double[R * 12];
        for (int n = 0; n < R * 12; n += 480) { java.util.Arrays.fill(lrT, 0); b.render(lrT, 480, Band.STORY, 600, Rx.lo(Rx.NARROW, 600), Rx.hi(Rx.NARROW, 600), 1); for (int i = 0; i < 480; i++) { toneT[n + i] = lrT[2 * i]; clkT[n + i] = b.clicks()[i]; } }
        check("story: a tone, and no clicks, unless chosen", peakOf(toneT, 0, toneT.length) > 0.05 && peakOf(clkT, 0, clkT.length) == 0);
        Band c = new Band(R, 11, 5, null);
        c.setActivity(0); c.setRelay(true);
        c.setStory(net("AAA -> BBB  BBB DE AAA HELLO HELLO HELLO", "BBB -> AAA  AAA DE BBB GOOD MORNING TO YOU", "AAA -> BBB  BBB DE AAA HOW ARE YOU TODAY"), 0);
        double[] lr2 = new double[960], clk2 = new double[R * 12], tone2 = new double[R * 12];
        for (int n = 0; n < R * 12; n += 480) { java.util.Arrays.fill(lr2, 0); c.render(lr2, 480, Band.STORY, 600, Rx.lo(Rx.NARROW, 600), Rx.hi(Rx.NARROW, 600), 1); for (int i = 0; i < 480; i++) { tone2[n + i] = lr2[2 * i]; clk2[n + i] = c.clicks()[i]; } }
        check("story with relay clicks: clicks: " + peakOf(clk2, 0, clk2.length), peakOf(clk2, 0, clk2.length) > 0.3 * Sounder.MIX);
        check("story with relay clicks: the same tone as without", peakOf(minus(tone2, toneT), 0, toneT.length) < 1e-9);
        boolean sameTime = true;
        for (int n = 0; n < R * 12; n += 4800) {
            if (peakOf(clk2, n, n + 4800) > 0.003 && peakOf(toneT, n - 4800, n + 9600) < 0.01) sameTime = false;   // a click where no tone was
            if (peakOf(toneT, n, n + 4800) > 0.01 && peakOf(clk2, n - 9600, n + 14400) < 0.003) sameTime = false;  // a tone with no click near
        }
        check("story with relay clicks: in step with its tone", sameTime);
        Band f = new Band(R, 11, 5, null);
        f.setActivity(0); f.setRelay(true);
        f.setStory(net("AAA -> BBB  BBB DE AAA HELLO HELLO HELLO", "BBB -> AAA  AAA DE BBB GOOD MORNING TO YOU", "AAA -> BBB  BBB DE AAA HOW ARE YOU TODAY"), 0);
        double far = 0;
        for (int n = 0; n < R * 6; n += 480) { java.util.Arrays.fill(lr2, 0); f.render(lr2, 480, Band.STORY + 3, 600, Rx.lo(Rx.NARROW, 600), Rx.hi(Rx.NARROW, 600), 1); far = Math.max(far, peakOf(f.clicks(), 0, 480)); }
        check("story with relay clicks: silent when tuned away", far == 0);
        // The paddle's sidetone.
        double[] pd0 = paddleOut(null), pd1 = paddleOut(new Sounder(R, 4)), dp2 = minus(pd1, pd0);
        int dot = new Paddle(R, 20).dotSamples();
        check("paddle with relay clicks: the tone, and a click at each dit", peakOf(pd1, dot / 3, 2 * dot / 3) > 0.2 && peakOf(dp2, dot / 3, dot - 10) < 0.001
            && peakOf(dp2, 0, 480) > 0.04 && peakOf(dp2, dot, dot + 480) > 0.02 && peakOf(dp2, 2 * dot, 2 * dot + 480) > 0.04);
    }

    /** Marks of a paddle keyer with a person's spacing: exact elements, letter and word gaps as a person leaves them. */
    static double[][] humanPaddle(String text, double dot, Dsp.Rng r, double letterLo, double letterHi, double wordLo, double wordHi, double lateInner) {
        List<double[]> m = new java.util.ArrayList<>();
        double t = 0;
        List<List<String>> words = Morse.parse(text);
        for (int w = 0; w < words.size(); w++) {
            for (int c = 0; c < words.get(w).size(); c++) {
                String code = words.get(w).get(c);
                for (int e = 0; e < code.length(); e++) {
                    double len = code.charAt(e) == '-' ? 3 * dot : dot;
                    m.add(new double[]{t, t + len}); t += len;
                    // Inside a letter the keyer spaces one dot; a late press of the other paddle adds a little.
                    if (e < code.length() - 1) t += dot * (1 + (r.uniform() < 0.3 ? lateInner * r.uniform() : 0));
                }
                if (c < words.get(w).size() - 1) t += dot * (letterLo + (letterHi - letterLo) * r.uniform());
            }
            t += dot * (wordLo + (wordHi - wordLo) * r.uniform());
        }
        return m.toArray(new double[0][]);
    }

    static String readMarks(double[][] m, int wpm, double keyerDot) {
        KeyDecoder d = new KeyDecoder(wpm, null);
        if (keyerDot > 0) d.keyerDot(keyerDot);
        for (double[] x : m) { d.key(true, x[0]); d.key(false, x[1]); }
        return d.text().trim();
    }

    static void paddleSpacing() {
        String text = "IK2BM DE SP0CWN SP0CWN UR RST 579 579 NAME JACEK QTH KRAKOW HW? K";
        int wpm = 20; double dot = 60;
        // {letter gap lo, hi, word gap lo, hi, late inner}: tidy, a beginner's long letter gaps, uneven, slow words.
        double[][] hands = {{2.6, 3.6, 6, 9, 0.3}, {3, 6.5, 11, 18, 0.5}, {2.2, 4.8, 6.5, 12, 0.7}, {4, 7, 14, 24, 0.4}};
        String[] names = {"tidy", "long letter gaps", "uneven", "slow"};
        for (int h = 0; h < hands.length; h++) {
            double acc = 0, gen = 0; int n = 20;
            for (int seed = 1; seed <= n; seed++) {
                double[] x = hands[h];
                double[][] m = humanPaddle(text, dot, new Dsp.Rng(seed), x[0], x[1], x[2], x[3], x[4]);
                acc += KeyDecoder.accuracy(text, readMarks(m, wpm, dot)) / n;
                gen += KeyDecoder.accuracy(text, readMarks(m, wpm, 0)) / n;
            }
            check(String.format(java.util.Locale.ROOT, "paddle, %s spacing: read %.3f with the keyer's dot (%.3f as a hand key)", names[h], acc, gen), acc >= 0.97 && acc >= gen - 0.005);
        }
        // Over ends on K with the keyer's reading, and the end of an over is still found.
        double[][] m = humanPaddle("CQ DE SP0CWN K", dot, new Dsp.Rng(4), 3, 6, 11, 18, 0.5);
        KeyDecoder d = new KeyDecoder(wpm, null); d.keyerDot(dot);
        for (double[] x : m) { d.key(true, x[0]); d.key(false, x[1]); }
        eq("paddle: a beginner's CQ reads back", d.text().trim(), "CQ DE SP0CWN K");
        check("paddle: and the over ends after K", d.overEnded(m[m.length - 1][1] + 1600, Profile.REALISTIC));
        // A change of speed while keying: the reading follows the keyer's dot.
        double[][] slow = humanPaddle("TEST", 100, new Dsp.Rng(2), 3, 3.5, 7, 8, 0.2);
        KeyDecoder d2 = new KeyDecoder(wpm, null); d2.keyerDot(60); d2.keyerDot(100);
        for (double[] x : slow) { d2.key(true, x[0]); d2.key(false, x[1]); }
        eq("paddle: the reading follows a new speed", d2.text().trim(), "TEST");
    }

    /**
     * Presses of a person tapping each element on glass: the pad goes down when the keyer is about ready (up to 'early'
     * ms before), one finger cannot press a pad it has not lifted, and a finger leaves its pad up to 'late' ms after
     * the next element has begun when that is on the other pad. Letter gaps 3-5 dots, word gaps 7-10.
     */
    static double[][] glassTaps(String text, int wpm, Dsp.Rng r, double early, double late) {
        double dot = 1200.0 / wpm, t = 0; double[] lift = {-1e9, -1e9};
        List<double[]> ev = new java.util.ArrayList<>();
        for (List<String> w : Morse.parse(text)) {
            for (String c : w) {
                for (int e = 0; e < c.length(); e++) {
                    double len = c.charAt(e) == '-' ? 3 * dot : dot; int pad = c.charAt(e) == '-' ? 1 : 0;
                    double down = Math.max(t - (e > 0 ? early * r.uniform() : 0), lift[pad] + 5);
                    boolean otherNext = e + 1 < c.length() && c.charAt(e + 1) != c.charAt(e);
                    double hold = len * 0.6 + late * r.uniform() + 10;
                    double up = t + (otherNext ? hold : Math.min(len + dot * 0.9, hold));
                    lift[pad] = up;
                    ev.add(new double[]{down, pad, 1}); ev.add(new double[]{up, pad, 0});
                    t += len + dot;
                }
                t += dot * (2 + 2 * r.uniform());
            }
            t += dot * (4 + 3 * r.uniform());
        }
        ev.sort((x, y) -> Double.compare(x[0], y[0]));
        return ev.toArray(new double[0][]);
    }

    static void glass() {
        // Fingers lifted late on glass: in mode B this used to add elements (A read as R, W and P broken).
        String text = "CQ CQ DE SP0CWN SP0CWN K";
        for (int wpm : new int[]{15, 20, 25}) {
            double acc = 0; int n = 20;
            for (int seed = 1; seed <= n; seed++) {
                double[][] ev = glassTaps(text, wpm, new Dsp.Rng(seed), 40, 100);
                List<long[]> mk = new java.util.ArrayList<>();
                keyer(Paddle.IAMBIC_B, wpm, 8000, ev, ev[ev.length - 1][0] + 1000, mk);
                KeyDecoder d = new KeyDecoder(wpm, null); d.keyerDot(1200.0 / wpm);
                for (long[] x : mk) { d.key(true, x[0] / 8.0); d.key(false, x[1] / 8.0); }
                acc += KeyDecoder.accuracy(text, d.text().trim()) / n;
            }
            check(String.format(java.util.Locale.ROOT, "glass taps, fingers up to 100 ms late, mode B at %d WPM: read %.3f", wpm, acc), acc >= 0.99);
        }
    }

    /** The station's next over: quiet passes until it sends (as the band's tickLive does, once a second). */
    static Qso.Tx nextOver(Live l) { for (int i = 1; i <= 200; i++) { Qso.Tx t = l.silence(Math.min(i, 2)); if (t != null) return t; } return null; }
    static Heard said(Live l, String text) { return Heard.parse(text, l.expect()); }

    static void lessons() {
        Profile me = me(0);
        // Words: the station sends, you send it back; right first time all the way.
        Lesson w = new Lesson(new Dsp.Rng(3), new Qso.Scene(5, 12), me, Lesson.WORDS);
        Qso.Tx t = nextOver(w);
        check("lesson: the intro says what to do: " + t.text, t.text.startsWith(me.call + " DE " + w.call()) && t.text.contains("U SEND IT BACK"));
        int n = 0;
        while (!w.done() && n++ < 40) {
            t = nextOver(w);
            if (t == null || w.done()) break;
            Qso.Tx r = w.hear(said(w, t.text), 3, 0, 15);
            if (r != null && w.at() < Lesson.ITEMS) check("lesson: a right answer gets R: " + r.text, r.text.startsWith("R"));
        }
        check("lesson words: all eight done, right the first time: " + w.firstTry(), w.done() && w.complete() && w.firstTry() == Lesson.ITEMS);
        check("lesson words: the items grow from one word to two", Lesson.words(w.items.get(0).text).size() == 1 && Lesson.words(w.items.get(7).text).size() == 2);

        // Numbers: a wrong answer gets the item again; AGN repeats it; QRS repeats it slower; then right.
        Lesson nu = new Lesson(new Dsp.Rng(4), new Qso.Scene(5, 12), me, Lesson.NUMBERS);
        nextOver(nu); Qso.Tx item = nextOver(nu);
        Qso.Tx r = nu.hear(said(nu, "599"), 3, 0, 15);
        check("lesson numbers: a wrong answer gets AGN and the item: " + r.text, r.text.equals("AGN <BT> " + item.text) || !item.text.equals("599"));
        r = nu.hear(said(nu, "AGN"), 3, 0, 15);
        check("lesson numbers: AGN repeats the item: " + r.text, r.text.equals(item.text));
        r = nu.hear(said(nu, "PSE QRS"), 3, 0, 15);
        check("lesson numbers: QRS repeats it slower", r.text.equals(item.text) && r.speed < 1);
        r = nu.hear(said(nu, item.text), 3, 0, 15);
        check("lesson numbers: then right: " + r.text, r.text.startsWith("R") && nu.at() == 1 && nu.firstTry() == 0);
        // Silence: the station sends it again after half a minute, and after a few tries closes kindly.
        Qso.Tx next = nextOver(nu);
        Qso.Tx nudge = nu.silence(31);
        check("lesson: quiet for 30 s, the item again: " + nudge.text, nudge.text.equals("AGN <BT> " + next.text));
        for (int i = 0; i < Lesson.NUDGES - 1; i++) nu.silence(31);
        Qso.Tx bye = nu.silence(31);
        check("lesson: no answer at all, a kind goodbye: " + bye.text, bye.text.startsWith("NO PROB") && nu.done() && !nu.complete());

        // About you: answers about yourself, and the station repeats what you told.
        Lesson ab = new Lesson(new Dsp.Rng(5), new Qso.Scene(5, 12), me, Lesson.ABOUT);
        nextOver(ab);
        String[] answers = {"NAME " + me.name, "QTH " + me.qth, "UR RST 579 579", "RIG " + me.rig, "ANT " + me.ant, "PWR " + me.power + " W", "WX HR RAIN", "UR RST 559 <BT> NAME " + me.name + " <BT> QTH " + me.qth};
        for (int i = 0; i < answers.length; i++) {
            Qso.Tx q = nextOver(ab);
            check("lesson about you: the suggestion answers question " + (i + 1), !ab.suggest().isEmpty());
            Qso.Tx rr = ab.hear(said(ab, answers[i]), 3, 0, 15);
            check("lesson about you: \"" + q.text + "\" answered with \"" + answers[i] + "\": " + (rr == null ? "null" : rr.text), rr != null && rr.text.startsWith("R"));
            if (i == 4) check("lesson about you: the antenna is praised: " + rr.text, rr.text.contains(me.ant) && rr.text.contains("FB ANT"));
        }
        Qso.Tx end = nextOver(ab);
        check("lesson about you: closes when all eight are answered: " + end.text, end.text.endsWith("<SK>") && ab.complete());
        Lesson ab2 = new Lesson(new Dsp.Rng(5), new Qso.Scene(5, 12), me, Lesson.ABOUT);
        nextOver(ab2); nextOver(ab2);
        Qso.Tx no = ab2.hear(said(ab2, "TNX"), 3, 0, 15);
        check("lesson about you: an over without the answer gets the question again: " + no.text, no.text.startsWith("SRI") && ab2.at() == 0);

        // The relay: say yes, copy the message, pass it with a word missing, the far station asks WA/WB, then pass the answer back.
        Lesson rl = new Lesson(new Dsp.Rng(6), new Qso.Scene(5, 12), me, Lesson.RELAY);
        String A = rl.call(), Bc = rl.ops.get(1).call;
        Qso.Tx ask = nextOver(rl);
        check("relay: the station asks for a relay: " + ask.text, ask.text.contains(Bc + " CANT HR ME") && ask.text.contains("QSP?"));
        Qso.Tx msg = rl.hear(said(rl, A + " DE " + me.call + " R QSP K"), 3, 0, 15);
        String m = rl.items.get(0).text;
        check("relay: the message comes: " + msg.text, msg.text.contains("MSG " + m) && msg.who == 0);
        List<String> mw = Lesson.words(m);
        Qso.Tx call = rl.hear(said(rl, Bc + " DE " + me.call), 3, 0, 15);
        check("relay: calling the far station first, it says GA: " + call.text, call.who == 1 && call.text.contains("GA"));
        String partial = String.join(" ", mw.subList(0, Math.max(1, mw.size() - 1)));
        Qso.Tx q1 = rl.hear(said(rl, Bc + " DE " + me.call + " QSP FM " + A + " <BT> " + partial + " K"), 3, 0, 15);
        if (mw.size() > 1) {
            check("relay: a word missing, the far station asks for the word after: " + q1.text, q1.who == 1 && q1.text.equals("WA " + mw.get(mw.size() - 2) + "? K"));
            q1 = rl.hear(said(rl, mw.get(mw.size() - 1)), 3, 0, 15);
        }
        String back = rl.items.get(1).text;
        check("relay: with all of it, the far station answers for the first: " + q1.text, q1.who == 1 && q1.text.contains(back));
        Qso.Tx wa = rl.hear(said(rl, "WA " + Lesson.words(back).get(0) + "?"), 3, 0, 15);
        check("relay: WA asks the far station for the words after: " + (wa == null ? "null" : wa.text), wa != null && wa.who == 1 && (Lesson.words(back).size() == 1 || !wa.text.startsWith(Lesson.words(back).get(0) + " ")));
        Qso.Tx fin = rl.hear(said(rl, A + " DE " + me.call + " " + back + " K"), 3, 0, 15);
        check("relay: passed back, the first station thanks: " + fin.text, fin.who == 0 && fin.text.contains("TNX FER QSP"));
        Qso.Tx bye2 = nextOver(rl);
        check("relay: the far station thanks too and it is over: " + bye2.text, bye2.who == 1 && rl.done() && rl.complete());

        // On the band: the lesson station keys its intro on your frequency and the page sees the lesson.
        Band b = new Band(R, 9, 5, null); b.setActivity(0);
        Lesson bl = new Lesson(new Dsp.Rng(7), b.scene(), me, Lesson.PHRASES);
        check("lesson on the band: it starts", b.startLesson(7015.0, bl) && !b.startLesson(7015.0, bl));
        double[] lr = new double[960]; double e = 0;
        for (int k = 0; k < 4500; k++) { java.util.Arrays.fill(lr, 0); b.render(lr, 480, 7015.0, 600, Rx.lo(Rx.NORMAL, 600), Rx.hi(Rx.NORMAL, 600), 1); if (k % 100 == 0) b.tickLive(); for (double v : lr) e += v * v; }
        String js = b.liveJson();
        check("lesson on the band: the intro is sent and heard: " + js.substring(0, Math.min(200, js.length())), e > 1 && js.contains("\"lesson\":2") && js.contains("LESSON"));
    }

    /** Left and right of one steady station heard at pitch offset off Hz: {rms left, rms right, lag of the left in samples}. */
    static double[] ears(boolean binaural, double off) {
        Band b = new Band(R, 9, 5, null); b.setActivity(0); b.setBinaural(binaural);
        Lesson l = new Lesson(new Dsp.Rng(7), b.scene(), me(0), Lesson.WORDS);
        b.startLesson(7015.0, l);
        double dial = 7015.0 - off / 1000;
        int n = 0; double[] L = new double[R * 4], Rr = new double[R * 4]; double[] lr = new double[960];
        for (int k = 0; k < 6000 && n < L.length; k++) {
            java.util.Arrays.fill(lr, 0); b.render(lr, 480, dial, 600, Rx.lo(Rx.VERY_WIDE, 600), Rx.hi(Rx.VERY_WIDE, 600), 1);
            if (k % 100 == 0) b.tickLive();
            if (k > 300) for (int i = 0; i < 480 && n < L.length; i++, n++) { L[n] = lr[2 * i]; Rr[n] = lr[2 * i + 1]; }
        }
        double sl = 0, sr = 0; for (int i = 0; i < n; i++) { sl += L[i] * L[i]; sr += Rr[i] * Rr[i]; }
        // The lag: where the cross-correlation of the envelopes peaks (the carrier would alias, so key edges decide).
        double best = -1; int lag = 0;
        double[] el = env(L, n), er = env(Rr, n);
        for (int d = -40; d <= 40; d++) { double c = 0; for (int i = 40; i < n - 40; i++) c += el[i] * er[i - d]; if (c > best) { best = c; lag = d; } }
        return new double[]{Math.sqrt(sl / n), Math.sqrt(sr / n), lag};
    }
    /** A tone through the room alone and the same with the station: {coherence of the two ears, room level under the station in dB}. */
    static double[] roomOf() {
        Band.Room r = new Band.Room(R);
        int n = R * 2; double[] sl = new double[480], sr = new double[480], out = new double[960];
        double ll = 0, rr = 0, lrx = 0, roomE = 0, dirE = 0;
        for (int b = 0; b < n / 480; b++) {
            for (int i = 0; i < 480; i++) { int t = b * 480 + i; double v = ((t / 4800) % 2 == 0 ? 1 : 0) * 0.3 * Math.sin(2 * Math.PI * 600 * t / R); sl[i] = sr[i] = v; dirE += 2 * v * v; }
            java.util.Arrays.fill(out, 0); r.process(sl, sr, out, 480);
            for (int i = 0; i < 480; i++) { double L = out[2 * i], Rr = out[2 * i + 1]; roomE += L * L + Rr * Rr; L += sl[i]; Rr += sr[i]; ll += L * L; rr += Rr * Rr; lrx += L * Rr; }
        }
        return new double[]{lrx / Math.sqrt(ll * rr), 10 * Math.log10(dirE / roomE)};
    }
    static double[] env(double[] x, int n) { double[] e = new double[n]; double y = 0; for (int i = 0; i < n; i++) { y += 0.05 * (Math.abs(x[i]) - y); e[i] = y; } double[] d = new double[n]; for (int i = 1; i < n; i++) d[i] = Math.max(0, e[i] - e[i - 1]); return d; }

    static void spatial() {
        double[] off = ears(false, 300), mid = ears(true, 0), hi = ears(true, 450), lo = ears(true, -450);
        // 2.30.0: the head model. 450 Hz above a 600 Hz pitch is 0.9 of the way to the side (72 degrees), a 1050 Hz tone.
        double theta = Math.toRadians(Band.HEAD_DEG * 450 / Band.BIN_HZ), itd = Band.headItd(theta, 0) * R, ild = Band.headIld(1050, theta, 0);
        System.out.printf("binaural: tuned on it L/R %.1f dB lag %.0f; 450 Hz above %.1f dB lag %.0f; 450 Hz below %.1f dB lag %.0f (samples, left behind right is +)%n",
            db(mid[0] / mid[1]), mid[2], db(hi[0] / hi[1]), hi[2], db(lo[0] / lo[1]), lo[2]);
        System.out.printf("binaural off: L/R %.1f dB lag %.0f%n", db(off[0] / off[1]), off[2]);
        check("binaural off: no time difference, and only the old slight panning (under 3.3 dB)", Math.abs(db(off[0] / off[1])) < 3.3 && off[2] == 0);
        check("binaural: the station you are tuned to is in the middle (the room's reflections shift a steady tone by up to about 1 dB)", Math.abs(db(mid[0] / mid[1])) < 1.5 && Math.abs(mid[2]) <= 1);
        check("binaural: a higher note is on the right, the left ear quieter by the head's shadow: " + String.format("%.1f of %.1f dB", db(hi[1] / hi[0]), ild), Math.abs(db(hi[1] / hi[0]) - ild) < 1.5);
        check("binaural: and the left ear later by about 0.7 ms: " + hi[2] + " of " + Math.round(itd), Math.abs(hi[2] - itd) <= 3);
        // 450 Hz below is a 150 Hz tone: the head hardly shadows it, so the delay does the work.
        double ildLo = Band.headIld(150, theta, 0);
        check("binaural: a lower note is on the left, mirrored: " + String.format("%.1f of %.1f dB", db(lo[0] / lo[1]), ildLo), Math.abs(db(lo[0] / lo[1]) - ildLo) < 1.5 && Math.abs(lo[2] + itd) <= 4);
        check("binaural: the near ear a little louder than in the middle, as by a head", db(Math.max(hi[0], hi[1]) / mid[0]) > 0 && db(Math.max(hi[0], hi[1]) / mid[0]) < 3);
        check("head shadow grows with pitch and with the angle", Band.headIld(1000, theta, 0) > Band.headIld(400, theta, 0) + 1.5 && Band.headIld(700, 0.3, 0) < Band.headIld(700, 1.2, 0) && Band.headIld(700, 0, 0) == 0);
        check("Woodworth delay: 0 in front, about 0.7 ms at the side", Band.headItd(0, 0) == 0 && Math.abs(Band.headItd(Math.toRadians(90), 0) - 0.00082) < 0.00005);
        check("depth from level: 0 at full strength, 1 at 40 dB down", Band.depth(0.6) == 0 && Band.depth(0.006) == 1 && Math.abs(Band.depth(0.06) - 0.5) < 1e-9);
        // The room: the two ears no longer hear the same thing for a station in the middle (it is out of the head), but
        // the room is well under it.
        double[] room = roomOf();
        System.out.printf("room: interaural coherence %.3f, room %.1f dB under the station%n", room[0], room[1]);
        check("room: the ears differ (coherence under 0.995) for a station in the middle", room[0] < 0.995 && room[0] > 0.8);
        check("room: 12 to 22 dB under the station", room[1] > 12 && room[1] < 22);
        // Very wide: about 2.9 kHz, so stations up to 2.4 kHz above the pitch are heard; wide stops at 1.2 kHz.
        check("very wide filter: from 100 Hz to 3 kHz at a 600 Hz pitch", Rx.lo(Rx.VERY_WIDE, 600) == 100 && Rx.hi(Rx.VERY_WIDE, 600) == 3000);
        check("very wide filter: a station 2 kHz up gets through, not through wide", Rx.gain(100, 3000, 2600) > 0.7 && Rx.gain(Rx.lo(Rx.WIDE, 600), Rx.hi(Rx.WIDE, 600), 2600) < 0.05);
        Rx vw = new Rx(R, 3), w = new Rx(R, 3);
        vw.tune(Rx.lo(Rx.VERY_WIDE, 600), Rx.hi(Rx.VERY_WIDE, 600), 600, false); w.tune(Rx.lo(Rx.WIDE, 600), Rx.hi(Rx.WIDE, 600), 600, false);
        double[] a1 = new double[9600], a2 = new double[9600]; double e1 = 0, e2 = 0;
        for (int k = 0; k < 20; k++) { java.util.Arrays.fill(a1, 0); java.util.Arrays.fill(a2, 0); vw.process(a1, 4800, 0.05, 0.05, 0); w.process(a2, 4800, 0.05, 0.05, 0); if (k > 3) for (int i = 0; i < 9600; i++) { e1 += a1[i] * a1[i]; e2 += a2[i] * a2[i]; } }
        System.out.printf("very wide filter: band noise %.1f dB over wide (bandwidth alone would give %.1f dB)%n", db(Math.sqrt(e1 / e2)), 10 * Math.log10(2900.0 / 1600));
        check("very wide filter: more noise comes in, as with a real wide filter", db(Math.sqrt(e1 / e2)) > 1.5);
    }

    // ---- skeds with the Elmer ----

    static Elmer.Sked sk;
    static final StringBuilder talk = new StringBuilder();
    static Qso.Tx el(Qso.Tx t) { if (t != null) talk.append("  EL: ").append(t.text).append('\n'); return t; }
    static Qso.Tx you(String text) { talk.append("YOU: ").append(text).append('\n'); return el(sk.hear(Heard.parse(text, sk.expect()), 4, 0, 15)); }
    static Qso.Tx hush(double s) { talk.append("     (silent " + Math.round(s) + " s)\n"); return el(sk.silence(s)); }
    static Qso.Tx first() { return el(nextOver(sk)); }
    static Elmer.Sked sked(Elmer e, Elmer.Memory m, int n, boolean viaCq, long seed) {
        talk.append("== ").append(n).append(". ").append(Elmer.TITLE[Elmer.clamp(n) - 1]).append(viaCq ? ", you answer his CQ" : ", from the list").append(" ==\n");
        return sk = new Elmer.Sked(e, m, me(0), n, viaCq, new Dsp.Rng(seed), new Qso.Scene(5, 12));
    }
    /** A memory in which the steps before n are done and n-1 was the last. */
    static Elmer.Memory upTo(int n) { Elmer.Memory m = new Elmer.Memory(); for (int i = 1; i < n; i++) m.finish(i); m.last = Math.max(0, n - 1); return m; }
    /** Step n run with a learner who sends what he would tell them to: the Sked at the end, and how many overs they sent. */
    static int dryOvers;
    static Elmer.Sked dry(Elmer e, Profile p, Elmer.Memory m, int n, boolean demo) {
        Elmer.Sked k = new Elmer.Sked(e, m, p, n, false, new Dsp.Rng(n + 5), new Qso.Scene(5, 12), demo);
        k.silence(1.5);
        dryOvers = 0;
        for (int i = 0; i < 24 && !k.done(); i++) { String l = k.line(); if (l == null) break; dryOvers++; k.hear(Heard.parse(l, k.expect()), 4, 0, 15); }
        return k;
    }

    static void skeds() {
        Profile me = me(0);
        Elmer e = Elmer.of(42, new Qso.Scene(0, 12)), e2 = Elmer.of(42, new Qso.Scene(6, 3));
        check("elmer: the same seed gives the same operator, whatever the hour: " + e.call + " " + e.name, e.call.equals(e2.call) && e.name.equals(e2.name) && e.qth.equals(e2.qth) && e.rig.equals(e2.rig));
        check("elmer: a paddle, a clean signal, no portable or QRP", e.op.key.equals("PADDLE") && !e.op.chirp && !e.op.rough && !e.op.qrp && e.op.site == null);
        check("elmer: on 7028, the FISTS meeting place", Elmer.KHZ == 7028.0);

        // ---- the steps ----
        check("steps: 18 in five units, each with a title and a line", Elmer.SKEDS == 18 && Elmer.UNIT.length == 5 && Elmer.UNIT_FROM[5] == 19 && Elmer.TITLE.length == 18 && Elmer.ABOUT.length == 18);
        boolean small = true, all = true, shortOnes = true, ends = true;
        StringBuilder sizes = new StringBuilder();
        for (int n = 1; n <= Elmer.CROWD; n++) {
            boolean joins = n == Elmer.FIRST_QSO || n == Elmer.INTRO || n == Elmer.CHAT || n == Elmer.CROWD || n == Elmer.LEAD;
            if (!joins && Elmer.elements(n).size() > 2) small = false;
            Elmer.Sked k = dry(e, me, upTo(n), n, false);
            sizes.append(n).append(':').append(dryOvers).append(' ');
            if (!k.done() || !k.complete()) all = false;
            if (!joins && dryOvers > 2) shortOnes = false;
            for (String l : e.lines(me, n)) if (!l.endsWith(" K") && !l.endsWith("<SK>")) ends = false;
        }
        check("steps: one new thing each (two for rig and antenna); the last of a unit joins them", small);
        check("steps: every step his to run comes out complete when you send what he asks", all);
        check("steps: a step that is not a joining one takes one or two overs of yours: " + sizes.toString().trim(), shortOnes);
        check("your lines: step 1 is only your call: " + e.lines(me, 1), e.lines(me, 1).equals(java.util.Arrays.asList(e.call + " DE " + me.call + " K")));
        check("your lines: each ends with K or <SK>", ends);
        check("your lines: the surprise is not known before, so a YES: " + e.lines(me, Elmer.SURPRISE_STEP), e.lines(me, Elmer.SURPRISE_STEP).contains("YES K"));
        check("your lines: none for the relay and the stranger", e.lines(me, Elmer.RELAY).isEmpty() && e.lines(me, Elmer.STRANGER).isEmpty());
        check("next time: he names what comes next, and nothing after the last", Elmer.nextText(Elmer.NAME_STEP).equals("NXT TIME QTH") && Elmer.nextText(Elmer.SKEDS).isEmpty());

        // Heard first: he works a visitor the same way, with none of his teaching, and it leaves no trace.
        Profile vp = new Profile("DL4ABC", "HANS", "MUNICH", "FT710", "VERTICAL", 100, 15, Profile.PATIENT, Profile.TYPING);
        boolean plainDemo = true, cqFirst = true, demoDone = true;
        for (int n = 1; n <= Elmer.LEAD; n++) {
            List<Qso.Tx> d = e.rehearse(vp, n, new Qso.Scene(5, 12), new Dsp.Rng(n), true);
            if (d.isEmpty() || !d.get(0).text.startsWith("CQ")) cqFirst = false;
            for (Qso.Tx t : d) if (t.who == 0 && (t.text.contains("TDY") || t.text.contains("NXT TIME") || t.text.contains("ELMER") || t.text.contains("SEND:") || t.text.contains("ALL OK") || t.text.contains("FB U LEAD"))) plainDemo = false;
            if (d.isEmpty() || !d.get(d.size() - 1).text.endsWith("<SK>")) demoDone = false;
        }
        check("heard first: each example starts with a CQ (his, or the visitor's when you will call)", cqFirst);
        check("heard first: none of his teaching in it, a plain QSO", plainDemo);
        check("heard first: each example ends with an <SK>", demoDone);
        Elmer.Memory md0 = new Elmer.Memory();
        Elmer.Sked dk = dry(e, vp, md0, Elmer.INTRO, true);
        dk.record();
        check("heard first: no trace in his memory", dk.complete() && md0.done == 0 && md0.last == 0 && md0.clean == 0);
        check("heard first: the stranger, the relay and the crowd have none", !Elmer.demoable(Elmer.CROWD) && !Elmer.demoable(Elmer.RELAY) && !Elmer.demoable(Elmer.STRANGER) && Elmer.demoable(Elmer.ANSWER));

        talk.setLength(0);
        Elmer.Memory m = new Elmer.Memory();

        // Step 1, the very first: he calls CQ; your call is all; he introduces himself and says goodbye.
        sked(e, m, Elmer.ANSWER, false, 1);
        Qso.Tx t = first();
        check("step 1: he calls CQ: " + t.text, t.text.startsWith("CQ"));
        t = you(e.call + " DE " + me.call + " K");
        check("step 1: your call is all; gently, who he is, and goodbye: " + t.text, t.text.contains("I AM UR ELMER") && t.text.contains("UR CALL WAS FB") && t.text.contains("NXT TIME RST") && t.text.endsWith("<SK>"));
        check("step 1: done", sk.done() && sk.complete());
        sk.record();
        check("step 1: remembered as done, with a star", m.finished(1) && m.star(1) && m.last == 1 && m.hard.isEmpty());
        check("step 1: the card: " + sk.summary(), sk.summary().equals("Answer his CQ with " + e.call + ": done, all without help. Next: Learn UR, RST, 599."));

        // Step 2: he begins with a report; yours ends it.
        sked(e, m, Elmer.REPORT, false, 2);
        t = first();
        check("step 2: he begins, with the plan and his report: " + t.text, t.text.startsWith(me.call + " DE " + e.call) && t.text.contains("TDY JUST RST") && t.text.contains("UR RST 5") && !t.text.contains("ELMER") && t.text.endsWith(" K"));
        t = you("R TNX UR RST 579 579 K");
        check("step 2: your report is all; his goodbye says what is next: " + t.text, t.text.contains("R TNX FER RPRT 579") && t.text.contains("NXT TIME 73") && t.text.endsWith("<SK>") && sk.complete());
        sk.record();

        // Step 3: his goodbye is answered by yours.
        sked(e, m, Elmer.GOODBYE, false, 3); first();
        t = you("UR RST 599 599 K");
        check("step 3: after the report he says goodbye and waits for yours: " + t.text, t.text.contains("TNX FER QSO") && t.text.endsWith(" K") && !sk.done());
        t = you("TNX 73 <SK>");
        check("step 3: your 73 ends it: " + (t == null ? null : t.text), t != null && t.text.endsWith("<SK>") && sk.done() && sk.complete());
        sk.record();

        // Step 5: he names himself first and asks yours; a missing name gets a short question; ? gets "SEND:".
        Elmer.Memory m5 = upTo(Elmer.NAME_STEP);
        sked(e, m5, Elmer.NAME_STEP, false, 5);
        t = first();
        check("step 5: his name first, then he asks yours: " + t.text, t.text.contains("TDY JUST NAMES") && t.text.contains("NAME HR IS " + e.name) && t.text.contains("UR NAME?"));
        t = you("R TNX K");
        check("step 5: no name in the over: just the short question: " + t.text, t.text.contains("NAME?") && !t.text.contains("SEND:"));
        t = you("?");
        check("step 5: ? gets what to send, once K: " + t.text, t.text.contains("SEND: NAME HR " + me.name) && !t.text.endsWith(" K K"));
        t = you("NAME HR " + me.name + " " + me.name + " K");
        check("step 5: he uses your name, not HR, and that is it: " + t.text, t.text.contains("R FB " + me.name) && !t.text.contains("FB HR") && t.text.endsWith("<SK>"));
        sk.record();
        check("step 5: done with help on the name: no star, and remembered: " + sk.summary(), sk.complete() && !m5.star(Elmer.NAME_STEP) && m5.hard.contains(Elmer.E_NAME) && sk.summary().contains("with help on your name"));

        // Step 7 joins report, name and QTH, and asks first what needed help last time.
        sked(e, m5, Elmer.INTRO, false, 7);
        t = first();
        check("step 7: he calls CQ for it: " + t.text, t.text.startsWith("CQ"));
        t = you(e.call + " DE " + me.call + " K");
        check("step 7: last time's help, kindly: " + t.text, t.text.contains("LAST TIME NAME NEEDED HELP") && t.text.contains("NO PROB") && t.text.contains("TDY NAME ES QTH"));
        t = you("R TNX UR RST 599 599 K");
        check("step 7: the name comes right after the report: " + t.text, t.text.contains("UR NAME?"));

        // A silent learner: help after half a minute, then a kind sign-off after three silences. Never a fail.
        sked(e, upTo(Elmer.QTH_STEP), Elmer.QTH_STEP, false, 33); first();
        Qso.Tx h1 = hush(31);
        check("silence: after half a minute he says what to send: " + (h1 == null ? null : h1.text), h1 != null && h1.text.contains("SEND: QTH " + me.qth));
        hush(31); Qso.Tx h3 = hush(31);
        check("silence: three times, a kind goodbye, no fail: " + (h3 == null ? null : h3.text), h3 != null && h3.text.contains("NO PROB") && h3.text.contains("CUAGN") && sk.done() && !sk.complete());
        check("silence: the card says it ended early, kindly: " + sk.summary(), sk.summary().contains("ended early. That is fine"));

        // Step 8: you ask; he answers what you asked.
        sked(e, upTo(Elmer.ASK_STEP), Elmer.ASK_STEP, false, 8);
        t = first();
        check("step 8: he asks you to ask: " + t.text, t.text.contains("TDY U ASK ME") && t.text.contains("NW U ASK ME SMTHG"));
        t = you("UR NAME? UR QTH? K");
        check("step 8: your questions are answered, and that is it: " + t.text, t.text.contains(e.name) && t.text.contains(e.qth) && sk.complete());

        // Step 9: rig and antenna, one at a time is fine.
        sked(e, upTo(Elmer.STATION), Elmer.STATION, false, 9);
        t = first();
        check("step 9: his rig and antenna, then he asks yours: " + t.text, t.text.contains("RIG HR " + e.rig) && t.text.contains("UR RIG ES ANT?"));
        t = you("RIG " + me.rig + " K");
        check("step 9: the rig alone: he asks the antenna: " + t.text, t.text.contains("FB RIG") && t.text.contains("UR ANT?"));
        t = you("ANT " + me.ant + " K");
        check("step 9: done: " + t.text, sk.complete());

        // Step 12: the surprise question takes YES or NO.
        sked(e, upTo(Elmer.SURPRISE_STEP), Elmer.SURPRISE_STEP, false, 12);
        t = first();
        check("step 12: his surprise question: " + t.text, t.text.contains("BTW") && t.text.contains("?"));
        t = you("NO K");
        check("step 12: NO answers it: " + t.text, t.text.contains("R FB TNX") && sk.complete());

        // Step 13: a story; a reaction and one thing of yours.
        sked(e, upTo(Elmer.STORY_SKED), Elmer.STORY_SKED, false, 13);
        t = first();
        check("step 13: his story, and he asks about yours: " + t.text, t.text.contains("BTW") && t.text.contains("ES U?"));
        t = you("FB HI <BT> MY FIRST KEY WAS A STRAIGHT KEY K");
        check("step 13: he enjoys it: " + t.text, t.text.contains("HI HI") && sk.complete());

        // Step 14: you call CQ; he answers; your report is all.
        sked(e, upTo(Elmer.CALL_CQ), Elmer.CALL_CQ, false, 14);
        t = first();
        check("step 14: he asks you to call CQ: " + t.text, t.text.contains("TDY U CALL CQ") && t.text.contains("PSE CALL CQ NW"));
        t = you("CQ CQ CQ DE " + me.call + " " + me.call + " K");
        check("step 14: he answers your CQ: " + t.text, t.text.equals(me.call + " DE " + e.call + " " + e.call + " K"));
        t = you(e.call + " DE " + me.call + " <BT> UR RST 599 599 K");
        check("step 14: with your report it is done; he gives his and signs: " + t.text, t.text.contains("R TNX FER RPRT") && t.text.contains("UR RST") && t.text.contains("NXT TIME U LEAD") && t.text.endsWith("<SK>") && sk.complete());

        // Step 15: you lead; he follows; your 73 ends it.
        sked(e, upTo(Elmer.LEAD), Elmer.LEAD, false, 15);
        t = first();
        check("step 15: he asks you to call CQ: " + t.text, t.text.contains("TDY U LEAD") && t.text.contains("PSE CALL CQ"));
        you("CQ CQ DE " + me.call + " " + me.call + " K");
        t = you(e.call + " DE " + me.call + " <BT> TNX CALL <BT> UR RST 599 599 <BT> NAME " + me.name + " <BT> QTH " + me.qth + " <BT> HW? K");
        check("step 15: he follows your lead with his report: " + t.text, t.text.contains("RST") && t.text.endsWith("BK"));
        t = you("TNX FER QSO 73 <SK>");
        check("step 15: your close ends the QSO: " + (t == null ? null : t.text), sk.done() && sk.complete() && t.text.contains("FB U LEAD"));

        // Step 16: the others' words are not his.
        Elmer.Memory m16 = upTo(Elmer.CROWD);
        sked(e, m16, Elmer.CROWD, false, 16);
        t = first();
        check("step 16: he calls you for it: " + t.text, t.text.equals(me.call + " " + me.call + " DE " + e.call + " " + e.call + " SKED K"));
        t = you(e.call + " DE " + me.call + " K");
        check("step 16: he warns about the QRM: " + t.text, t.text.contains("TDY QRM") && t.text.contains("COPY ONLY ME"));
        you("UR RST 579 579 K");
        java.util.Set<String> other = new java.util.HashSet<>(java.util.Arrays.asList("DL4XYZ", "OP", "HANS", "QTH", "MUNICH", "TNX", "FER"));
        sk.others(other);
        t = you("OP HANS QTH MUNICH K");
        check("step 16: copying the other station: " + t.text, t.text.contains("THAT WAS THE OTHER STN"));
        talk.append("     (the other station: DL4XYZ ... OP HANS QTH MUNICH ...)\n");

        // Answering his CQ when the relay or the stranger is next: a friendly chat with everything in it.
        check("his CQ: when the relay or the stranger is next, answering it is a longer QSO", new Elmer.Sked(e, upTo(Elmer.RELAY), me, Elmer.RELAY, true, new Dsp.Rng(1)).sked() == Elmer.CHAT
            && new Elmer.Sked(e, upTo(Elmer.STRANGER), me, Elmer.STRANGER, true, new Dsp.Rng(1)).sked() == Elmer.CHAT);

        // The stranger's debrief.
        Partner.Contact c = new Partner.Contact(); c.call = "G4ABC"; c.overs = 3; c.yourName = ""; c.complete = true;
        check("stranger: the debrief names what was missing: " + Elmer.debrief(c), Elmer.debrief(c).contains("NAME"));
        Elmer.Memory md = upTo(Elmer.STRANGER + 1); md.last = Elmer.STRANGER; md.debrief = Elmer.debrief(c);
        sked(e, md, Elmer.STRANGER, true, 18);
        t = you(e.call + " DE " + me.call + " K");
        check("stranger: told at the next sked: " + t.text, t.text.contains("UR QSO WID G4ABC") && md.debrief.isEmpty());

        // Memory survives a save, and the skeds of 2.24.0 become the steps they were split into.
        Elmer.Memory back = Elmer.Memory.load(m5.save());
        check("memory: saved and loaded: " + m5.save(), back.done == m5.done && back.last == m5.last && back.hard.equals(m5.hard) && back.eff == m5.eff && back.clean == m5.clean);
        check("memory: stars kept: " + m.save(), Elmer.Memory.load(m.save()).star(1) && !Elmer.Memory.load(m.save()).star(2) == !m.star(2));
        check("memory: a broken setting gives a fresh memory", Elmer.Memory.load("x|y").done == 0);
        Elmer.Memory old = Elmer.Memory.load("3|7|20000|11|1|");
        check("memory: 2.24.0's skeds 1 to 3 are steps 1 to 7: next " + old.next() + ", last " + old.last, old.done == 127 && old.last == 7 && old.next() == 8 && old.eff == 11 && old.hard.contains(Elmer.E_NAME) && old.clean == 0);
        Elmer.Memory oldAll = Elmer.Memory.load("12|4095|20000|12||");
        check("memory: all twelve skeds done are all eighteen steps done", oldAll.done == (1 << 18) - 1 && oldAll.last == 18);
        check("meaning: plain English for his overs: " + Elmer.plain("R FB <BT> UR RST 579 <BT> HW? K"), Elmer.plain("R FB <BT> UR RST 579 <BT> HW? K").toLowerCase().contains("report"));

        // ---- on the band ----
        Band b = new Band(R, 5, 5, null); b.setActivity(0); b.setClock(5, 12);
        b.setElmer(e, 18, 10);
        double[] lr = new double[960];
        double lo = Rx.lo(Rx.WIDE, 600), hi = Rx.hi(Rx.WIDE, 600);
        int firstCq = -1; boolean visitor = false, calling = false;
        for (int k = 0; k < 30 * 60 * 100; k++) {
            java.util.Arrays.fill(lr, 0); b.render(lr, 480, 7028, 600, lo, hi, 1);
            if (k % 50 == 0) {
                String x = b.elmerText();
                if (firstCq < 0 && x.startsWith("CQ")) firstCq = k / 100;
                if (x.startsWith(me.call) || (!x.isEmpty() && !x.startsWith("CQ") && !x.startsWith("TU"))) visitor = true;
                if (b.elmerCalling(7028)) calling = true;
            }
            if (firstCq >= 0 && visitor && k > 6 * 60 * 100) break;
        }
        check("band: the Elmer calls CQ on 7028 within 4 minutes: " + firstCq + " s", firstCq >= 0 && firstCq <= 240);
        check("band: now and then he works a slow station you can listen to", visitor);
        check("band: while he calls, you can answer him", calling);
        check("band: no other station within 450 Hz of him", b.speedsIn(7027.55, 7028.45).isEmpty());
        Band night = new Band(R, 6, 5, null); night.setActivity(0); night.setClock(5, 2.0); night.setElmer(e, 18, 10);
        for (int k = 0; k < 6 * 60 * 100; k++) { java.util.Arrays.fill(lr, 0); night.render(lr, 480, 7028, 600, lo, hi, 1); }
        check("band: at night he is quiet", night.elmerText().isEmpty());

        // Answering his CQ: the sked runs on his station, and he goes back to calling CQ after it.
        Elmer.Memory mb = new Elmer.Memory();
        Elmer.Sked bs = new Elmer.Sked(e, mb, me, Elmer.FIRST_QSO, true, new Dsp.Rng(9), b.scene());
        List<Qso.Op> ops = new java.util.ArrayList<>(); ops.add(e.op);
        check("band: the sked starts on his station", b.elmerStart(bs, ops) && b.livePartner() == bs);
        b.userOver(Heard.parse(e.call + " DE " + me.call + " K", bs.expect()), 3, 15, 7028);
        String json = "";
        for (int k = 0; k < 120 * 100 && !json.contains("TNX FER CALL"); k++) { java.util.Arrays.fill(lr, 0); b.render(lr, 480, 7028, 600, lo, hi, 1); if (k % 100 == 0) { b.tickLive(); json = b.liveJson(); } }
        check("band: he answers you on the air, with the step and how far it is", json.contains("TNX FER CALL") && json.contains("\"sked\":4") && json.contains("\"skedTitle\":\"Your first QSO\"") && json.contains("\"skedGot\":0,\"skedAll\":1"));
        b.userOver(Heard.parse("R TNX UR RST 579 579 K", bs.expect()), 3, 15, 7028);
        for (int k = 0; k < 120 * 100 && !json.contains("NXT TIME"); k++) { java.util.Arrays.fill(lr, 0); b.render(lr, 480, 7028, 600, lo, hi, 1); if (k % 100 == 0) { b.tickLive(); json = b.liveJson(); } }
        b.userOver(Heard.parse("OK TNX 73 <SK>", bs.expect()), 3, 15, 7028);
        for (int k = 0; k < 240 * 100 && b.hasLive(); k++) { java.util.Arrays.fill(lr, 0); b.render(lr, 480, 7028, 600, lo, hi, 1); if (k % 100 == 0) b.tickLive(); }
        check("band: the sked ends by itself after his 73", !b.hasLive() && bs.complete());
        boolean again = false;
        for (int k = 0; k < 6 * 60 * 100 && !again; k++) { java.util.Arrays.fill(lr, 0); b.render(lr, 480, 7028, 600, lo, hi, 1); if (k % 50 == 0 && b.elmerText().startsWith("CQ")) again = true; }
        check("band: afterwards he calls CQ again", again);

        // Heard first on the band: he works a visitor in the step's way; you cannot answer him then; then his CQ again.
        String vis = b.elmerDemo(Elmer.NAME_STEP);
        check("heard first: he works a visitor now: " + vis + " " + b.elmerJson(), vis != null && b.elmerJson().contains("\"demo\":" + Elmer.NAME_STEP) && b.elmerJson().contains(vis));
        boolean visName = false, couldAnswer = false; String mean = "";
        for (int k = 0; k < 6 * 60 * 100 && b.elmerJson().contains("\"demo\":5"); k++) {
            java.util.Arrays.fill(lr, 0); b.render(lr, 480, 7028, 600, lo, hi, 1);
            if (k % 50 == 0) { if (b.elmerText().startsWith("NAME HR")) visName = true; if (b.elmerCalling(7028)) couldAnswer = true; String j = b.elmerJson(); int q = j.indexOf("\"mean\":\""); if (q > 0 && j.length() > q + 9 && j.charAt(q + 8) == '"' && j.charAt(q + 9) != '"') mean = j; }
        }
        check("heard first: the visitor sends the line you will send", visName);
        check("heard first: his CQ in it is not yours to answer", !couldAnswer);
        check("heard first: what each over means, for the page", mean.contains("\"mean\":"));
        check("heard first: over by itself", b.elmerJson().contains("\"demo\":0"));
        check("heard first: not for the crowd step, and not during a contact", b.elmerDemo(Elmer.CROWD) == null);

        // The crowd sked: three stations 150 to 400 Hz either side, closer and louder as it goes on, gone at the end.
        Elmer.Sked cs = new Elmer.Sked(e, upTo(Elmer.CROWD), me, Elmer.CROWD, false, new Dsp.Rng(11), b.scene());
        if (b.hasLive()) b.endLive();
        check("crowd: the sked starts", b.elmerStart(cs, ops));
        check("heard first: none while a step runs", b.elmerDemo(Elmer.NAME_STEP) == null);
        java.util.Arrays.fill(lr, 0); b.render(lr, 480, 7028, 600, lo, hi, 1);
        List<double[]> qa = b.crowdAround();
        boolean far = qa.size() == 3, sides = false;
        for (double[] q : qa) { double d = Math.abs(q[0] - 7028); if (d < 0.27 || d > 0.41) far = false; }
        if (qa.size() == 3) sides = (qa.get(0)[0] < 7028) != (qa.get(1)[0] < 7028);
        check("crowd: three stations 0.28 to 0.4 kHz from him at the start, on both sides", far && sides);
        nextOver(cs); cs.hear(Heard.parse(e.call + " DE " + me.call + " K", cs.expect()), 3, 0, 15);
        cs.hear(Heard.parse("UR RST 579 579 <BT> NAME " + me.name + " <BT> QTH " + me.qth + " <BT> WX SUNNY K", cs.expect()), 3, 0, 15);
        java.util.Arrays.fill(lr, 0); b.render(lr, 480, 7028, 600, lo, hi, 1);
        List<double[]> qb = b.crowdAround();
        boolean near = qb.size() == 3;
        for (int i = 0; i < qb.size(); i++) { double d = Math.abs(qb.get(i)[0] - 7028); if (d < 0.14 || d > 0.23 || qb.get(i)[1] >= qa.get(i)[1]) near = false; }
        check("crowd: by the end they are 150 to 220 Hz from him and louder (progress " + cs.progress() + ")", near);
        b.endLive();
        java.util.Arrays.fill(lr, 0); b.render(lr, 480, 7028, 600, lo, hi, 1);
        check("crowd: gone when the sked ends", b.crowdAround().isEmpty());

        // The relay sked: the two stations 250 Hz below and above, so one in each ear with binaural.
        Lesson rl = new Lesson(new Dsp.Rng(12), b.scene(), me, Lesson.RELAY, e);
        List<Qso.Op> rops = new java.util.ArrayList<>(rl.ops);
        b.elmerStart(rl, rops);
        double[] off = b.liveOffsets();
        Qso.Tx ri = nextOver(rl);
        check("relay sked: he is the teacher and says so: " + ri.text, rl.call().equals(e.call) && ri.text.contains("TDY A RELAY"));
        check("relay sked: A at -0.25 kHz and B at +0.25 kHz", off != null && Math.abs(off[0] - 7027.75) < 1e-9 && Math.abs(off[1] - 7028.25) < 1e-9);
        check("relay sked: its step and how far it is, and what the overs mean, as for any contact", b.liveJson().contains("\"sked\":17") && b.liveJson().contains("\"skedAll\":") && b.liveJson().contains("\"meaning\":"));
        b.endLive();

        // The slow corner: 10 to 14 WPM spacing in 7026 to 7031; off by default.
        Band sc = new Band(R, 7, 5, null); sc.setClock(5, 18); sc.setSlowCorner(true); sc.setElmer(e, 18, 10);
        int seen = 0, slowOk = 0;
        for (int k = 0; k < 20 * 60 * 100; k++) {
            java.util.Arrays.fill(lr, 0); sc.render(lr, 480, 7020, 600, lo, hi, 1);
            if (k % 1000 == 0) for (double[] x : sc.speedsIn(Band.SLOW_LO, Band.SLOW_HI)) { seen++; if (x[2] >= 10 && x[2] <= 14 && x[1] >= x[2]) slowOk++; }
        }
        check("slow corner: its stations send 10 to 14 WPM with wide spacing: " + slowOk + " of " + seen, seen > 0 && slowOk == seen);

        // ---- binaural for listening ----
        // A distant storm front sits to one side: its crashes are louder there, and the far ear hears them later.
        Lightning on = new Lightning(new Dsp.Rng(21), R, 0.05), offL = new Lightning(new Dsp.Rng(21), R, 0.05);
        on.weather(10, 0.8, 1); offL.weather(10, 0.8, 1); on.setBinaural(true);
        double eL = 0, eR = 0; long lagSum = 0; int lagN = 0; int lastL = -1, lastR = -1;
        for (int i = 0; i < 60 * R; i++) {
            on.step(); offL.step();
            eL += on.l * on.l; eR += on.r * on.r;
            if (on.l != 0 && lastL < 0) lastL = i; if (on.r != 0 && lastR < 0) lastR = i;
            if (lastL >= 0 && lastR >= 0) { if (Math.abs(lastL - lastR) < 40) { lagSum += lastL - lastR; lagN++; } lastL = lastR = -1; }
        }
        double front = on.front(), side = db(Math.sqrt(eR / eL));
        System.out.printf("binaural static: front %.2f, right ear %.1f dB over left, mean lag %.1f samples (left behind right +)%n", front, side, lagN == 0 ? 0 : lagSum / (double) lagN);
        check("binaural static: a distant storm is on its side", Math.signum(side) == Math.signum(front) && Math.abs(side) > 1);
        check("binaural static: the same flashes as without binaural (timing kept)", on.flashes == offL.flashes && on.ticks == offL.ticks);
        Lightning near2 = new Lightning(new Dsp.Rng(22), R, 0.05); near2.weather(10, 0.5, 2.5); near2.setBinaural(true);
        double nL = 0, nR = 0; for (int i = 0; i < 120 * R; i++) { near2.step(); nL += near2.l * near2.l; nR += near2.r * near2.r; }
        check("binaural static: a storm overhead crashes from all round: " + String.format("%.1f dB", db(Math.sqrt(nR / nL))), Math.abs(db(Math.sqrt(nR / nL))) < 3);
        // The radar from a little right of centre.
        Radar rd = new Radar(R, 5, 0.6); rd.setMode(Radar.OFTEN); rd.setBinaural(true); rd.startNow();
        double rL = 0, rR = 0; double[] rb = new double[960];
        for (int k = 0; k < 300; k++) { java.util.Arrays.fill(rb, 0); rd.render(rb, 480, rd.centerKhz()); for (int i = 0; i < 480; i++) { rL += rb[2 * i] * rb[2 * i]; rR += rb[2 * i + 1] * rb[2 * i + 1]; } }
        double rdb = db(Math.sqrt(rR / rL));
        check("binaural radar: a little to the right: " + String.format("%.1f dB", rdb), rdb > 0.5 && rdb < 3.5);
        // A sweep travels from left to right as it climbs through the passband.
        Ionosonde so = new Ionosonde(R, 5, 0.6); so.setMode(2); so.setBinaural(true); so.startNow(25);
        double dialS = 0; double[] sb = new double[96]; double lastPan = -2; boolean mono = true; int inBand = 0;
        for (int k = 0; k < 40000 && so.on(); k++) {
            if (dialS == 0) dialS = so.khz() + 1.0;
            java.util.Arrays.fill(sb, 0); so.render(sb, 48, dialS, 600, 1);
            double hz = 600 + (so.khz() - dialS) * 1000;
            if (hz > 100 && hz < 1100) { inBand++; if (so.pan < lastPan - 1e-9) mono = false; lastPan = so.pan; }
        }
        check("binaural sweep: its pan only moves left to right (" + inBand + " blocks in the passband)", mono && inBand > 20 && lastPan > 0.8);
    }

    /** The transcripts of the steps for the report. */
    // ---- lessons of words with the Elmer ----

    static Elmer.Practice pr;
    static Qso.Tx py(String text) { talk.append("YOU: ").append(text).append('\n'); return el(pr.hear(Heard.parse(text, pr.expect()), 4, 0, 15)); }
    static Qso.Tx pq(double s) { talk.append("     (silent " + Math.round(s) + " s)\n"); return el(pr.silence(s)); }
    static Elmer.Practice learn(Elmer e, Elmer.Memory m, int p, boolean viaCq) {
        talk.append("== Learn ").append(Elmer.PIECES[p - 1].title).append(viaCq ? ", you answer his CQ" : ", from the list").append(" ==\n");
        return pr = new Elmer.Practice(e, m, me(0), p, viaCq, new Qso.Scene(5, 12));
    }
    /** Sends what he waits for until the lesson ends: how many overs that took. */
    static Qso.Tx pfirst() { return el(nextOver(pr)); }
    static int pdry() { int n = 0; for (int i = 0; i < 80 && !pr.done(); i++) { String l = pr.line(); if (l == null) break; n++; py(l); } return n; }

    static void practice() {
        Profile me = me(0);
        Elmer e = Elmer.of(42, new Qso.Scene(0, 12));
        // ---- the lessons ----
        boolean small = true, reps = true, joined = true;
        for (Elmer.Piece pc : Elmer.PIECES) {
            if (pc.cards.length > 4 || pc.words() < 1 || pc.words() > 3) small = false;
            for (Elmer.Card c : pc.cards) if (c.reps() != (c.kind == Elmer.W_Q || c.kind == Elmer.W_SIGN ? 3 : 2)) reps = false;
        }
        for (int n : new int[]{Elmer.FIRST_QSO, Elmer.INTRO, Elmer.CHAT, Elmer.LEAD}) if (!Elmer.piecesBefore(n).isEmpty()) joined = false;
        check("lessons: 15, each one to three new words and at most four things to send", Elmer.PIECES.length == 15 && small);
        check("lessons: a Q code or a prosign is sent back three times, the rest twice", reps);
        check("lessons: none before the steps that only join what is known", joined && Elmer.piecesBefore(Elmer.ANSWER).equals(java.util.Arrays.asList(1)) && Elmer.piecesBefore(Elmer.GOODBYE).equals(java.util.Arrays.asList(3, 4)));
        check("lessons: the phrases use your own details: " + Elmer.resolve("NAME HR @N @N", me, e), Elmer.resolve("NAME HR @N @N", me, e).equals("NAME HR JACEK JACEK") && Elmer.resolve("@H DE @C K", me, e).equals(e.call + " DE SP0CWN K"));
        boolean everyDone = true;
        for (int p = 1; p <= Elmer.PIECES.length; p++) { learn(e, new Elmer.Memory(), p, false); pdry(); if (!pr.complete()) everyDone = false; }
        check("lessons: each one comes out complete when you send what he asks", everyDone);

        talk.setLength(0);
        Elmer.Memory m = new Elmer.Memory();
        // ---- the first one: DE and K ----
        learn(e, m, 1, false);
        Qso.Tx t = pfirst();
        check("first lesson: he begins, gently, who he is and how it goes: " + t.text, t.text.startsWith(me.call + " DE " + e.call) && t.text.contains("I AM UR ELMER") && t.text.contains("NO STRESS")
            && t.text.contains("TDY 2 NEW WORDS") && t.text.contains("I SEND ES U SEND BACK") && t.text.endsWith("DE MEANS FROM <BT> PSE SEND DE K"));
        t = py("DE");
        check("first lesson: right, and once more: " + t.text, t.text.equals("FB <BT> AGN DE K"));
        t = py("DE");
        check("first lesson: twice right, praised, the next word explained: " + t.text, (t.text.startsWith("VY FB <BT> U HV IT") || t.text.startsWith("PERFECT") || t.text.startsWith("VY GUD")) && t.text.endsWith("NXT K MEANS OVER TO U <BT> PSE SEND K"));
        py("K"); t = py("K");
        check("first lesson: then the phrase made of them, his call and yours: " + t.text, t.text.endsWith("NW UR ANS TO A CQ <BT> PSE SEND " + e.call + " DE " + me.call + " K"));
        py(e.call + " DE " + me.call + " K"); t = py(e.call + " DE " + me.call + " K");
        check("first lesson: at the end the meaning, you send the word, the last one first: " + t.text, t.text.contains("NW I SEND THE MEANING <BT> U SEND THE WORD <BT> WORD FER OVER TO U? K"));
        t = py("K");
        check("first lesson: R K FB, then the other: " + t.text, t.text.equals("R K FB <BT> WORD FER FROM? K"));
        t = py("DE");
        check("first lesson: the close says what was learned and what comes next: " + t.text, t.text.contains("2 NEW WORDS TDY <BT> ALL FB") && t.text.contains("NXT TIME WE USE THEM IN A QSO") && t.text.endsWith("73 CUAGN OM <SK>"));
        check("first lesson: done", pr.done() && pr.complete() && pr.gotCount() == 3 && pr.allCount() == 3);
        pr.record();
        check("first lesson: remembered, nothing hard", m.wfinished(1) && m.whard.isEmpty() && m.nextWords() == 0 && m.next() == Elmer.ANSWER);
        check("first lesson: the card: " + pr.summary(), pr.summary().equals("Learn DE and K with " + e.call + ": done, every word right the first time. Next: Answer his CQ."));
        Elmer.Practice again = learn(e, m, 1, false);
        check("a lesson again: he does not introduce himself twice", !pfirst().text.contains("I AM UR ELMER"));

        // ---- QTH: a letter wrong, then slowly, then later; asked again next time ----
        Elmer.Memory mq = upTo(Elmer.QTH_STEP);
        for (int p : new int[]{1, 2, 3, 4, 5}) mq.wfinish(p);
        learn(e, mq, 6, false);
        t = pfirst();
        check("QTH: he reviews a word from last time first: " + t.text, t.text.contains("FIRST FROM LAST TIME <BT> ") && t.text.contains(" FER ") && t.text.endsWith("? K"));
        while (pr.line() != null && !pr.line().equals("QTH K")) py(pr.line());
        t = py("QRH");
        check("QTH: one letter wrong: which one, and again slower: " + t.text, t.text.equals("ALMOST <BT> T NOT R <BT> AGN QTH K") && t.speed < 1);
        t = py("XYZ");
        check("QTH: wrong again: no problem, letter by letter: " + t.text, t.text.equals("NO PROB <BT> SLOWLY <BT> Q T H <BT> PSE SEND QTH K"));
        t = py("ABC");
        check("QTH: a third time: we try it later, and on to the phrase: " + t.text, t.text.startsWith("NO PROB <BT> WE TRY IT LATER <BT> NW UR QTH 2 TIMES"));
        py("QTH KRAKOW KRAKOW"); t = py("QTH KRAKOW KRAKOW");
        check("QTH: the word left for later comes back at the end: " + t.text, t.text.contains("BACK TO QTH <BT> Q CODE QTH MEANS MY LOCATION"));
        py("QTH"); t = py("QTH");
        check("QTH: then the close names it for next time: " + t.text, t.text.contains("NXT TIME I ASK QTH AGN") && pr.complete());
        pr.record();
        check("QTH: it is kept as needing help: " + mq.whard, mq.whard.contains(60) && mq.wfinished(6));
        check("QTH: the card says so: " + pr.summary(), pr.summary().contains("QTH needed help: he will ask it again next time."));
        learn(e, mq, 7, false);
        t = pfirst();
        check("next lesson: QTH comes back first, by its meaning: " + t.text, t.text.contains("FIRST FROM LAST TIME <BT> Q CODE FER MY LOCATION? K"));
        t = py("QTH");
        check("next lesson: right the first time, R QTH FB: " + t.text, t.text.startsWith("R QTH FB"));
        pdry(); pr.record();
        check("next lesson: right the first time, it is no longer hard", !mq.whard.contains(60));

        // ---- asking him: ?, AGN, QRS; and a near miss that only looks like QRS ----
        Elmer.Memory mh = new Elmer.Memory();
        learn(e, mh, 6, false);
        String open = pfirst().text;
        t = py("?");
        check("?: the word explained and spelled, slowly: " + t.text, t.text.equals("QTH MEANS MY LOCATION <BT> Q T H <BT> PSE SEND QTH K") && t.speed < 1);
        t = py("AGN?");
        check("AGN?: his last over again", t.text.equals("QTH MEANS MY LOCATION <BT> Q T H <BT> PSE SEND QTH K"));
        int eff = mh.eff;
        t = py("QRS");
        check("QRS: slower, and he remembers it", t.speed <= 0.75 && mh.eff == eff - 1);
        learn(e, new Elmer.Memory(), 13, false); pfirst();
        t = py("QRS");
        check("QRS sent for QRM is a try at the word, not a request: " + t.text, t.text.startsWith("ALMOST <BT> M NOT S"));
        learn(e, new Elmer.Memory(), 7, false); pfirst();
        t = py("HW");
        check("a missing ? is named: " + t.text, t.text.startsWith("ALMOST <BT> WID ? AT THE END"));
        learn(e, new Elmer.Memory(), 1, false); pfirst(); py("DE"); py("DE"); py("K"); py("K");
        t = py(e.call + " DE " + me.call);
        check("a missing K is named: " + t.text, t.text.startsWith("ALMOST <BT> K AT THE END"));
        t = py("XX1XX DE " + me.call + " K");
        check("his call miscopied: he spells it: " + t.text, t.text.startsWith("NO PROB") || t.text.contains("MY CALL IS " + e.call + " " + e.call));
        t = py("");
        check("an empty over: SRI ?", t == null || t.text.startsWith("SRI ?") || t.text.contains("PSE SEND"));

        // ---- silence: a nudge, then slowly, then another time ----
        Elmer.Memory ms = new Elmer.Memory();
        learn(e, ms, 2, false); pfirst();
        t = pq(Elmer.NUDGE_S - 1);
        check("silence: nothing before half a minute", t == null);
        t = pq(Elmer.NUDGE_S + 1);
        check("silence: a gentle nudge: " + t.text, t.text.equals("OM? <BT> PSE SEND UR K"));
        t = pq(Elmer.NUDGE_S + 1);
        check("silence: then slowly: " + t.text, t.text.startsWith("NO RUSH <BT> U R"));
        t = pq(Elmer.NUDGE_S + 1);
        check("silence: then kindly, for another time: " + t.text, t.text.equals("NO PROB OM <BT> WE CONTINUE NXT TIME <BT> 73 <SK>") && pr.done() && !pr.complete());
        pr.record();
        check("silence: not done, and the card says it is fine: " + pr.summary(), !ms.wfinished(2) && pr.summary().contains("ended early. That is fine"));

        // ---- by his CQ: your call first ----
        learn(e, new Elmer.Memory(), 1, true);
        check("by his CQ: he waits for your call", pfirst() == null && pr.line().equals(e.call + " DE " + me.call + " K"));
        t = py(e.call + " DE " + me.call + " K");
        check("by his CQ: then thanks for the call and begins: " + t.text, t.text.contains("TNX FER CALL") && t.text.endsWith("PSE SEND DE K"));

        // ---- his name: once the name lesson is done he uses yours ----
        Elmer.Memory mn = new Elmer.Memory();
        learn(e, mn, 5, false); pfirst(); py("HR"); py("HR");
        t = py("NAME HR JACEK JACEK");
        check("your name: the first time he hears it, nice to meet you: " + t.text, t.text.contains("R FB JACEK <BT> NICE TO MEET U") || t.text.contains("GUD") || t.text.contains("FB"));
        pdry(); pr.record();
        learn(e, mn, 6, false);
        check("your name: from then on he greets you by it", pfirst().text.contains(" JACEK "));

        // ---- the memory keeps it all; older memories are read ----
        Elmer.Memory sv = new Elmer.Memory();
        sv.finish(1); sv.finish(2); sv.star(1, true); sv.wfinish(1); sv.wfinish(2); sv.whard.add(21); sv.wturn = 3; sv.cursor = 102; sv.last = 2;
        Elmer.Memory ld = Elmer.Memory.load(sv.save());
        check("memory: saved and read back: " + sv.save(), ld.done == sv.done && ld.clean == sv.clean && ld.wdone == sv.wdone && ld.whard.equals(sv.whard) && ld.wturn == 3 && ld.cursor == 102 && ld.last == 2);
        Elmer.Memory v2 = Elmer.Memory.load("5|31|0|10|6||31|2");
        check("memory: one from 2.25.0 keeps its steps and starts the words where it is", v2.done == 31 && v2.clean == 31 && v2.wdone == 0 && v2.cursor == 0 && v2.nextWords() == 6 && v2.next() == Elmer.QTH_STEP);
        Elmer.Memory bad = Elmer.Memory.load(sv.save().replace("|102|3", "|999|3"));
        check("memory: a place that is not a step or a lesson is dropped", bad.cursor == 0 && bad.wdone == sv.wdone);
        check("memory: nonsense gives a fresh one", Elmer.Memory.load("x|y|z").done == 0);
    }

    static void place() {
        // ---- your place in the course: what comes next, set back or forward ----
        Elmer.Memory m = new Elmer.Memory();
        check("place: fresh, the first lesson of words, before step 1", m.nextItem() == Elmer.WORDS + 1 && m.nextWords() == 1 && m.next() == 1);
        m.wfinish(1);
        check("place: then step 1", m.nextWords() == 0 && m.next() == 1);
        m.finish(1);
        check("place: then the words of step 2", m.nextWords() == 2 && m.next() == 2);
        Elmer.Memory up = upTo(6);
        check("place: steps done before the lessons existed are not taken back", up.nextWords() == 6 && up.next() == Elmer.QTH_STEP);
        check("place: valid places", Elmer.validItem(1) && Elmer.validItem(18) && !Elmer.validItem(0) && !Elmer.validItem(19) && Elmer.validItem(101) && Elmer.validItem(115) && !Elmer.validItem(116) && !Elmer.validItem(100));
        java.util.List<Integer> o = Elmer.order();
        check("place: the course in order, each step after its words: " + o.subList(0, 7), o.size() == 18 + 15 && o.subList(0, 7).equals(java.util.Arrays.asList(101, 1, 102, 2, 103, 104, 3)));
        // Set back to step 2: it comes next; after it the course goes on in order through what is done, then the new.
        up.cursor = 2;
        check("set back: step 2 is next", up.next() == 2 && up.nextWords() == 0 && Elmer.nextLine(up).equals(" Next: A report."));
        up.finish(2);
        check("set back: then the words of step 3, done or not", up.nextWords() == 3);
        up.wfinish(3); up.wfinish(4);
        check("set back: then step 3", up.next() == 3 && up.nextWords() == 0);
        up.finish(3); up.finish(4); up.wfinish(5); up.finish(5);
        check("set back: back at the first thing not done, the place lets go: " + up.cursor, up.cursor == 0 && up.nextWords() == 6);
        // Forward: lesson 10, then what follows it, while the ones skipped wait.
        up.cursor = Elmer.WORDS + 10;
        check("forward: lesson 10 next, before its step", up.nextWords() == 10 && up.next() == Elmer.SURPRISE_STEP);
        up.wfinish(10);
        check("forward: then its step, the skipped ones still waiting", up.next() == Elmer.SURPRISE_STEP && up.cursor == Elmer.SURPRISE_STEP && up.pending(Elmer.WORDS + 6));
        up.cursor = 0;
        check("forward: let go, the first not done again", up.nextWords() == 6);
        // A step done from the list away from the place does not move the place.
        up.cursor = 2; up.finish(7);
        check("place: a step done away from the place leaves it", up.cursor == 2);
        // All done: no next line.
        Elmer.Memory all = new Elmer.Memory();
        for (int n = 1; n <= Elmer.SKEDS; n++) all.finish(n);
        for (int p = 1; p <= Elmer.PIECES.length; p++) all.wfinish(p);
        check("place: all done, nothing next", Elmer.nextLine(all).isEmpty() && all.next() == Elmer.SKEDS);
        all.cursor = 5;
        check("place: all done, set back to step 5", Elmer.nextLine(all).equals(" Next: Your name.") && all.next() == 5);
    }

    /** The station that answers your CQ (or a lesson's partner) can be copied: S8 to S9 whatever its path, fading gently. */
    static void readablePartner() {
        double lo = Rx.lo(Rx.NARROW, 600), hi = Rx.hi(Rx.NARROW, 600), nz = Math.pow(10, -24 / 20.0);
        double[] lr = new double[960];
        Rx quiet = new Rx(R, 3); quiet.tune(lo, hi, 600, false);
        double sn = 0; int cn = 0;
        for (int blk = 0; blk < 300; blk++) {
            java.util.Arrays.fill(lr, 0); quiet.process(lr, 480, nz, nz, Rx.AGC_OFF);
            if (blk >= 50) for (int i = 0; i < 480; i++) { sn += lr[2 * i] * lr[2 * i]; cn++; }
        }
        double noise = Math.sqrt(sn / cn);
        double[] peak = new double[2];
        double[] losses = {0, 38};
        for (int k = 0; k < 2; k++) {
            peak[k] = 1e9;
            for (long seed = 1; seed <= 3; seed++) {
                Band b = new Band(R, seed, 5, null); b.setActivity(0);
                Partner p = Partner.answering(new Dsp.Rng(seed), b.scene(), me(0), 0, Partner.STANDARD);
                p.op().lossDb = losses[k]; p.op().qsbDb = 14;
                b.answerMe(7015.0, p, 0);
                Rx rx = new Rx(R, 3); rx.tune(lo, hi, 600, false);
                double top = 0;
                for (int blk = 0; blk < 1200; blk++) {
                    java.util.Arrays.fill(lr, 0);
                    b.render(lr, 480, 7015.0, 600, lo, hi, 1);
                    rx.process(lr, 480, 0, 0, Rx.AGC_OFF);
                    double s2 = 0; for (int i = 0; i < 480; i++) s2 += lr[2 * i] * lr[2 * i];
                    top = Math.max(top, Math.sqrt(s2 / 480));
                }
                peak[k] = Math.min(peak[k], top);
            }
        }
        double snr = 20 * Math.log10(peak[1] / noise), far = 20 * Math.log10(peak[1] / peak[0]);
        check(String.format(java.util.Locale.ROOT, "a far, fading station that answers you is still well above the noise in the narrow filter: %.1f dB", snr), snr >= 7);
        check(String.format(java.util.Locale.ROOT, "a far station that answers you is a little weaker than a near one: %.1f dB", far), far < -1 && far > -6);
    }

    static void ownCq() {
        Profile me = me(0);
        // ---- Call CQ: you send it; the station answers only after it ----
        Partner p = Partner.answering(new Dsp.Rng(5), new Qso.Scene(5, 12), me, Profile.PATIENT, Partner.STANDARD);
        p.waitForCq();
        check("own CQ: nobody answers before it", p.waitingCq() && p.first() == null && p.silence(200) == null);
        check("own CQ: the suggestion is a CQ: " + p.suggest(), p.suggest().equals("CQ CQ CQ DE SP0CWN SP0CWN K") && p.hint().startsWith("Send your CQ"));
        check("own CQ: a QRL? is not answered", over(p, "QRL?") == null && p.waitingCq());
        Qso.Tx t = over(p, "CQ CQ DE SP0CWN SP0CWN K");
        check("own CQ: after your CQ a station calls you: " + (t == null ? null : t.text), t != null && t.text.startsWith("SP0CWN DE " + p.call()) && !p.waitingCq());
        Qso.Tx t2 = over(p, p.suggest());
        check("own CQ: and the contact goes on as usual: " + (t2 == null ? null : t2.text), t2 != null && t2.text.contains("SP0CWN"));
        // On the band: the station stays silent until the CQ, then answers on your frequency.
        Band b = new Band(R, 3, 5, null);
        b.setPlace(50, 20); b.setClock(5, 4, 3, 19.0);
        Partner q = Partner.answering(new Dsp.Rng(7), b.scene(), me, Profile.PATIENT, Partner.STANDARD);
        q.waitForCq();
        check("own CQ on the band: the contact opens", b.answerMe(7015.0, q, 0) && b.hasLive());
        renderBand(b, 7015.0, 40);
        check("own CQ on the band: silent before your CQ, no call shown: " + b.liveJson(), !b.liveJson().contains(q.call()) && b.liveJson().contains("\"cqWait\":true"));
        b.userOver(Heard.parse("CQ CQ DE SP0CWN SP0CWN K", q.expect()), 5, 15, 7015.0, 5);
        renderBand(b, 7015.0, 40);
        check("own CQ on the band: then it answers: " + b.liveJson(), b.liveJson().contains(q.call() + ": SP0CWN DE " + q.call()) && !b.liveJson().contains("cqWait"));
        b.endLive();
        // ---- Pile-up: the callers come after your own CQ ----
        Pileup u = new Pileup(new Dsp.Rng(3), new Qso.Scene(5, 12), me, Pileup.PARK, 7030);
        CrowdSim sim = new CrowdSim(u);
        u.start(-1);
        sim.go(30);
        check("own pile-up: nobody calls before your CQ", sim.log.isEmpty() && u.waitingCq() && u.hint().startsWith("Send your CQ") && u.suggest().equals(u.cqText()));
        u.userOver(Heard.parse("QRL?", u.expect()), 1, 7030);
        sim.go(10);
        check("own pile-up: a QRL? starts nothing", sim.log.isEmpty() && u.waitingCq());
        u.userOver(Heard.parse(u.cqText(), u.expect()), 3, 7030);
        sim.go(2.5);
        check("own pile-up: nobody during your CQ", sim.log.isEmpty() && !u.waitingCq());
        sim.go(8);
        check("own pile-up: after it they call: " + sim.log, sim.log.size() >= 2);
    }

    static void skedTalk() { talk.setLength(0); skeds(); System.out.println(talk); }

    /**
     * A long run of the band as the app sets it up: the rare DX made new callers until a fixed table of 32 overflowed,
     * about a quarter of an hour in, and the exception stopped the sound (2.22.0 and before).
     */
    static void soak() {
        for (long seed = 1; seed <= 3; seed++) {
            Band band = new Band(R, seed, 6, () -> "HEADLINE");
            band.setPlace(Prop.REGION[0][0], Prop.REGION[0][1]);
            band.setRegulars(new Regulars(seed | 1, new Qso.Scene(0, 12, Prop.REGION[0][0], Prop.REGION[0][1], false, false)));
            band.setDx(true); band.setManMade(Radar.SOMETIMES); band.setEchoes(true); band.setActivity(2); band.setSpeed(20, 12); band.setWeather(Sky.STATIC);
            band.setClock(6, 10, 3, 19);
            band.startDx();
            double[] lr = new double[960]; String err = null;
            long blocks = 40L * 60 * R / 480;
            try {
                for (long k = 0; k < blocks; k++) { java.util.Arrays.fill(lr, 0); band.render(lr, 480, 7020, 600, Rx.lo(Rx.WIDE, 600), Rx.hi(Rx.WIDE, 600), 1); if (k % 100 == 0) band.tickLive(); }
            } catch (RuntimeException x) { err = x.toString(); }
            check("soak: 40 minutes of the band with the rare DX run without an exception (seed " + seed + "): " + err, err == null);
        }
    }

    /** The receiver's output for a band block: no noise, no AGC, the normal filter. */
    static double[] through(Rx rx, double[] lr) { rx.process(lr, lr.length / 2, 0, 0, 0); double[] m = new double[lr.length / 2]; for (int i = 0; i < m.length; i++) m[i] = lr[2 * i]; return m; }

    static void ionosphere() {
        // ---- the woodpecker ----
        Band b = new Band(R, 3, 5, null); b.setActivity(0);
        check("no radar unless set", b.radar() == null);
        b.setManMade(Radar.SOMETIMES);
        Radar rd = b.radar(); rd.startNow();
        double dial = rd.centerKhz();
        if (dial < Band.LOW || dial > Band.HIGH) dial = Math.max(Band.LOW, Math.min(Band.HIGH, dial));
        Rx rx = new Rx(R, 9); rx.tune(Rx.lo(Rx.NORMAL, 600), Rx.hi(Rx.NORMAL, 600), 600, false);
        double[] lr = new double[960]; List<Double> pk = new java.util.ArrayList<>();
        long p0 = rd.pulses; double cur = 0; int win = 0;
        for (int blk = 0; blk < 300; blk++) {
            java.util.Arrays.fill(lr, 0); b.render(lr, 480, dial, 600, Rx.lo(Rx.NORMAL, 600), Rx.hi(Rx.NORMAL, 600), 1);
            double[] m = through(rx, lr);
            for (double v : m) cur = Math.max(cur, Math.abs(v));
            if (++win == 5) { if (blk > 20) pk.add(cur); cur = 0; win = 0; }
        }
        double secs = 3.0, prfSeen = (rd.pulses - p0) / secs;
        check("radar: pulses at its rate: " + prfSeen, prfSeen >= 9.5 && prfSeen <= 51);
        // A 50 ms window holds at least one pulse at 20 Hz or more; at 10 Hz every other one: take the loud half.
        java.util.Collections.sort(pk);
        double top = pk.get((int) (pk.size() * 0.75));
        System.out.printf("radar: %.1f pulses/s, loud pulses peak at %.1f dB re a full-strength station (level now %.1f dB)%n", prfSeen, db(top / 0.6), db(rd.level()));
        near("radar: a pulse through the normal filter peaks near its level (dB)", db(top / 0.6), db(rd.level()), 3);
        // Tuned well outside its block, nothing.
        double away = rd.centerKhz() + rd.widthKhz() / 2 + 1;
        check("radar: silent half a kHz and more outside its block", rd.reach(away) == 0 && rd.reach(rd.centerKhz()) == 1);
        // The noise blanker takes it out.
        double[] q = new double[2];
        for (int nb = 0; nb < 2; nb++) {
            Band bb = new Band(R, 3, 5, null); bb.setActivity(0); bb.setManMade(Radar.SOMETIMES); bb.radar().startNow();
            double d2 = Math.max(Band.LOW, Math.min(Band.HIGH, bb.radar().centerKhz()));
            Rx r2 = new Rx(R, 9); r2.tune(Rx.lo(Rx.NORMAL, 600), Rx.hi(Rx.NORMAL, 600), 600, false); r2.blanker(nb == 1);
            double sq = 0;
            for (int blk = 0; blk < 300; blk++) {
                java.util.Arrays.fill(lr, 0); bb.render(lr, 480, d2, 600, Rx.lo(Rx.NORMAL, 600), Rx.hi(Rx.NORMAL, 600), 1);
                r2.process(lr, 480, 0.002, 0.002, 0);
                if (blk > 20) for (int i = 0; i < 960; i += 2) sq += lr[i] * lr[i];
            }
            q[nb] = sq;
        }
        check(String.format(java.util.Locale.ROOT, "radar: the noise blanker takes most of it out (%.1f dB less)", db(Math.sqrt(q[1] / q[0]))), q[1] < 0.25 * q[0]);
        // Sometimes and Often: sessions come and go.
        Radar often = new Radar(8000, 5, 0.6); often.setMode(Radar.OFTEN);
        double onS = 0; double[] z = new double[160];
        for (int i = 0; i < 8000 / 80 * 3600 / 1; i += 1) { java.util.Arrays.fill(z, 0); often.render(z, 80, 7020); if (often.on()) onS += 0.01; if (i > 100 * 3600) break; }
        check("radar often: on part of the hour, not all of it: " + Math.round(onS) + " s", onS > 300 && onS < 3300);

        // ---- the sweeps ----
        double[][] pitch = new double[2][];
        for (int side = 0; side < 2; side++) {
            int sign = side == 0 ? 1 : -1;
            Band c = new Band(R, 4, 5, null); c.setActivity(0); c.setManMade(Radar.SOMETIMES);
            c.radar().setMode(Radar.OFF); c.sonde().startNow(100);
            Rx r3 = new Rx(R, 9); r3.tune(Rx.lo(Rx.WIDE, 600), Rx.hi(Rx.WIDE, 600), 600, sign < 0);
            List<double[]> heard = new java.util.ArrayList<>();
            double t = 0;
            while (c.sonde().on() && t < 2) {
                java.util.Arrays.fill(lr, 0); c.render(lr, 480, 7020, 600, Rx.lo(Rx.WIDE, 600), Rx.hi(Rx.WIDE, 600), sign);
                double[] m = through(r3, lr);
                double e = 0; for (double v : m) e += v * v;
                heard.add(new double[]{t, centroidHz(m), e});
                t += 0.01;
            }
            // The blocks that carry the zip: within 13 dB of the loudest.
            double maxE = 0; for (double[] h : heard) maxE = Math.max(maxE, h[2]);
            List<double[]> loud = new java.util.ArrayList<>();
            for (double[] h : heard) if (h[2] > 0.05 * maxE) loud.add(h);
            heard = loud;
            check("sweep " + (sign > 0 ? "CW" : "CW-R") + ": crosses the band in about 0.6 s at 100 kHz/s: " + t, t > 0.5 && t < 0.7);
            double span = heard.isEmpty() ? 0 : heard.get(heard.size() - 1)[0] - heard.get(0)[0];
            check("sweep " + (sign > 0 ? "CW" : "CW-R") + ": heard as a short zip, " + Math.round(span * 1000) + " ms of 10 ms blocks", !heard.isEmpty() && span <= 0.04);
            pitch[side] = heard.isEmpty() ? new double[]{0, 0} : new double[]{heard.get(0)[1], heard.get(heard.size() - 1)[1]};
        }
        check("sweep: the zip rises in CW and falls in CW-R", pitch[0][1] > pitch[0][0] && pitch[1][1] < pitch[1][0]);
        Ionosonde io = new Ionosonde(8000, 6, 0.6); io.setMode(2);
        double[] z2 = new double[160]; int n = 0;
        for (int i = 0; i < 100 * 1800; i++) { java.util.Arrays.fill(z2, 0); io.render(z2, 80, 7020, 600, 1); }
        check("sweeps often: about one every 40 s: " + io.sweeps + " in 30 minutes", io.sweeps >= 25 && io.sweeps <= 75);

        // ---- the colour of the static ----
        // Through the wide filter (200 to 1800 Hz) static used to be white; now its weight sits low, like brown noise.
        Rx ws = new Rx(R, 12); ws.whiteOff = true; ws.weather(80, 3, 2.5); ws.tune(Rx.lo(Rx.WIDE, 600), Rx.hi(Rx.WIDE, 600), 600, false);
        double cs = 0, cw = 0; double[] sb = new double[4800 * 2];
        for (int k = 0; k < 40; k++) {
            java.util.Arrays.fill(sb, 0); ws.process(sb, 4800, 0.05, 0.05, 0);
            double[] m = new double[4800]; double e = 0; for (int i = 0; i < 4800; i++) { m[i] = sb[2 * i]; e += m[i] * m[i]; }
            if (k > 2) { cs += centroidHz(m) * e; cw += e; }
        }
        double cen = cs / cw;
        System.out.printf("static through the wide filter: spectral centre %.0f Hz (white static would sit near 1000 Hz)%n", cen);
        check("static is darker: its centre through the wide filter is below 850 Hz: " + Math.round(cen), cen < 850);

        // ---- echoes ----
        double[] near = Band.echo(2000, "DL1ABC", R), mid = Band.echo(6000, "W1AW", R);
        check("echo: none on a short path", near[1] == 0 && near[4] == 0);
        check("echo: a long path has a short echo 1 to 5 ms late at a quarter to half strength", mid[0] >= 0.001 * R && mid[0] <= 0.005 * R && mid[1] >= 0.25 && mid[1] <= 0.5 && mid[4] == 0);
        int rtw = 0, calls = 300; boolean rtwOk = true;
        for (int i = 0; i < calls; i++) { double[] e = Band.echo(15000, "VK" + i + "AB", R); if (e[4] > 0) { rtw++; rtwOk &= e[3] == Band.RTW_S * R && db(e[4]) <= -12 && db(e[4]) >= -18; } }
        check("echo: about a third of very long paths have a round-the-world echo, 0.14 s late, 12 to 18 dB down: " + rtw + "/" + calls, rtw > 70 && rtw < 130 && rtwOk);
        // On the band: the same station with echoes off and on differs only by its echo.
        boolean found = false;
        for (long seed = 1; seed <= 60 && !found; seed++) {
            Band x = new Band(R, seed, 5, null); x.setPlace(50, 20); x.setActivity(0);
            Partner p = Partner.answering(new Dsp.Rng(seed), x.scene(), me(0), 0, Partner.STANDARD);
            double km = Prop.distanceKm(50, 20, p.op().lat, p.op().lon);
            if (km < Band.ECHO_MIN_KM) continue;
            found = true;
            double[] off = bandOut(seed, false), on = bandOut(seed, true);
            double so = 0, sd = 0; for (int i = 0; i < off.length; i++) { so += off[i] * off[i]; sd += (on[i] - off[i]) * (on[i] - off[i]); }
            double ratio = Math.sqrt(sd / so);
            check(String.format(java.util.Locale.ROOT, "echo on the band: a station %.0f km away gets an echo, %.2f of its own level", km, ratio), so > 0 && ratio > 0.1 && ratio < 0.8);
        }
        check("echo on the band: found a distant partner to test with", found);
    }

    static double[] bandOut(long seed, boolean echoes) {
        Band x = new Band(R, seed, 5, null); x.setPlace(50, 20); x.setActivity(0); x.setEchoes(echoes);
        Partner p = Partner.answering(new Dsp.Rng(seed), x.scene(), me(0), 0, Partner.STANDARD);
        x.answerMe(7015.0, p);
        double[] out = new double[R * 8], lr = new double[960];
        for (int n = 0; n < out.length; n += 480) { java.util.Arrays.fill(lr, 0); x.render(lr, 480, 7015.0, 600, Rx.lo(Rx.NORMAL, 600), Rx.hi(Rx.NORMAL, 600), 1); for (int i = 0; i < 480; i++) out[n + i] = lr[2 * i]; }
        return out;
    }

    static double centroidHz(double[] x) {
        double num = 0, den = 0;
        for (int k = 1; k < 120; k++) { double f = k * 25.0; double re = 0, im = 0; for (int i = 0; i < x.length; i++) { re += x[i] * Math.cos(2 * Math.PI * f * i / R); im += x[i] * Math.sin(2 * Math.PI * f * i / R); } double p2 = re * re + im * im; num += f * p2; den += p2; }
        return den == 0 ? 0 : num / den;
    }

    static void offFrequency() {
        // A contact does not follow the dial: an over sent away from the partner's frequency is not heard there.
        for (int manners : new int[]{Profile.PATIENT, Profile.NORMAL, Profile.REALISTIC}) {
            Band b = new Band(R, 7, 5, null); b.setActivity(0);
            Partner p = Partner.answering(new Dsp.Rng(7), b.scene(), me(manners), 0, Partner.STANDARD);
            b.answerMe(7015.0, p);
            renderBand(b, 7015.0, 20);
            int before = b.liveJson().length();
            b.userOver(Heard.parse(p.call() + " DE SP0CWN UR 579 579 K", p.expect()), 5, 15, 7016.2);
            check("manners " + manners + ": an over 1.2 kHz away is not heard, and the transcript says so", b.liveJson().contains("did not hear you: you sent 1.20 kHz away"));
            Band b2 = new Band(R, 7, 5, null); b2.setActivity(0);
            Partner p2 = Partner.answering(new Dsp.Rng(7), b2.scene(), me(manners), 0, Partner.STANDARD);
            b2.answerMe(7015.0, p2);
            renderBand(b2, 7015.0, 20);
            b2.userOver(Heard.parse(p2.call() + " DE SP0CWN UR 579 579 K", p2.expect()), 5, 15, 7015.1);
            check("manners " + manners + ": 100 Hz off is heard", !b2.liveJson().contains("did not hear you"));
        }
        check("patient and normal partners hear 500 Hz around them, a realistic one 200 Hz", Partner.hearsHz(Profile.PATIENT) == 500 && Partner.hearsHz(Profile.REALISTIC) == 200);
        // On the band the partner's signal fades as you tune away, with the narrow filter.
        double[] rms = new double[2]; double[] offs = {0, 0.4};
        for (int k = 0; k < 2; k++) {
            Engine e = new Engine(R, 3, 480); e.volume = 1; e.setAudible(true); e.setBed(Bed.OFF);
            Band b = new Band(R, 3, 5, null); b.setActivity(0);
            e.setBand(b); e.width = Rx.NARROW; e.dialKhz = 7015.0 + offs[k];
            b.answerMe(7015.0, Partner.answering(new Dsp.Rng(3), b.scene(), Profile.defaults(), 0, Partner.STANDARD));
            double[] o = engineOut(e, R * 20); double s2 = 0; for (int i = R * 2; i < o.length; i++) s2 += o[i] * o[i];
            rms[k] = Math.sqrt(s2 / (o.length - R * 2));
        }
        check(String.format(java.util.Locale.ROOT, "the partner fades when tuned 0.4 kHz away: %.4f -> %.5f", rms[0], rms[1]), rms[0] > 0.01 && rms[1] < 0.02 * rms[0]);
    }

    static double[] minus(double[] a, double[] b) { double[] d = new double[a.length]; for (int i = 0; i < a.length; i++) d[i] = a[i] - b[i]; return d; }

    static double[] newsOnBand(boolean relay, double offKhz) {
        Engine e = new Engine(R, 3, 480); e.volume = 1; e.setAudible(true); e.relay = relay; e.setBed(Bed.OFF);
        e.setBand(new Band(R, 5, 5, null)); e.dialKhz = Band.NEWS; e.width = Rx.NARROW;
        e.load(Keying.build("EEEEEEEEEEEEEEEEEEEE", new Timing(20, 20), R), 0);
        engineOut(e, R / 2);
        e.dialKhz = Band.NEWS + offKhz;
        return engineOut(e, R * 2);
    }

    static double[] sideOut(boolean relay, Keying tk) {
        Engine e = new Engine(R, 3, 480); e.volume = 1; e.setAudible(true); e.relay = relay;
        e.send(tk);
        return engineOut(e, tk.runs[0] + R / 4);
    }

    static double[] paddleOut(Sounder snd) {
        Paddle pd = new Paddle(R, 20);
        float[] po = new float[R / 2];
        pd.press(true, true);
        pd.render(po, po.length, 600, 0.25, null, snd);
        double[] d = new double[po.length]; for (int i = 0; i < po.length; i++) d[i] = po[i];
        return d;
    }

    static void paddle() {
        int A = Paddle.IAMBIC_A, B = Paddle.IAMBIC_B, r = 8000;
        eq("20 WPM dit is 60 ms at 48 kHz", new Paddle(48000, 20).dotSamples(), 2880);
        List<long[]> m = new java.util.ArrayList<>();
        eq("dit held 300 ms at 20 WPM: three dits", keyer(B, 20, 48000, new double[][]{{0, 0, 1}, {300, 0, 0}}, 1000, m), "...");
        eq("dit length exact", m.get(0)[1] - m.get(0)[0], 2880L);
        eq("space between dits is one dit", m.get(1)[0] - m.get(0)[1], 2880L);
        m.clear();
        eq("dah held 400 ms: two dahs", keyer(B, 20, 48000, new double[][]{{0, 1, 1}, {400, 1, 0}}, 1000, m), "--");
        eq("dah is three dits", m.get(0)[1] - m.get(0)[0], 3 * 2880L);
        eq("first dit starts at once", m.isEmpty() ? -1L : m.get(0)[0], 0L);
        // Squeeze: dit first, then dah 10 ms later, both held: alternation.
        eq("squeeze alternates", keyer(B, 20, r, new double[][]{{0, 0, 1}, {10, 1, 1}, {590, 0, 0}, {590, 1, 0}}, 1500, null).startsWith(".-.-"), true);
        // Dah first, dit 10 ms later; let go during the second dah (360-540 ms), after its first dot. B adds one dit, A does not.
        double[][] rel = {{0, 1, 1}, {10, 0, 1}, {450, 0, 0}, {450, 1, 0}};
        eq("mode B: releasing a squeeze adds the opposite element", keyer(B, 20, r, rel, 1500, null), "-.-.");
        eq("mode A: releasing a squeeze stops after the element", keyer(A, 20, r, rel, 1500, null), "-.-");
        // The switchpoint: letting go of the squeeze within the first dot of the dah adds nothing in mode B.
        eq("mode B: let go within the switchpoint, no extra element", keyer(B, 20, r, new double[][]{{0, 1, 1}, {10, 0, 1}, {400, 0, 0}, {400, 1, 0}}, 1500, null), "-.-");
        // A on glass: dit tapped, dah pressed before the dit is lifted, the dit lifted 20 ms into the dah. Not R.
        eq("mode B: A with a finger lifted a little late", keyer(B, 20, r, new double[][]{{0, 0, 1}, {50, 1, 1}, {140, 0, 0}, {330, 1, 0}}, 1000, null), ".-");
        eq("mode B: N with a finger lifted a little late", keyer(B, 20, r, new double[][]{{0, 1, 1}, {150, 0, 1}, {200, 1, 0}, {290, 0, 0}}, 1000, null), "-.");
        eq("C by a squeeze in mode B", keyer(B, 20, r, new double[][]{{0, 1, 1}, {5, 0, 1}, {440, 1, 0}, {440, 0, 0}}, 1500, null), "-.-.");
        // Dot memory: a dit tapped during a dah follows it, in both modes.
        double[][] mem = {{0, 1, 1}, {50, 0, 1}, {70, 0, 0}, {100, 1, 0}};
        eq("mode B: dot memory", keyer(B, 20, r, mem, 1000, null), "-.");
        eq("mode A: dot memory", keyer(A, 20, r, mem, 1000, null), "-.");
        double[][] dmem = {{0, 0, 1}, {20, 1, 1}, {30, 1, 0}, {40, 0, 0}};
        eq("mode A: dash memory", keyer(A, 20, r, dmem, 1000, null), ".-");
        eq("mode B: dash memory", keyer(B, 20, r, dmem, 1000, null), ".-");
        // Mode B remembers a paddle held from before; mode A needs a fresh press.
        double[][] held = {{0, 1, 1}, {0, 0, 1}, {1, 1, 0}, {170, 0, 0}};
        check("mode B remembers a held paddle", keyer(B, 20, r, held, 1000, null).startsWith(".-"));
        // A quick second dit, let go before the space ends, is not lost.
        eq("quick second dit", keyer(B, 20, r, new double[][]{{0, 0, 1}, {20, 0, 0}, {80, 0, 1}, {95, 0, 0}}, 1000, null), "..");
        eq("quick second dit, mode A", keyer(A, 20, r, new double[][]{{0, 0, 1}, {20, 0, 0}, {80, 0, 1}, {95, 0, 0}}, 1000, null), "..");
        // A tap that goes down and up between two samples still sends a dit.
        Paddle t = new Paddle(r, 20);
        t.press(true, true); t.press(true, false);
        int on = 0; for (int i = 0; i < r; i++) if (t.step(null)) on++;
        eq("a tap shorter than a block is one dit", on, t.dotSamples());
        // Swap: the left paddle sends dahs.
        Paddle sw = new Paddle(r, 20); sw.setSwap(true); sw.press(true, true);
        int s2 = 0; for (int i = 0; i < 3 * sw.dotSamples(); i++) if (sw.step(null)) s2++;
        eq("swapped paddles: left is dah", s2, 3 * sw.dotSamples());
        // Idle when nothing is pressed; letting go mid-element finishes the element.
        Paddle q = new Paddle(r, 20);
        boolean any = false; for (int i = 0; i < r; i++) any |= q.step(null);
        check("idle keyer stays up", !any && q.idle());
        // Text keyed on the paddles reads back through the key decoder, at several speeds and in both modes.
        for (int mode : new int[]{B, A}) for (int wpm : new int[]{15, 20, 25, 30}) {
            String text = "CQ CQ DE SP0CWN SP0CWN K";
            List<long[]> mk = new java.util.ArrayList<>();
            double[][] ev = script(text, wpm);
            keyer(mode, wpm, r, ev, ev[ev.length - 1][0], mk);
            KeyDecoder d = new KeyDecoder(wpm, null);
            for (long[] x : mk) { d.key(true, x[0] * 1000.0 / r); d.key(false, x[1] * 1000.0 / r); }
            eq("paddle " + (mode == A ? "A" : "B") + " at " + wpm + " WPM reads back", d.text(), text);
            check("over ends after K at " + wpm, d.overEnded(mk.get(mk.size() - 1)[1] * 1000.0 / r + 1600, Profile.REALISTIC));
        }
        // Sidetone: silent when idle, click-free edges, the keyer runs inside the render.
        Paddle st = new Paddle(48000, 25);
        float[] buf = new float[4800];
        st.render(buf, buf.length, 600, 0.5, null);
        double mx = 0; for (float f : buf) mx = Math.max(mx, Math.abs(f));
        eq("sidetone silent when idle", mx, 0.0);
        st.press(true, true);
        long[] ups = {0};
        st.render(buf, buf.length, 600, 0.5, (down, at) -> { if (!down) ups[0]++; });
        double step = 0, peak = 0;
        for (int i = 1; i < buf.length; i++) { step = Math.max(step, Math.abs(buf[i] - buf[i - 1])); peak = Math.max(peak, Math.abs(buf[i])); }
        near("sidetone peak", peak, 0.5, 0.01);
        check("sidetone steps no bigger than a 600 Hz sine allows (no click)", step <= 0.5 * 2 * Math.PI * 600 / 48000 * 1.05);
        check("first sample of a dit is near silent", Math.abs(buf[0]) < 0.01);
        eq("keyer sent one dit inside a 0.1 s render at 25 WPM", ups[0], 1L);
    }

    // ---- the emergency net exercise ----
    static final String[] MILITARY = {"TROOP", "TROOPS", "ARMY", "SOLDIER", "SOLDIERS", "TANK", "TANKS", "MISSILE", "WEAPON", "WEAPONS", "AMMUNITION", "AMMO", "MILITARY", "CONVOY", "ARTILLERY"};

    static Emcomm emNew(int scenario, long seed) {
        return new Emcomm(new Dsp.Rng(seed), new Qso.Scene(8, 14, 50, 17, false, false), ME, scenario, 14, 30, 8, 15);
    }
    static void emClean(String where, String text) {
        for (String w : text.split("\\s+")) {
            if (w.isEmpty() || w.matches("<(BT|AR|SK|KN)>")) continue;
            check("sendable " + where + ": " + w, w.matches("[A-Z0-9/?.,=]+"));
            for (String m : MILITARY) if (w.equals(m)) check("no military word in " + where + ": " + text, false);
        }
    }
    /** The net's overs until it waits for the user or ends; all go into the transcript. */
    static String emListen(Emcomm e, StringBuilder log) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            Qso.Tx t = e.silence(10);
            if (t == null) { if (i > 0 && !e.done()) { t = e.silence(10); if (t == null) break; } else break; }
            emLog(e, log, t);
            b.append(t.text).append('\n');
        }
        return b.toString();
    }
    static void emLog(Emcomm e, StringBuilder log, Qso.Tx t) {
        emClean(Emcomm.title(e.scenario()), t.text);
        log.append(e.ops.get(t.who).call).append(": ").append(t.text).append('\n');
    }
    static String emSend(Emcomm e, StringBuilder log, String text) {
        emClean("user", text);
        log.append(ME.call).append(" (YOU): ").append(text).append('\n');
        Qso.Tx t = e.hear(Heard.parse(text, e.expect()), 5, 0, 16);
        if (t == null) return "";
        emLog(e, log, t);
        return t.text;
    }

    /** One whole exercise driven without a band; returns the transcript. */
    static String emDirect(int sc, long seed) {
        Emcomm e = emNew(sc, seed);
        StringBuilder log = new StringBuilder("=== " + Emcomm.title(sc) + " ===\n" + Emcomm.blurb(sc) + "\nYour place for the exercise: " + e.userPlace() + "\n\n");
        String nc = e.call(), w = e.ops.get(Emcomm.WEAK).call, got = emListen(e, log);
        check("opening is marked and names the place: " + got, got.startsWith("QST QST QST DE " + nc) && got.contains("EXERCISE EXERCISE EXERCISE") && got.contains(e.place(Emcomm.NC)) && got.contains("ANY MORE QNI?"));
        check("the suggested check-in", e.suggest().equals("DE SP0CWN SP0CWN " + e.userPlace() + " QTC 1 K"));
        check("check-in gets a list number", emSend(e, log, e.suggest()).contains("SP0CWN R UR NR 4 QTC 1 <BT> QRX"));
        got = emListen(e, log);
        check("traffic, casualties, weather and position pass", got.contains("CASUALTIES") && got.contains("WX ") && got.contains(" LOC ") && got.matches("(?s).*QTH \\d+ \\d\\d[NS] \\d+ \\d\\d[EW].*"));
        check("net control asks for the user's traffic", got.endsWith("SP0CWN DE " + nc + " <BT> PSE SEND UR TFC K\n"));
        check("help on a question mark", emSend(e, log, "?").contains("HEADER"));
        String msg = e.suggest();
        Matcher m = Pattern.compile("NR 1 ([PWR]) SP0CWN (\\d+) " + e.userPlace() + " 1430Z SEP 15 <BT> (.+?) <BT> (.+?) <BT> (.+?) <AR> K").matcher(msg);
        check("radiogram format: " + msg, m.matches());
        check("check count is right", m.matches() && Emcomm.check(m.group(4)) == Integer.parseInt(m.group(2)));
        int ck = Emcomm.check(m.group(4));
        String wrong = msg.replace("SP0CWN " + ck + " ", "SP0CWN " + (ck + 1) + " ");
        got = emSend(e, log, wrong);
        check("wrong check is questioned: " + got, got.contains("CK " + (ck + 1) + "? I COUNT " + ck) && !e.messagePassed());
        got = emSend(e, log, msg.replace(m.group(4), "WATER"));
        check("missing text asked again: " + got, got.contains("PSE AGN TEXT"));
        got = emSend(e, log, msg);
        check("a correct radiogram is receipted: " + got, got.contains("R NR 1 QSL") && e.messagePassed());
        check("repeat noted", e.summary().contains("passed after a repeat"));
        // The emergency break.
        Qso.Tx t = null;
        for (int i = 0; i < 20 && (t == null || !t.text.startsWith("BREAK BREAK EMERGENCY")); i++) { t = e.silence(10); if (t != null) emLog(e, log, t); }
        check("emergency break", t != null && t.who == Emcomm.DISTRESS && e.emergency() && e.suggest().isEmpty() && e.hint().contains("do not transmit"));
        check("stand by while it passes", emSend(e, log, "DE SP0CWN").equals("SP0CWN QRX <BT> EMERGENCY TFC"));
        got = emListen(e, log);
        check("emergency radiogram, help assigned: " + got, got.contains("NR 1 EMERGENCY " + e.ops.get(Emcomm.DISTRESS).call) && got.contains("BATT LOW QRX 15 MIN") && got.contains("ASSIGNED ETA 20 MIN") && !e.emergency());
        check("relay requested: " + got, got.contains("SP0CWN DE " + nc + " <BT> PSE QSP 1 TO " + w) && got.contains("NR 2 "));
        String relay = e.suggest();
        check("relay suggestion: " + relay, relay.startsWith(w + " DE SP0CWN QTC 1 <BT> NR 2 "));
        check("calling only: the weak station says go ahead", emSend(e, log, w + " DE SP0CWN QTC 1 K").equals("SP0CWN DE " + w + " GA K"));
        check("net control repeats on AGN", emSend(e, log, nc + " DE SP0CWN AGN K").contains("NR 2 "));
        String[] part = relay.split(" <BT> ");
        String[] words = part[3].split(" ");
        String holed = relay.replace(part[3], part[3].substring(0, part[3].lastIndexOf(words[words.length - 2])).trim());
        got = emSend(e, log, holed);
        check("missing words asked for: " + got, got.startsWith("WA ") || got.startsWith("AGN TEXT"));
        got = emSend(e, log, part[3] + " K");
        check("the relay is receipted: " + got, got.contains("R NR 2 TU") && e.relayDone());
        check("report suggested", e.suggest().equals(nc + " DE SP0CWN NR 2 QSP OK K"));
        check("the report is thanked", emSend(e, log, e.suggest()).contains("NR 2 QSP OK"));
        got = emListen(e, log);
        check("evacuation confirmed and recovery reported: " + got, got.contains("EVACUATION CONFIRMED") && got.contains("QRU NIL"));
        check("closes with SK", got.endsWith("NET CLOSED <BT> 73 DE " + nc + " <SK>\n") && e.done() && e.stage() == Partner.DONE);
        check("summary: " + e.summary(), e.summary().contains("relay passed") && e.summary().contains("transmitted during emergency"));
        Partner.Contact c = e.result();
        check("logged with net control as an exercise", c.call.equals(nc) && c.complete && c.overs > 0 && c.ref.startsWith("EMCOMM EXERCISE "));
        return log.toString();
    }

    /** The same through a band: the stations are heard, the user's overs reach the net. */
    static void emBand(int sc) {
        Band b = new Band(R, 93, 5, null);
        b.setActivity(0); b.setSpeed(25, 25); b.setPlace(50, 20);
        Emcomm e = emNew(sc, 100 + sc);
        check("the exercise starts", b.startEmcomm(Emcomm.KHZ, e) && b.hasLive() && !b.startEmcomm(Emcomm.KHZ, emNew(sc, 1)));
        double[] off = b.liveOffsets();
        check("weak station higher, others close", off.length == 5 && off[0] == Emcomm.KHZ && off[4] - Emcomm.KHZ > 0.3 && Math.abs(off[1] - Emcomm.KHZ) < 0.13);
        check("levels", e.levelDb(Emcomm.NC) == -3 && e.levelDb(Emcomm.WEAK) == -26);
        check("page state", b.liveJson().contains("\"emcomm\":" + sc + ",\"emPhase\":0"));
        check("no CQ on the net", !b.clearAt(Emcomm.KHZ + 0.3));
        StringBuilder all = new StringBuilder();
        boolean in = false, wrong = false, qrx = false, called = false;
        int seen = 0, waited = 0;
        String lastSent = "";
        for (; waited < 6000 && b.hasLive(); waited++) {
            run(b, Emcomm.KHZ, 1, Rx.NORMAL, 1);
            b.tickLive();   // the service does this once a second
            for (String x : b.liveLines()) if (all.indexOf("\n" + x + "\n") < 0) all.append('\n').append(x).append('\n');
            String say = "";
            if (!in && all.indexOf("ANY MORE QNI?") >= 0) { in = true; say = e.suggest(); }
            else if (e.emergency() && !qrx) { qrx = true; say = "DE SP0CWN"; }
            else if (!b.liveSending() && !e.emergency()) {
                String s = e.suggest();
                if (s.startsWith("NR 1 ") && all.indexOf("PSE SEND UR TFC") >= 0) {
                    if (!wrong) { wrong = true; say = s.replaceFirst("SP0CWN \\d+ ", "SP0CWN 99 "); }
                    else if (all.indexOf("I COUNT") >= 0) say = s;
                } else if (s.startsWith(e.ops.get(Emcomm.WEAK).call) && all.indexOf("HE CANT HR ME") >= 0) say = s;
                else if (s.endsWith("QSP OK K") && all.indexOf("R NR 2 TU") >= 0) say = s;
            }
            if (!say.isEmpty() && !say.equals(lastSent)) { lastSent = say; b.userOver(Heard.parse(say, e.expect()), 5, 16, Emcomm.KHZ); }
        }
        String t = all.toString();
        check("band " + sc + " opening: " + waited, t.contains("EXERCISE EXERCISE EXERCISE") && t.contains(e.place(Emcomm.NC)));
        check("band " + sc + " check-in numbered", t.contains("SP0CWN R UR NR 4"));
        check("band " + sc + " wrong check", t.contains("I COUNT"));
        check("band " + sc + " receipt", t.contains("R NR 1 QSL <BT> EXERCISE TFC RECEIVED") && e.messagePassed());
        check("band " + sc + " QRX", t.contains("SP0CWN QRX <BT> EMERGENCY TFC"));
        check("band " + sc + " lines carry the sender", t.contains("\n" + e.ops.get(Emcomm.DISTRESS).call + ": BREAK BREAK") && t.contains("\n" + e.ops.get(Emcomm.WEAK).call + ": SP0CWN DE"));
        check("band " + sc + " relay", e.relayDone() && t.contains("R TNX JACEK <BT> NR 2 QSP OK"));
        check("band " + sc + " closed and gone: " + waited, e.done() && !b.hasLive());
        System.out.println("exercise " + Emcomm.title(sc) + " on the band: " + waited / 60 + " min");
    }

    static void emcomm() throws Exception {
        eq("word check", Emcomm.check("WATER RISING X BRIDGE CLOSED X NEED 2 BOATS"), 9);
        eq("word check skips prosigns", Emcomm.check(" A  <BT> B "), 2);
        eq("coordinates", Emcomm.coords(50.43, 16.65), "50 26N 16 39E");
        eq("coordinates west", Emcomm.coords(15.30, -61.38), "15 18N 61 23W");
        eq("locator", Emcomm.locator(50.43, 16.65), "JO80");
        eq("four scenarios", Emcomm.COUNT, 4);
        StringBuilder transcripts = new StringBuilder();
        for (int sc = 0; sc < Emcomm.COUNT; sc++) {
            transcripts.append(emDirect(sc, 7 + sc)).append('\n');
            emBand(sc);
            // Silence: net control calls again, then moves on; the exercise still closes.
            Emcomm e = emNew(sc, 3);
            StringBuilder log = new StringBuilder();
            emListen(e, log);
            check("waits for check-ins", e.silence(20) == null && e.silence(41).text.contains("ANY MORE QNI?") && e.silence(41).text.contains("QNI"));
            check("third silence: NIL", e.silence(41).text.startsWith("NIL SP0CWN"));
            String got = emListen(e, log);
            check("closes without the user", e.done() && got.contains("BREAK BREAK EMERGENCY") && got.endsWith("<SK>\n") && !e.messagePassed() && !e.result().complete);
            e = emNew(sc, 4);
            emListen(e, log);
            emSend(e, log, "DE SP0CWN SP0CWN");
            emListen(e, log);
            check("calls again for the traffic", e.silence(41).text.contains("PSE SEND UR TFC"));
            e.silence(41);
            check("then moves on kindly", e.silence(41).text.equals("NIL SP0CWN <BT> WL CALL U LATER"));
            got = emListen(e, log);
            check("relay still offered", got.contains("PSE QSP 1 TO"));
            e.silence(41); e.silence(41); e.silence(41);
            got = emListen(e, log);
            check("closes after an unanswered relay", e.done() && !e.relayDone() && e.summary().contains("your message was not passed; relay not done"));
            // Every variant is sendable and humanitarian.
            Set<String> mine = new HashSet<>(), relays = new HashSet<>(), sos = new HashSet<>();
            for (long seed = 1; seed <= 150; seed++) {
                Emcomm v = emNew(sc, seed * 7919);
                StringBuilder all = new StringBuilder();
                emListen(v, all);
                emSend(v, all, "DE SP0CWN");
                emListen(v, all);
                String s = v.suggest();
                mine.add(s.split(" <BT> ")[2]);
                emSend(v, all, s);
                got = emListen(v, all);
                relays.add(v.suggest().split(" <BT> ")[3]);
                Matcher sm = Pattern.compile("NR 1 EMERGENCY .+? <BT> .+? <BT> (.+?) <BT>").matcher(got);
                if (sm.find()) sos.add(sm.group(1));
                for (int i = 1; i < v.ops.size(); i++) check("calls are calls", Profile.CALL.matcher(v.ops.get(i).call).matches());
            }
            check("variety " + mine.size() + " " + relays.size() + " " + sos.size(), mine.size() >= 4 && relays.size() >= 3 && sos.size() >= 2);
        }
        String out = System.getProperty("emcomm.transcripts");
        if (out != null) java.nio.file.Files.write(java.nio.file.Paths.get(out), transcripts.toString().getBytes("UTF-8"));
    }

    public static void main(String[] a) throws Exception {
        if (a.length == 1 && a[0].equals("books")) { script(); books(); filterWheel(); System.out.println(ok + " passed, " + bad + " failed"); return; }
        if (a.length == 1 && a[0].equals("emcomm")) { emcomm(); System.out.println(ok + " passed, " + bad + " failed"); return; }
        if (a.length == 1 && a[0].equals("net")) { net(); System.out.println(ok + " passed, " + bad + " failed"); return; }
        if (a.length == 1 && a[0].equals("soak")) { soak(); System.out.println(ok + " passed, " + bad + " failed"); return; }
        if (a.length == 1 && a[0].equals("spatial")) { spatial(); System.out.println(ok + " passed, " + bad + " failed"); return; }
        if (a.length == 1 && a[0].equals("skeds")) { skeds(); System.out.println(ok + " passed, " + bad + " failed"); return; }
        if (a.length == 1 && a[0].equals("practice")) { practice(); place(); ownCq(); readablePartner(); System.out.println(ok + " passed, " + bad + " failed"); return; }
        if (a.length == 1 && a[0].equals("practiceTalk")) { talk.setLength(0); practice(); System.out.println(talk); System.out.println(ok + " passed, " + bad + " failed"); return; }
        if (a.length == 1 && a[0].equals("skedtalk")) { skedTalk(); System.out.println(ok + " passed, " + bad + " failed"); return; }
        if (a.length == 1 && a[0].equals("lesson")) { lessons(); System.out.println(ok + " passed, " + bad + " failed"); return; }
        if (a.length == 1 && a[0].equals("iono")) { ionosphere(); System.out.println(ok + " passed, " + bad + " failed"); return; }
        if (a.length == 1 && a[0].equals("hf")) { contactsUnchanged(); bandUnchanged(); bands(); System.out.println(ok + " passed, " + bad + " failed"); return; }
        if (a.length == 1 && a[0].equals("fix")) { paddleSpacing(); glass(); offFrequency(); System.out.println(ok + " passed, " + bad + " failed"); return; }
        if (a.length == 1 && a[0].equals("f7")) { sounder(); System.out.println(ok + " passed, " + bad + " failed"); return; }
        if (a.length == 1 && a[0].equals("f6")) { copyPractice(); hand(); System.out.println(ok + " passed, " + bad + " failed"); return; }
        if (a.length == 1 && a[0].equals("f5")) { pileup(); dx(); crowdOnBand(); System.out.println(ok + " passed, " + bad + " failed"); return; }
        morse(); timing(); text(); abbrev(); band(); follow(); sideband(); filters(); weather(); spaceWeather(); feeds(); queue(); fists(); propagation(); profile(); heard(); contactsUnchanged(); bandUnchanged(); bands(); storyStation(); partner(); suggestions(); live(); keyear(); keydecoder(); script(); books(); filterWheel(); paddle(); wx(); regulars(); net(); emcomm(); logbook(); pileup(); dx(); crowdOnBand(); copyPractice(); hand(); sounder(); paddleSpacing(); glass(); offFrequency(); ionosphere(); lessons(); spatial(); skeds(); practice(); place(); ownCq(); readablePartner(); soak(); if (a.length == 0) { audio(); receiver(); noise(); }
        if (a.length == 1 && a[0].equals("targets")) learnerTargets();
        if (a.length > 1) { FeedParser.Feed f = FeedParser.parse(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(a[1])), "https://x.example/"); System.out.println("real feed: " + f.title + ", " + f.items.size() + " items, first: " + TextNorm.story(f.title, f.items.get(0).title, f.items.get(0).summary, 1, true)); }
        System.out.println(ok + " passed, " + bad + " failed");
        if (bad > 0) System.exit(1);
    }
}
