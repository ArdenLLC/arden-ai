package com.yize.ardenai;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Arden AI v4 history package (import/export), pure Java, no Android deps.
 *
 * Envelope (shared with the web version):
 * {format:"arden-ai-history", version:4, exportedAt, appVersion:"4.1.2",
 *  aiGenerated:true, scope:"all"|"single", checksum, notice,
 *  data:{conversations, memory, settings, favorites}}
 * checksum is SHA-256 hex of the canonical JSON (sorted keys) of data.
 * API keys / tokens / passwords are never exported: sensitive keys are
 * stripped recursively and key-shaped string values are redacted.
 * Imported content is moderation-scanned: any message (or memory /
 * favorite / setting text) hitting the red line is replaced with the
 * unified refusal (or dropped) and counted in Stats.blocked.
 */
public final class HistoryCore {
    private HistoryCore() {}

    public static final String FORMAT = "arden-ai-history";
    public static final int VERSION = 4;
    public static final String APP_VERSION = "4.1.2";
    public static final String NOTICE =
            "AI生成内容标识：本历史包中的 Arden 回复为 AI 生成内容，仅供参考，请自行核实。"
            + "隐私提醒：历史包包含你的对话、记忆与收藏，请妥善保管，不要随意分享；"
            + "包内不包含 API Key。备案等手续齐备前，Arden AI 仅供个人测试使用。";
    public static final int MAX_CONVERSATIONS = 5000;
    public static final int MAX_MESSAGES = 200000;
    public static final int MAX_TEXT_CHARS = 200000;

    public static final class Stats {
        public int conversations, messages, memory, favorites, settingsKeys;
        public int blocked;       // entries replaced/dropped by moderation scan
        public int redacted;      // suspected keys redacted
        public int duplicates;    // skipped identical ids (merge preview/result)
        public int conflicts;     // same id, different content -> kept under new id
        public int added;         // conversations actually added (merge)
        public boolean single;
        public String exportedAt = "";
        public String appVersion = "";
    }

    public static final class Package {
        public Map<String, Object> data;   // normalized + sanitized
        public Stats stats = new Stats();
    }

    // ------------------------------------------------------------ build
    /** Build an export envelope JSON string from normalized-ish data. */
    public static String build(Map<String, Object> data, boolean single,
                               String exportedAtIso) {
        Package p = sanitize(data);
        Map<String, Object> env = new LinkedHashMap<>();
        env.put("format", FORMAT);
        env.put("version", (long) VERSION);
        env.put("exportedAt", exportedAtIso == null ? "" : exportedAtIso);
        env.put("appVersion", APP_VERSION);
        env.put("aiGenerated", Boolean.TRUE);
        env.put("scope", single ? "single" : "all");
        env.put("notice", NOTICE);
        env.put("checksum", checksum(p.data));
        env.put("data", p.data);
        return writeJson(env, true);
    }

