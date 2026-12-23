package com.zifang.z.config.starter.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Z-Config Spring Boot 配置属性。
 *
 * <pre>
 * z:
 *   config:
 *     enabled: true                       # 启用 ZConfigService + ZNamingService 自动装配
 *     server-addr: localhost:8848         # Z-Config server 地址
 *     namespace: default                  # namespace 隔离
 *     username:                           # 可选, 鉴权
 *     password:
 *     connect-timeout-ms: 5000
 *     long-poll-timeout-ms: 30000
 *     auto-refresh: true                  # 配置变更自动刷新 (ZConfigListenerManager)
 * </pre>
 */
@ConfigurationProperties(prefix = "z.config")
public class ZConfigProperties {

    /** 是否启用 Z-Config 自动装配. 默认 false. */
    private boolean enabled = false;

    /** Z-Config server 地址 (host:port). 必填. 支持逗号分隔多个地址用于故障转移，如 "host1:8848,host2:8848". */
    private String serverAddr;

    /** Namespace 隔离. 必填. */
    private String namespace = "default";

    /** 鉴权用户名 (可选). */
    private String username;

    /** 鉴权密码 (可选). */
    private String password;

    /** 服务间内部调用令牌 (可选), 经 X-Z-Internal-Token 头传给宿主 SSO 闸门. */
    private String internalToken;

    /** 连接超时 (ms). */
    private long connectTimeoutMs = 5000;

    /** 长轮询超时 (ms) — server hold 住直到配置变更或超时. */
    private long longPollTimeoutMs = 30000;

    /** 是否自动监听配置变更 + 触发回调. */
    private boolean autoRefresh = true;

    /** Naming 实例注册配置. */
    private final Naming naming = new Naming();

    /** 特性开关配置. */
    private final FeatureFlag featureFlag = new FeatureFlag();

    /** 应用启动配置（Nacos 风格 application 命名空间，dataId 默认取 spring.application.name）. */
    private final Application application = new Application();

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getServerAddr() { return serverAddr; }
    public void setServerAddr(String serverAddr) { this.serverAddr = serverAddr; }

    public String getNamespace() { return namespace; }
    public void setNamespace(String namespace) { this.namespace = namespace; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getInternalToken() { return internalToken; }
    public void setInternalToken(String internalToken) { this.internalToken = internalToken; }

    public long getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(long connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }

    public long getLongPollTimeoutMs() { return longPollTimeoutMs; }
    public void setLongPollTimeoutMs(long longPollTimeoutMs) { this.longPollTimeoutMs = longPollTimeoutMs; }

    public boolean isAutoRefresh() { return autoRefresh; }
    public void setAutoRefresh(boolean autoRefresh) { this.autoRefresh = autoRefresh; }

    public Naming getNaming() { return naming; }

    public FeatureFlag getFeatureFlag() { return featureFlag; }

    public Application getApplication() { return application; }

    /** 应用启动配置相关配置. */
    public static class Application {

        /** 是否在启动时拉取应用配置 dataId. 默认 true（仍需 z.config.enabled=true）. */
        private boolean enabled = true;

        /** 应用配置所在命名空间. 默认 application. */
        private String namespace = "application";

        /** 应用配置所在 group. 默认 DEFAULT_GROUP. */
        private String group = "DEFAULT_GROUP";

        /** 应用配置 dataId. 留空时取 spring.application.name（即 repo 名，如 z-opc / z-team）. */
        private String dataId;

        /** 启动拉取超时 (ms). */
        private long timeoutMs = 3000;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public String getNamespace() { return namespace; }
        public void setNamespace(String namespace) { this.namespace = namespace; }

        public String getGroup() { return group; }
        public void setGroup(String group) { this.group = group; }

        public String getDataId() { return dataId; }
        public void setDataId(String dataId) { this.dataId = dataId; }

        public long getTimeoutMs() { return timeoutMs; }
        public void setTimeoutMs(long timeoutMs) { this.timeoutMs = timeoutMs; }
    }

    /** Naming 实例注册相关配置. */
    public static class Naming {

        /** 应用就绪后自动把 (spring.application.name, ip, server.port) 注册到 Z-Config. 默认 true. */
        private boolean autoRegister = true;

        /** 注册用的 IP 覆写. 默认取本机非回环 IPv4. */
        private String ip;

        public boolean isAutoRegister() { return autoRegister; }
        public void setAutoRegister(boolean autoRegister) { this.autoRegister = autoRegister; }

        public String getIp() { return ip; }
        public void setIp(String ip) { this.ip = ip; }
    }

    /** 特性开关数据源相关配置. */
    public static class FeatureFlag {

        /** 是否装配 FeatureFlagService bean. 默认 true（仍需 z.config.enabled=true）. */
        private boolean enabled = true;

        /** 开关配置所在的 group. */
        private String group = "DEFAULT_GROUP";

        /** 开关配置 dataId. */
        private String dataId = "feature-flags";

        /** 本地缓存刷新间隔 (ms), 0 表示不自动刷新. */
        private long refreshIntervalMs = 10000;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public String getGroup() { return group; }
        public void setGroup(String group) { this.group = group; }

        public String getDataId() { return dataId; }
        public void setDataId(String dataId) { this.dataId = dataId; }

        public long getRefreshIntervalMs() { return refreshIntervalMs; }
        public void setRefreshIntervalMs(long refreshIntervalMs) { this.refreshIntervalMs = refreshIntervalMs; }
    }
}
