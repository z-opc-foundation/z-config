package com.zifang.z.config.starter.autoconfigure;

import com.zifang.z.config.client.support.ZConfigHttpFetcher;
import com.zifang.z.config.common.Constance;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MutablePropertySources;

import java.util.Map;

/**
 * 启动期应用配置引导（对齐 Nacos 的 application 配置加载）.
 *
 * <p>当 {@code z.config.enabled=true} 且 {@code z.config.application.enabled=true}（默认 true）时：</p>
 * <ol>
 *   <li>解析应用配置坐标：namespace 默认 {@code application}，group 默认 {@code DEFAULT_GROUP}，
 *       dataId 默认取 {@code spring.application.name}（即 repo 名，如 {@code z-opc} / {@code z-team}）；</li>
 *   <li>在容器刷新前经 HTTP 拉取该 dataId 的内容（YAML 或 Properties），解析为扁平的键值并写入
 *       {@link ZConfigPropertySource}，插入到 {@code systemEnvironment} 之后（低于环境变量/命令行参数，
 *       高于本地 application.yml）；</li>
 *   <li>服务端不可达或配置为空时只记日志，不阻断启动 —— 所有配置项在代码里都有默认值。</li>
 * </ol>
 *
 * <p>运行期的长连接监听与热刷新由 {@link ZConfigApplicationManager} 接手。</p>
 */
public class ZConfigApplicationEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final Log log = LogFactory.getLog(ZConfigApplicationEnvironmentPostProcessor.class);

    /** 在 ConfigDataEnvironmentPostProcessor（HIGHEST_PRECEDENCE + 10）之后执行，才能读到 application.yml 里的配置. */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        try {
            doProcess(environment);
        } catch (Exception e) {
            log.warn("[z-config] 启动期加载应用配置失败（忽略，走代码默认值）: " + e.getMessage());
        }
    }

    private void doProcess(ConfigurableEnvironment environment) {
        if (!Boolean.parseBoolean(environment.getProperty("z.config.enabled", "false"))) {
            return;
        }
        if (!Boolean.parseBoolean(environment.getProperty("z.config.application.enabled", "true"))) {
            return;
        }
        String serverAddr = environment.getProperty("z.config.server-addr");
        if (serverAddr == null || serverAddr.trim().isEmpty()) {
            log.warn("[z-config] 未配置 z.config.server-addr，跳过应用配置加载");
            return;
        }
        String namespace = environment.getProperty("z.config.application.namespace", Constance.APPLICATION_NAMESPACE);
        String group = environment.getProperty("z.config.application.group", Constance.DEFAULT_GROUP);
        String dataId = environment.getProperty("z.config.application.data-id");
        if (dataId == null || dataId.trim().isEmpty()) {
            dataId = environment.getProperty("spring.application.name");
        }
        if (dataId == null || dataId.trim().isEmpty()) {
            log.warn("[z-config] 未配置 z.config.application.data-id 且无 spring.application.name，跳过应用配置加载");
            return;
        }
        dataId = dataId.trim();
        String internalToken = environment.getProperty("z.config.internal-token");
        long timeoutMs = parseLong(environment.getProperty("z.config.application.timeout-ms"), 3000L);

        String content = ZConfigHttpFetcher.fetch(serverAddr, namespace, internalToken, group, dataId, timeoutMs);
        Map<String, Object> values = ZConfigContentParser.parse(content, "z-config:" + dataId);
        ZConfigPropertySource propertySource = new ZConfigPropertySource(
                "z-config-application[" + namespace + "/" + group + "/" + dataId + "]", values);
        MutablePropertySources sources = environment.getPropertySources();
        if (sources.contains("systemEnvironment")) {
            sources.addAfter("systemEnvironment", propertySource);
        } else {
            sources.addLast(propertySource);
        }
        ZConfigBootstrapState.set(new ZConfigBootstrapState(namespace, group, dataId, propertySource));
        if (content == null) {
            log.info("[z-config] 应用配置未命中或服务端不可达，走代码默认值: " + namespace + "/" + group + "/" + dataId);
        } else {
            log.info("[z-config] 已加载应用配置: " + namespace + "/" + group + "/" + dataId
                    + " (" + values.size() + " keys)");
        }
    }

    private static long parseLong(String value, long defaultValue) {
        if (value == null || value.trim().isEmpty()) {
            return defaultValue;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
