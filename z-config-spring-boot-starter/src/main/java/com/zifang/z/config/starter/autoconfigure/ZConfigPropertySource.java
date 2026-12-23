package com.zifang.z.config.starter.autoconfigure;

import org.springframework.core.env.MapPropertySource;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 由 z-config 应用配置（application 命名空间，dataId = repo 名）承载的 PropertySource。
 *
 * <p>内容可原位替换（配置中心推送时刷新），供 {@link ZConfigApplicationManager} 热更新使用。</p>
 */
public class ZConfigPropertySource extends MapPropertySource {

    public ZConfigPropertySource(String name, Map<String, Object> source) {
        super(name, new LinkedHashMap<>(source));
    }

    @SuppressWarnings("unchecked")
    public void replace(Map<String, Object> newValues) {
        Map<String, Object> target = (Map<String, Object>) getSource();
        target.clear();
        target.putAll(newValues);
    }
}
