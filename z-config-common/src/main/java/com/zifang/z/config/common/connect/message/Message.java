package com.zifang.z.config.common.connect.message;

import com.zifang.z.config.common.connect.CommandType;


public abstract class Message {

    // 指令类型（对应 CommandType）
    // ⚠ 字段用 int 而不是 short：z-util JsonUtil.convertValue 不认 short/Short（无分支，落回 Integer），
    //   长连接 JSON 反序列化 field.set(short, Integer) 会抛 IllegalArgumentException；
    //   int 走 JsonUtil 的 int 分支，协议写入仍是 2 字节 short（编解码器按 short 读写）。
    private int commandType;

    // 消息时间戳（毫秒级）
    private long timestamp;

    // 业务数据（子类扩展）
    private Object data;

    public abstract CommandType getCommand();

    public short getCommandType() {
        return (short) commandType;
    }

    public void setCommandType(short commandType) {
        this.commandType = commandType;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public Object getData() {
        return data;
    }

    public void setData(Object data) {
        this.data = data;
    }
}