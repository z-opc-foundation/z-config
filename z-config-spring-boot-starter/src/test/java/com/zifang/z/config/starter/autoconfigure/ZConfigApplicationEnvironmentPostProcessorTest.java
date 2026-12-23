package com.zifang.z.config.starter.autoconfigure;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class ZConfigApplicationEnvironmentPostProcessorTest {

    private static HttpServer startFakeServer(String content, String[] capturedPath) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/config/getConfig", exchange -> {
            if (capturedPath != null) {
                capturedPath[0] = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            }
            String body = "{\"success\":true,\"code\":200,\"message\":\"ok\",\"data\":"
                    + com.zifang.util.json.JsonUtil.toJson(content) + "}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.setExecutor(null);
        server.start();
        return server;
    }

    private static StandardEnvironment baseEnv(String serverAddr, String dataId) {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                "z.config.enabled", "true",
                "z.config.server-addr", serverAddr,
                "spring.application.name", dataId
        )));
        return env;
    }

    @Test
    @DisplayName("z.config.enabled 未开时跳过，Environment 不变")
    void disabledSkips() {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                "z.config.enabled", "false",
                "z.config.server-addr", "127.0.0.1:1",
                "spring.application.name", "z-opc"
        )));
        ZConfigBootstrapState.clear();
        new ZConfigApplicationEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());
        assertNull(env.getProperty("some.remote.key"));
        assertNull(ZConfigBootstrapState.get());
    }

    @Test
    @DisplayName("启动期按 application 命名空间 + spring.application.name 拉取 YAML 并插入 Environment")
    void loadsApplicationConfig() throws Exception {
        String[] captured = new String[1];
        String yaml = "demo:\n  greet: hello-from-z-config\n  count: 42\n";
        HttpServer server = startFakeServer(yaml, captured);
        try {
            String addr = "127.0.0.1:" + server.getAddress().getPort();
            StandardEnvironment env = baseEnv(addr, "z-demo");
            ZConfigBootstrapState.clear();
            new ZConfigApplicationEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());

            assertEquals("hello-from-z-config", env.getProperty("demo.greet"));
            assertEquals("42", env.getProperty("demo.count"));
            assertNotNull(captured[0]);
            assertTrueContains(captured[0], "\"nameSpace\":\"application\"");
            assertTrueContains(captured[0], "\"dataId\":\"z-demo\"");

            ZConfigBootstrapState state = ZConfigBootstrapState.get();
            assertNotNull(state);
            assertEquals("application", state.getNamespace());
            assertEquals("DEFAULT_GROUP", state.getGroup());
            assertEquals("z-demo", state.getDataId());
            state.getPropertySource().replace(Map.of("demo.greet", "updated"));
            assertEquals("updated", env.getProperty("demo.greet"));
        } finally {
            server.stop(0);
            ZConfigBootstrapState.clear();
        }
    }

    @Test
    @DisplayName("服务端不可达时不阻断启动，走本地默认值")
    void unreachableDoesNotFail() {
        StandardEnvironment env = baseEnv("127.0.0.1:1", "z-demo");
        env.getPropertySources().addFirst(new MapPropertySource("defaults", Map.of("demo.greet", "local-default")));
        ZConfigBootstrapState.clear();
        new ZConfigApplicationEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());
        assertEquals("local-default", env.getProperty("demo.greet"));
        // 启动期未拉到也保留状态：运行期长连接上线后可热推覆盖
        assertNotNull(ZConfigBootstrapState.get());
    }

    @Test
    @DisplayName("支持 Properties 内容与显式 data-id 覆盖")
    void parsesPropertiesAndExplicitDataId() throws Exception {
        HttpServer server = startFakeServer("a.b=1\n", null);
        try {
            StandardEnvironment env = new StandardEnvironment();
            env.getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                    "z.config.enabled", "true",
                    "z.config.server-addr", "127.0.0.1:" + server.getAddress().getPort(),
                    "z.config.application.data-id", "custom-id"
            )));
            new ZConfigApplicationEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());
            assertEquals("1", env.getProperty("a.b"));
        } finally {
            server.stop(0);
            ZConfigBootstrapState.clear();
        }
    }

    @Test
    @DisplayName("服务端不可达时回退本地快照（Nacos 风格），拉取成功则刷新快照")
    void fallsBackToLocalSnapshot() throws Exception {
        // 第一次成功拉取 → 写快照
        HttpServer server = startFakeServer("demo:\n  greet: from-remote\n", null);
        String key = "z-snapshot-demo-" + System.nanoTime();
        try {
            StandardEnvironment env = baseEnv("127.0.0.1:" + server.getAddress().getPort(), key);
            new ZConfigApplicationEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());
            assertEquals("from-remote", env.getProperty("demo.greet"));
        } finally {
            server.stop(0);
        }
        // 第二次换不可达地址 → 回退快照
        try {
            StandardEnvironment env2 = baseEnv("127.0.0.1:1", key);
            new ZConfigApplicationEnvironmentPostProcessor().postProcessEnvironment(env2, new SpringApplication());
            assertEquals("from-remote", env2.getProperty("demo.greet"));
        } finally {
            ZConfigBootstrapState.clear();
            java.nio.file.Files.deleteIfExists(java.nio.file.Paths.get(
                    System.getProperty("user.home"), ".zconfig", "snapshot", "application",
                    "DEFAULT_GROUP_" + key + ".snapshot"));
        }
    }

    @Test
    @DisplayName("解析器兼容 YAML 与 Properties")
    void parserHandlesBothFormats() {
        Map<String, Object> y = ZConfigContentParser.parse("x:\n  y: 1\n", "t");
        assertEquals("1", String.valueOf(y.get("x.y")));
        Map<String, Object> p = ZConfigContentParser.parse("x.y=1\n", "t");
        assertEquals("1", p.get("x.y"));
    }

    private static void assertTrueContains(String text, String expected) {
        if (!text.contains(expected)) {
            throw new AssertionError("期望包含 " + expected + "，实际: " + text);
        }
    }
}
