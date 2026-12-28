package pl.cwnews;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A story as a script of overs between stations: a radio net ("LV-426 Net" format, see docs/STORIES.md) or a plain
 * book. Pure Java, so it runs in the tests on a PC.
 */
final class Script {
    /** One over. text is ready for Morse (prosigns as {@code <BT>}); pauseS is the silence before it; episode indexes {@link #episodes}. */
    static final class Line {
        final String speaker, to, text;
        final double pauseS;
        final int episode;
        Line(String speaker, String to, String text, double pauseS, int episode) { this.speaker = speaker; this.to = to; this.text = text; this.pauseS = pauseS; this.episode = episode; }
    }
    /** An episode: its title and the index of its first line. */
    static final class Episode {
        final String title;
        final int first;
        Episode(String title, int first) { this.title = title; this.first = first; }
    }

    String title = "";
    final List<Line> lines = new ArrayList<>();
    final List<Episode> episodes = new ArrayList<>();
    String[] calls = new String[0];
    String[] names = new String[0];

    private static final Pattern STAMPED = Pattern.compile("^\\s*[\\d.]+ min  (.+)$");
    private static final Pattern MARKER = Pattern.compile("^===\\s*EP\\s*(\\d+)\\s*(.*?)\\s*===$");
    private static final Pattern BODY = Pattern.compile("^(\\S+) -> (\\S+)\\s+(.*)$");
    private static final Pattern LEGEND = Pattern.compile("^@\\s*(\\S+)\\s*=\\s*(.+)$");
    private static final Pattern PROSIGN = Pattern.compile("<[A-Z]{2}>");
    // Chapter words in English, Polish and a few other languages (2.31.0), and a number alone on its line (XII, 12.).
    private static final Pattern HEADING = Pattern.compile("(?iu)^(CHAPTER|BOOK|PART|ACT|SCENE|SECTION|PROLOGUE|EPILOGUE|PREFACE|INTRODUCTION"
        + "|ROZDZIA[\u0141L]|CZ[\u0118E][\u015aS][\u0106C]|TOM\\s+(?:[IVXLC]+|\\d+)|KSI[\u0118E]GA|PROLOG|EPILOG|WST[\u0118E]P|POS[\u0141L]OWIE|KAPITEL|CHAPITRE|CAPITOLO|CAP[\u00cdI]TULO|GLAVA|KAPITOLA)(?=[\\s.:,;)\u2014-]|$).*");
    private static final Pattern NUMBER_ONLY = Pattern.compile("^([IVXLC]{1,7}|\\d{1,3})[.)]?$");
    private static final int MAX_WORDS = 40;

    static Script parse(String fileName, String text) {
        Script s = new Script();
        if (text == null) text = "";
        if (text.length() > 0 && text.charAt(0) == '﻿') text = text.substring(1);
        String[] raw = text.split("\r\n|\r|\n", -1);
        boolean net = false;
        for (String l : raw) {
            Matcher m = STAMPED.matcher(l);
            if (m.matches()) {
                String b = m.group(1).trim();
                if (MARKER.matcher(b).matches() || BODY.matcher(b).matches()) { net = true; break; }
            }
        }
        String base = fileName == null ? "" : fileName.replaceAll("^.*[/\\\\]", "").replaceAll("\\.[A-Za-z0-9]{1,5}$", "").replace('_', ' ').trim();
        if (net) parseNet(s, raw, base); else parseBook(s, raw, base);
        return s;
    }

    private static String clean(String body) {
        String up = body.toUpperCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(up.length() + 8);
        Matcher m = PROSIGN.matcher(up);
        int at = 0;
        while (m.find()) {
            out.append(TextNorm.forMorse(up.substring(at, m.start()))).append(' ').append(m.group()).append(' ');
            at = m.end();
        }
        out.append(TextNorm.forMorse(up.substring(at)));
        return out.toString().replaceAll("\\s+", " ").trim();
    }

