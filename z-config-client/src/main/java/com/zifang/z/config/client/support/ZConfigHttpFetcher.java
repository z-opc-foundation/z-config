package com.zifang.z.config.client.support;

import com.zifang.util.core.meta.Result;
import com.zifang.z.config.common.model.config.ZConfigQueryRequest;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;

/**
 * 轻量 HTTP 拉取工具：不建立 Netty 长连接，只按 serverAddr（逗号分隔，逐个尝试）拉一次配置。
 *
 * <p>供 Spring Boot 启动期（EnvironmentPostProcessor）在容器刷新前读取应用配置使用。
 * 所有 Server 不可用或配置为空时返回 {@code null}，由调用方走本地默认值。</p>
 */
public final class ZConfigHttpFetcher {

    private static final Logger log = LogManager.getLogger(ZConfigHttpFetcher.class);

    private ZConfigHttpFetcher() {
    }

    private static final String SNAPSHOT_ROOT = System.getProperty("user.home") + "/.zconfig/snapshot";

    /**
     * @return 配置内容；服务端不可达/不存在时回退本地快照（与运行期 Nacos 风格快照同路径）
     */
    public static String fetch(String serverAddr, String namespace, String internalToken,
                               String group, String dataId, long timeoutMs) {
        if (dataId == null || dataId.trim().isEmpty()) {
            return null;
        }
        String remote = fetchRemote(serverAddr, namespace, internalToken, group, dataId, timeoutMs);
        if (remote != null) {
            writeSnapshot(namespace, group, dataId, remote);
            return remote;
        }
        String snapshot = readSnapshot(namespace, group, dataId);
        if (snapshot != null) {
            log.info("[z-config] 服务端不可达/未命中，使用本地快照: {}/{}/{}", namespace, group, dataId);
        }
        return snapshot;
    }

    private static String fetchRemote(String serverAddr, String namespace, String internalToken,
                                      String group, String dataId, long timeoutMs) {
        if (serverAddr == null || serverAddr.trim().isEmpty()) {
            return null;
        }
        for (String raw : serverAddr.split(",")) {
            String addr = raw.trim();
            if (addr.isEmpty()) {
                continue;
            }
            int idx = addr.lastIndexOf(':');
            if (idx <= 0 || idx == addr.length() - 1) {
                log.warn("[z-config] 无效的 server 地址（应为 host:port），跳过: {}", addr);
                continue;
            }
            String host = addr.substring(0, idx);
            int port;
            try {
                port = Integer.parseInt(addr.substring(idx + 1));
            } catch (NumberFormatException e) {
                log.warn("[z-config] 无效的端口，跳过: {}", addr);
                continue;
            }
            try {
                ConfigCallClient client = new ConfigCallClient(host, port, internalToken, timeoutMs);
                Result<String> r = client.getConfig(ZConfigQueryRequest.of(namespace, group, dataId));
                if (r != null && r.isSuccess() && r.getData() != null) {
                    return r.getData();
                }
                log.debug("[z-config] 从 {}:{} 拉取配置未命中: ns={}, group={}, dataId={}",
                        host, port, namespace, group, dataId);
            } catch (Exception e) {
                log.warn("[z-config] 从 {}:{} 拉取配置失败: {}", host, port, e.getMessage());
            }
        }
        return null;
    }

    static Path snapshotPath(String namespace, String group, String dataId) {
        String ns = (namespace == null || namespace.trim().isEmpty()) ? "default" : namespace.trim();
        String safeName = ((group == null ? "DEFAULT_GROUP" : group) + "_" + dataId)
                .replaceAll("[^a-zA-Z0-9._\\-]", "_");
        return Paths.get(SNAPSHOT_ROOT, ns, safeName + ".snapshot");
    }

    static void writeSnapshot(String namespace, String group, String dataId, String content) {
        if (content == null) {
            return;
        }
        Path path = snapshotPath(namespace, group, dataId);
        try {
            Files.createDirectories(path.getParent());
            Files.write(path, content.getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            log.warn("[z-config] 写入本地快照失败: {}: {}", path, e.getMessage());
        }
    }

    static String readSnapshot(String namespace, String group, String dataId) {
        Path path = snapshotPath(namespace, group, dataId);
        try {
            if (Files.exists(path)) {
                return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            log.warn("[z-config] 读取本地快照失败: {}: {}", path, e.getMessage());
        }
        return null;
    }
}
