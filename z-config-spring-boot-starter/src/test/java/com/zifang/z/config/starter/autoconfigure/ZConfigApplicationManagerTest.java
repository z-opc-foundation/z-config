package com.zifang.z.config.starter.autoconfigure;

import com.zifang.util.core.meta.Result;
import com.zifang.z.config.client.config.ZConfigService;
import com.zifang.z.config.client.config.listener.ZConfigListener;
import com.zifang.z.config.starter.properties.ZConfigProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ZConfigApplicationManagerTest {

    static class FakeZConfigService implements ZConfigService {
        final Map<String, ZConfigListener> listeners = new HashMap<>();
        String initial;

        @Override
        public void handleServerResponse(com.zifang.z.config.common.model.PollResponse response) {
        }

        @Override
        public void rebuildListenerManager() {
        }

        @Override
        public void addListener(String group, String dataId, ZConfigListener listener) {
            addListener("default", group, dataId, listener);
        }

        @Override
        public void addListener(String namespace, String group, String dataId, ZConfigListener listener) {
            listeners.put(namespace + "/" + group + "/" + dataId, listener);
        }

        @Override
        public Result<String> getConfig(String group, String dataId, long timeout) {
            return Result.success(initial);
        }

        @Override
        public Result<String> saveConfig(String group, String dataId, String content) {
            return Result.success("ok");
        }
    }

    @ConfigurationProperties(prefix = "demo")
    public static class DemoProps {
        private String greet = "code-default";

        public String getGreet() {
            return greet;
        }

        public void setGreet(String greet) {
            this.greet = greet;
        }
    }

    @com.zifang.z.config.starter.ZConfigListener(dataId = "z-demo.legacy")
    public static class LegacyAnnotated {
        final AtomicReference<String> received = new AtomicReference<>();

        public void onConfigChanged(String content) {
            received.set(content);
        }
    }

    @Configuration
    @EnableConfigurationProperties(DemoProps.class)
    static class TestConfig {
        @Bean
        FakeZConfigService fakeZConfigService() {
            return new FakeZConfigService();
        }
    }

    @Test
    @DisplayName("推送到达后原位刷新 PropertySource 并重新绑定 @ConfigurationProperties；@ZConfigListener bean 自动注册回调")
    void pushRefreshesPropertySourceAndAnnotatedBeans() {
        AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext();
        ctx.register(TestConfig.class, ZConfigApplicationManagerTest.LegacyAnnotated.class);
        Map<String, Object> initial = new HashMap<>();
        initial.put("demo.greet", "remote-initial");
        ZConfigPropertySource ps = new ZConfigPropertySource("z-config-application[application/DEFAULT_GROUP/z-demo]", initial);
        ctx.getEnvironment().getPropertySources().addFirst(ps);
        FakeZConfigService fake = new FakeZConfigService();
        ZConfigProperties props = new ZConfigProperties();
        ctx.registerBean(FakeZConfigService.class, () -> fake);
        ctx.registerBean(ZConfigApplicationManager.class,
                () -> new ZConfigApplicationManager(fake, props,
                        (org.springframework.core.env.ConfigurableEnvironment) ctx.getEnvironment(), ctx));
        // 上下文刷新前设置启动状态
        ZConfigBootstrapState.set(new ZConfigBootstrapState("application", "DEFAULT_GROUP", "z-demo", ps));
        ctx.refresh();

        // 启动期值已绑定到 @ConfigurationProperties
        DemoProps demoProps = ctx.getBean(DemoProps.class);
        assertEquals("remote-initial", demoProps.getGreet());

        // 推送新内容 → PropertySource 原位更新 + rebind
        ZConfigListener appListener = fake.listeners.get("application/DEFAULT_GROUP/z-demo");
        org.junit.jupiter.api.Assertions.assertNotNull(appListener);
        appListener.receiveConfigInfo("demo:\n  greet: pushed-value\n");
        assertEquals("pushed-value", ps.getProperty("demo.greet"));
        assertEquals("pushed-value", demoProps.getGreet());

        // @ZConfigListener 注册 + 回调
        ZConfigListener legacy = fake.listeners.get("default/DEFAULT_GROUP/z-demo.legacy");
        legacy.receiveConfigInfo("raw");
        assertEquals("raw", ctx.getBean(LegacyAnnotated.class).received.get());
        ZConfigBootstrapState.clear();
        ctx.close();
    }
}
