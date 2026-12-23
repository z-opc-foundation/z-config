package com.zifang.z.config.client;

import com.zifang.z.config.common.connect.CommandType;
import com.zifang.z.config.common.connect.message.HeartbeatMessage;
import com.zifang.z.config.common.connect.message.NormalMessage;
import com.zifang.z.config.common.connect.message.NormalResponse;
import com.zifang.z.config.common.connect.serializer.JsonSerializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessageSerializationTest {

    private final JsonSerializer serializer = new JsonSerializer();

    @Test
    @DisplayName("NormalMessage 可 JSON 往返（commandType 为 int 后 JsonUtil 能填回）")
    void normalMessageRoundTrip() throws Exception {
        NormalMessage msg = new NormalMessage("LISTENER_CONFIG_REQUEST", "{\"nameSpace\":\"application\"}");
        byte[] bytes = serializer.serialize(msg);
        NormalMessage back = serializer.deserialize(bytes, NormalMessage.class);
        assertNotNull(back);
        assertEquals("LISTENER_CONFIG_REQUEST", back.getBizCommand());
        assertEquals("{\"nameSpace\":\"application\"}", back.getParams());
        assertEquals(CommandType.NORMAL_MESSAGE.getCode(), back.getCommandType());
        assertTrue(back.getTimestamp() > 0);
    }

    @Test
    @DisplayName("HeartbeatMessage / NormalResponse 可 JSON 往返")
    void heartbeatAndResponseRoundTrip() throws Exception {
        HeartbeatMessage hb = new HeartbeatMessage(CommandType.HEARTBEAT_REQUEST);
        HeartbeatMessage hbBack = serializer.deserialize(serializer.serialize(hb), HeartbeatMessage.class);
        assertNotNull(hbBack);
        assertEquals(CommandType.HEARTBEAT_REQUEST, hbBack.getCommand());

        NormalResponse resp = new NormalResponse(true, "ok");
        resp.setBizCommandType("LISTENER_CONFIG_RESPONSE");
        NormalResponse respBack = serializer.deserialize(serializer.serialize(resp), NormalResponse.class);
        assertNotNull(respBack);
        assertTrue(respBack.isSuccess());
        assertEquals("LISTENER_CONFIG_RESPONSE", respBack.getBizCommandType());
        assertEquals(CommandType.NORMAL_RESPONSE.getCode(), respBack.getCommandType());
    }
}
