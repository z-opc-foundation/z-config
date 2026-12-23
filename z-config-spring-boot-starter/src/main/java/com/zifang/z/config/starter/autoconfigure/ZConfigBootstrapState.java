package com.zifang.z.config.starter.autoconfigure;

/**
 * 启动期应用配置引导结果（EnvironmentPostProcessor 写入，运行期 bean 读取以挂接长连接监听）.
 */
public class ZConfigBootstrapState {

    private static volatile ZConfigBootstrapState current;

    private final String namespace;
    private final String group;
    private final String dataId;
    private final ZConfigPropertySource propertySource;

    public ZConfigBootstrapState(String namespace, String group, String dataId, ZConfigPropertySource propertySource) {
        this.namespace = namespace;
        this.group = group;
        this.dataId = dataId;
        this.propertySource = propertySource;
    }

    public static void set(ZConfigBootstrapState state) {
        current = state;
    }

    public static ZConfigBootstrapState get() {
        return current;
    }

    public static void clear() {
        current = null;
    }

    public String getNamespace() {
        return namespace;
    }

    public String getGroup() {
        return group;
    }

    public String getDataId() {
        return dataId;
    }

    public ZConfigPropertySource getPropertySource() {
        return propertySource;
    }
}
