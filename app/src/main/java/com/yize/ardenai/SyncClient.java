package com.yize.ardenai;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Supabase PostgREST sync client (v4.1) for table arden_sync.
 * Row-level security restricts every row to its owner; the app only
 * ever sends the user's own access token + publishable key.
 * Blocking calls; use from a background thread.
 */
public final class SyncClient {
    private SyncClient() {}

    public static class SyncException extends Exception {
        public final boolean notInitialized;
        SyncException(String msg, boolean notInitialized) {
            super(msg);
            this.notInitialized = notInitialized;
        }
    }

    private static String request(String method, String path, String body,
                                  String accessToken, String prefer)
            throws Exception {
        HttpURLConnection conn = (HttpURLConnection)
                new URL(AuthClient.base() + path).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY);
        conn.setRequestProperty("Authorization", "Bearer " + accessToken);
        conn.setRequestProperty("Content-Type", "application/json");
        if (prefer != null) conn.setRequestProperty("Prefer", prefer);
        if (body != null) {
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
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
        String raw = sb.toString();
        if (status < 200 || status >= 300) {
            if (SyncCore.isNotInitialized(status, raw)) {
                throw new SyncException(SyncCore.NOT_INITIALIZED, true);
            }
            if (status == 401 || status == 403) {
                throw new SyncException("登录已过期，请重新登录后再同步", false);
            }
            String detail = raw;
            try {
                JSONObject err = new JSONObject(raw);
                detail = err.optString("message", raw);
            } catch (Exception ignored) { }
            throw new SyncException("同步失败（" + status + "）"
                    + (detail.isEmpty() ? "" : "：" + detail), false);
        }
        return raw;
    }

    /** Pull all of the user's sync rows (RLS-scoped). */
    @SuppressWarnings("unchecked")
    public static List<SyncCore.Item> pull(String accessToken, String userId)
            throws Exception {
        String path = "/rest/v1/arden_sync"
                + "?select=kind,item_id,payload,updated_at,deleted"
                + "&order=updated_at.asc&limit=10000";
        if (userId != null && !userId.isEmpty()) {
            path += "&user_id=eq." + userId;
        }
        String raw = request("GET", path, null, accessToken, null);
        List<SyncCore.Item> out = new ArrayList<>();
        JSONArray arr = new JSONArray(raw.isEmpty() ? "[]" : raw);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject row = arr.optJSONObject(i);
            if (row == null) continue;
            Map<String, Object> payload = new java.util.LinkedHashMap<>();
            JSONObject p = row.optJSONObject("payload");
            if (p != null) {
                Object parsed = HistoryCore.parseJson(p.toString());
                if (parsed instanceof Map) payload = (Map<String, Object>) parsed;
            }
            out.add(new SyncCore.Item(
                    row.optString("kind"), row.optString("item_id"), payload,
                    SyncCore.parseIso(row.optString("updated_at")),
                    row.optBoolean("deleted", false)));
        }
        return out;
    }

    /** Upsert items in batches (merge-duplicates on the primary key). */
    public static void push(String accessToken, String userId,
                            List<SyncCore.Item> items) throws Exception {
        if (items == null || items.isEmpty()) return;
        // v4.1.3: same-batch duplicate PKs / null tombstone payload
        // both make PostgREST reject the whole upsert with HTTP 400.
        items = SyncCore.dedupeForUpload(items);
        final int batch = 100;
        for (int from = 0; from < items.size(); from += batch) {
            JSONArray arr = new JSONArray();
            int to = Math.min(items.size(), from + batch);
            for (int i = from; i < to; i++) {
                SyncCore.Item it = items.get(i);
                JSONObject row = new JSONObject();
                row.put("user_id", userId);
                row.put("kind", it.kind);
                row.put("item_id", it.itemId);
                row.put("payload", it.deleted ? new JSONObject()
                        : new JSONObject(
                                HistoryCore.writeJson(it.payload, false)));
                row.put("updated_at", SyncCore.toIso(
                        it.updatedAt > 0 ? it.updatedAt : System.currentTimeMillis()));
                row.put("deleted", it.deleted);
                arr.put(row);
            }
            request("POST",
                    "/rest/v1/arden_sync?on_conflict=user_id,kind,item_id",
                    arr.toString(), accessToken,
                    "resolution=merge-duplicates,return=minimal");
        }
    }
}
