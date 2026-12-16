package com.yize.ardenai;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * API helpers (v4.1): friendly error classification, token usage estimate,
 * model-list parsing, endpoint derivation. Pure Java, unit-testable.
 */
public final class ApiCore {
    private ApiCore() {}

    public static final String ERR_KEY = "Key 无效或已过期，请检查 API Key 是否填对";
    public static final String ERR_QUOTA = "额度不足或请求太频繁（429），请稍后再试或检查账户额度";
    public static final String ERR_NETWORK = "网络连接失败，请检查网络后重试";
    public static final String ERR_TIMEOUT = "请求超时，请稍后重试，或在设置里调大超时时间";
    public static final String ERR_MODEL = "模型不存在或无权使用，请检查模型名";
    public static final String ERR_SERVER = "服务商暂时故障，请稍后再试";
    public static final String ERR_BAD = "请求被拒绝，请检查接口地址、模型名与参数";

    /** Classify an HTTP status (+ provider detail) into a friendly message. */
    public static String classifyHttp(int status, String detail) {
        String d = detail == null ? "" : detail.trim();
        String low = d.toLowerCase(java.util.Locale.ROOT);
        String base;
        if (status == 401 || status == 403
                || low.contains("invalid api key") || low.contains("incorrect api key")
                || low.contains("unauthorized") || low.contains("authentication")) {
            base = ERR_KEY;
        } else if (status == 429 || low.contains("rate limit")
                || low.contains("insufficient_quota") || low.contains("quota")) {
            base = ERR_QUOTA;
        } else if (status == 404 || low.contains("model_not_found")
                || low.contains("model not found") || low.contains("does not exist")) {
            base = ERR_MODEL;
        } else if (status == 408 || status == 504) {
            base = ERR_TIMEOUT;
        } else if (status >= 500) {
            base = ERR_SERVER;
        } else if (status >= 400) {
            base = ERR_BAD;
        } else {
            base = "请求失败";
        }
        String msg = base + "（" + status + "）";
        if (!d.isEmpty() && d.length() <= 160) msg += "：" + d;
        return msg;
    }

    /** Classify a transport exception by class name / message. */
    public static String classifyException(Throwable e) {
        if (e == null) return ERR_NETWORK;
        String name = e.getClass().getSimpleName();
        String msg = e.getMessage() == null ? "" : e.getMessage();
        String low = (name + " " + msg).toLowerCase(java.util.Locale.ROOT);
        if (low.contains("sockettimeout") || low.contains("timed out")
                || low.contains("timeout")) {
            return ERR_TIMEOUT;
        }
        if (low.contains("unknownhost") || low.contains("connectexception")
                || low.contains("ssl") || low.contains("socket")
                || low.contains("eof") || low.contains("broken pipe")
                || low.contains("connection reset") || low.contains("network")) {
            return ERR_NETWORK + (msg.isEmpty() ? "" : "：" + msg);
        }
        return msg.isEmpty() ? ERR_NETWORK : msg;
    }

    /** Retryable: transient network/timeout or provider 5xx/429. */
    public static boolean isRetryable(int status) {
        return status == 408 || status == 429 || status >= 500;
    }

    public static boolean isRetryableException(Throwable e) {
        if (e == null) return false;
        String s = classifyException(e);
        return s.startsWith(ERR_NETWORK) || s.startsWith(ERR_TIMEOUT);
    }

    /**
     * Rough token estimate: CJK/kana/hangul chars ≈ 0.75 token each,
     * other text ≈ 4 chars per token. Always ≥1 for non-empty text.
     */
    public static int estimateTokens(String text) {
        if (text == null || text.isEmpty()) return 0;
        int cjk = 0, other = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c >= 0x4E00 && c <= 0x9FFF) || (c >= 0x3400 && c <= 0x4DBF)
                    || (c >= 0x3040 && c <= 0x30FF) || (c >= 0xAC00 && c <= 0xD7AF)
                    || (c >= 0xF900 && c <= 0xFAFF)) {
                cjk++;
            } else if (!Character.isWhitespace(c)) {
                other++;
            }
        }
        double est = cjk * 0.75 + other / 4.0;
        return Math.max(1, (int) Math.ceil(est));
    }

    /** Estimate for a chat request: system + messages + per-message overhead. */
    public static int estimatePromptTokens(String system, List<String> contents) {
        int total = estimateTokens(system) + 3;
        if (contents != null) {
            for (String c : contents) total += estimateTokens(c) + 4;
        }
        return total;
    }

    static String trimBase(String baseUrl) {
        String base = baseUrl == null ? "" : baseUrl.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        if (base.isEmpty()) base = "https://api.openai.com/v1";
        if (base.endsWith("/chat/completions")) {
            base = base.substring(0, base.length() - "/chat/completions".length());
        }
        return base;
    }

    public static String chatUrl(String baseUrl) {
        return trimBase(baseUrl) + "/chat/completions";
    }

    public static String modelsUrl(String baseUrl) {
        return trimBase(baseUrl) + "/models";
    }

    /** Gateway health candidates: origin /health first, then base /health. */
    public static List<String> healthUrls(String baseUrl) {
        String base = trimBase(baseUrl);
        List<String> out = new ArrayList<>();
        int scheme = base.indexOf("://");
        int slash = scheme < 0 ? -1 : base.indexOf('/', scheme + 3);
        if (slash > 0) out.add(base.substring(0, slash) + "/health");
        String withBase = base + "/health";
        if (!out.contains(withBase)) out.add(withBase);
        return out;
    }

    /** Parse an OpenAI-compatible /models response into sorted model ids. */
    @SuppressWarnings("unchecked")
    public static List<String> parseModelIds(String json) {
        List<String> out = new ArrayList<>();
        try {
            Object root = HistoryCore.parseJson(json == null ? "" : json);
            Object data = root instanceof Map ? ((Map<String, Object>) root).get("data") : root;
            if (data instanceof List) {
                for (Object o : (List<Object>) data) {
                    if (o instanceof Map) {
                        Object id = ((Map<String, Object>) o).get("id");
                        if (id instanceof String && !((String) id).trim().isEmpty()) {
                            out.add(((String) id).trim());
                        }
                    } else if (o instanceof String && !((String) o).trim().isEmpty()) {
                        out.add(((String) o).trim());
                    }
                }
            }
        } catch (Exception ignored) { }
        java.util.Collections.sort(out);
        return out;
    }
}
