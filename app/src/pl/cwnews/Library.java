package pl.cwnews;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Free books for the story station: Project Gutenberg (searched on its site, plain text downloaded) and Wolne Lektury
 * (its catalogue kept on the phone as one line per book and searched there, plain text downloaded). Only the parsing
 * and the addresses are here, so the tests can run them on a PC; the app does the fetching. Pure Java.
 */
final class Library {
    static final String GUTENBERG = "pg", WOLNE = "wl";
    /** How long the Wolne Lektury catalogue is kept before it is fetched again. */
    static final long WL_KEEP_MS = 30L * 24 * 3600 * 1000;
    static final String WL_CATALOGUE = "https://wolnelektury.pl/api/books/";

    /** One book found: its source (GUTENBERG or WOLNE), its id there (a number or a slug), title and author. */
    static final class Hit {
        final String src, id, title, author;
        Hit(String src, String id, String title, String author) { this.src = src; this.id = id; this.title = title; this.author = author; }
        String json() { return "{\"src\":" + Script.quote(src) + ",\"id\":" + Script.quote(id) + ",\"title\":" + Script.quote(title) + ",\"author\":" + Script.quote(author) + "}"; }
    }

    private Library() { }

    static String gutenbergSearch(String q) {
        try { return "https://www.gutenberg.org/ebooks/search.opds/?query=" + java.net.URLEncoder.encode(q.trim(), "UTF-8"); }
        catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); }
    }

    /** The address of a book's text, or null for an id that is not one of the source's. */
    static String textUrl(String src, String id) {
        if (id == null) return null;
        if (GUTENBERG.equals(src) && id.matches("\\d{1,7}")) return "https://www.gutenberg.org/cache/epub/" + id + "/pg" + id + ".txt";
        if (WOLNE.equals(src) && id.matches("[a-z0-9-]{1,120}")) return "https://wolnelektury.pl/media/book/txt/" + id + ".txt";
        return null;
    }

    private static final Pattern ENTRY = Pattern.compile("<entry>(.*?)</entry>", Pattern.DOTALL);
    private static final Pattern PG_ID = Pattern.compile("<id>[^<]*/ebooks/(\\d+)(?:\\.opds)?</id>");

    /** The books in a Gutenberg OPDS search answer (entries without a book number, such as "No records found", are left out). */
    static List<Hit> gutenberg(String xml) {
        List<Hit> out = new ArrayList<>();
        if (xml == null) return out;
        Matcher e = ENTRY.matcher(xml);
        while (e.find()) {
            String x = e.group(1);
            Matcher id = PG_ID.matcher(x);
            if (!id.find()) continue;
            String t = tag(x, "title"), a = tag(x, "content");
            if (a.matches("(?i)^\\d[\\d,.]* downloads?$")) a = "";
            if (t.isEmpty()) continue;
            out.add(new Hit(GUTENBERG, id.group(1), t, a));
        }
        return out;
    }

    private static String tag(String x, String name) {
        Matcher m = Pattern.compile("<" + name + "\\b[^>]*>(.*?)</" + name + ">", Pattern.DOTALL).matcher(x);
        return m.find() ? Epub.text(m.group(1)) : "";
    }

    private static final Pattern OBJ = Pattern.compile("\\{[^{}]*\\}");

    /** The Wolne Lektury catalogue (the JSON list of all books) as one line per book: slug, title, author, tab separated. */
    static String wlCompact(String json) {
        StringBuilder b = new StringBuilder();
        if (json == null) return "";
        Matcher m = OBJ.matcher(json);
        while (m.find()) {
            String o = m.group(), slug = field(o, "slug"), t = field(o, "title"), a = field(o, "author");
            if (slug.isEmpty() || t.isEmpty() || !slug.matches("[a-z0-9-]{1,120}")) continue;
            b.append(slug).append('\t').append(t.replace('\t', ' ')).append('\t').append(a.replace('\t', ' ')).append('\n');
        }
        return b.toString();
    }

    /** A string field of a flat JSON object, with its escapes worked out, or "". */
    static String field(String o, String name) {
        Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(o);
        if (!m.find()) return "";
        String s = m.group(1);
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 >= s.length()) { b.append(c); continue; }
            char n = s.charAt(++i);
            switch (n) {
                case 'n': b.append(' '); break;
                case 't': b.append(' '); break;
                case 'r': break;
                case 'u':
                    if (i + 4 < s.length()) { try { b.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16)); i += 4; } catch (NumberFormatException e) { b.append('u'); } }
                    break;
                default: b.append(n);
            }
        }
        return b.toString().trim();
    }

    /**
     * The books of the compact catalogue whose title and author hold every word of the query, letters compared without
     * case or Polish marks: the title itself first, then titles that begin with it, then the author's books, then the rest.
     * At most max.
     */
    static List<Hit> wlSearch(String compact, String q, int max) {
        List<List<Hit>> rank = new ArrayList<>();
        for (int i = 0; i < 5; i++) rank.add(new ArrayList<Hit>());
        String fq = fold(q);
        String[] words = fq.split("\\s+");
        if (compact == null || fq.isEmpty()) return rank.get(0);
        for (String line : compact.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 3) continue;
            String t = fold(f[1]), a = fold(f[2]), all = t + " " + a;
            boolean every = true, inTitle = true, inAuthor = true;
            for (String w : words) {
                if (!all.contains(w)) { every = false; break; }
                if (!t.contains(w)) inTitle = false;
                if (!a.contains(w)) inAuthor = false;
            }
            if (!every) continue;
            int r = t.equals(fq) ? 0 : t.startsWith(fq) ? 1 : inAuthor ? 2 : inTitle ? 3 : 4;
            rank.get(r).add(new Hit(WOLNE, f[0], f[1], f[2]));
        }
        List<Hit> out = new ArrayList<>();
        for (List<Hit> l : rank) for (Hit h : l) { if (out.size() >= max) return out; out.add(h); }
        return out;
    }

    private static String fold(String s) { return TextNorm.forMorse(s == null ? "" : s).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim(); }

    /** Hits as a JSON array for the page. */
    static String json(List<Hit> hits) {
        StringBuilder b = new StringBuilder("[");
        for (Hit h : hits) { if (b.length() > 1) b.append(','); b.append(h.json()); }
        return b.append(']').toString();
    }

    /** A file name for a downloaded book: its title, safe for the stories folder. */
    static String fileName(Hit h) {
        String n = (h.author.isEmpty() ? "" : h.author.replaceAll("^.*\\s", "") + " - ") + h.title.replaceAll("[:;].*$", "");
        n = n.replace('\u0141', 'L').replace('\u0142', 'l');
        n = java.text.Normalizer.normalize(n, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "").replaceAll("[\"',]", "");
        return Script.fileName(n);
    }
}
