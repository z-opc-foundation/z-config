package com.zifang.z.config.starter.autoconfigure;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.boot.env.PropertiesPropertySourceLoader;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.origin.OriginTrackedValue;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ByteArrayResource;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 应用配置内容解析：兼容 YAML 与 Properties（dataId 无后缀，按内容推断）。
 *
 * <p>先按 YAML 解析（覆盖绝大多数 repo 的 yml 配置），解析失败或结果为空时回退 Properties；
 * 结果统一扁平化为 {@code a.b.c -> 标量字符串}。</p>
 */
final class ZConfigContentParser {

    private static final Log log = LogFactory.getLog(ZConfigContentParser.class);

    private ZConfigContentParser() {
    }

    static Map<String, Object> parse(String content, String name) {
        if (content == null || content.trim().isEmpty()) {
            return new LinkedHashMap<>();
        }
        // 形如 key=value 的行按 Properties 优先（YAML 解析这种文本会给出无意义结果而不是失败）
        boolean looksLikeProperties = java.util.regex.Pattern
                .compile("^\\s*[^#!\\s][^=:\\n]*=", java.util.regex.Pattern.MULTILINE)
                .matcher(content).find();
        if (looksLikeProperties) {
            Map<String, Object> props = tryProperties(content, name);
            if (props != null && !props.isEmpty()) {
                return props;
            }
        }
        Map<String, Object> result = tryYaml(content, name);
        if (result == null || result.isEmpty()) {
            Map<String, Object> props = tryProperties(content, name);
            if (props != null && !props.isEmpty()) {
                return props;
            }
        }
        return result == null ? new LinkedHashMap<>() : result;
    }

    private static Map<String, Object> tryYaml(String content, String name) {
        try {
            List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                    .load(name, new ByteArrayResource(content.getBytes(StandardCharsets.UTF_8)));
            return flatten(sources);
        } catch (Exception e) {
            log.debug("按 YAML 解析失败，回退 Properties: " + e.getMessage());
            return null;
        }
    }

    private static Map<String, Object> tryProperties(String content, String name) {
        try {
            List<PropertySource<?>> sources = new PropertiesPropertySourceLoader()
                    .load(name, new ByteArrayResource(content.getBytes(StandardCharsets.UTF_8)));
            return flatten(sources);
        } catch (Exception e) {
            log.debug("按 Properties 解析失败: " + e.getMessage());
            return null;
        }
    }

    private static Map<String, Object> flatten(List<PropertySource<?>> sources) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (sources == null) {
            return map;
        }
        for (PropertySource<?> ps : sources) {
            Object src = ps.getSource();
            if (src instanceof Map) {
                putFlattened(map, "", (Map<?, ?>) src);
            }
        }
        return map;
    }

    private static void putFlattened(Map<String, Object> out, String prefix, Map<?, ?> src) {
        for (Map.Entry<?, ?> e : src.entrySet()) {
            if (e.getKey() == null) {
                continue;
            }
            String key = prefix.isEmpty() ? String.valueOf(e.getKey()) : prefix + "." + e.getKey();
            Object value = unwrap(e.getValue());
            if (value instanceof Map) {
                putFlattened(out, key, (Map<?, ?>) value);
            } else if (value != null) {
                out.put(key, value);
            }
        }
    }

    private static Object unwrap(Object value) {
        if (value instanceof OriginTrackedValue) {
            return ((OriginTrackedValue) value).getValue();
        }
        return value;
    }
}
