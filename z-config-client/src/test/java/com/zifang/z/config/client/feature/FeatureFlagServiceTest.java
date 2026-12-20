package com.zifang.z.config.client.feature;

import com.zifang.util.core.gray.GrayContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FeatureFlagServiceTest {

    private static final String JSON = "{"
            + "\"flags\": {"
            + "  \"new-checkout\": true,"
            + "  \"legacy-search\": false,"
            + "  \"canary-search\": { \"enabled\": true, \"grayTags\": [\"blue\", \"green\"] },"
            + "  \"vip-banner\": { \"enabled\": true, \"attributes\": { \"tier\": \"vip\", \"region\": \"cn\" } }"
            + "}"
            + "}";

    @Test
    @DisplayName("解析 flag 对象/布尔，未定义开关 fail-closed 返回 false")
    void parseAndEvaluateBasicFlags() {
        FeatureFlagService service = new FeatureFlagService(() -> JSON, 0);
        assertTrue(service.isEnabled("new-checkout"));
        assertFalse(service.isEnabled("legacy-search"));
        assertFalse(service.isEnabled("not-defined"));
        assertFalse(service.isEnabled(null));
        assertEquals(4, service.allFlags().size());
        assertFalse(service.isEnabled("canary-search"));
        assertTrue(service.isEnabled("canary-search", Collections.emptyMap(), "blue"));
    }

    @Test
    @DisplayName("灰度标签来自当前线程 GrayContext；退出后清理不影响下一次判定")
    void grayTagFromGrayContext() {
        FeatureFlagService service = new FeatureFlagService(() -> JSON, 0);
        try {
            GrayContext.set("green");
            assertTrue(service.isEnabled("canary-search"));
            GrayContext.set("red");
            assertFalse(service.isEnabled("canary-search"));
        } finally {
            GrayContext.clear();
        }
        assertNull(GrayContext.current());
        assertFalse(service.isEnabled("canary-search"));
    }

    @Test
    @DisplayName("必需属性全部匹配才开启，少一个或值不同都不开")
    void attributesRequireAllMatch() {
        FeatureFlagService service = new FeatureFlagService(() -> JSON, 0);
        Map<String, String> vipCn = new HashMap<>();
        vipCn.put("tier", "vip");
        vipCn.put("region", "cn");
        assertTrue(service.isEnabled("vip-banner", vipCn));

        Map<String, String> vipOnly = Collections.singletonMap("tier", "vip");
        assertFalse(service.isEnabled("vip-banner", vipOnly));

        Map<String, String> wrong = new HashMap<>();
        wrong.put("tier", "normal");
        wrong.put("region", "cn");
        assertFalse(service.isEnabled("vip-banner", wrong));
    }

    @Test
    @DisplayName("配置解析失败或加载抛异常时保留上次成功结果")
    void refreshFailureKeepsPrevious() {
        AtomicReference<String> content = new AtomicReference<>(JSON);
        FeatureFlagService service = new FeatureFlagService(content::get, 0);
        assertTrue(service.isEnabled("new-checkout"));

        content.set("{ broken json");
        assertFalse(service.refresh());
        assertTrue(service.isEnabled("new-checkout"));

        content.set("");
        assertFalse(service.refresh());
        assertTrue(service.isEnabled("new-checkout"));
    }

    @Test
    @DisplayName("加载器抛运行时异常不向外扩散，返回 false 且保留旧值")
    void loaderExceptionIsSwallowed() {
        AtomicReference<String> content = new AtomicReference<>(JSON);
        FeatureFlagService service = new FeatureFlagService(() -> {
            String s = content.get();
            if ("boom".equals(s)) {
                throw new IllegalStateException("server down");
            }
            return s;
        }, 0);
        assertTrue(service.isEnabled("new-checkout"));
        content.set("boom");
        assertFalse(service.refresh());
        assertTrue(service.isEnabled("new-checkout"));
    }

    @Test
    @DisplayName("支持顶层直接 map（无 flags 包装），按刷新间隔重新加载")
    void topLevelMapAndRefreshInterval() {
        Map<String, String> attrs = new HashMap<>();
        attrs.put("tier", "vip");
        attrs.put("region", "cn");
        String topLevel = "{\"new-checkout\": true, \"vip-banner\": {\"enabled\": true, \"attributes\": {\"tier\": \"vip\", \"region\": \"cn\"}}}";
        AtomicInteger loads = new AtomicInteger();
        FeatureFlagService service = new FeatureFlagService(() -> {
            loads.incrementAndGet();
            return topLevel;
        }, 0);
        assertTrue(service.isEnabled("new-checkout"));
        assertTrue(service.isEnabled("vip-banner", attrs, null));
        assertEquals(1, loads.get());
        assertTrue(service.refresh());
        assertEquals(2, loads.get());
    }
}
