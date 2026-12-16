package com.yize.ardenai;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * OpenAI-compatible chat client (v4.1: options, friendly errors,
 * connection test, model list, gateway health, one stream retry).
 * Endpoint, key and model are supplied by the user and stored only
 * on-device. No key ships with the app. Blocking; background thread.
 */
public final class AiClient {
    private AiClient() {}

    public static class Msg {
        public final String role;
        public final String content;
        public final String imageDataUrl;
        public Msg(String role, String content) { this(role, content, null); }
        public Msg(String role, String content, String imageDataUrl) {
            this.role = role; this.content = content; this.imageDataUrl = imageDataUrl;
        }
    }

    public interface DeltaCallback { void onDelta(String delta); }
    public interface CancelCheck { boolean cancelled(); }

    /** User-tunable request options (我的 → 模型与 API). */
    public static class Options {
        public double temperature = 0.7;
        public int maxTokens = 0;        // 0 = provider default
        public int timeoutSec = 90;
        public Options() {}
        public Options(double temperature, int maxTokens, int timeoutSec) {
            this.temperature = Math.max(0, Math.min(2, temperature));
            this.maxTokens = Math.max(0, maxTokens);
            this.timeoutSec = Math.max(10, Math.min(600, timeoutSec));
        }
    }

    public static class ApiException extends Exception {
        public final int status;
        ApiException(int status, String detail) {
            super(ApiCore.classifyHttp(status, detail));
            this.status = status;
        }
        ApiException(Throwable cause) {
            super(ApiCore.classifyException(cause));
            this.status = 0;
            initCause(cause);
        }
    }

    public static class TestResult {
        public boolean ok;
        public String message = "";
        public List<String> models = new java.util.ArrayList<>();
        public long latencyMs;
    }

    static JSONObject messageJson(Msg m) throws Exception {
        if (m.imageDataUrl != null && !m.imageDataUrl.isEmpty()
                && "user".equals(m.role)) {
            JSONArray parts = new JSONArray();
            parts.put(new JSONObject().put("type", "text").put("text", m.content));
            parts.put(new JSONObject().put("type", "image_url")
                    .put("image_url", new JSONObject().put("url", m.imageDataUrl)));
            return new JSONObject().put("role", m.role).put("content", parts);
        }
        return new JSONObject().put("role", m.role).put("content", m.content);
    }

    static String endpoint(String baseUrl) {
        return ApiCore.chatUrl(baseUrl);
    }

    private static JSONObject body(String model, String systemPrompt,
                                   List<Msg> history, Options opt,
                                   boolean stream) throws Exception {
        JSONArray messages = new JSONArray();
        if (systemPrompt != null && !systemPrompt.isEmpty()) {
            messages.put(new JSONObject().put("role", "system").put("content", systemPrompt));
        }
        for (Msg m : history) messages.put(messageJson(m));
        JSONObject body = new JSONObject()
                .put("model", model == null || model.trim().isEmpty()
                        ? "gpt-4o-mini" : model.trim())
                .put("messages", messages)
                .put("temperature", opt.temperature);
        if (opt.maxTokens > 0) body.put("max_tokens", opt.maxTokens);
        if (stream) body.put("stream", true);
        return body;
    }