    private static void parseNet(Script s, String[] raw, String base) {
        for (String l : raw) { if (l.trim().length() > 0) { s.title = l.trim(); break; } }
        if (s.title.length() == 0) s.title = base;
        Map<String, String> legend = new HashMap<>();
        List<String> order = new ArrayList<>();
        Random rnd = new Random(s.title.hashCode());
        boolean seenTitle = false, newEp = false;
        for (String l : raw) {
            String t = l.trim();
            if (t.length() == 0) continue;
            if (!seenTitle) { seenTitle = true; continue; }
            Matcher lg = LEGEND.matcher(t);
            if (lg.matches()) {
                String c = lg.group(1).toUpperCase(Locale.ROOT);
                if (!legend.containsKey(c)) { legend.put(c, lg.group(2).trim()); order.add(c); }
                continue;
            }
            Matcher st = STAMPED.matcher(l);
            if (!st.matches()) continue;
            String b = st.group(1).trim();
            Matcher mk = MARKER.matcher(b);
            if (mk.matches()) {
                String et = mk.group(2).length() > 0 ? mk.group(2) : "EP " + mk.group(1);
                s.episodes.add(new Episode(et, s.lines.size()));
                newEp = true;
                continue;
            }
            Matcher bd = BODY.matcher(b);
            if (!bd.matches()) continue;
            String txt = clean(bd.group(3));
            if (txt.length() == 0) continue;
            String from = bd.group(1).toUpperCase(Locale.ROOT), to = bd.group(2).toUpperCase(Locale.ROOT);
            if (s.episodes.isEmpty()) s.episodes.add(new Episode(s.title, 0));
            double pause = s.lines.isEmpty() ? 0 : newEp ? 10 : Math.round((1.5 + 1.5 * rnd.nextDouble()) * 10) / 10.0;
            newEp = false;
            s.lines.add(new Line(from, to, txt, pause, s.episodes.size() - 1));
            if (!legend.containsKey(from) && !order.contains(from)) order.add(from);
        }
        s.calls = order.toArray(new String[0]);
        s.names = new String[s.calls.length];
        for (int i = 0; i < s.calls.length; i++) s.names[i] = legend.containsKey(s.calls[i]) ? legend.get(s.calls[i]) : s.calls[i];
    }

    private static boolean isHeading(String p) {
        if (p.length() == 0 || p.length() > 60 || p.indexOf('\n') >= 0) return false;
        if (p.startsWith("### ") || NUMBER_ONLY.matcher(p).matches()) return true;
        if (HEADING.matcher(p).matches() && p.split("\\s+").length <= 10) return true;
        // A line in capitals inside quotes is speech or a signature ("CAROLINE BINGLEY."), not a chapter.
        if (p.matches(".*[\"\u201c\u201d\u201e\u00ab\u00bb].*")) return false;
        boolean letter = false;
        for (int i = 0; i < p.length(); i++) {
            char c = p.charAt(i);
            if (Character.isLetter(c)) { letter = true; if (Character.isLowerCase(c)) return false; }
        }
        return letter && p.split("\\s+").length <= 8 && !p.matches(".*[.!?]$");
    }

