package com.yize.ardenai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Original lightweight Markdown parser (v3.0). Pure Java, no Android deps,
 * so it is unit-testable on a plain JVM. MainActivity turns blocks into
 * Views/Spannables; this class only decides structure.
 */
public final class MarkdownCore {
    private MarkdownCore() {}

    public static final class Block {
        public final String type; // heading/paragraph/list/quote/code/table/hr
        public final int level;   // heading level, else 0
        public final String text; // body (code body / paragraph / quote / list item)
        public final String lang; // code language label, else ""
        public final boolean ordered;
        public final List<String[]> rows; // table rows (first = header), else null

        Block(String type, int level, String text, String lang, boolean ordered,
              List<String[]> rows) {
            this.type = type; this.level = level; this.text = text;
            this.lang = lang == null ? "" : lang; this.ordered = ordered;
            this.rows = rows;
        }
    }

    public static final class Inline {
        public final String type; // text/bold/italic/bolditalic/code/link
        public final String text;
        public final String url;
        Inline(String type, String text, String url) {
            this.type = type; this.text = text; this.url = url == null ? "" : url;
        }
    }

    public static final class Token {
        public final String type; // keyword/string/number/comment/plain
        public final int start;
        public final int end;
        Token(String type, int start, int end) {
            this.type = type; this.start = start; this.end = end;
        }
    }

    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s+(.*)$");
    private static final Pattern UL = Pattern.compile("^\\s*[-*+]\\s+(.*)$");
    private static final Pattern OL = Pattern.compile("^\\s*(\\d+)[.)]\\s+(.*)$");
    private static final Pattern TABLE_SEP =
            Pattern.compile("^\\|?[\\s:|-]+\\|?$");

    public static List<Block> parse(String md) {
        List<Block> out = new ArrayList<>();
        if (md == null) return out;
        String[] lines = md.replace("\r\n", "\n").split("\n", -1);
        int i = 0;
        while (i < lines.length) {
            String line = lines[i];
            String trim = line.trim();
            if (trim.isEmpty()) { i++; continue; }
            if (trim.startsWith("```")) {
                String lang = trim.substring(3).trim();
                StringBuilder code = new StringBuilder();
                i++;
                while (i < lines.length && !lines[i].trim().startsWith("```")) {
                    if (code.length() > 0) code.append("\n");
                    code.append(lines[i]);
                    i++;
                }
                if (i < lines.length) i++; // closing fence
                out.add(new Block("code", 0, code.toString(), lang, false, null));
                continue;
            }
            Matcher h = HEADING.matcher(trim);
            if (h.matches()) {
                out.add(new Block("heading", h.group(1).length(), h.group(2).trim(),
                        "", false, null));
                i++; continue;
            }
            if (trim.matches("^(-{3,}|\\*{3,}|_{3,})$")) {
                out.add(new Block("hr", 0, "", "", false, null));
                i++; continue;
            }
            // Table: header row + separator row + body rows
            if (trim.contains("|") && i + 1 < lines.length
                    && TABLE_SEP.matcher(lines[i + 1].trim()).matches()
                    && lines[i + 1].contains("-")) {
                List<String[]> rows = new ArrayList<>();
                rows.add(splitRow(trim));
                i += 2;
                while (i < lines.length && lines[i].trim().contains("|")
                        && !lines[i].trim().isEmpty()) {
                    rows.add(splitRow(lines[i].trim()));
                    i++;
                }
                out.add(new Block("table", 0, "", "", false, rows));
                continue;
            }
            if (trim.startsWith(">")) {
                StringBuilder q = new StringBuilder();
                while (i < lines.length && lines[i].trim().startsWith(">")) {
                    if (q.length() > 0) q.append("\n");
                    q.append(lines[i].trim().replaceFirst("^>\\s?", ""));
                    i++;
                }
                out.add(new Block("quote", 0, q.toString(), "", false, null));
                continue;
            }
            Matcher ul = UL.matcher(line);
            Matcher ol = OL.matcher(line);
            if (ul.matches() || ol.matches()) {
                boolean ordered = ol.matches();
                StringBuilder items = new StringBuilder();
                while (i < lines.length) {
                    Matcher u = UL.matcher(lines[i]);
                    Matcher o = OL.matcher(lines[i]);
                    if (ordered && o.matches()) {
                        if (items.length() > 0) items.append("\n");
                        items.append(o.group(2).trim());
                    } else if (!ordered && u.matches()) {
                        if (items.length() > 0) items.append("\n");
                        items.append(u.group(1).trim());
                    } else break;
                    i++;
                }
                out.add(new Block("list", 0, items.toString(), "", ordered, null));
                continue;
            }
            StringBuilder p = new StringBuilder(trim);
            i++;
            while (i < lines.length) {
                String t = lines[i].trim();
                if (t.isEmpty() || t.startsWith("```") || t.startsWith(">")
                        || HEADING.matcher(t).matches()
                        || UL.matcher(lines[i]).matches()
                        || OL.matcher(lines[i]).matches()) break;
                p.append("\n").append(t);
                i++;
            }
            out.add(new Block("paragraph", 0, p.toString(), "", false, null));
        }
        return out;
    }

