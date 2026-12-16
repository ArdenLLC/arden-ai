package com.yize.ardenai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cloud sync merge + moderation core (v4.1). Pure Java, unit-testable.
 *
 * One row per item in Supabase table arden_sync:
 * (user_id, kind, item_id, payload jsonb, updated_at, deleted).
 * kind = conversation | memory | favorite | settings.
 * Merge rule: newer updated_at wins; on a tie a tombstone (deleted)
 * beats a live item, otherwise the local copy wins (no churn).
 *
 * Moderation is continuous on every path: any payload pulled from the
 * cloud (or about to be uploaded) is scanned string-by-string with the
 * strict baseline; red-line text is replaced with the unified refusal
 * before it is stored or shown. Normal objective content is untouched.
 * Secret-shaped keys are stripped and key-shaped values redacted, the
 * same as history packages; API keys / tokens never sync.
 */
public final class SyncCore {
    private SyncCore() {}

    public static final String KIND_CONVERSATION = "conversation";
    public static final String KIND_MEMORY = "memory";
    public static final String KIND_FAVORITE = "favorite";
    public static final String KIND_SETTINGS = "settings";
    public static final String[] KINDS = {
            KIND_CONVERSATION, KIND_MEMORY, KIND_FAVORITE, KIND_SETTINGS};
    public static final String SINGLETON_ID = "all";
    // v4.1.2 设置单例 id 与网页版统一为 "settings"（旧版安卓用 "all"，
    // 与网页 settings 行并存时会互相覆盖；收藏单例仍为 "all"，
    // 网页逐条收藏 sid:mid 与安卓收藏单例互不覆盖，见 apply 过滤）。
    public static final String SETTINGS_ID = "settings";
    public static final String NOT_INITIALIZED =
            "云端未初始化，请按SUPABASE_SETUP.md运行schema";

    public static final class Item {
        public String kind;
        public String itemId;
        public Map<String, Object> payload;
        public long updatedAt;      // epoch millis
        public boolean deleted;

        public Item(String kind, String itemId, Map<String, Object> payload,
                    long updatedAt, boolean deleted) {
            this.kind = kind == null ? "" : kind;
            this.itemId = itemId == null ? "" : itemId;
            this.payload = payload == null ? new LinkedHashMap<>() : payload;
            this.updatedAt = updatedAt;
            this.deleted = deleted;
        }

        public String key() { return kind + ":" + itemId; }

        public Item copy() {
            @SuppressWarnings("unchecked")
            Map<String, Object> p = (Map<String, Object>) HistoryCore.deepCopy(payload);
            return new Item(kind, itemId, p, updatedAt, deleted);
        }
    }

    public static final class MergeResult {
        public List<Item> merged = new ArrayList<>();
        public int fromRemote;     // remote items that won / were new
        public int tombstones;     // deleted items in merged set
        public int blocked;        // strings replaced by moderation scan
    }

    /** True when the table/RPC is missing (PostgREST 404 / PGRST205 / 42P01). */
    public static boolean isNotInitialized(int status, String body) {
        String b = body == null ? "" : body;
        return b.contains("PGRST205") || b.contains("42P01")
                || b.contains("PGRST202")
                || (status == 404 && (b.contains("arden_sync")
                        || b.contains("delete_user") || b.contains("schema cache")));
    }

    // ------------------------------------------------------------ merge
    /**
     * Merge local and remote item lists. Remote payloads must already be
     * moderation-sanitized by the caller (see sanitizeItem); merge itself
     * is purely about recency + tombstones.
     */
    public static MergeResult merge(List<Item> local, List<Item> remote) {
        MergeResult r = new MergeResult();
        Map<String, Item> byKey = new LinkedHashMap<>();
        // v4.1.3: local duplicates keep newest (tie: tombstone wins),
        // same rule as dedupeForUpload, never last-in-list blindly.
        for (Item it : dedupeForUpload(local)) {
            byKey.put(it.key(), it);
        }
        if (remote != null) {
            for (Item it : remote) {
                if (it == null || it.itemId.isEmpty()) continue;
                Item cur = byKey.get(it.key());
                if (cur == null) {
                    byKey.put(it.key(), it);
                    r.fromRemote++;
                } else if (it.updatedAt > cur.updatedAt
                        || (it.updatedAt == cur.updatedAt && it.deleted && !cur.deleted)) {
                    byKey.put(it.key(), it);
                    r.fromRemote++;
                }
            }
        }
        r.merged.addAll(byKey.values());
        for (Item it : r.merged) if (it.deleted) r.tombstones++;
        return r;
    }

