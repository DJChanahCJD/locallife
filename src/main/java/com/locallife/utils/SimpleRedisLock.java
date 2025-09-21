package com.locallife.utils;

import java.util.Collections;
import java.util.concurrent.TimeUnit;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import cn.hutool.core.lang.UUID;

public class SimpleRedisLock implements ILock{

    private String name;
    private StringRedisTemplate stringRedisTemplate;
    private static final String KEY_PREFIX = "lock:";
    private static final String ID_PREFIX = UUID.randomUUID().toString(true) + "-"; //  不带-的uuid

    // lua脚本
    private static final DefaultRedisScript<Long> LUA_SCRIPT;
    static {
        LUA_SCRIPT = new DefaultRedisScript<>();
        LUA_SCRIPT.setLocation(new ClassPathResource("unlock.lua"));
        LUA_SCRIPT.setResultType(Long.class);
    }

    public SimpleRedisLock(String name, StringRedisTemplate stringRedisTemplate) {
        this.name = name;
        this.stringRedisTemplate = stringRedisTemplate;
    }
    @Override
    public boolean tryLock(long timeoutSec) {
        // 获取线程标识
        String threadId = ID_PREFIX + Thread.currentThread().getId();
        Boolean success = stringRedisTemplate.opsForValue()
            .setIfAbsent(KEY_PREFIX + name, threadId, timeoutSec, TimeUnit.SECONDS);
        return Boolean.TRUE.equals(success);    //  避免空指针异常
    }

    // @Override
    // public void unlock() {
    //     String threadId = ID_PREFIX + Thread.currentThread().getId();
    //     String id = stringRedisTemplate.opsForValue().get(KEY_PREFIX + name);
    //     if (threadId.equals(id)) {
    //         // 判断后可能阻塞，要保证判断和事务的原子性，一起处理，使用lua脚本
    //         stringRedisTemplate.delete(KEY_PREFIX + name);
    //     }
    // }
    
    @Override
    public void unlock() {
        // 通过lua脚本释放锁，保证判断线程ID和释放锁的原子性
        stringRedisTemplate.execute(
            LUA_SCRIPT,
            Collections.singletonList(KEY_PREFIX + name),
            ID_PREFIX + Thread.currentThread().getId());
    }
}
