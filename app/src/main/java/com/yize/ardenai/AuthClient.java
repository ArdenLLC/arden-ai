package com.yize.ardenai;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Supabase Auth client (v4.1): sign-up / sign-in / refresh / recover /
 * change password / delete account (RPC delete_user) / current user.
 * Only the publishable (anon) key ships with the app — never a secret key.
 * Blocking calls; use from a background thread.
 */
public final class AuthClient {
    private AuthClient() {}

    public static class Result {
        public String email = "";
        public String userId = "";
        public String accessToken = "";
        public String refreshToken = "";
        public long expiresAtMs = 0;
        public boolean confirmationRequired = false;
    }

    public static boolean isConfigured() {
        return BuildConfig.SUPABASE_URL != null && !BuildConfig.SUPABASE_URL.isEmpty()
                && BuildConfig.SUPABASE_ANON_KEY != null && !BuildConfig.SUPABASE_ANON_KEY.isEmpty();
    }

    static String base() {
        String u = BuildConfig.SUPABASE_URL.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u;
    }

    static class HttpError extends Exception {
        final int status;
        final String body;
        HttpError(int status, String body, String friendly) {
            super(friendly);
            this.status = status;
            this.body = body == null ? "" : body;
        }
    }

    static String friendly(int status, JSONObject json, String raw) {
        String msg = json == null ? "" : json.optString("msg",
                json.optString("message", json.optString("error_description",
                        json.optString("error", ""))));
        String low = (msg + " " + raw).toLowerCase(java.util.Locale.ROOT);
        if (low.contains("invalid login credentials")) return "邮箱或密码不正确";
        if (low.contains("email not confirmed")) return "邮箱尚未验证，请先去邮箱点击验证链接再登录";
        if (low.contains("already registered") || low.contains("already been registered")
                || low.contains("user already exists")) return "这个邮箱已注册，请直接登录";
        if (low.contains("password should be") || low.contains("weak password")
                || low.contains("password is too")) return "密码太弱，请换一个更长的密码（至少6位）";
        if (low.contains("rate limit") || status == 429) return "操作太频繁，请稍后再试";
        if (low.contains("invalid email") || low.contains("unable to validate email")) {
            return "邮箱格式不正确";
        }
        if (status == 401 || low.contains("invalid jwt") || low.contains("token is expired")
                || low.contains("refresh_token_not_found")
                || low.contains("invalid refresh token")) {
            return "登录已过期，请重新登录";
        }
        if (!msg.isEmpty()) return msg;
        return "请求失败（" + status + "）";
    }

    static JSONObject request(String method, String path, JSONObject body,
                              String bearer) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(base() + path).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        conn.setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY);
        conn.setRequestProperty("Authorization", "Bearer "
                + (bearer == null || bearer.isEmpty()
                        ? BuildConfig.SUPABASE_ANON_KEY : bearer));
        conn.setRequestProperty("Content-Type", "application/json");
        if (body != null && !"GET".equals(method)) {
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
        }
        int status = conn.getResponseCode();
        InputStream in = status >= 200 && status < 300
                ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (in != null) {
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
        }
        String raw = sb.toString().trim();
        JSONObject json;
        try {
            json = raw.isEmpty() ? new JSONObject() : new JSONObject(raw);
        } catch (Exception e) {
            json = new JSONObject();
        }
        if (status < 200 || status >= 300) {
            throw new HttpError(status, raw, friendly(status, json, raw));
        }
        return json;
    }

    private static Result parseSession(JSONObject json, String fallbackEmail) {
        Result r = new Result();
        r.accessToken = json.optString("access_token", "");
        r.refreshToken = json.optString("refresh_token", "");
        long expiresIn = json.optLong("expires_in", 0);
        if (expiresIn > 0) r.expiresAtMs = System.currentTimeMillis() + expiresIn * 1000;
        JSONObject user = json.optJSONObject("user");
        if (user != null) {
            r.userId = user.optString("id", "");
            r.email = user.optString("email", fallbackEmail);
        } else {
            r.userId = json.optString("id", "");
            r.email = json.optString("email", fallbackEmail);
        }
        if (r.email == null || r.email.isEmpty()) r.email = fallbackEmail;
        r.confirmationRequired = r.accessToken.isEmpty();
        return r;
    }

    public static Result signUp(String email, String password) throws Exception {
        JSONObject json = request("POST", "/auth/v1/signup",
                new JSONObject().put("email", email).put("password", password), null);
        return parseSession(json, email);
    }

    public static Result signIn(String email, String password) throws Exception {
        JSONObject json = request("POST", "/auth/v1/token?grant_type=password",
                new JSONObject().put("email", email).put("password", password), null);
        Result r = parseSession(json, email);
        if (r.accessToken.isEmpty()) throw new Exception("登录失败，请重试");
        return r;
    }

    public static Result refresh(String refreshToken) throws Exception {
        JSONObject json = request("POST", "/auth/v1/token?grant_type=refresh_token",
                new JSONObject().put("refresh_token", refreshToken), null);
        Result r = parseSession(json, "");
        if (r.accessToken.isEmpty()) throw new Exception("登录已过期，请重新登录");
        return r;
    }

    public static void recover(String email) throws Exception {
        request("POST", "/auth/v1/recover",
                new JSONObject().put("email", email), null);
    }

    public static void changePassword(String accessToken, String newPassword)
            throws Exception {
        request("PUT", "/auth/v1/user",
                new JSONObject().put("password", newPassword), accessToken);
    }

    public static Result getUser(String accessToken) throws Exception {
        JSONObject json = request("GET", "/auth/v1/user", null, accessToken);
        Result r = new Result();
        r.userId = json.optString("id", "");
        r.email = json.optString("email", "");
        r.accessToken = accessToken;
        return r;
    }

    public static void signOut(String accessToken) {
        try {
            request("POST", "/auth/v1/logout", new JSONObject(), accessToken);
        } catch (Exception ignored) { }
    }

    public static void deleteAccount(String accessToken) throws Exception {
        try {
            request("POST", "/rest/v1/rpc/delete_user", new JSONObject(), accessToken);
        } catch (HttpError e) {
            if (SyncCore.isNotInitialized(e.status, e.body)) {
                throw new Exception(SyncCore.NOT_INITIALIZED
                        + "（含 delete_user 函数）后重试，或邮件联系 ardenchen2026@qq.com 注销");
            }
            throw e;
        }
    }
}
