package com.zifang.z.config.common.connect.message;

import com.zifang.z.config.common.connect.CommandType;

public class HeartbeatMessage extends Message {


    // 心跳消息无额外数据，可扩展添加设备ID等
    // 无参构造供 JSON 反序列化（JsonUtil 需要无参构造走字段绑定，否则会拿唯一带参构造按参数名匹配）
    public HeartbeatMessage() {
    }

    public HeartbeatMessage(CommandType commandType) {
        super.setCommandType(commandType.getCode());
        super.setTimestamp(System.currentTimeMillis());
    }

    @Override
    public CommandType getCommand() {
        return CommandType.getByCode(super.getCommandType());
    }
}