    public static String checksum(Map<String, Object> data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(writeJson(data, false).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------ parse
    /** Parse + validate + sanitize an imported package. Throws on bad files. */
    public static Package parse(String json) {
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("文件为空");
        }
        Object root = new Parser(json).parseAll();
        if (!(root instanceof Map)) throw new IllegalArgumentException("不是历史包 JSON");
        @SuppressWarnings("unchecked")
        Map<String, Object> env = (Map<String, Object>) root;
        if (!FORMAT.equals(str(env.get("format")))) {
            throw new IllegalArgumentException("format 不是 arden-ai-history");
        }
        long version = num(env.get("version"), -1);
        if (version < 1 || version > VERSION) {
            throw new IllegalArgumentException("不支持的历史包版本：" + version);
        }
        if (!(env.get("data") instanceof Map)) {
            throw new IllegalArgumentException("历史包缺少 data");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> rawData = (Map<String, Object>) env.get("data");
        // Verify checksum against the data exactly as received (canonical form),
        // before any sanitizing, so tampered/corrupt files are rejected.
        String given = str(env.get("checksum"));
        if (given.isEmpty()) throw new IllegalArgumentException("历史包缺少 checksum");
        if (!given.equalsIgnoreCase(checksum(rawData))) {
            throw new IllegalArgumentException("checksum 校验失败，文件可能已损坏或被修改");
        }
        Package p = sanitize(rawData);
        p.stats.single = "single".equals(str(env.get("scope")))
                || p.stats.conversations <= 1 && env.get("scope") == null
                        && rawData.get("memory") == null;
        p.stats.exportedAt = str(env.get("exportedAt"));
        p.stats.appVersion = str(env.get("appVersion"));
        return p;
    }

    // ------------------------------------------------------------ sanitize
    /** Normalize structure, strip secrets, moderation-scan text. */
    public static Package sanitize(Map<String, Object> data) {
        if (data == null) throw new IllegalArgumentException("data 为空");
        Package p = new Package();
        Map<String, Object> out = new LinkedHashMap<>();

        List<Object> convs = new ArrayList<>();
        Object rawConvs = data.get("conversations");
        if (rawConvs != null && !(rawConvs instanceof List)) {
            throw new IllegalArgumentException("conversations 格式不对");
        }
        List<?> convList = rawConvs == null ? new ArrayList<>() : (List<?>) rawConvs;
        if (convList.size() > MAX_CONVERSATIONS) {
            throw new IllegalArgumentException("对话数量超过上限");
        }
        int msgTotal = 0;
        for (int i = 0; i < convList.size(); i++) {
            if (!(convList.get(i) instanceof Map)) {
                throw new IllegalArgumentException("conversations[" + i + "] 格式不对");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> c = (Map<String, Object>) deepCopy(convList.get(i));
            stripSecrets(c, p.stats);
            // v4.1.1 历史包导出/导入剥离附件 base64 原图（只留文件名等元信息）
            stripAttachmentData(c);
            Object rawMsgs = c.get("messages");
            if (rawMsgs != null && !(rawMsgs instanceof List)) {
                throw new IllegalArgumentException("messages 格式不对");
            }
            List<Object> msgs = new ArrayList<>();
            List<?> msgList = rawMsgs == null ? new ArrayList<>() : (List<?>) rawMsgs;
            msgTotal += msgList.size();
            if (msgTotal > MAX_MESSAGES) {
                throw new IllegalArgumentException("消息数量超过上限");
            }
            for (int j = 0; j < msgList.size(); j++) {
                if (!(msgList.get(j) instanceof Map)) {
                    throw new IllegalArgumentException("messages[" + j + "] 格式不对");
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> m = (Map<String, Object>) msgList.get(j);
                Object content = m.get("c");
                if (content == null) content = m.get("content");
                if (content != null && !(content instanceof String)) {
                    throw new IllegalArgumentException("消息内容格式不对");
                }
                String text = content == null ? "" : (String) content;
                if (text.length() > MAX_TEXT_CHARS) {
                    text = text.substring(0, MAX_TEXT_CHARS);
                }
                String role = str(m.get("r"));
                if (role.isEmpty()) role = str(m.get("role"));
                if (!"user".equals(role) && !"assistant".equals(role)) {
                    role = "assistant";
                }
                // Import moderation: red-line messages become the unified refusal.
                if (Moderation.check(text, Moderation.LEVEL_STRICT, null, true) != null) {
                    text = Texts.REFUSAL;
                    m.remove("chart");
                    m.remove("img");
                    p.stats.blocked++;
                }
                m.put("r", role);
                m.put("c", redactKeys(text, p.stats));
                m.remove("content");
                m.remove("role");
                if (str(m.get("id")).isEmpty()) {
                    m.put("id", "m-" + shortHash(role + "|" + text + "|" + j));
                }
                msgs.add(m);
            }
            c.put("messages", msgs);
            String title = str(c.get("title"));
            if (title.isEmpty()) title = "对话";
            if (Moderation.check(title, Moderation.LEVEL_STRICT, null, true) != null) {
                title = "已拦截的对话";
                p.stats.blocked++;
            }
            c.put("title", redactKeys(title, p.stats));
            if (str(c.get("id")).isEmpty()) {
                String first = msgs.isEmpty() ? ""
                        : str(((Map<?, ?>) msgs.get(0)).get("c"));
                c.put("id", "c-" + shortHash(title + "|" + first + "|" + i));
            }
            convs.add(c);
            p.stats.messages += msgs.size();
        }
        out.put("conversations", convs);
        p.stats.conversations = convs.size();

        // memory: list of {id,cat,text,ts}
        List<Object> mem = new ArrayList<>();
        Object rawMem = data.get("memory");
        if (rawMem != null && !(rawMem instanceof List)) {
            throw new IllegalArgumentException("memory 格式不对");
        }
        if (rawMem instanceof List) {
            for (Object o : (List<?>) rawMem) {
                if (!(o instanceof Map)) continue;
                @SuppressWarnings("unchecked")
                Map<String, Object> e = (Map<String, Object>) deepCopy(o);
                stripSecrets(e, p.stats);
                String text = str(e.get("text"));
                if (text.isEmpty()) continue;
                if (Moderation.check(text, Moderation.LEVEL_STRICT, null, true) != null) {
                    p.stats.blocked++;
                    continue;
                }
                e.put("text", redactKeys(text, p.stats));
                if (e.get("id") == null) e.put("id", "mem-" + shortHash(text));
                mem.add(e);
            }
        }
        out.put("memory", mem);
        p.stats.memory = mem.size();

        // settings: flat map; secret/safety keys stripped by caller allowlist too
        Map<String, Object> settings = new LinkedHashMap<>();
        Object rawSettings = data.get("settings");
        if (rawSettings != null && !(rawSettings instanceof Map)) {
            throw new IllegalArgumentException("settings 格式不对");
        }
        if (rawSettings instanceof Map) {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) rawSettings).entrySet()) {
                String k = String.valueOf(e.getKey());
                if (isSecretKey(k)) { p.stats.redacted++; continue; }
                Object v = deepCopy(e.getValue());
                if (v instanceof String) {
                    String sv = (String) v;
                    if (Moderation.check(sv, Moderation.LEVEL_STRICT, null, true) != null
                            && sv.length() > 4) {
                        p.stats.blocked++;
                        continue;
                    }
                    v = redactKeys(sv, p.stats);
                } else if (v instanceof Map || v instanceof List) {
                    stripSecrets(v, p.stats);
                }
                settings.put(k, v);
            }
        }
        out.put("settings", settings);
        p.stats.settingsKeys = settings.size();

        // favorites: {replies:[{id,text}], tools:[id...]} (array form accepted)
        Map<String, Object> fav = new LinkedHashMap<>();
        List<Object> replies = new ArrayList<>();
        List<Object> tools = new ArrayList<>();
        Object rawFav = data.get("favorites");
        List<?> rawReplies = null;
        if (rawFav instanceof List) {
            rawReplies = (List<?>) rawFav;
        } else if (rawFav instanceof Map) {
            Object r = ((Map<?, ?>) rawFav).get("replies");
            if (r instanceof List) rawReplies = (List<?>) r;
            else if (r instanceof String) rawReplies = splitReplies((String) r);
            Object t = ((Map<?, ?>) rawFav).get("tools");
            if (t instanceof List) {
                for (Object x : (List<?>) t) if (x instanceof String) tools.add(x);
            } else if (t instanceof String) {
                for (String x : ((String) t).split(",")) {
                    if (!x.trim().isEmpty()) tools.add(x.trim());
                }
            }
        } else if (rawFav instanceof String) {
            rawReplies = splitReplies((String) rawFav);
        }
        if (rawReplies != null) {
            for (Object o : rawReplies) {
                String text;
                Map<String, Object> entry = new LinkedHashMap<>();
                if (o instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> m = (Map<String, Object>) deepCopy(o);
                    stripSecrets(m, p.stats);
                    text = str(m.get("text"));
                    if (text.isEmpty()) text = str(m.get("c"));
                    entry.putAll(m);
                } else {
                    text = o == null ? "" : String.valueOf(o);
                }
                if (text.trim().isEmpty()) continue;
                if (Moderation.check(text, Moderation.LEVEL_STRICT, null, true) != null) {
                    p.stats.blocked++;
                    continue;
                }
                entry.put("text", redactKeys(text, p.stats));
                entry.remove("c");
                if (str(entry.get("id")).isEmpty()) {
                    entry.put("id", "fav-" + shortHash(text));
                }
                replies.add(entry);
            }
        }
        fav.put("replies", replies);
        fav.put("tools", tools);
        out.put("favorites", fav);
        p.stats.favorites = replies.size() + tools.size();

        p.data = out;
        return p;
    }

    private static List<Object> splitReplies(String s) {
        List<Object> out = new ArrayList<>();
        for (String part : s.split("\n---\n")) {
            if (!part.trim().isEmpty()) out.add(part.trim());
        }
        return out;
    }

    // ------------------------------------------------------------ merge
    /**
     * Merge imported data into current data (both already sanitized).
     * Same id + identical content = duplicate (skipped); same id + different
     * content = conflict (imported copy kept under a fresh id). Settings:
     * existing values win, imported fills gaps. Returns merged data;
     * stats are written into the imported package's Stats.
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> merge(Map<String, Object> current,
                                            Package imported) {
        Map<String, Object> cur = sanitize(current).data;
        Map<String, Object> imp = imported.data;
        Stats st = imported.stats;

        List<Object> convs = new ArrayList<>((List<Object>) cur.get("conversations"));
        Map<String, Map<String, Object>> byId = new LinkedHashMap<>();
        for (Object o : convs) {
            Map<String, Object> c = (Map<String, Object>) o;
            byId.put(str(c.get("id")), c);
        }
        for (Object o : (List<Object>) imp.get("conversations")) {
            Map<String, Object> c = (Map<String, Object>) deepCopy(o);
            String id = str(c.get("id"));
            Map<String, Object> existing = byId.get(id);
            if (existing == null) {
                convs.add(c);
                byId.put(id, c);
                st.added++;
            } else if (writeJson(existing, false).equals(writeJson(c, false))) {
                st.duplicates++;
            } else {
                String nid = id + "-imported-" + shortHash(writeJson(c, false));
                int n = 2;
                while (byId.containsKey(nid)) nid = id + "-imported-" + (n++);
                c.put("id", nid);
                convs.add(c);
                byId.put(nid, c);
                st.conflicts++;
                st.added++;
            }
        }

        List<Object> mem = new ArrayList<>((List<Object>) cur.get("memory"));
        java.util.Set<String> memKeys = new java.util.HashSet<>();
        for (Object o : mem) {
            Map<String, Object> e = (Map<String, Object>) o;
            memKeys.add(str(e.get("id")) + "|" + str(e.get("text")));
        }
        for (Object o : (List<Object>) imp.get("memory")) {
            Map<String, Object> e = (Map<String, Object>) deepCopy(o);
            String key = str(e.get("id")) + "|" + str(e.get("text"));
            boolean sameText = false;
            for (Object x : mem) {
                if (str(((Map<String, Object>) x).get("text")).equals(str(e.get("text")))) {
                    sameText = true;
                    break;
                }
            }
            if (memKeys.contains(key) || sameText) {
                st.duplicates++;
            } else {
                mem.add(e);
                memKeys.add(key);
            }
        }

        Map<String, Object> settings = new LinkedHashMap<>(
                (Map<String, Object>) cur.get("settings"));
        for (Map.Entry<String, Object> e
                : ((Map<String, Object>) imp.get("settings")).entrySet()) {
            if (!settings.containsKey(e.getKey())) settings.put(e.getKey(), e.getValue());
        }

        Map<String, Object> curFav = (Map<String, Object>) cur.get("favorites");
        Map<String, Object> impFav = (Map<String, Object>) imp.get("favorites");
        List<Object> replies = new ArrayList<>((List<Object>) curFav.get("replies"));
        java.util.Set<String> replyTexts = new java.util.HashSet<>();
        for (Object o : replies) replyTexts.add(str(((Map<String, Object>) o).get("text")));
        for (Object o : (List<Object>) impFav.get("replies")) {
            Map<String, Object> e = (Map<String, Object>) deepCopy(o);
            if (replyTexts.contains(str(e.get("text")))) st.duplicates++;
            else { replies.add(e); replyTexts.add(str(e.get("text"))); }
        }
        List<Object> tools = new ArrayList<>((List<Object>) curFav.get("tools"));
        for (Object o : (List<Object>) impFav.get("tools")) {
            if (!tools.contains(o)) tools.add(o);
        }
        Map<String, Object> fav = new LinkedHashMap<>();
        fav.put("replies", replies);
        fav.put("tools", tools);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("conversations", convs);
        out.put("memory", mem);
        out.put("settings", settings);
        out.put("favorites", fav);
        return out;
    }

    /** Preview merge outcome against current data without mutating either. */
    public static Stats preview(Map<String, Object> current, Package imported) {
        Package copy = new Package();
        copy.data = imported.data;
        copy.stats = new Stats();
        copy.stats.conversations = imported.stats.conversations;
        copy.stats.messages = imported.stats.messages;
        copy.stats.memory = imported.stats.memory;
        copy.stats.favorites = imported.stats.favorites;
        copy.stats.settingsKeys = imported.stats.settingsKeys;
        copy.stats.blocked = imported.stats.blocked;
        copy.stats.redacted = imported.stats.redacted;
        copy.stats.single = imported.stats.single;
        copy.stats.exportedAt = imported.stats.exportedAt;
        copy.stats.appVersion = imported.stats.appVersion;
        merge(current, copy);
        return copy.stats;
    }

    /** Parse any JSON text into Map/List/String/Number/Boolean/null. */
    public static Object parseJson(String json) {
        return new Parser(json).parseAll();
    }

    // ------------------------------------------------------------ secrets
    // v4.1.2 脱敏形状扩宽：sk-/Bearer 之外，Supabase secret、Google、
    // GitHub、JWT、Slack、AWS 等常见密钥形状进云端/历史包前一律脱敏。
    private static final Pattern KEY_VALUE = Pattern.compile(
            "(sk-[A-Za-z0-9_\\-]{16,}|Bearer\\s+[A-Za-z0-9_\\-\\.]{16,}"
            + "|sb_secret_[A-Za-z0-9_\\-]{8,}|AIza[0-9A-Za-z_\\-]{20,}"
            + "|gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}"
            + "|eyJ[A-Za-z0-9_\\-]{10,}\\.[A-Za-z0-9_\\-]{10,}\\.[A-Za-z0-9_\\-]{5,}"
            + "|xox[baprs]-[A-Za-z0-9-]{10,}|AKIA[0-9A-Z]{16})");

    public static boolean isSecretKey(String key) {
        String k = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return k.contains("apikey") || k.contains("accesstoken")
                || k.contains("refreshtoken") || k.contains("accounttoken")
                || k.contains("password") || k.contains("passwd")
                || k.contains("secret") || k.contains("authorization")
                || k.equals("token") || k.equals("cookie")
                || k.contains("privatekey") || k.contains("sessionkey");
    }

    private static String redactKeys(String text, Stats st) {
        String out = redactSecretValues(text);
        if (!out.equals(text)) st.redacted++;
        return out;
    }

    /**
     * 脱敏正文里 sk- / Bearer 形状的疑似密钥值（历史包与云同步共用）。
     * 只替换形状匹配的值，正常文本原样返回。
     */
    public static String redactSecretValues(String text) {
        if (text == null) return null;
        return KEY_VALUE.matcher(text).replaceAll("[已移除疑似密钥]");
    }

    /** 递归剥离附件 base64：dataUrl/imageDataUrl/base64 字段与 data:;base64, 值。 */
    @SuppressWarnings("unchecked")
    public static void stripAttachmentData(Object node) {
        if (node instanceof Map) {
            Map<String, Object> map = (Map<String, Object>) node;
            List<String> drop = new ArrayList<>();
            for (Map.Entry<String, Object> e : map.entrySet()) {
                String k = e.getKey();
                Object v = e.getValue();
                if ("dataUrl".equals(k) || "imageDataUrl".equals(k)
                        || "base64".equals(k)
                        || (v instanceof String
                            && ((String) v).startsWith("data:")
                            && ((String) v).contains(";base64,"))) {
                    drop.add(k);
                } else {
                    stripAttachmentData(v);
                }
            }
            for (String k : drop) map.remove(k);
        } else if (node instanceof List) {
            for (Object o : (List<Object>) node) stripAttachmentData(o);
        }
    }

    @SuppressWarnings("unchecked")
    private static void stripSecrets(Object node, Stats st) {
        if (node instanceof Map) {
            Map<String, Object> map = (Map<String, Object>) node;
            List<String> drop = new ArrayList<>();
            for (Map.Entry<String, Object> e : map.entrySet()) {
                if (isSecretKey(e.getKey())) drop.add(e.getKey());
                else stripSecrets(e.getValue(), st);
            }
            for (String k : drop) { map.remove(k); st.redacted++; }
        } else if (node instanceof List) {
            for (Object o : (List<Object>) node) stripSecrets(o, st);
        }
    }

    // ------------------------------------------------------------ json io
    public static Object deepCopy(Object node) {
        if (node instanceof Map) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) node).entrySet()) {
                out.put(String.valueOf(e.getKey()), deepCopy(e.getValue()));
            }
            return out;
        }
        if (node instanceof List) {
            List<Object> out = new ArrayList<>();
            for (Object o : (List<?>) node) out.add(deepCopy(o));
            return out;
        }
        return node;
    }

    /** Canonical JSON writer: sorted keys; pretty = 2-space indent. */
    public static String writeJson(Object node, boolean pretty) {
        StringBuilder sb = new StringBuilder();
        write(node, sb, pretty, 0);
        return sb.toString();
    }

    private static void write(Object node, StringBuilder sb, boolean pretty, int depth) {
        if (node == null) { sb.append("null"); return; }
        if (node instanceof String) { writeString((String) node, sb); return; }
        if (node instanceof Boolean) { sb.append(node); return; }
        if (node instanceof Number) {
            double d = ((Number) node).doubleValue();
            if (d == Math.rint(d) && Math.abs(d) < 9.0e15) {
                sb.append(Long.toString((long) d));
            } else {
                sb.append(node.toString());
            }
            return;
        }
        if (node instanceof Map) {
            Map<String, Object> sorted = new TreeMap<>();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) node).entrySet()) {
                sorted.put(String.valueOf(e.getKey()), e.getValue());
            }
            if (sorted.isEmpty()) { sb.append("{}"); return; }
            sb.append('{');
            boolean first = true;
            for (Map.Entry<String, Object> e : sorted.entrySet()) {
                if (!first) sb.append(',');
                first = false;
                if (pretty) sb.append('\n').append(indent(depth + 1));
                writeString(e.getKey(), sb);
                sb.append(':');
                if (pretty) sb.append(' ');
                write(e.getValue(), sb, pretty, depth + 1);
            }
            if (pretty) sb.append('\n').append(indent(depth));
            sb.append('}');
            return;
        }
        if (node instanceof List) {
            List<?> list = (List<?>) node;
            if (list.isEmpty()) { sb.append("[]"); return; }
            sb.append('[');
            boolean first = true;
            for (Object o : list) {
                if (!first) sb.append(',');
                first = false;
                if (pretty) sb.append('\n').append(indent(depth + 1));
                write(o, sb, pretty, depth + 1);
            }
            if (pretty) sb.append('\n').append(indent(depth));
            sb.append(']');
            return;
        }
        writeString(String.valueOf(node), sb);
    }

    private static String indent(int depth) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < depth; i++) sb.append("  ");
        return sb.toString();
    }

    private static void writeString(String s, StringBuilder sb) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        sb.append('"');
    }

    private static final class Parser {
        private final String s;
        private int pos;
        Parser(String s) { this.s = s; }

        Object parseAll() {
            Object v = value(0);
            ws();
            if (pos != s.length()) throw new IllegalArgumentException("JSON 尾部有多余内容");
            return v;
        }
        private void ws() {
            while (pos < s.length() && " \t\n\r".indexOf(s.charAt(pos)) >= 0) pos++;
        }
        private char peek() {
            ws();
            if (pos >= s.length()) throw new IllegalArgumentException("JSON 不完整");
            return s.charAt(pos);
        }
        private Object value(int depth) {
            if (depth > 100) throw new IllegalArgumentException("JSON 嵌套过深");
            char c = peek();
            if (c == '{') return object(depth);
            if (c == '[') return array(depth);
            if (c == '"') return string();
            if (c == 't') { expect("true"); return Boolean.TRUE; }
            if (c == 'f') { expect("false"); return Boolean.FALSE; }
            if (c == 'n') { expect("null"); return null; }
            return number();
        }
        private void expect(String lit) {
            if (!s.startsWith(lit, pos)) throw new IllegalArgumentException("JSON 格式不对");
            pos += lit.length();
        }
        private Map<String, Object> object(int depth) {
            Map<String, Object> map = new LinkedHashMap<>();
            pos++; // {
            if (peek() == '}') { pos++; return map; }
            while (true) {
                if (peek() != '"') throw new IllegalArgumentException("JSON 对象键格式不对");
                String key = string();
                if (peek() != ':') throw new IllegalArgumentException("JSON 缺少冒号");
                pos++;
                map.put(key, value(depth + 1));
                char c = peek();
                if (c == ',') { pos++; continue; }
                if (c == '}') { pos++; return map; }
                throw new IllegalArgumentException("JSON 对象格式不对");
            }
        }
        private List<Object> array(int depth) {
            List<Object> list = new ArrayList<>();
            pos++; // [
            if (peek() == ']') { pos++; return list; }
            while (true) {
                list.add(value(depth + 1));
                char c = peek();
                if (c == ',') { pos++; continue; }
                if (c == ']') { pos++; return list; }
                throw new IllegalArgumentException("JSON 数组格式不对");
            }
        }
        private String string() {
            StringBuilder sb = new StringBuilder();
            pos++; // opening quote
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (pos >= s.length()) break;
                    char e = s.charAt(pos++);
                    switch (e) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (pos + 4 > s.length()) {
                                throw new IllegalArgumentException("JSON 转义不完整");
                            }
                            int cp = Integer.parseInt(s.substring(pos, pos + 4), 16);
                            pos += 4;
                            if (Character.isHighSurrogate((char) cp)
                                    && pos + 6 <= s.length()
                                    && s.charAt(pos) == '\\' && s.charAt(pos + 1) == 'u') {
                                int lo = Integer.parseInt(s.substring(pos + 2, pos + 6), 16);
                                if (Character.isLowSurrogate((char) lo)) {
                                    sb.appendCodePoint(Character.toCodePoint((char) cp, (char) lo));
                                    pos += 6;
                                    break;
                                }
                            }
                            sb.append((char) cp);
                            break;
                        default:
                            throw new IllegalArgumentException("JSON 转义不对");
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("JSON 字符串不完整");
        }
        private Number number() {
            int start = pos;
            while (pos < s.length() && "-+0123456789.eE".indexOf(s.charAt(pos)) >= 0) pos++;
            if (start == pos) throw new IllegalArgumentException("JSON 值格式不对");
            String text = s.substring(start, pos);
            try {
                if (text.contains(".") || text.contains("e") || text.contains("E")) {
                    return Double.parseDouble(text);
                }
                return Long.parseLong(text);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("JSON 数字格式不对");
            }
        }
    }

    // ------------------------------------------------------------ helpers
    static String str(Object o) { return o instanceof String ? (String) o : ""; }

    private static long num(Object o, long fallback) {
        return o instanceof Number ? ((Number) o).longValue() : fallback;
    }

    static String shortHash(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256")
                    .digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 6; i++) sb.append(String.format("%02x", d[i]));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(s.hashCode());
        }
    }
}
