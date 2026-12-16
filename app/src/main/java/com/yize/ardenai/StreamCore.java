package com.yize.ardenai;

import java.util.ArrayList;
import java.util.List;

/**
 * Original SSE streaming helpers (v3.0). Pure Java: parse one
 * OpenAI-compatible server-sent-event line into its text delta, and
 * chunk a finished reply for simulated on-device streaming.
 */
public final class StreamCore {
    private StreamCore() {}

    public static boolean isDone(String line) {
        return line != null && line.trim().equals("data: [DONE]");
    }

    /**
     * Return the delta text of an SSE line, or null when the line carries
     * no text (keep-alive, role-only chunk, [DONE], non-data line).
     * Handles both delta.content (streaming) and message.content.
     */
    public static String parseSseDelta(String line) {
        if (line == null) return null;
        String t = line.trim();
        if (!t.startsWith("data:")) return null;
        String json = t.substring(5).trim();
        if (json.isEmpty() || "[DONE]".equals(json)) return null;
        int delta = json.indexOf("\"delta\"");
        int searchFrom = delta >= 0 ? delta : 0;
        String content = extractJsonString(json, "\"content\"", searchFrom);
        if (content == null && delta >= 0) {
            content = extractJsonString(json, "\"content\"", 0);
        }
        return content;
    }

    /** Extract and unescape the JSON string value after key, from offset. */
    static String extractJsonString(String json, String key, int from) {
        int k = json.indexOf(key, Math.max(0, from));
        if (k < 0) return null;
        int colon = json.indexOf(':', k + key.length());
        if (colon < 0) return null;
        int i = colon + 1;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
        if (i >= json.length() || json.charAt(i) != '"') return null; // null/number
        StringBuilder sb = new StringBuilder();
        i++;
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c == '"') return sb.toString();
            if (c == '\\' && i + 1 < json.length()) {
                char e = json.charAt(i + 1);
                switch (e) {
                    case 'n': sb.append('\n'); i += 2; break;
                    case 't': sb.append('\t'); i += 2; break;
                    case 'r': sb.append('\r'); i += 2; break;
                    case 'b': sb.append('\b'); i += 2; break;
                    case 'f': sb.append('\f'); i += 2; break;
                    case '/': sb.append('/'); i += 2; break;
                    case '\\': sb.append('\\'); i += 2; break;
                    case '"': sb.append('"'); i += 2; break;
                    case 'u':
                        if (i + 5 < json.length()) {
                            try {
                                sb.append((char) Integer.parseInt(
                                        json.substring(i + 2, i + 6), 16));
                            } catch (Exception ignored) { }
                            i += 6;
                        } else i += 2;
                        break;
                    default: sb.append(e); i += 2; break;
                }
            } else {
                sb.append(c);
                i++;
            }
        }
        return sb.toString();
    }

    /** Split text into small chunks for simulated streaming display. */
    public static List<String> chunkText(String text, int maxChunk) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        int size = Math.max(1, maxChunk);
        int i = 0;
        while (i < text.length()) {
            int end = Math.min(text.length(), i + size);
            // Prefer breaking at a newline/space near the end of the chunk.
            if (end < text.length()) {
                int br = Math.max(text.lastIndexOf('\n', end - 1),
                        text.lastIndexOf(' ', end - 1));
                if (br > i + size / 2) end = br + 1;
            }
            out.add(text.substring(i, end));
            i = end;
        }
        return out;
    }
}
