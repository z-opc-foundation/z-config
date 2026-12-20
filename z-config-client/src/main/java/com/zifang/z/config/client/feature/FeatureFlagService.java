package com.zifang.z.config.client.feature;

import com.zifang.util.core.gray.GrayContext;
import com.zifang.util.core.meta.Result;
import com.zifang.util.json.JsonUtil;
import com.zifang.util.json.model.JsonArray;
import com.zifang.util.json.model.JsonObject;
import com.zifang.z.config.client.config.ZConfigService;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 特性开关服务：从 z-config 读取开关定义 JSON，并在本地缓存/按刷新间隔重新加载。
 *
 * <p>配置内容格式（支持顶层直接是 map，或包一层 {@code flags}；单开关也可直接写 boolean）：</p>
 * <pre>{@code
 * {
 *   "flags": {
 *     "new-checkout": { "enabled": true },
 *     "canary-search": { "enabled": true, "grayTags": ["blue", "green"] },
 *     "vip-banner":    { "enabled": true, "attributes": { "tier": "vip" } }
 *   }
 * }
 * }</pre>
 *
 * <p>判定顺序：总开关 → 灰度标签（{@link GrayContext#current()} 或显式传入）→ 必需属性全部匹配。
 * 未定义的开关一律返回 false（fail-closed）。加载/解析失败时保留上一次成功解析的开关表。</p>
 */
public class FeatureFlagService {

    private static final Logger log = LogManager.getLogger(FeatureFlagService.class);

    /** 配置内容加载器（测试可注入内存实现，生产走 {@link ZConfigService}）。 */
    @FunctionalInterface
    public interface ConfigLoader {
        String load();
    }

    private final ConfigLoader loader;
    private final long refreshIntervalMs;
    private final Map<String, FeatureFlag> flags = new ConcurrentHashMap<>();
    private volatile long loadedAtMillis;
    private volatile boolean loaded;

    public FeatureFlagService(ConfigLoader loader) {
        this(loader, 10000L);
    }

    public FeatureFlagService(ConfigLoader loader, long refreshIntervalMs) {
        if (loader == null) {
            throw new IllegalArgumentException("loader 不能为空");
        }
        this.loader = loader;
        this.refreshIntervalMs = refreshIntervalMs;
    }

    /** 以 {@link ZConfigService#getConfig(group, dataId, timeout)} 为数据源的构造。 */
    public FeatureFlagService(ZConfigService configService, String group, String dataId) {
        this(() -> {
            Result<String> r = configService.getConfig(group, dataId, 3000L);
            return r != null && r.isSuccess() ? r.getData() : null;
        }, 10000L);
    }

    /** 返回全部已加载开关（只读快照）。 */
    public Map<String, FeatureFlag> allFlags() {
        ensureLoaded();
        return Collections.unmodifiableMap(new LinkedHashMap<>(flags));
    }

    public FeatureFlag flag(String key) {
        ensureLoaded();
        return key == null ? null : flags.get(key);
    }

    /** 用当前线程 {@link GrayContext#current()} 作为灰度标签判定。 */
    public boolean isEnabled(String key) {
        return isEnabled(key, Collections.emptyMap());
    }

    /** 显式传入属性与灰度标签（不读 {@link GrayContext}）。 */
    public boolean isEnabled(String key, Map<String, String> attributes, String grayTag) {
        FeatureFlag f = flag(key);
        return f != null && f.evaluate(grayTag, attributes);
    }

    /** 以当前 {@link GrayContext} 标签 + 给定属性判定。 */
    public boolean isEnabled(String key, Map<String, String> attributes) {
        return isEnabled(key, attributes, GrayContext.current());
    }

    /** 立即从数据源重新加载；解析失败保留旧值并返回 false。 */
    public synchronized boolean refresh() {
        String content;
        try {
            content = loader.load();
        } catch (RuntimeException e) {
            log.warn("加载特性开关配置失败，保留上次结果: {}", e.getMessage());
            return false;
        }
        if (content == null || content.trim().isEmpty()) {
            log.debug("特性开关配置为空，保留上次结果");
            return false;
        }
        try {
            Map<String, FeatureFlag> parsed = parse(content);
            flags.clear();
            flags.putAll(parsed);
            loadedAtMillis = System.currentTimeMillis();
            loaded = true;
            return true;
        } catch (RuntimeException e) {
            log.warn("解析特性开关配置失败，保留上次结果: {}", e.getMessage());
            return false;
        }
    }

    /** 解析开关配置 JSON 为开关表。 */
    public static Map<String, FeatureFlag> parse(String content) {
        Map<String, FeatureFlag> out = new LinkedHashMap<>();
        JsonObject root = JsonUtil.parseObject(content);
        if (root == null) {
            return out;
        }
        JsonObject source = root;
        Object wrapped = root.get("flags");
        if (wrapped instanceof JsonObject) {
            source = (JsonObject) wrapped;
        }
        for (Map.Entry<String, Object> e : source.getAllKeyValue()) {
            String key = e.getKey();
            if ("flags".equals(key) && wrapped instanceof JsonObject) {
                continue;
            }
            Object v = e.getValue();
            if (v instanceof Boolean) {
                out.put(key, new FeatureFlag(key, (Boolean) v, null, null));
            } else if (v instanceof JsonObject) {
                JsonObject obj = (JsonObject) v;
                boolean enabled = Boolean.TRUE.equals(obj.getBoolean("enabled"));
                Map<String, String> attrs = new LinkedHashMap<>();
                Object a = obj.get("attributes");
                if (a instanceof JsonObject) {
                    for (Map.Entry<String, Object> ae : ((JsonObject) a).getAllKeyValue()) {
                        if (ae.getValue() != null) {
                            attrs.put(ae.getKey(), String.valueOf(ae.getValue()));
                        }
                    }
                }
                Set<String> tags = new LinkedHashSet<>();
                Object t = obj.get("grayTags");
                if (t instanceof JsonArray) {
                    JsonArray arr = (JsonArray) t;
                    for (int i = 0; i < arr.size(); i++) {
                        String tag = arr.getString(i);
                        if (tag != null && !tag.isEmpty()) {
                            tags.add(tag);
                        }
                    }
                }
                out.put(key, new FeatureFlag(key, enabled, attrs, tags));
            }
        }
        return out;
    }

    private void ensureLoaded() {
        if (!loaded) {
            refresh();
            return;
        }
        if (refreshIntervalMs > 0 && System.currentTimeMillis() - loadedAtMillis >= refreshIntervalMs) {
            refresh();
        }
    }
}
