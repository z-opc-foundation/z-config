package com.zifang.z.config.common;

public class Constance {

    public static final String NAME_SPACE = "namespace";
    public static final String GROUP = "group";
    public static final String DATA_ID = "dataId";
    public static final String SERVICE = "service";
    public static final String SERVICE_ADDR = "serverAddr";

    /**
     * 默认命名空间：未指定 namespace 时服务端回退到该值
     */
    public static final String DEFAULT_NAMESPACE = "DEFAULT_NAMESPACE";

    /**
     * 应用配置命名空间：各 repo web 的启动配置（dataId = repo 名，如 z-team）统一落在这里
     */
    public static final String APPLICATION_NAMESPACE = "application";

    /**
     * 默认分组（对齐 Nacos）
     */
    public static final String DEFAULT_GROUP = "DEFAULT_GROUP";

    /**
     * 监听配置 / 订阅注册中心的默认端口
     */
    public static final int serveBindPort = 12888;

}
