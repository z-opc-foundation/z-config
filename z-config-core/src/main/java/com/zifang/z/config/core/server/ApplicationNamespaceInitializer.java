package com.zifang.z.config.core.server;

import com.zifang.z.config.common.Constance;
import com.zifang.z.config.core.domain.entity.ZNamespace;
import com.zifang.z.config.core.domain.service.IZNamespaceService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 启动时确保 {@code application} 命名空间存在（对齐 Nacos 的 public 命名空间）.
 *
 * <p>各 repo web 的启动配置（dataId = repo 名，如 {@code z-team}、{@code z-opc}）统一放在该命名空间下。
 * 已存在则不动；初始化失败只记日志，不阻断服务启动。</p>
 */
@Component
public class ApplicationNamespaceInitializer {

    private static final Logger log = LogManager.getLogger(ApplicationNamespaceInitializer.class);

    @Resource
    private IZNamespaceService zNamespaceService;

    @PostConstruct
    public void init() {
        try {
            if (zNamespaceService.findByNamespaceId(Constance.APPLICATION_NAMESPACE) != null) {
                return;
            }
            ZNamespace ns = new ZNamespace();
            ns.setNamespaceId(Constance.APPLICATION_NAMESPACE);
            ns.setNamespaceName("应用启动配置");
            ns.setNamespaceDesc("各应用启动配置命名空间，dataId 为 repo 名（如 z-team / z-opc）");
            ns.setConfigCount(0);
            ns.setMaxConfigCount(10000);
            ns.setEnabled(true);
            ns.setGmtCreate(LocalDateTime.now());
            ns.setGmtModified(LocalDateTime.now());
            zNamespaceService.save(ns);
            log.info("已初始化命名空间: {}", Constance.APPLICATION_NAMESPACE);
        } catch (Exception e) {
            log.warn("初始化命名空间 {} 失败（忽略，不阻断启动）: {}", Constance.APPLICATION_NAMESPACE, e.getMessage());
        }
    }
}
