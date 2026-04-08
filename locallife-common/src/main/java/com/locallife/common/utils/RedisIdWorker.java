package com.locallife.common.utils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import javax.annotation.Resource;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class RedisIdWorker {

    @Resource
    private StringRedisTemplate stringRedisTemplate;
    
    /**
     * 开始时间戳
     */
    private static final long BEGIN_TIMESTAMP = 1640995200L;    // 2022/1/1 0:0:0

    /**
     * 序列号的位数
     */
    private static final int COUNT_BITS = 32;

    public synchronized long nextId(String keyPrefix) {
        // 生成时间戳
        long timestamp = System.currentTimeMillis() - BEGIN_TIMESTAMP; 

        // 生成序列号
        String date = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy:MM:dd"));
        long count = stringRedisTemplate.opsForValue().increment("icr:" + keyPrefix + ":" + date);

        // 拼接（64位long, 0符号位 + 31时间戳 + 32 序列号）
        return ((timestamp << COUNT_BITS) & Long.MAX_VALUE) | count;
    }
}