package com.zifang.z.config.client.feature;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 单个特性开关定义：总开关 + 必需属性匹配 + 灰度标签名单。
 */
public final class FeatureFlag {

    private final String key;
    private final boolean enabled;
    private final Map<String, String> attributes;
    private final Set<String> grayTags;

    public FeatureFlag(String key, boolean enabled, Map<String, String> attributes, Set<String> grayTags) {
        this.key = key;
        this.enabled = enabled;
        this.attributes = attributes == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
        this.grayTags = grayTags == null
                ? Collections.emptySet()
                : Collections.unmodifiableSet(new LinkedHashSet<>(grayTags));
    }

    public String getKey() { return key; }
    public boolean isEnabled() { return enabled; }
    public Map<String, String> getAttributes() { return attributes; }
    public Set<String> getGrayTags() { return grayTags; }

    /**
     * 判定：总开关开着，且(若限定灰度标签)当前灰度标签命中，且所有必需属性都一致。
     *
     * @param grayTag    当前请求灰度标签(可为 null)
     * @param attributes 调用方上下文属性(可为 null)
     */
    public boolean evaluate(String grayTag, Map<String, String> attributes) {
        if (!enabled) {
            return false;
        }
        if (!grayTags.isEmpty() && (grayTag == null || !grayTags.contains(grayTag))) {
            return false;
        }
        for (Map.Entry<String, String> e : this.attributes.entrySet()) {
            String actual = attributes == null ? null : attributes.get(e.getKey());
            if (actual == null) {
                actual = grayTag;
            }
            String expected = e.getValue();
            if (expected == null ? actual != null : !expected.equals(actual)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public String toString() {
        return "FeatureFlag{key='" + key + "', enabled=" + enabled
                + ", attributes=" + attributes + ", grayTags=" + grayTags + '}';
    }
}