    private static void parseBook(Script s, String[] raw, String base) {
        List<String> body = new ArrayList<>();
        int start = -1, end = -1;
        String gTitle = null;
        for (int i = 0; i < raw.length; i++) {
            String t = raw[i].trim();
            // The innermost START and END: an EPUB of a Gutenberg book carries Gutenberg's marks inside ours.
            if (end < 0 && t.startsWith("*** START OF")) start = i;
            else if (start >= 0 && end < 0 && t.startsWith("*** END OF")) end = i;
            if (gTitle == null && t.startsWith("Title:") && (start < 0 || i < start + 40)) gTitle = t.substring(6).trim();
        }
        for (int i = start + 1; i < (end < 0 ? raw.length : end); i++) body.add(raw[i]);
        // paragraphs
        List<String> paras = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String l : body) {
            String t = l.trim();
            if (t.length() == 0 || t.matches("^-{3,}$")) {
                if (cur.length() > 0) { paras.add(cur.toString()); cur.setLength(0); }
                if (t.length() > 0) paras.add(t);
            }
            else { if (cur.length() > 0) cur.append(" "); cur.append(t); }
        }
        if (cur.length() > 0) paras.add(cur.toString());
        // Wolne Lektury's text files begin: author, title (one or more lines), ISBN.
        if (gTitle == null) for (int i = 1; i < Math.min(8, paras.size()); i++) {
            if (paras.get(i).startsWith("ISBN") && paras.get(0).length() < 60) { gTitle = paras.get(1).length() < 90 ? paras.get(1) : null; break; }
        }
        paras = withoutMatter(paras);
        s.title = gTitle != null && gTitle.length() > 0 ? gTitle : base.length() > 0 ? base : "";
        if (s.title.length() == 0) for (String p : paras) { s.title = p.length() > 60 ? p.substring(0, 60) : p; break; }
        String call = shortCall(s.title);
        boolean any = false;
        for (String p : paras) if (!isHeading(p) && !p.startsWith("### ") && clean(p).length() > 0) { any = true; break; }
        if (any) {
            s.calls = new String[]{call};
            s.names = new String[]{s.title.length() > 0 ? s.title : call};
        }
        Random rnd = new Random(s.title.hashCode());
        boolean newEp = false;
        for (String p : paras) {
            if (isHeading(p) || p.startsWith("### ")) {
                // A chapter mark from an EPUB ("### name") may be long; it is a chapter all the same.
                String h = p.startsWith("### ") ? p.substring(4).trim() : p;
                if (h.length() > 80) h = h.substring(0, 80);
                String name = clean(light(h)).replaceAll("[.,]+$", "");
                if (name.isEmpty()) name = h;
                // Two headings in a row (BOOK I, then THE FARM or ARGUMENT): one chapter with both names, none left empty.
                Episode last = s.episodes.isEmpty() ? null : s.episodes.get(s.episodes.size() - 1);
                if (last != null && last.first == s.lines.size()) {
                    s.episodes.remove(s.episodes.size() - 1);
                    if (!GENERIC.matcher(name).matches()) name = GENERIC.matcher(last.title).matches() ? name : last.title + " " + name;
                    else name = last.title;
                    if (name.length() > 80) name = name.substring(0, 80);
                }
                s.episodes.add(new Episode(name, s.lines.size()));
                newEp = true;
                continue;
            }
            String txt = clean(light(p));
            if (txt.length() == 0) continue;
            for (String over : cut(txt)) {
                if (!over.matches(".*[A-Z0-9].*")) continue;
                if (s.episodes.isEmpty()) s.episodes.add(new Episode(s.title, 0));
                double pause = s.lines.isEmpty() ? 0 : newEp ? 10 : Math.round((1.5 + 1.5 * rnd.nextDouble()) * 10) / 10.0;
                newEp = false;
                s.lines.add(new Line(call, "ALL", over + " <BT>", pause, s.episodes.size() - 1));
            }
        }
        mergeTiny(s);
    }

    /**
     * A book's punctuation made light for the ear (2.31.0): only . , ? are kept. Ellipses and ! become one full stop,
     * ; : and dashes a comma; quotes, brackets, apostrophes and other marks go (DON'T is DONT, CHILD-LIFE is CHILD LIFE).
     */
    static String light(String p) {
        String t = p.replace('\u2026', '.').replace("&", " and ")
            .replaceAll("(?<=\\p{L})['\u2019](?=\\p{L})", "")
            .replaceAll("(?<=\\p{L})-(?=\\p{L})", " ")
            .replaceAll("\\s*[\u2014\u2013]+\\s*|\\s+-+\\s+|--+", ", ")
            .replaceAll("[;:]", ",")
            .replaceAll("[?][?!.]*|[!][?!.]*[?][?!.]*", "?")
            .replaceAll("!+", ".")
            .replaceAll("[\"\u201c\u201d\u201e\u00ab\u00bb\u2018\u2019'()\\[\\]{}<>*_/\\\\|~#^+=@$%]", " ")
            .replaceAll("\\.{2,}", ".");
        // Tidy what is left: no space before a mark, no mark twice, no comma just before a full stop.
        t = t.replaceAll("\\s+([.,?])", "$1").replaceAll("([.,?])(?:\\s*[.,])+", "$1").replaceAll(",\\s*([.?])", "$1")
            .replaceAll("^[\\s.,]+", "").replaceAll("\\s+", " ").trim();
        return t;
    }

    /** Chapters of one or two overs (numbered stanzas, a list) join the chapter before them, so the menu stays useful. */
    private static void mergeTiny(Script s) {
        int n = s.episodes.size();
        if (n < 3) return;
        List<Episode> keep = new ArrayList<>();
        int[] map = new int[n];
        for (int i = 0; i < n; i++) {
            int end = i + 1 < n ? s.episodes.get(i + 1).first : s.lines.size();
            boolean tiny = end - s.episodes.get(i).first < 3 && i > 0 && n > 12;
            if (!tiny || keep.isEmpty()) keep.add(s.episodes.get(i));
            map[i] = keep.size() - 1;
        }
        if (keep.size() == n) return;
        s.episodes.clear(); s.episodes.addAll(keep);
        for (int i = 0; i < s.lines.size(); i++) {
            Line l = s.lines.get(i);
            s.lines.set(i, new Line(l.speaker, l.to, l.text, l.pauseS, map[l.episode]));
        }
    }

    // What a book carries that is not the story (2.31.0), so that it is not sent: notes about the e-book, licences,
    // publishers' and Wolne Lektury's notes, and tables of contents; inside paragraphs, illustration and page marks and
    // footnote numbers.
    private static final Pattern MATTER = Pattern.compile("(?iu)^(produced by|e-?text prepared by|this e-?book|this etext|updated editions|transcriber'?s? note|"
        + "end of (the )?project gutenberg|project gutenberg|copyright|all rights reserved|isbn|first published|printed in|cover( design| image)?\\b|"
        + "\\[?illustration|\\[?footnote|footnotes?:|ta lektura|wersja lektury|utw[o\u00f3]r opracowany|opracowanie redakcyjne|publikacja zrealizowana|"
        + "fundacja nowoczesna polska|wolne ?lektury|wolnych lektur|wspieraj|wesprzyj|darowizn|przeka[\u017cz] 1|pomagam|1 ?% podatku|donate|donation|wydawca|[\u017az]r[o\u00f3]d[\u0142l]o:|tekst opracowany|przypisy|ok[\u0142l]adka|wsparcie finansowe|"
        + "https?://|www\\.)");
    private static final Pattern CONTENTS = Pattern.compile("(?iu)^(table of )?contents\\.?$|^spis tre[\u015bs]ci\\.?$|^(list of )?illustrations\\.?$|^inhalt(sverzeichnis)?\\.?$|^table des mati[\u00e8e]res\\.?$");
    private static final Pattern INLINE = Pattern.compile("(?i)\\[(illustration|pg\\.? ?\\d+|page \\d+|\\d{1,3}|[a-z])\\b[^\\]]*\\]|\\{\\d+\\}|_|\\s\\*\\s");

    private static final Pattern IMPRINT = Pattern.compile("(?iu)\\b(PRESS|PRINTED|PRINTERS?|PRINTING|DRUKARNIA|WYDAWNICTWO|TYPESET)\\b");
    /** Headings that only describe the chapter after a real one. */
    private static final Pattern GENERIC = Pattern.compile("(?i)^(ARGUMENT|ARGUMENTS|SUMMARY|STRESZCZENIE|SYNOPSIS)\\.?$");
    /** Where the story begins: a chapter, book or part (or a number alone), not a preface. */
    private static final Pattern STORY = Pattern.compile("(?iu)^(### )?((CHAPTER|BOOK|PART|PROLOGUE|ROZDZIA[\u0141L]|KSI[\u0118E]GA|CZ[\u0118E][\u015aS][\u0106C]|PROLOG|KAPITEL|CHAPITRE|CAPITOLO|CAP[\u00cdI]TULO|GLAVA|KAPITOLA|TOM)(?=[\\s.:,;)\u2014-]|$)|[IVXLC]{1,7}[.)]?(\\s|$)|\\d{1,3}[.)]?(\\s|$)).*");
    /** Where the story has ended: notes, appendices, licences. */
    private static final Pattern BACK = Pattern.compile("(?iu)^(### )?(NOTES|FOOTNOTES|ENDNOTES|NOTES AND COMMENTS|APPENDIX|GLOSSARY|INDEX|PRZYPISY|ANEKS|INDEKS|S[\u0141L]OWNICZEK|THE END|KONIEC|FINIS|ENDE|FIN|THE FULL PROJECT GUTENBERG LICEN[CS]E|COLOPHON|ABOUT THIS (BOOK|E-?BOOK)|O KSI[\u0104A][\u017bZ]CE)\\.?$");
    private static final Pattern GLUED_NOTE = Pattern.compile("(?<=[a-z\u00e0-\u017f!?.,;:\u2019\u201d'\"]|[A-Za-z]{3})\\d{1,3}(?=[\\s,.;:!?]|$)");

    /** The paragraphs without the matter around the story (see MATTER): front matter, back matter, notes, licences. */
    static List<String> withoutMatter(List<String> all) {
        List<String> paras = new ArrayList<>();
        for (String p : all) {
            String q = INLINE.matcher(p).replaceAll(" ");
            q = GLUED_NOTE.matcher(q).replaceAll("").replaceAll("\\s+", " ").trim();
            if (!q.isEmpty()) paras.add(q);
        }
        int n = paras.size(), from = 0, to = n;
        // The story starts at the first chapter that is followed by some real text, if that comes in the first 40 %.
        for (int i = 0; i < n * 0.4; i++) {
            String p = paras.get(i);
            if (!(p.startsWith("### ") || isHeading(p)) || !STORY.matcher(p).matches()) continue;
            // A number alone starts the story only as the first one (1 or I), not item 8 of a list.
            String bare = p.replace("### ", "").trim();
            if (NUMBER_ONLY.matcher(bare).matches() && !bare.matches("^(1|I)[.)]?$")) continue;
            int chars = 0;
            for (int j = i + 1; j < n && j < i + 40; j++) {
                String q = paras.get(j);
                if ((q.startsWith("### ") || isHeading(q)) && !GENERIC.matcher(q.replace("### ", "")).matches()) break;
                chars += q.length();
            }
            if (chars >= 600) { from = i; break; }
        }
        // Without chapters, the short lines at the top (author, title, publisher) go.
        if (from == 0) while (from < n && from < 10 && paras.get(from).length() < 70 && !paras.get(from).startsWith("### ") && !STORY.matcher(paras.get(from)).matches() && !paras.get(from).matches(".*[.!?\u2026]$")) from++;
        if (from >= n) from = 0;
        for (int i = Math.max(from + 1, (int) (n * 0.6)); i < n; i++) {
            String p = paras.get(i);
            if (BACK.matcher(p).matches() || p.matches("^-{3,}$")) { to = i; break; }
        }
        for (int k = 0; k < 3 && to - 1 > from; k++) {
            String p = paras.get(to - 1);
            if (p.length() < 160 && IMPRINT.matcher(p).find()) to--; else break;
        }
        List<String> out = new ArrayList<>();
        boolean toc = false;
        for (int i = from; i < to; i++) {
            String p = paras.get(i);
            if (p.isEmpty()) continue;
            if (p.matches("^[*\\s.\u00b7-]+$")) continue;
            if (CONTENTS.matcher(p).matches()) { toc = true; continue; }
            // A table of contents: short entries, until the first real paragraph.
            if (toc) { if (p.length() < 90 && !p.matches(".*[.!?\u2026\"\u201d]$") || p.matches(".*\\s\\d{1,4}$")) continue; toc = false; }
            if (MATTER.matcher(p).find() && p.length() < 400) continue;
            out.add(p);
        }
        return out;
    }

    private static String shortCall(String title) {
        Matcher m = Pattern.compile("[A-Z0-9]+").matcher(TextNorm.forMorse(title));
        String c = "";
        while (m.find()) { if (!m.group().equals("THE") && !m.group().equals("A") && !m.group().equals("AN")) { c = m.group(); break; } }
        if (c.length() > 6) c = c.substring(0, 6);
        return c.length() == 0 ? "BOOK" : c;
    }

    /** Cuts a paragraph into overs of at most about MAX_WORDS words, at sentence ends. */
    private static final Pattern ABBR = Pattern.compile("(MR|MRS|MS|DR|ST|PROF|REV|GEN|CAPT|COL|LT|SGT|MT|JR|SR|NO|VOL|FIG|P|PP|NP|TZN|TJ|UL|KS|WG|PW|[A-Z])");
    private static List<String> cut(String txt) {
        List<String> sentences = new ArrayList<>();
        // A sentence ends at . ? ! (with its closing quotes and brackets) before a space, but not after MR. DR. ST. and the like.
        Matcher m = Pattern.compile("[.?!]+[\"')\\]]*(?=\\s|$)").matcher(txt);
        int from = 0;
        while (m.find()) {
            String before = txt.substring(from, m.start());
            String last = before.replaceAll("^.*[\\s\"'(]", "");
            if (txt.charAt(m.start()) == '.' && m.end() - m.start() == 1 && ABBR.matcher(last).matches()) continue;
            String t = txt.substring(from, m.end()).trim();
            if (t.length() > 0) sentences.add(t);
            from = m.end();
        }
        if (from < txt.length() && txt.substring(from).trim().length() > 0) sentences.add(txt.substring(from).trim());
        List<String> overs = new ArrayList<>();
        StringBuilder o = new StringBuilder();
        int words = 0;
        for (String sen : sentences) {
            String[] w = sen.split(" ");
            if (w.length > MAX_WORDS) {
                if (words > 0) { overs.add(o.toString()); o.setLength(0); words = 0; }
                for (int i = 0; i < w.length; i += MAX_WORDS) {
                    StringBuilder part = new StringBuilder();
                    for (int j = i; j < Math.min(w.length, i + MAX_WORDS); j++) { if (part.length() > 0) part.append(' '); part.append(w[j]); }
                    overs.add(part.toString());
                }
                continue;
            }
            if (words > 0 && words + w.length > MAX_WORDS) { overs.add(o.toString()); o.setLength(0); words = 0; }
            if (o.length() > 0) o.append(' ');
            o.append(sen);
            words += w.length;
        }
        if (words > 0) overs.add(o.toString());
        return overs;
    }

    /**
     * Pitch offsets in Hz from the story frequency, one per call (parallel to {@link #calls}). Six slots, {@link #SLOTS}.
     * Calls are placed in order of how much they talk; each takes the slot that keeps it {@link #APART} Hz or more from
     * the partners it talks to most (then the farthest, then the least used). The result is then improved by a seeded
     * search so the least talk is left between calls closer than that. Three mutual partners fit (-75, -15, 45).
     */
    /** Pitch slots in Hz from the story frequency, 30 Hz apart (the ear tells 20 Hz apart; this only has to tell stations apart), and the least gap kept between partners. */
    static final int[] SLOTS = {-75, -45, -15, 15, 45, 75};
    static final int APART = 60;

    private static long cost(int[][] w, int[] slot, int[] slots) {
        long c = 0;
        for (int a = 0; a < slot.length; a++)
            for (int b = a + 1; b < slot.length; b++)
                if (w[a][b] > 0 && Math.abs(slots[slot[a]] - slots[slot[b]]) < APART) c += w[a][b];
        return c;
    }

    static int[] offsetsHz(Script s) {
        final int[] slots = SLOTS;
        int n = s.calls.length;
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < n; i++) idx.put(s.calls[i], i);
        int[] talk = new int[n];
        int[][] w = new int[n][n];
        for (Line l : s.lines) {
            Integer a = idx.get(l.speaker), b = idx.get(l.to);
            if (a == null) continue;
            talk[a]++;
            if (b != null && !b.equals(a)) { w[a][b]++; w[b][a]++; }
        }
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        final int[] tk = talk;
        java.util.Arrays.sort(order, new java.util.Comparator<Integer>() {
            public int compare(Integer x, Integer y) { return tk[x] != tk[y] ? tk[y] - tk[x] : x - y; }
        });
        int[] slot = new int[n];
        java.util.Arrays.fill(slot, -1);
        int[] used = new int[slots.length];
        for (int c : order) {
            int best = 0;
            long bc = Long.MAX_VALUE, bd = -1;
            int bu = Integer.MAX_VALUE;
            for (int k = 0; k < slots.length; k++) {
                long conflict = 0, dist = 0;
                for (int p = 0; p < n; p++) {
                    if (slot[p] < 0 || w[c][p] == 0) continue;
                    int d = Math.abs(slots[k] - slots[slot[p]]);
                    if (d < APART) conflict += w[c][p];
                    dist += (long) w[c][p] * d;
                }
                if (conflict < bc || (conflict == bc && (dist > bd || (dist == bd && used[k] < bu)))) { best = k; bc = conflict; bd = dist; bu = used[k]; }
            }
            slot[c] = best;
            used[best]++;
        }
        // Improve it: hill climbing from the greedy result and from seeded random starts, keeping the least talk between
        // calls closer than 100 Hz. Deterministic, as the seed is the title.
        int[] bestSlot = slot.clone();
        long bestCost = cost(w, slot, slots);
        Random rnd = new Random(s.title.hashCode());
        for (int start = 0; start < 60 && n > 1; start++) {
            int[] t = bestSlot.clone();
            if (start > 0) for (int i = 0; i < n; i++) t[i] = rnd.nextInt(slots.length);
            for (int pass = 0; pass < 20; pass++) {
                boolean moved = false;
                for (int c = 0; c < n; c++) {
                    int keep = t[c];
                    long bc = cost(w, t, slots);
                    for (int k = 0; k < slots.length; k++) {
                        if (k == keep) continue;
                        t[c] = k;
                        long cf = cost(w, t, slots);
                        if (cf < bc) { bc = cf; keep = k; moved = true; }
                    }
                    t[c] = keep;
                }
                if (!moved) break;
            }
            long c = cost(w, t, slots);
            if (c < bestCost) { bestCost = c; bestSlot = t; }
        }
        slot = bestSlot;
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = slots[slot[i]];
        return out;
    }

    /** A safe name for an added file in the app's own folder: letters, digits, space, dot, dash and underscore, ending in .txt. */
    static String fileName(String display) {
        String n = display == null ? "" : display.replaceAll("^.*[/\\\\]", "").replaceAll("\\.[A-Za-z0-9]{1,5}$", "");
        n = n.replaceAll("[^A-Za-z0-9 ._-]", "_").replaceAll("\\.{2,}", ".").replaceAll("^[ .]+|[ .]+$", "");
        if (n.length() > 60) n = n.substring(0, 60).trim();
        return (n.isEmpty() ? "story" : n) + ".txt";
    }

    /** Whether a story id is one this app can open: asset:NAME or file:NAME with a plain name, no folders. */
    static boolean validId(String id) {
        if (id == null) return false;
        String n = id.startsWith("asset:") ? id.substring(6) : id.startsWith("file:") ? id.substring(5) : null;
        return n != null && !n.isEmpty() && !n.contains("/") && !n.contains("\\") && !n.equals(".") && !n.equals("..");
    }

    /** This story for the Settings menu and the Episode menu: {"id","title","added","total","episodes":[{"t","first"}]}. */
    String json(String id) {
        StringBuilder b = new StringBuilder("{\"id\":").append(quote(id)).append(",\"title\":").append(quote(title))
            .append(",\"added\":").append(id.startsWith("file:")).append(",\"total\":").append(lines.size()).append(",\"episodes\":[");
        for (int i = 0; i < episodes.size(); i++) {
            if (i > 0) b.append(',');
            b.append("{\"t\":").append(quote(episodes.get(i).title)).append(",\"first\":").append(episodes.get(i).first).append('}');
        }
        return b.append("]}").toString();
    }

    static String quote(String t) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < ' ') b.append(' ');
            else b.append(c);
        }
        return b.append('"').toString();
    }
}
