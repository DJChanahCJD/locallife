package com.locallife.utils;

import lombok.Data;

import java.time.LocalDateTime;

// 用于为热点数据提供逻辑过期
@Data
public class RedisData {
    private LocalDateTime expireTime;   // 逻辑过期时间
    private Object data;
}
