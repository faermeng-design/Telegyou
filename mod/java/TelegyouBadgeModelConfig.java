package org.telegram.ui;

import android.content.Context;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.json.JSONObject;
import org.telegram.messenger.BadgeManager;
import org.telegram.messenger.TelegyouLang;

/**
 * Maps stable server badge identifiers/keys to interactive 3D GLB model specifications.
 * Supports dynamic server overrides via Cloudflare Edge / Supabase catalog without rebuilding the APK.
 * Supports Owner, Beta Tester and the 1M message reward.
 */
public final class TelegyouBadgeModelConfig {
    public static final String BADGE_KEY_OWNER = "owner";
    public static final String BADGE_KEY_TESTER = "tester";
    public static final long BADGE_ID_TESTER = 3L;

    private static final String DEFAULT_TESTER_PATH = "/static/badges/models/beta_tester_v4.glb";
    private static final String DEFAULT_TESTER_VERSION = "v4";
    private static final String DEFAULT_TESTER_SHA256 =
            "ac4cac7ad32a0b9a3b6e27427c527e48187bccd6e571a9ff2719be192b65d0fb";
    private static final String DEFAULT_TESTER_DESC_RU = "Этот пользователь тестирует мод";

    private static final Set<String> ENABLED_3D_BADGES;
    private static final Map<String, DefaultModel> DEFAULTS;

    static {
        Set<String> enabled = new HashSet<>();
        enabled.add(BADGE_KEY_OWNER);
        enabled.add("official");
        enabled.add("end_2026");
        enabled.add("developer");
        enabled.add(BADGE_KEY_TESTER);
        enabled.add(TelegyouPersonalGoal.KEY);
        ENABLED_3D_BADGES = Collections.unmodifiableSet(enabled);

        Map<String, DefaultModel> map = new HashMap<>();
        map.put(BADGE_KEY_TESTER, new DefaultModel(
                DEFAULT_TESTER_PATH,
                DEFAULT_TESTER_VERSION,
                DEFAULT_TESTER_SHA256,
                "Beta Tester",
                DEFAULT_TESTER_DESC_RU));
        map.put(TelegyouPersonalGoal.KEY, new DefaultModel(
                "/static/badges/models/million_messages_v1.glb", "v1",
                "54ce40253063aa7a947c760d3558bf74853ffa2d95520300addef9fb89a50b9c",
                "1M", "За 1 миллион отправленных сообщений"));
        map.put(BADGE_KEY_OWNER, new DefaultModel(
                "/static/badges/models/owner_v1.glb", "v1",
                "a01fb1832b4614cc9281bc779c7ea4758e90713a91ec553e589d81b7f5474da4",
                "Владелец", "Владелец Telegyou"));
        map.put("official", new DefaultModel(
                "/static/badges/models/official_v1.glb", "v1",
                "9b7ab7e145f22b7e708e4774b58e543dd27df6b349bc7e9c9c48111ec19b8227",
                "Official channel", "Официальный канал Telegyou"));
        map.put("developer", new DefaultModel(
                "/static/badges/models/developer_v1.glb", "v1",
                "c1707b552523f21d89ef4954753e916cf01e51969856272feaed814bdbcb7409",
                "Разработчик", "Разработчик Telegyou"));
        map.put("end_2026", new DefaultModel(
                "/static/badges/models/end_2026_v1.glb", "v1",
                "7e9d884de2d9afe8d5981bc983f869f97b004b9acfc9eae3b6895ce51a0aae7c",
                "Конец 2026", "Можно было получить в розыгрыше под конец 2026 года"));
        DEFAULTS = Collections.unmodifiableMap(map);
    }

    private static final class DefaultModel {
        final String relativePath;
        final String version;
        final String sha256;
        final String fallbackTitle;
        final String fallbackDescriptionRu;

        DefaultModel(String relativePath, String version, String sha256, String fallbackTitle, String fallbackDescriptionRu) {
            this.relativePath = relativePath;
            this.version = version;
            this.sha256 = sha256;
            this.fallbackTitle = fallbackTitle;
            this.fallbackDescriptionRu = fallbackDescriptionRu;
        }
    }

