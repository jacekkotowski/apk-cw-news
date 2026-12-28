package pl.cwnews;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * An EPUB book as plain text for the story station: the title on a "Title:" line, then the chapters in reading order,
 * each starting with a "### name" line (from the table of contents, or the chapter's first heading), then its
 * paragraphs, one per line with blank lines between. Pure Java, so it runs in the tests on a PC.
 */
final class Epub {
    /** The most a book may unpack to, and the most one file inside it may be. */
    static final int MAX_TOTAL = 40 * 1024 * 1024, MAX_FILE = 8 * 1024 * 1024;

    private Epub() { }

    /** The book as text, or null if it is not an EPUB that can be read (no container, no spine, or DRM). */
    static String toText(byte[] epub) {
        Map<String, byte[]> files;
        try { files = unzip(epub); } catch (IOException | RuntimeException e) { return null; }
        if (files == null || files.containsKey("META-INF/encryption.xml") && hasDrm(files.get("META-INF/encryption.xml"))) return null;
        byte[] cont = files.get("META-INF/container.xml");
        if (cont == null) return null;
        Matcher root = Pattern.compile("full-path\\s*=\\s*\"([^\"]+)\"").matcher(str(cont));
        if (!root.find()) return null;
        String opfPath = root.group(1);
        byte[] opfB = files.get(opfPath);
        if (opfB == null) return null;
        String opf = str(opfB), base = dirOf(opfPath);
        String title = firstText(opf, "dc:title"), author = firstText(opf, "dc:creator");
        // The manifest: id to href (and media type); the spine: the reading order by id.
        Map<String, String> href = new HashMap<>(), type = new HashMap<>();
        String tocId = null, navHref = null;
        for (String item : tags(opf, "item")) {
            String id = attr(item, "id"), h = attr(item, "href"), mt = attr(item, "media-type"), pr = attr(item, "properties");
            if (id == null || h == null) continue;
            href.put(id, resolve(base, h)); type.put(id, mt == null ? "" : mt);
            if (pr != null && pr.contains("nav")) navHref = resolve(base, h);
        }
        Matcher sp = Pattern.compile("<(?:\\w+:)?spine\\b([^>]*)>").matcher(opf);
        if (sp.find()) tocId = attr(sp.group(1), "toc");
        List<String> order = new ArrayList<>();
        for (String ref : tags(opf, "itemref")) {
            String id = attr(ref, "idref"), lin = attr(ref, "linear");
            if (id != null && href.containsKey(id) && !"no".equals(lin)) order.add(href.get(id));
        }
        if (order.isEmpty()) return null;
        // The chapter names: the first name the table of contents gives each file.
        Map<String, String> names = new HashMap<>();
        if (navHref != null && files.containsKey(navHref)) navNames(str(files.get(navHref)), dirOf(navHref), names);
        if (names.isEmpty() && tocId != null && href.containsKey(tocId) && files.containsKey(href.get(tocId))) ncxNames(str(files.get(href.get(tocId))), dirOf(href.get(tocId)), names);
        StringBuilder out = new StringBuilder();
        if (title != null) title = title.replaceAll("\\s*/.*$", "");
        if (title != null && !title.isEmpty()) out.append("Title: ").append(title).append('\n');
        if (author != null && !author.isEmpty()) out.append("Author: ").append(author).append('\n');
        out.append("*** START OF THE BOOK ***\n\n");
        for (String f : order) {
            byte[] b = files.get(f);
            if (b == null || f.equals(navHref)) continue;
            String html = str(b), name = names.get(f);
            // Not the story: covers, title pages, tables of contents, notes, licences, publishers' appeals.
            if (SKIP_FILE.matcher(f.replaceAll("^.*/", "")).find() || name != null && SKIP_NAME.matcher(name).find() || SKIP_TYPE.matcher(html).find()) continue;
            List<String[]> blocks = blocks(html);
            if (name == null) for (String[] x : blocks) if (x[0].equals("h")) { name = x[1]; break; }
            boolean any = false;
            for (String[] x : blocks) if (x[0].equals("p")) { any = true; break; }
            if (!any) continue;
            if (name != null && !name.isEmpty()) out.append("### ").append(name).append("\n\n");
            boolean skipName = true;
            for (String[] x : blocks) {
                // The chapter's own heading is its name already.
                if (x[0].equals("h") && skipName && name != null && same(x[1], name)) { skipName = false; continue; }
                out.append(x[1]).append("\n\n");
            }
        }
        out.append("*** END OF THE BOOK ***\n");
        return out.toString();
    }

    private static final Pattern SKIP_FILE = Pattern.compile("(?i)^(cover|coverpage|wrap0000|title|titlepage|fund\\d*|support|donate|annotations|last|toc|nav|copyright|colophon|licen[cs]e|about|footnotes?|endnotes|notes|pg-header|pg-footer|imprint|uncopyright)[-_.\\d]*(x?html?|xht)$");
    private static final Pattern SKIP_NAME = Pattern.compile("(?iu)^(strona tytu|title page|cover|ok\u0142adka|okladka|spis tre|table of contents|contents$|przypisy|footnotes|endnotes|notes$|informacje o|about this|colophon|copyright|licen[cs]e|imprint|the full project gutenberg)");
    private static final Pattern SKIP_TYPE = Pattern.compile("<body\\b[^>]*epub:type\\s*=\\s*\"[^\"]*(cover|titlepage|copyright-page|toc|footnotes|endnotes|colophon|imprint)");

    private static boolean same(String a, String b) { return a.replaceAll("\\W+", "").equalsIgnoreCase(b.replaceAll("\\W+", "")); }

    private static boolean hasDrm(byte[] enc) {
        // Font obfuscation is not DRM: only that is allowed.
        String s = str(enc);
        Matcher m = Pattern.compile("Algorithm\\s*=\\s*\"([^\"]+)\"").matcher(s);
        while (m.find()) if (!m.group(1).contains("obfuscation") && !m.group(1).contains("font")) return true;
        return false;
    }

    private static Map<String, byte[]> unzip(byte[] zip) throws IOException {
        Map<String, byte[]> m = new HashMap<>();
        long total = 0;
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(zip))) {
            byte[] buf = new byte[16384];
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                if (e.isDirectory()) continue;
                String n = e.getName().replace('\\', '/');
                boolean want = n.endsWith(".xml") || n.endsWith(".opf") || n.endsWith(".ncx") || n.matches("(?i).*\\.x?html?$") || n.endsWith(".xht");
                if (!want) continue;
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                for (int k; (k = z.read(buf)) > 0; ) {
                    o.write(buf, 0, k);
                    if (o.size() > MAX_FILE || total + o.size() > MAX_TOTAL) return null;
                }
                total += o.size();
                m.put(n, o.toByteArray());
            }
        }
        return m;
    }

    private static String str(byte[] b) {
        String s = new String(b, StandardCharsets.UTF_8);
        return s.length() > 0 && s.charAt(0) == '\uFEFF' ? s.substring(1) : s;
    }

    private static String dirOf(String p) { int i = p.lastIndexOf('/'); return i < 0 ? "" : p.substring(0, i + 1); }

    /** A relative href against a directory, without its #fragment, with ../ and %20 worked out. */
    static String resolve(String dir, String h) {
        int hash = h.indexOf('#');
        if (hash >= 0) h = h.substring(0, hash);
        try { h = java.net.URLDecoder.decode(h.replace("+", "%2B"), "UTF-8"); } catch (Exception ignored) { }
        List<String> parts = new ArrayList<>();
        for (String s : (h.startsWith("/") ? h.substring(1) : dir + h).split("/")) {
            if (s.isEmpty() || s.equals(".")) continue;
            if (s.equals("..")) { if (!parts.isEmpty()) parts.remove(parts.size() - 1); } else parts.add(s);
        }
        return String.join("/", parts);
    }

    private static List<String> tags(String xml, String name) {
        List<String> l = new ArrayList<>();
        Matcher m = Pattern.compile("<(?:\\w+:)?" + name + "\\b([^>]*)/?>").matcher(xml);
        while (m.find()) l.add(m.group(1));
        return l;
    }

    private static String attr(String tag, String name) {
        Matcher m = Pattern.compile("(?:^|\\s)" + name + "\\s*=\\s*(\"([^\"]*)\"|'([^']*)')").matcher(tag);
        return m.find() ? (m.group(2) != null ? m.group(2) : m.group(3)) : null;
    }

    private static String firstText(String xml, String tag) {
        Matcher m = Pattern.compile("<" + tag + "\\b[^>]*>(.*?)</" + tag + ">", Pattern.DOTALL).matcher(xml);
        return m.find() ? text(m.group(1)) : null;
    }

    private static void navNames(String nav, String dir, Map<String, String> names) {
        Matcher toc = Pattern.compile("<nav\\b[^>]*epub:type\\s*=\\s*\"toc\"[^>]*>(.*?)</nav>", Pattern.DOTALL).matcher(nav);
        String body = toc.find() ? toc.group(1) : nav;
        Matcher a = Pattern.compile("<a\\b([^>]*)>(.*?)</a>", Pattern.DOTALL).matcher(body);
        while (a.find()) {
            String h = attr(a.group(1), "href"), t = text(a.group(2));
            if (h == null || t.isEmpty()) continue;
            String f = resolve(dir, h);
            if (!names.containsKey(f)) names.put(f, t);
        }
    }

    private static void ncxNames(String ncx, String dir, Map<String, String> names) {
        Matcher p = Pattern.compile("<navPoint\\b.*?<text>(.*?)</text>.*?<content\\b([^>]*)/?>", Pattern.DOTALL).matcher(ncx);
        while (p.find()) {
            String src = attr(p.group(2), "src"), t = text(p.group(1));
            if (src == null || t.isEmpty()) continue;
            String f = resolve(dir, src);
            if (!names.containsKey(f)) names.put(f, t);
        }
    }

    private static final Pattern BLOCK = Pattern.compile("<(/?)(p|div|h[1-6]|li|blockquote|br|tr|section|article|dt|dd|title|head|script|style)\\b[^>]*?(/?)>", Pattern.CASE_INSENSITIVE);

    /** The text of a chapter file as blocks: {"h", heading} or {"p", paragraph}, in order. */
    static List<String[]> blocks(String html) {
        List<String[]> out = new ArrayList<>();
        Matcher bodyM = Pattern.compile("<body\\b[^>]*>(.*)</body>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE).matcher(html);
        String body = bodyM.find() ? bodyM.group(1) : html;
        body = body.replaceAll("(?s)<!--.*?-->", "").replaceAll("(?is)<(script|style)\\b.*?</\\1>", "")
            // Note and page marks: a link that is only a number, a superscript, a page number.
            .replaceAll("(?is)<sup\\b[^>]*>.*?</sup>", "")
            .replaceAll("(?is)<a\\b[^>]*>\\s*[\\[(]?\\*?\\d{0,4}[a-z]?\\*?[\\])]?\\s*</a>", "")
            .replaceAll("(?is)<(span|div|a)\\b[^>]*class\\s*=\\s*\"[^\"]*(pagenum|page-number|pageno|noteref|annotation-anchor)[^\"]*\"[^>]*>.*?</\\1>", "");
        Matcher m = BLOCK.matcher(body);
        StringBuilder cur = new StringBuilder();
        boolean heading = false;
        int at = 0;
        while (m.find()) {
            cur.append(body, at, m.start());
            at = m.end();
            String tag = m.group(2).toLowerCase(java.util.Locale.ROOT);
            boolean close = !m.group(1).isEmpty();
            if (tag.equals("br")) { cur.append(' '); continue; }
            flush(out, cur, heading);
            heading = !close && tag.startsWith("h") && tag.length() == 2;
        }
        cur.append(body.substring(at));
        flush(out, cur, heading);
        return out;
    }

    private static void flush(List<String[]> out, StringBuilder cur, boolean heading) {
        String t = text(cur.toString());
        cur.setLength(0);
        if (!t.isEmpty()) out.add(new String[]{heading ? "h" : "p", t});
    }

    private static final Map<String, String> ENT = new HashMap<>();
    static {
        String[] e = {"amp", "&", "lt", "<", "gt", ">", "quot", "\"", "apos", "'", "nbsp", " ", "mdash", "\u2014", "ndash", "\u2013",
            "hellip", "\u2026", "laquo", "\u00ab", "raquo", "\u00bb", "lsquo", "\u2018", "rsquo", "\u2019", "ldquo", "\u201c", "rdquo", "\u201d",
            "bdquo", "\u201e", "shy", "", "copy", "\u00a9", "eacute", "\u00e9", "oacute", "\u00f3", "aacute", "\u00e1"};
        for (int i = 0; i < e.length; i += 2) ENT.put(e[i], e[i + 1]);
    }

    /** Markup to plain text: tags dropped, entities decoded, white space made single. */
    static String text(String html) {
        String s = html.replaceAll("(?s)<[^>]*>", "");
        StringBuilder b = new StringBuilder(s.length());
        Matcher m = Pattern.compile("&(#x?[0-9a-fA-F]+|\\w+);").matcher(s);
        int at = 0;
        while (m.find()) {
            b.append(s, at, m.start());
            String g = m.group(1);
            try {
                if (g.startsWith("#x") || g.startsWith("#X")) b.appendCodePoint(Integer.parseInt(g.substring(2), 16));
                else if (g.startsWith("#")) b.appendCodePoint(Integer.parseInt(g.substring(1)));
                else b.append(ENT.containsKey(g) ? ENT.get(g) : " ");
            } catch (RuntimeException e) { b.append(' '); }
            at = m.end();
        }
        b.append(s.substring(at));
        return b.toString().replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
    }

    /** Reads a stream to bytes, at most max, or null if there is more. */
    static byte[] readAll(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        for (int n; (n = in.read(buf)) > 0; ) { out.write(buf, 0, n); if (out.size() > max) return null; }
        return out.toByteArray();
    }
}
