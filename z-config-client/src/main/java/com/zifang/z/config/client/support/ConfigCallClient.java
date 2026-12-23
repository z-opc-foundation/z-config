package com.zifang.z.config.client.support;

import com.zifang.util.core.meta.Result;
import com.zifang.util.core.meta.page.Pageable;
import com.zifang.util.http.client.HttpExecutionResult;
import com.zifang.util.http.client.HttpExecutor;
import com.zifang.util.json.JsonUtil;
import com.zifang.util.json.define.TypeReference;
import com.zifang.util.json.model.JsonObject;
import com.zifang.z.config.common.model.ZConfigDTO;
import com.zifang.z.config.common.model.config.ZConfigPageRequest;
import com.zifang.z.config.common.model.config.ZConfigQueryRequest;
import com.zifang.z.config.common.model.config.ZConfigSaveRequest;

import java.util.HashMap;
import java.util.Map;

public class ConfigCallClient {

    private final String serverHost;
    private final int serverPort;
    private final Map<String, String> headers;
    private final HttpExecutor httpExecutor;

    public ConfigCallClient(String serverHost, int serverPort) {
        this(serverHost, serverPort, null);
    }

    public ConfigCallClient(String serverHost, int serverPort, String internalToken) {
        this(serverHost, serverPort, internalToken, 0L);
    }

    /**
     * @param timeoutMs 连接/读/写超时（毫秒），<=0 走默认执行器超时
     */
    public ConfigCallClient(String serverHost, int serverPort, String internalToken, long timeoutMs) {
        this.serverHost = serverHost;
        this.serverPort = serverPort;
        Map<String, String> h = new HashMap<>();
        h.put("Content-Type", "application/json");
        if (internalToken != null && !internalToken.trim().isEmpty()) {
            h.put("X-Z-Internal-Token", internalToken);
        }
        this.headers = h;
        this.httpExecutor = timeoutMs > 0
                ? new HttpExecutor(timeoutMs, timeoutMs, timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
                : HttpExecutor.getDefault();
    }

    private String base() {
        return "http://" + serverHost + ":" + serverPort + "/api/config";
    }

    public Result<String> getConfig(ZConfigQueryRequest request) {
        return doPost("/getConfig", request, String.class);
    }

    public Result<String> saveConfig(ZConfigSaveRequest request) {
        return doPost("/saveConfig", request, String.class);
    }

    public Result<Pageable<ZConfigDTO>> pageConfig(ZConfigPageRequest request) {
        // 泛型参数描述的是 data 本身（Pageable<ZConfigDTO>），不是整个信封
        return doPost("/pageConfig", request,
                new TypeReference<Pageable<ZConfigDTO>>() {
                });
    }

    private <T> Result<T> doPost(String path, Object body, Class<T> dataClass) {
        String jsonBody = JsonUtil.toJson(body);
        HttpExecutionResult r = httpExecutor.executeByMethodUrl(
                "POST", base() + path, headers, jsonBody);
        if (!r.isSuccess()) { return fail(r.getError() == null ? "http error" : r.getError()); }
        return parseJsonResult(r.getBody(), dataClass);
    }

    private <T> Result<T> doPost(String path, Object body, TypeReference<T> ref) {
        String jsonBody = JsonUtil.toJson(body);
        HttpExecutionResult r = httpExecutor.executeByMethodUrl(
                "POST", base() + path, headers, jsonBody);
        if (!r.isSuccess()) { return fail(r.getError() == null ? "http error" : r.getError()); }
        return parseJsonResult(r.getBody(), ref);
    }

    private <T> Result<T> parseJsonResult(String body, Class<T> dataClass) {
        if (body == null || body.isEmpty()) { return fail("empty response"); }
        try {
            JsonObject json = JsonUtil.parseObject(body);
            Boolean success = json.getBoolean("success");
            if (success == null || !success) {
                String msg = json.getString("message");
                return Result.fail(msg != null ? msg : "request failed");
            }
            return Result.<T>success().data(JsonEnvelope.readData(json, dataClass));
        } catch (Exception e) {
            return fail("parse failed: " + e.getMessage());
        }
    }

    private <T> Result<T> parseJsonResult(String body, TypeReference<T> ref) {
        if (body == null || body.isEmpty()) { return fail("empty response"); }
        try {
            JsonObject json = JsonUtil.parseObject(body);
            Boolean success = json.getBoolean("success");
            if (success == null || !success) {
                String msg = json.getString("message");
                return Result.fail(msg != null ? msg : "request failed");
            }
            return Result.<T>success().data(JsonEnvelope.readData(json, ref));
        } catch (Exception e) {
            return fail("parse failed: " + e.getMessage());
        }
    }

    private <T> Result<T> fail(String msg) {
        return Result.fail(msg);
    }
}