    public static final class Spec {
        public final String badgeKey;
        public final String modelUrl;
        public final String version;
        public final String sha256;

        public boolean isBundled() {
            return "v1".equals(version)
                    && (BADGE_KEY_OWNER.equals(badgeKey) || TelegyouPersonalGoal.KEY.equals(badgeKey)
                    || "end_2026".equals(badgeKey) || "official".equals(badgeKey) || "developer".equals(badgeKey));
        }

        public Spec(String badgeKey, String modelUrl, String version, String sha256) {
            this.badgeKey = badgeKey;
            this.modelUrl = modelUrl;
            this.version = version;
            this.sha256 = sha256 == null ? "" : sha256.trim().toLowerCase(Locale.ROOT);
        }
    }

    private TelegyouBadgeModelConfig() {}

    /**
     * Resolves a stable server badge key from either key or numeric database ID.
     * Never matches localized display labels.
     */
    public static String normalizeBadgeKey(String badgeKey, long badgeId) {
        if (badgeKey != null) {
            String trimmed = badgeKey.trim().toLowerCase(Locale.ROOT);
            if (!trimmed.isEmpty() && !"null".equals(trimmed)) {
                return trimmed;
            }
        }
        if (badgeId == 2L) return BADGE_KEY_OWNER;
        if (badgeId == BADGE_ID_TESTER) {
            return BADGE_KEY_TESTER;
        }
        return "";
    }

    public static boolean supports3D(String badgeKey, long badgeId) {
        String norm = normalizeBadgeKey(badgeKey, badgeId);
        return !norm.isEmpty() && ENABLED_3D_BADGES.contains(norm);
    }

    public static Spec resolve(Context context, String badgeKey, long badgeId, JSONObject badgeJson) {
        String key = normalizeBadgeKey(badgeKey, badgeId);
        if (key.isEmpty() || !ENABLED_3D_BADGES.contains(key)) {
            return null;
        }

        DefaultModel def = DEFAULTS.get(key);
        JSONObject cat = TelegyouEdgeClient.peekCatalogBadge(key);

        String serverUrl = firstNonEmpty(
                badgeJson == null ? null : badgeJson.optString("model_url", ""),
                cat == null ? null : cat.optString("model_url", ""));
        String serverVersion = firstNonEmpty(
                badgeJson == null ? null : badgeJson.optString("model_version", ""),
                cat == null ? null : cat.optString("model_version", ""));
        String serverSha = firstNonEmpty(
                badgeJson == null ? null : badgeJson.optString("model_sha256", ""),
                cat == null ? null : cat.optString("model_sha256", ""));

        String resolvedUrl = "";
        if (!serverUrl.isEmpty() && serverUrl.startsWith("https://")) {
            resolvedUrl = TelegyouEdgeClient.rewriteAssetUrl(serverUrl);
        }
        if (resolvedUrl.isEmpty() && def != null) {
            String edge = TelegyouEdgeClient.edgeBaseUrl();
            if (!edge.isEmpty()) {
                // A version or checksum without a remote URL cannot override the APK asset.
                return new Spec(key, TelegyouEdgeClient.rewriteAssetUrl(edge + def.relativePath), def.version, def.sha256);
            }
        }
        if (resolvedUrl.isEmpty()) {
            return null;
        }

        String resolvedVersion;
        String resolvedSha;
        if (!serverVersion.isEmpty()) {
            resolvedVersion = sanitizeToken(serverVersion);
            // Only enforce default SHA when the URL & version still match the built-in default.
            if (!serverSha.isEmpty()) {
                resolvedSha = serverSha;
            } else if (def != null && def.version.equals(serverVersion) && resolvedUrl.endsWith(def.relativePath)) {
                resolvedSha = def.sha256;
            } else {
                resolvedSha = "";
            }
        } else if (def != null) {
            resolvedVersion = sanitizeToken(def.version);
            resolvedSha = (!serverSha.isEmpty()) ? serverSha
                    : (resolvedUrl.endsWith(def.relativePath) ? def.sha256 : "");
        } else {
            resolvedVersion = "v1";
            resolvedSha = serverSha;
        }

        return new Spec(key, resolvedUrl, resolvedVersion, resolvedSha);
    }

