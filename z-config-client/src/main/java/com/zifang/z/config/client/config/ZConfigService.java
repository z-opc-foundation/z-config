package com.zifang.z.config.client.config;

import com.zifang.util.core.meta.Result;
import com.zifang.z.config.client.config.listener.ZConfigListener;
import com.zifang.z.config.common.model.PollResponse;

public interface ZConfigService {

    void handleServerResponse(PollResponse response);

    void rebuildListenerManager();

    /**
     * 注册配置监听（参数顺序与实现一致：group, dataId, listener）.
     */
    void addListener(String group, String dataId, ZConfigListener listener);

    /**
     * 注册配置监听（显式指定 namespace，覆盖客户端默认 namespace）.
     */
    default void addListener(String namespace, String group, String dataId, ZConfigListener listener) {
        addListener(group, dataId, listener);
    }

    Result<String> getConfig(String group, String dataId, long timeout);

    /**
     * 读取配置（三层缓存：内存 -> 本地快照 -> 服务端拉取）.
     */
    default String getConfig(String dataId, String group) {
        return null;
    }

    /**
     * 保存配置信息
     *
     * @param group   组
     * @param dataId  数据id
     * @param content 数据体
     */
    Result<String> saveConfig(String group, String dataId, String content);
}