    /**
     * v4.1.3: dedupe one upsert batch by (kind, item_id), keeping the
     * newest updatedAt (tie: tombstone beats live). Postgres
     * ON CONFLICT rejects a batch containing the same primary key
     * twice (HTTP 400), so push must never send duplicates.
     * Tombstone payload is forced to {} (payload column is NOT NULL;
     * null would also 400 the whole batch).
     */
    public static List<Item> dedupeForUpload(List<Item> items) {
        Map<String, Item> byKey = new LinkedHashMap<>();
        if (items != null) {
            for (Item it : items) {
                if (it == null || it.itemId == null || it.itemId.isEmpty()) continue;
                Item clean = it.deleted
                        ? new Item(it.kind, it.itemId,
                                new LinkedHashMap<>(), it.updatedAt, true)
                        : it;
                Item cur = byKey.get(clean.key());
                if (cur == null || clean.updatedAt > cur.updatedAt
                        || (clean.updatedAt == cur.updatedAt
                                && clean.deleted && !cur.deleted)) {
                    byKey.put(clean.key(), clean);
                }
            }
        }
        return new ArrayList<>(byKey.values());
    }

    public static List<Item> alive(List<Item> items, String kind) {
        List<Item> out = new ArrayList<>();
        if (items != null) for (Item it : items) {
            if (!it.deleted && kind.equals(it.kind)) out.add(it);
        }
        return out;
    }

    // ------------------------------------------------------------ moderation
    /**
     * Scan one item's payload in place (on a copy): every string value is
     * checked with the strict baseline; hits become the unified refusal
     * (conversation titles become 「已拦截的对话」). Secret keys are
     * stripped, embedded image data is dropped (local-only, too large to
     * sync). Returns the sanitized copy; blocked count goes to stats[0]
     * when provided.
     */
    public static Item sanitizeItem(Item item, int[] stats) {
        Item out = item.copy();
        if (!out.deleted) {
            out.payload = sanitizeMap(out.payload, stats);
        } else {
            out.payload = new LinkedHashMap<>();
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> sanitizeMap(Map<String, Object> map, int[] stats) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : map.entrySet()) {
            String k = e.getKey();
            // v4.1.1：api_base 不同步（防云端改接口地址劫持 Key），
            // 附件 base64 不上云，密钥字段照旧剔除。
            if (HistoryCore.isSecretKey(k) || "img".equals(k)
                    || "imageDataUrl".equals(k) || "dataUrl".equals(k)
                    || "base64".equals(k) || "api_base".equals(k)) {
                continue;
            }
            out.put(k, sanitizeValue(k, e.getValue(), stats));
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    static Object sanitizeValue(String key, Object v, int[] stats) {
        if (v instanceof String) {
            String s = (String) v;
            // ids / roles / urls / timestamps are structural, not content
            if ("id".equals(key) || "r".equals(key) || "role".equals(key)
                    || "m".equals(key) || "cat".equals(key)
                    // operator block-list itself: stored, never displayed
                    || "mod_custom_words".equals(key)) {
                return s;
            }
            if (Moderation.check(s, Moderation.LEVEL_STRICT, null, true) != null) {
                if (stats != null) stats[0]++;
                return "title".equals(key) ? "已拦截的对话" : Texts.REFUSAL;
            }
            // v4.1.1 同步脱敏：正文里 sk-/Bearer 形状值上传/入库前脱敏
            //（复用历史包 redact 逻辑），正常文本不受影响。
            return HistoryCore.redactSecretValues(s);
        }
        if (v instanceof Map) return sanitizeMap((Map<String, Object>) v, stats);
        if (v instanceof List) {
            List<Object> out = new ArrayList<>();
            for (Object o : (List<Object>) v) out.add(sanitizeValue(key, o, stats));
            return out;
        }
        return v;
    }

    /** Sanitize a whole pulled list; returns copies, counts blocked. */
    public static List<Item> sanitizeAll(List<Item> items, int[] stats) {
        List<Item> out = new ArrayList<>();
        if (items != null) for (Item it : items) out.add(sanitizeItem(it, stats));
        return out;
    }

    // ------------------------------------------------------------ 防串号
    /** 本地数据归属判定：0=可直接同步（无 owner 或同账号），1=换账号需用户选择。 */
    public static int ownerDecision(String localOwner, String accountUid) {
        if (accountUid == null || accountUid.isEmpty()) return 1;
        if (localOwner == null || localOwner.isEmpty()) return 0;
        return localOwner.equals(accountUid) ? 0 : 1;
    }

    // ------------------------------------------------------------ time
    public static String toIso(long epochMs) {
        return java.time.Instant.ofEpochMilli(epochMs).toString();
    }

    public static long parseIso(String iso) {
        if (iso == null || iso.trim().isEmpty()) return 0;
        try {
            return java.time.Instant.parse(iso.trim()).toEpochMilli();
        } catch (Exception e) {
            try {
                return java.time.OffsetDateTime.parse(iso.trim())
                        .toInstant().toEpochMilli();
            } catch (Exception e2) {
                return 0;
            }
        }
    }
}