    private static HttpURLConnection open(String url, String apiKey,
                                          Options opt, boolean stream)
            throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(opt.timeoutSec * 1000);
        conn.setRequestProperty("Content-Type", "application/json");
        if (stream) conn.setRequestProperty("Accept", "text/event-stream");
        if (apiKey != null && !apiKey.trim().isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
        }
        return conn;
    }

    private static String readAll(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        if (in != null) {
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append("\n");
            }
        }
        return sb.toString();
    }

    private static String errorDetail(String raw) {
        String detail = raw == null ? "" : raw.trim();
        try {
            JSONObject err = new JSONObject(detail).optJSONObject("error");
            if (err != null) detail = err.optString("message", detail);
        } catch (Exception ignored) { }
        return detail;
    }

    public static String chat(String baseUrl, String apiKey, String model,
                              String systemPrompt, List<Msg> history) throws Exception {
        return chat(baseUrl, apiKey, model, systemPrompt, history, new Options());
    }

    public static String chat(String baseUrl, String apiKey, String model,
                              String systemPrompt, List<Msg> history,
                              Options opt) throws Exception {
        if (opt == null) opt = new Options();
        try {
            HttpURLConnection conn = open(endpoint(baseUrl), apiKey, opt, false);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body(model, systemPrompt, history, opt, false)
                        .toString().getBytes(StandardCharsets.UTF_8));
            }
            int status = conn.getResponseCode();
            String raw = readAll(status >= 200 && status < 300
                    ? conn.getInputStream() : conn.getErrorStream());
            if (status < 200 || status >= 300) {
                throw new ApiException(status, errorDetail(raw));
            }
            JSONObject json = new JSONObject(raw);
            JSONArray choices = json.optJSONArray("choices");
            if (choices == null || choices.length() == 0) {
                throw new Exception("接口未返回内容");
            }
            JSONObject msg = choices.getJSONObject(0).optJSONObject("message");
            String content = msg == null ? "" : msg.optString("content", "");
            if (content.isEmpty()) throw new Exception("接口返回为空");
            return content.trim();
        } catch (ApiException e) {
            throw e;
        } catch (IOException e) {
            throw new ApiException(e);
        }
    }

    public static String chatStream(String baseUrl, String apiKey, String model,
                                    String systemPrompt, List<Msg> history,
                                    DeltaCallback onDelta,
                                    CancelCheck cancel) throws Exception {
        return chatStream(baseUrl, apiKey, model, systemPrompt, history,
                onDelta, cancel, new Options());
    }

    /**
     * SSE streaming with one automatic retry when the connection drops
     * before any delta arrived (no duplicated output). Output moderation
     * is the caller's job on every delta and on the final text.
     */
    public static String chatStream(String baseUrl, String apiKey, String model,
                                    String systemPrompt, List<Msg> history,
                                    DeltaCallback onDelta,
                                    CancelCheck cancel,
                                    Options opt) throws Exception {
        if (opt == null) opt = new Options();
        boolean[] emitted = {false};
        DeltaCallback tracking = delta -> {
            if (delta != null && !delta.isEmpty()) emitted[0] = true;
            if (onDelta != null) onDelta.onDelta(delta);
        };
        try {
            return chatStreamOnce(baseUrl, apiKey, model, systemPrompt,
                    history, tracking, cancel, opt);
        } catch (ApiException e) {
            boolean retryable = e.status == 0
                    ? ApiCore.isRetryableException(e.getCause())
                    : ApiCore.isRetryable(e.status);
            if (!retryable || emitted[0]
                    || (cancel != null && cancel.cancelled())) throw e;
            // 断线重试 1 次（尚未输出任何内容时才重试，避免重复）
            return chatStreamOnce(baseUrl, apiKey, model, systemPrompt,
                    history, tracking, cancel, opt);
        }
    }

    private static String chatStreamOnce(String baseUrl, String apiKey, String model,
                                         String systemPrompt, List<Msg> history,
                                         DeltaCallback onDelta,
                                         CancelCheck cancel,
                                         Options opt) throws Exception {
        try {
            HttpURLConnection conn = open(endpoint(baseUrl), apiKey, opt, true);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body(model, systemPrompt, history, opt, true)
                        .toString().getBytes(StandardCharsets.UTF_8));
            }
            int status = conn.getResponseCode();
            InputStream in = status >= 200 && status < 300
                    ? conn.getInputStream() : conn.getErrorStream();
            StringBuilder full = new StringBuilder();
            StringBuilder raw = new StringBuilder();
            boolean sawSse = false;
            if (in != null) {
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        if (cancel != null && cancel.cancelled()) {
                            conn.disconnect();
                            return full.toString();
                        }
                        raw.append(line).append("\n");
                        if (StreamCore.isDone(line)) break;
                        String delta = StreamCore.parseSseDelta(line);
                        if (delta != null) {
                            sawSse = true;
                            if (!delta.isEmpty()) {
                                full.append(delta);
                                if (onDelta != null) onDelta.onDelta(delta);
                            }
                        }
                    }
                }
            }
            if (status < 200 || status >= 300) {
                throw new ApiException(status, errorDetail(raw.toString()));
            }
            if (!sawSse) {
                JSONObject json = new JSONObject(raw.toString());
                JSONArray choices = json.optJSONArray("choices");
                if (choices == null || choices.length() == 0) {
                    throw new Exception("接口未返回内容");
                }
                JSONObject msg = choices.getJSONObject(0).optJSONObject("message");
                String content = msg == null ? "" : msg.optString("content", "");
                if (content.isEmpty()) throw new Exception("接口返回为空");
                if (onDelta != null) onDelta.onDelta(content);
                return content.trim();
            }
            return full.toString().trim();
        } catch (ApiException e) {
            throw e;
        } catch (IOException e) {
            throw new ApiException(e);
        }
    }

    /** GET /models → model ids. Throws ApiException with friendly text. */
    public static List<String> listModels(String baseUrl, String apiKey,
                                          Options opt) throws Exception {
        if (opt == null) opt = new Options();
        try {
            HttpURLConnection conn = open(ApiCore.modelsUrl(baseUrl), apiKey, opt, false);
            conn.setRequestMethod("GET");
            int status = conn.getResponseCode();
            String raw = readAll(status >= 200 && status < 300
                    ? conn.getInputStream() : conn.getErrorStream());
            if (status < 200 || status >= 300) {
                throw new ApiException(status, errorDetail(raw));
            }
            return ApiCore.parseModelIds(raw);
        } catch (ApiException e) {
            throw e;
        } catch (IOException e) {
            throw new ApiException(e);
        }
    }

    /**
     * Connection test for any of the seven presets: GET /models first;
     * providers without it (404/405/501) fall back to a minimal request.
     */
    public static TestResult testConnection(String baseUrl, String apiKey,
                                            String model, Options opt) {
        TestResult r = new TestResult();
        long start = System.currentTimeMillis();
        try {
            r.models = listModels(baseUrl, apiKey, opt);
            r.ok = true;
            r.message = "连接成功 ◆ 接口可用"
                    + (r.models.isEmpty() ? "" : "，共 " + r.models.size() + " 个模型");
        } catch (ApiException e) {
            if (e.status == 404 || e.status == 405 || e.status == 501) {
                try {
                    Options small = new Options(0, 1,
                            opt == null ? 30 : opt.timeoutSec);
                    java.util.List<Msg> ping = new java.util.ArrayList<>();
                    ping.add(new Msg("user", "ping"));
                    chat(baseUrl, apiKey, model, "", ping, small);
                    r.ok = true;
                    r.message = "连接成功 ◆ 接口可用（该服务商无模型列表接口，已用最小请求验证）";
                } catch (Exception e2) {
                    r.ok = false;
                    r.message = e2.getMessage();
                }
            } else {
                r.ok = false;
                r.message = e.getMessage();
            }
        } catch (Exception e) {
            r.ok = false;
            r.message = ApiCore.classifyException(e);
        }
        r.latencyMs = System.currentTimeMillis() - start;
        if (r.ok) r.message += "（" + r.latencyMs + "ms）";
        return r;
    }

    /** Gateway health check: GET /health (origin first, then base). */
    public static TestResult healthCheck(String baseUrl, Options opt) {
        TestResult r = new TestResult();
        long start = System.currentTimeMillis();
        String lastError = "";
        for (String url : ApiCore.healthUrls(baseUrl)) {
            try {
                HttpURLConnection conn = open(url, "", opt == null
                        ? new Options(0.7, 0, 15) : opt, false);
                conn.setRequestMethod("GET");
                int status = conn.getResponseCode();
                String raw = readAll(status >= 200 && status < 300
                        ? conn.getInputStream() : conn.getErrorStream()).trim();
                if (status >= 200 && status < 300) {
                    r.ok = true;
                    r.latencyMs = System.currentTimeMillis() - start;
                    String brief = raw.length() > 120
                            ? raw.substring(0, 120) + "…" : raw;
                    r.message = "网关健康 ◆ " + url + " 返回 " + status
                            + "（" + r.latencyMs + "ms）"
                            + (brief.isEmpty() ? "" : "\n" + brief);
                    return r;
                }
                lastError = ApiCore.classifyHttp(status, errorDetail(raw));
            } catch (IOException e) {
                lastError = ApiCore.classifyException(e);
            }
        }
        r.ok = false;
        r.latencyMs = System.currentTimeMillis() - start;
        r.message = "网关健康检查失败：" + lastError
                + "（请确认网关已部署且地址正确）";
        return r;
    }
}