    public static String resolveTitle(String badgeKey, long badgeId, String candidateTitle, JSONObject badgeJson) {
        String key = normalizeBadgeKey(badgeKey, badgeId);
        JSONObject cat = TelegyouEdgeClient.peekCatalogBadge(key);
        String fromJson = badgeJson == null ? "" : badgeJson.optString("display_name", "").trim();
        String fromCat = cat == null ? "" : cat.optString("display_name", "").trim();
        String fromMgr = key.isEmpty() ? "" : BadgeManager.labelOf(key);
        if (fromMgr != null && fromMgr.equals(key)) {
            fromMgr = "";
        }
        if (BADGE_KEY_TESTER.equals(key)) {
            String chosen = firstNonEmpty(candidateTitle, fromJson, fromCat, fromMgr);
            if (chosen.isEmpty() || "tester".equalsIgnoreCase(chosen) || "Tester".equalsIgnoreCase(chosen)) {
                return "Beta Tester";
            }
            return chosen;
        }
        DefaultModel def = DEFAULTS.get(key);
        return firstNonEmpty(candidateTitle, fromJson, fromCat, fromMgr, def == null ? key : def.fallbackTitle);
    }

    public static String resolveDescription(String badgeKey, long badgeId, String candidateDesc, JSONObject badgeJson) {
        String key = normalizeBadgeKey(badgeKey, badgeId);
        JSONObject cat = TelegyouEdgeClient.peekCatalogBadge(key);
        String fromJson = badgeJson == null ? "" : badgeJson.optString("description", "").trim();
        String fromCat = cat == null ? "" : cat.optString("description", "").trim();
        String fromMgr = key.isEmpty() ? "" : BadgeManager.infoOf(key);
        String serverDesc = firstNonEmpty(candidateDesc, fromJson, fromCat, fromMgr);
        if (!serverDesc.isEmpty()) {
            return serverDesc;
        }
        DefaultModel def = DEFAULTS.get(key);
        if (def != null && def.fallbackDescriptionRu != null) {
            return TelegyouLang.t(def.fallbackDescriptionRu);
        }
        return "";
    }

    public static String resolveStaticIconUrl(String badgeKey, long badgeId, JSONObject badgeJson) {
        String key = normalizeBadgeKey(badgeKey, badgeId);
        JSONObject cat = TelegyouEdgeClient.peekCatalogBadge(key);
        String url = firstNonEmpty(
                badgeJson == null ? null : badgeJson.optString("icon_url", ""),
                cat == null ? null : cat.optString("icon_url", ""));
        if (url.startsWith("https://")) {
            return TelegyouEdgeClient.rewriteAssetUrl(url);
        }
        String edge = TelegyouEdgeClient.edgeBaseUrl();
        if (TelegyouPersonalGoal.KEY.equals(key)) return edge + "/static/badges/million_messages.png";
        if (BADGE_KEY_TESTER.equals(key) && !edge.isEmpty()) {
            return edge + "/static/badges/tester.png";
        }
        return "";
    }

    static String sanitizeToken(String raw) {
        if (raw == null) return "v1";
        String clean = raw.trim().replaceAll("[^A-Za-z0-9._-]", "_");
        return clean.isEmpty() ? "v1" : clean;
    }

    private static String firstNonEmpty(String... values) {
        if (values == null) return "";
        for (String v : values) {
            if (v != null) {
                String t = v.trim();
                // Android JSONObject.optString can stringify explicit JSON nulls.
                if (!t.isEmpty() && !"null".equalsIgnoreCase(t)) return t;
            }
        }
        return "";
    }
}
