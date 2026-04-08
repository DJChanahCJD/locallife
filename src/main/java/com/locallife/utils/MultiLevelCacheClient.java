package com.locallife.utils;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

import javax.annotation.Resource;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.hutool.json.JSONObject;
import lombok.extern.slf4j.Slf4j;

/**
 * 多级缓存工具类（L1: Caffeine本地缓存, L2: Redis分布式缓存）
 * 提供高性能的缓存解决方案，减少对Redis的访问压力
 */
@Slf4j
@Component
public class MultiLevelCacheClient {
    // 缓存重建线程池
    private static final ExecutorService CACHE_REBUILD_EXECUTOR = Executors.newFixedThreadPool(10);
    
    // 本地缓存锁，防止本地缓存并发重建
    private static final ReentrantLock LOCAL_CACHE_LOCK = new ReentrantLock();
    
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    
    // 本地缓存实例
    private final Cache<Object, Object> localCache;

    public MultiLevelCacheClient(Cache<Object, Object> localCache) {
        // 初始化Caffeine本地缓存
        this.localCache = localCache;
    }

    /**
     * 设置缓存（同时设置本地缓存和Redis缓存）
     * @param key 缓存键
     * @param value 缓存值
     * @param time 过期时间
     * @param unit 时间单位
     */
    public void set(String key, Object value, Long time, TimeUnit unit) {
        try {
            // 1. 设置本地缓存
            localCache.put(key, value);
            
            // 2. 设置Redis缓存
            stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), time, unit);
            