    static String[] splitRow(String row) {
        String r = row.trim();
        if (r.startsWith("|")) r = r.substring(1);
        if (r.endsWith("|")) r = r.substring(0, r.length() - 1);
        String[] cells = r.split("\\|", -1);
        for (int k = 0; k < cells.length; k++) cells[k] = cells[k].trim();
        return cells;
    }

    private static final Pattern INLINE = Pattern.compile(
            "\\*\\*\\*(.+?)\\*\\*\\*"
                    + "|\\*\\*(.+?)\\*\\*"
                    + "|(?<!\\*)\\*([^\\*]+?)\\*(?!\\*)"
                    + "|_([^_]+?)_"
                    + "|`([^`]+?)`"
                    + "|\\[([^\\]]+?)\\]\\((https?://[^\\s)]+)\\)"
                    + "|(https?://[^\\s<>\\)\\]]+)");

    public static List<Inline> parseInline(String text) {
        List<Inline> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        Matcher m = INLINE.matcher(text);
        int last = 0;
        while (m.find()) {
            if (m.start() > last) {
                out.add(new Inline("text", text.substring(last, m.start()), ""));
            }
            if (m.group(1) != null) out.add(new Inline("bolditalic", m.group(1), ""));
            else if (m.group(2) != null) out.add(new Inline("bold", m.group(2), ""));
            else if (m.group(3) != null) out.add(new Inline("italic", m.group(3), ""));
            else if (m.group(4) != null) out.add(new Inline("italic", m.group(4), ""));
            else if (m.group(5) != null) out.add(new Inline("code", m.group(5), ""));
            else if (m.group(6) != null) out.add(new Inline("link", m.group(6), m.group(7)));
            else if (m.group(8) != null) out.add(new Inline("link", m.group(8), m.group(8)));
            last = m.end();
        }
        if (last < text.length()) out.add(new Inline("text", text.substring(last), ""));
        return out;
    }

    // -------------------------------------------------- code highlighting
    private static final Set<String> KEYWORDS = new HashSet<>(Arrays.asList(
            "public", "private", "protected", "static", "final", "class", "interface",
            "extends", "implements", "void", "int", "long", "double", "float", "boolean",
            "char", "byte", "short", "new", "return", "if", "else", "for", "while", "do",
            "switch", "case", "break", "continue", "try", "catch", "finally", "throw",
            "throws", "import", "package", "this", "super", "null", "true", "false",
            "def", "function", "var", "let", "const", "async", "await", "yield", "lambda",
            "None", "True", "False", "print", "len", "range", "self", "in", "is", "not",
            "and", "or", "from", "as", "with", "pass", "raise", "global", "typeof",
            "instanceof", "delete", "of", "enum", "struct", "fn", "mut", "impl", "match",
            "SELECT", "FROM", "WHERE", "INSERT", "UPDATE", "DELETE", "CREATE", "TABLE",
            "JOIN", "GROUP", "ORDER", "BY", "LIMIT"));

    /** Original lightweight tokenizer: comments, strings, numbers, keywords. */
    public static List<Token> highlight(String code) {
        List<Token> out = new ArrayList<>();
        if (code == null || code.isEmpty()) return out;
        int n = code.length();
        int i = 0;
        while (i < n) {
            char c = code.charAt(i);
            // line comments // and # (but not ## markdown inside code is fine)
            if ((c == '/' && i + 1 < n && code.charAt(i + 1) == '/')
                    || c == '#') {
                int j = code.indexOf('\n', i);
                if (j < 0) j = n;
                out.add(new Token("comment", i, j));
                i = j; continue;
            }
            if (c == '/' && i + 1 < n && code.charAt(i + 1) == '*') {
                int j = code.indexOf("*/", i + 2);
                j = j < 0 ? n : j + 2;
                out.add(new Token("comment", i, j));
                i = j; continue;
            }
            if (c == '"' || c == '\'' || c == '`') {
                int j = i + 1;
                while (j < n) {
                    char d = code.charAt(j);
                    if (d == '\\') { j += 2; continue; }
                    if (d == c) { j++; break; }
                    if (d == '\n' && c != '`') break;
                    j++;
                }
                out.add(new Token("string", i, Math.min(j, n)));
                i = Math.min(j, n); continue;
            }
            if (Character.isDigit(c)) {
                int j = i;
                while (j < n && (Character.isDigit(code.charAt(j))
                        || code.charAt(j) == '.' || code.charAt(j) == '_')) j++;
                out.add(new Token("number", i, j));
                i = j; continue;
            }
            if (Character.isLetter(c) || c == '_' || c == '$') {
                int j = i;
                while (j < n && (Character.isLetterOrDigit(code.charAt(j))
                        || code.charAt(j) == '_' || code.charAt(j) == '$')) j++;
                if (KEYWORDS.contains(code.substring(i, j))) {
                    out.add(new Token("keyword", i, j));
                }
                i = j; continue;
            }
            i++;
        }
        return out;
    }

    /** Extract all fenced code blocks (for one-tap copy). */
    public static String extractCode(String md) {
        StringBuilder sb = new StringBuilder();
        for (Block b : parse(md)) {
            if ("code".equals(b.type)) {
                if (sb.length() > 0) sb.append("\n\n");
                sb.append(b.text);
            }
        }
        return sb.length() == 0 ? (md == null ? "" : md) : sb.toString();
    }
}
