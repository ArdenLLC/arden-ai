package com.yize.ardenai;

import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Original file-import logic (v3.0): classify attachments, summarize
 * text/CSV/JSON locally, and make a basic, honest attempt at PDF text
 * (uncompressed text-showing operators only; scanned/compressed PDFs
 * return "" so the UI can say so instead of pretending).
 * Pure Java, JVM-testable.
 */
public final class FileCore {
    private FileCore() {}

    public static final int MAX_TEXT_CHARS = 20000;

    /** kind: image/text/csv/json/pdf/other */
    public static String kindOf(String name, String mime) {
        String n = name == null ? "" : name.toLowerCase(java.util.Locale.US);
        String m = mime == null ? "" : mime.toLowerCase(java.util.Locale.US);
        if (m.startsWith("image/") || n.matches(".*\\.(png|jpe?g|gif|webp|bmp)$")) return "image";
        if (m.equals("application/pdf") || n.endsWith(".pdf")) return "pdf";
        if (n.endsWith(".csv") || m.equals("text/csv")) return "csv";
        if (n.endsWith(".json") || m.equals("application/json")) return "json";
        if (m.startsWith("text/") || n.matches(".*\\.(txt|md|markdown|log|xml|html?|java|py|js|ts|c|cpp|h|kt|swift|sh|yml|yaml|ini)$")) {
            return "text";
        }
        return "other";
    }

    /** Short local summary shown before/with the analysis prompt. */
    public static String summarize(String name, String kind, String content) {
        String c = content == null ? "" : content;
        int lines = c.isEmpty() ? 0 : c.split("\n").length;
        StringBuilder sb = new StringBuilder();
        sb.append("文件「").append(name == null ? "未命名" : name).append("」");
        switch (kind == null ? "" : kind) {
            case "csv": {
                String[] rows = c.split("\n");
                int cols = rows.length > 0 ? rows[0].split(",", -1).length : 0;
                sb.append("：CSV 表格，共 ").append(lines).append(" 行、约 ")
                        .append(cols).append(" 列");
                if (rows.length > 0) sb.append("，表头：").append(rows[0].trim());
                break;
            }
            case "json":
                sb.append("：JSON 数据，").append(c.length()).append(" 字符");
                break;
            case "pdf":
                sb.append(c.trim().isEmpty()
                        ? "：PDF，未能提取到文本（可能是扫描件或压缩流）"
                        : "：PDF，已提取文本约 " + c.length() + " 字符");
                break;
            default:
                sb.append("：文本，").append(lines).append(" 行、")
                        .append(c.length()).append(" 字符");
        }
        if (c.length() >= MAX_TEXT_CHARS) sb.append("（内容较长，已截取前部分分析）");
        return sb.append("。").toString();
    }

    public static String truncate(String content) {
        if (content == null) return "";
        return content.length() <= MAX_TEXT_CHARS
                ? content : content.substring(0, MAX_TEXT_CHARS);
    }

    /**
     * Basic PDF text attempt: collect literal strings shown by Tj/TJ
     * operators in uncompressed streams. Returns "" when nothing
     * readable is found (caller must say so honestly).
     */
    public static String extractPdfText(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return "";
        String raw = new String(bytes, StandardCharsets.ISO_8859_1);
        if (!raw.startsWith("%PDF")) return "";
        StringBuilder out = new StringBuilder();
        Pattern tj = Pattern.compile("\\((?:\\\\.|[^\\\\()])*\\)\\s*Tj");
        Matcher m = tj.matcher(raw);
        while (m.find() && out.length() < MAX_TEXT_CHARS) {
            String s = unescapePdf(m.group());
            if (!s.trim().isEmpty()) out.append(s).append("\n");
        }
        if (out.length() == 0) {
            Pattern tjArr = Pattern.compile("\\[((?:\\((?:\\\\.|[^\\\\()])*\\)|[^\\]])*)\\]\\s*TJ");
            Matcher m2 = tjArr.matcher(raw);
            Pattern lit = Pattern.compile("\\((?:\\\\.|[^\\\\()])*\\)");
            while (m2.find() && out.length() < MAX_TEXT_CHARS) {
                Matcher lm = lit.matcher(m2.group(1));
                StringBuilder line = new StringBuilder();
                while (lm.find()) line.append(unescapePdf(lm.group()));
                if (line.toString().trim().length() > 0) out.append(line).append("\n");
            }
        }
        String text = out.toString().trim();
        // Heuristic: mostly-printable text only; binary noise => honest "".
        if (text.isEmpty()) return "";
        int printable = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch >= 32 && ch != 127) printable++;
        }
        return printable * 10 >= text.length() * 8 ? text : "";
    }

    static String unescapePdf(String literalWithParens) {
        String s = literalWithParens;
        int open = s.indexOf('(');
        int close = s.lastIndexOf(')');
        if (open >= 0 && close > open) s = s.substring(open + 1, close);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char e = s.charAt(++i);
                switch (e) {
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case '(': sb.append('('); break;
                    case ')': sb.append(')'); break;
                    case '\\': sb.append('\\'); break;
                    default: sb.append(e); break;
                }
            } else sb.append(c);
        }
        return sb.toString();
    }
}