            log.debug("设置多级缓存成功，key: {}", key);
        } catch (Exception e) {
            log.error("设置多级缓存失败，key: {}", key, e);
            throw e;
        }
    }

    /**
     * 设置带逻辑过期的缓存（同时设置本地缓存和Redis缓存）
     * @param key 缓存键
     * @param value 缓存值
     * @param time 过期时间
     * @param unit 时间单位
     */
    public void setWithLogicalExpire(String key, Object value, Long time, TimeUnit unit) {
        try {
            // 1. 设置本地缓存（带逻辑过期时间）
            RedisData redisData = new RedisData();
            redisData.setData(value);
            redisData.setExpireTime(LocalDateTime.now().plusSeconds(unit.toSeconds(time)));
            localCache.put(key, redisData);
            
            // 2. 设置Redis缓存（带逻辑过期时间）
            RedisData redisDataForRedis = new RedisData();
            redisDataForRedis.setData(value);
            redisDataForRedis.setExpireTime(LocalDateTime.now().plusSeconds(unit.toSeconds(time)));
            stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(redisDataForRedis));
            
            log.debug("设置带逻辑过期的多级缓存成功，key: {}", key);
        } catch (Exception e) {
            log.error("设置带逻辑过期的多级缓存失败，key: {}", key, e);
            throw e;
        }
    }

    /**
     * 多级缓存查询（先查本地缓存，再查Redis缓存）
     * @param keyPrefix 键前缀
     * @param id 主键
     * @param type 返回值类型
     * @param dbFallback 数据库查询函数
     * @param time 过期时间
     * @param unit 时间单位
     * @param isHotKey 是否是热点key
     * @return 缓存值
     */
    public <R, ID> R queryWithMultiLevelCache(
            String keyPrefix,
            ID id,
            Class<R> type,
            Function<ID, R> dbFallback,
            Long time,
            TimeUnit unit,
            boolean isHotKey) {
        String key = keyPrefix + id;
        
        // 1. 查询本地缓存（L1缓存）
        Object localValue = localCache.getIfPresent(key);
        if (localValue != null) {
            log.debug("本地缓存命中，key: {}", key);
            
            if (isHotKey) {
                // 热点key使用逻辑过期
                if (localValue instanceof RedisData) {
                    RedisData redisData = (RedisData) localValue;
                    R r = JSONUtil.toBean((JSONObject) redisData.getData(), type);
                    LocalDateTime expireTime = redisData.getExpireTime();
                    
                    if (expireTime.isAfter(LocalDateTime.now())) {
                        // 未过期，直接返回
                        return r;
                    }
                    // 已过期，异步重建
                    asyncRebuildCache(key, id, type, dbFallback, time, unit, isHotKey);
                    return r;
                }
            }
            // 普通key直接返回
            return JSONUtil.toBean(JSONUtil.toJsonStr(localValue), type);
        }
        
        // 2. 查询Redis缓存（L2缓存）
        String json = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(json)) {
            log.debug("Redis缓存命中，key: {}", key);
            
            R r;
            if (isHotKey) {
                // 热点key使用逻辑过期
                RedisData redisData = JSONUtil.toBean(json, RedisData.class);
                r = JSONUtil.toBean((JSONObject) redisData.getData(), type);
                LocalDateTime expireTime = redisData.getExpireTime();
                
                if (expireTime.isAfter(LocalDateTime.now())) {
                    // 未过期，更新本地缓存并返回
                    localCache.put(key, redisData);
                    return r;
                }
                // 已过期，异步重建
                asyncRebuildCache(key, id, type, dbFallback, time, unit, isHotKey);
                return r;
            } else {
                // 普通key直接返回，并更新本地缓存
                r = JSONUtil.toBean(json, type);
                localCache.put(key, r);
                return r;
            }
        }
        
        // 3. 缓存未命中，空值判断（解决缓存穿透）
        if (json != null) {
            return null;
        }

        // 4. 分布式锁（解决缓存击穿）
        String lockKey = RedisConstants.LOCK_SHOP_KEY + id;

        asyncRebuildCache(key, id, type, dbFallback, time, unit, isHotKey);
        R r = null;
        try {
            boolean isLock = tryLock(lockKey);
            if (!isLock) {
                Thread.sleep(50); // 阻塞等待重试
                return queryWithMultiLevelCache(keyPrefix, id, type, dbFallback, time, unit, isHotKey);
            }
            
            // 5. 查询数据库
            r = dbFallback.apply(id);
            if (r == null) {
                // 空值写入缓存
                stringRedisTemplate.opsForValue().set(key, "", RedisConstants.CACHE_NULL_TTL, TimeUnit.MINUTES);
                return null;
            }
            
            // 6. 写入缓存（带随机过期时间，解决缓存雪崩）
            long actualTime = RedisUtils.getTTLwithRandom(time);
            if (isHotKey) {
                // 热点key使用逻辑过期
                setWithLogicalExpire(key, r, actualTime, unit);
            } else {
                set(key, r, actualTime, unit);
            }
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            unlock(lockKey);
        }
        return r;
    }
    
    /**
     * 异步重建缓存
     * @param key 缓存键
     * @param id 主键
     * @param type 返回值类型
     * @param dbFallback 数据库查询函数
     * @param time 过期时间
     * @param unit 时间单位
     * @param isHotKey 是否是热点key
     */
    private <R, ID> void asyncRebuildCache(String key, ID id, Class<R> type,
            Function<ID, R> dbFallback, Long time, TimeUnit unit, boolean isHotKey) {
        String lockKey = RedisConstants.LOCK_SHOP_KEY + id;
        boolean isLock = tryLock(lockKey);
        if (isLock) {
            CACHE_REBUILD_EXECUTOR.submit(() -> {
                try {
                    // 查询数据库
                    R r1 = dbFallback.apply(id);
                    // 重建缓存
                    if (isHotKey) {
                        setWithLogicalExpire(key, r1, time, unit);
                    } else {
                        set(key, r1, time, unit);
                    }
                    log.debug("异步重建缓存成功，key: {}", key);
                } catch (Exception e) {
                    log.error("异步重建缓存失败，key: {}", key, e);
                } finally {
                    unlock(lockKey);
                }
            });
        }
    }

    /**
     * 删除缓存（同时删除本地缓存和Redis缓存）
     * @param key 缓存键
     */
    public void delete(String key) {
        try {
            // 1. 删除本地缓存
            localCache.invalidate(key);
            
            // 2. 删除Redis缓存
            stringRedisTemplate.delete(key);
            
            log.debug("删除多级缓存成功，key: {}", key);
        } catch (Exception e) {
            log.error("删除多级缓存失败，key: {}", key, e);
            throw e;
        }
    }

    /**
     * 获取本地缓存统计信息
     * @return 缓存统计信息
     */
    public String getCacheStats() {
        return localCache.stats().toString();
    }

    /**
     * 尝试获取分布式锁
     * @param key 锁键
     * @return 是否获取成功
     */
    private boolean tryLock(String key) {
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", 10, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }
    
    /**
     * 释放分布式锁
     * @param key 锁键
     */
    private void unlock(String key) {
        stringRedisTemplate.delete(key);
    }
}