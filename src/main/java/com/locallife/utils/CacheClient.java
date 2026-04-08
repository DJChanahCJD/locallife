package com.locallife.utils;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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

@Slf4j
@Component
public class CacheClient {
    // 缓存重建线程池
    private static final ExecutorService CACHE_REBUILD_EXECUTOR = Executors.newFixedThreadPool(10);
    
    @Resource
    private StringRedisTemplate stringRedisTemplate;

     // 本地缓存实例
     private final Cache<Object, Object> localCache;

     // 初始化Caffeine本地缓存
     public CacheClient(Cache<Object, Object> localCache) {
         this.localCache = localCache;
     }

    public void set(String key, Object value, Long time, TimeUnit unit) {
        localCache.put(key, value);
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), time, unit);
    }

    public void setWithLogicalExpire(String key, Object value, Long time, TimeUnit unit) {
        RedisData redisData = new RedisData();
        redisData.setData(value);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(unit.toSeconds(time))); 
        // 写入缓存
        localCache.put(key, value);
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), time, unit);
    }


    // 缓存预热
    public <R, ID> void warmupHotKey(String keyPrefix, ID id, Class<R> type,
            Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        R r1 = dbFallback.apply(id);
        if (r1 == null) {
            return;
        }
        this.setWithLogicalExpire(keyPrefix, r1, time, unit);
    }


    private boolean tryLock(String key) {
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", 10, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }

    private void unlock(String key) {
        stringRedisTemplate.delete(key);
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
     * 统一的缓存查询方法
     * @param keyPrefix 键前缀
     * @param id 主键
     * @param type 返回值类型
     * @param dbFallback 数据库查询函数
     * @param time 过期时间
     * @param unit 时间单位
     * @param isHotKey 是否是热点key
     */
    public <R, ID> R queryWithCache(
            String keyPrefix,
            ID id,
            Class<R> type,
            Function<ID, R> dbFallback,
            Long time,
            TimeUnit unit,
            boolean isHotKey) {
        String key = keyPrefix + id;


        String json = stringRedisTemplate.opsForValue().get(key);

        // 1. 缓存命中，需要判断是否是逻辑过期
        if (StrUtil.isNotBlank(json)) {
            if (isHotKey) {
                // 热点key使用逻辑过期
                RedisData redisData = JSONUtil.toBean(json, RedisData.class);
                R r = JSONUtil.toBean((JSONObject) redisData.getData(), type);
                LocalDateTime expireTime = redisData.getExpireTime();

                if (expireTime.isAfter(LocalDateTime.now())) {
                    // 未过期，直接返回
                    return r;
                }
                // 已过期，异步重建
                String lockKey = RedisConstants.LOCK_SHOP_KEY + id;
                boolean isLock = tryLock(lockKey);
                if (isLock) {
                    CACHE_REBUILD_EXECUTOR.submit(() -> {
                        try {
                            // 查询数据库
                            R r1 = dbFallback.apply(id);
                            // 写入缓存
                            this.setWithLogicalExpire(key, r1, time, unit);
                        } finally {
                            unlock(lockKey);
                        }
                    });
                }
                return r;
            }
            // 普通key直接返回
            return JSONUtil.toBean(json, type);
        }

        // 2. 缓存未命中，空值判断（解决缓存穿透）
        if (json != null) {
            return null;
        }

        // 3. 分布式锁（解决缓存击穿）
        String lockKey = RedisConstants.LOCK_SHOP_KEY + id;
        R r = null;
        try {
            boolean isLock = tryLock(lockKey);
            if (!isLock) {
                Thread.sleep(50);   //  阻塞等待重试
                return queryWithCache(keyPrefix, id, type, dbFallback, time, unit, isHotKey);
            }

            // 4. 查询数据库
            r = dbFallback.apply(id);
            if (r == null) {
                // 空值写入缓存
                stringRedisTemplate.opsForValue().set(key, "", RedisConstants.CACHE_NULL_TTL, TimeUnit.MINUTES);
                return null;
            }

            // 5. 写入缓存（带随机过期时间，解决缓存雪崩）
            long actualTime = RedisUtils.getTTLwithRandom(time);
            if (isHotKey) {
                // 热点key使用逻辑过期
                this.setWithLogicalExpire(key, r, actualTime, unit);
            } else {
                this.set(key, r, actualTime, unit);
            }
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            unlock(lockKey);
        }
        return r;
    }

    /**
     * 统一的多级缓存查询方法（支持 Caffeine + Redis）
     */
    public <R, ID> R queryWithCacheV2(
            String keyPrefix,
            ID id,
            Class<R> type,
            Function<ID, R> dbFallback,
            Long time,
            TimeUnit unit,
            boolean isHotKey) {

        String key = keyPrefix + id;

        // ======= ① L1：查询本地缓存 =======
        Object localValue = localCache.getIfPresent(key);
        if (localValue != null) {
            log.debug("L1命中: {}", key);
            return JSONUtil.toBean((JSONObject) JSONUtil.parse(localValue), type);
        }

        // ======= ② L2：查询Redis缓存 =======
        String redisJson = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(redisJson)) {
            log.debug("L2命中: {}", key);

            if (isHotKey) {
                // 热点Key逻辑过期机制
                RedisData redisData = JSONUtil.toBean(redisJson, RedisData.class);
                R r = JSONUtil.toBean((JSONObject) redisData.getData(), type);

                // 未过期：同步写回L1
                if (redisData.getExpireTime().isAfter(LocalDateTime.now())) {
                    localCache.put(key, JSONUtil.toJsonStr(r)); // 写回本地缓存
                    return r;
                }

                // 已过期：异步重建
                String lockKey = RedisConstants.LOCK_SHOP_KEY + id;
                boolean isLock = tryLock(lockKey);
                if (isLock) {
                    CACHE_REBUILD_EXECUTOR.submit(() -> {
                        try {
                            R r1 = dbFallback.apply(id);
                            this.setWithLogicalExpire(key, r1, time, unit);
                            localCache.put(key, JSONUtil.toJsonStr(r1)); // 同步更新L1
                        } finally {
                            unlock(lockKey);
                        }
                    });
                }
                // 返回旧值
                return r;
            } else {
                // 普通Key
                R r = JSONUtil.toBean(redisJson, type);
                localCache.put(key, redisJson); // 回填L1
                return r;
            }
        }

        // ======= ③ Redis中空字符串（缓存穿透保护） =======
        if (redisJson != null) {
            log.debug("L2空值缓存命中: {}", key);
            return null;
        }

        // ======= ④ L3：查询数据库（带互斥锁防击穿） =======
        String lockKey = RedisConstants.LOCK_SHOP_KEY + id;
        R r = null;
        try {
            boolean isLock = tryLock(lockKey);
            if (!isLock) {
                Thread.sleep(50);
                return queryWithCache(keyPrefix, id, type, dbFallback, time, unit, isHotKey);
            }

            r = dbFallback.apply(id);
            if (r == null) {
                // 缓存空值防穿透
                stringRedisTemplate.opsForValue()
                        .set(key, "", RedisConstants.CACHE_NULL_TTL, TimeUnit.MINUTES);
                return null;
            }

            // ======= ⑤ 写入缓存（L2+L1） =======
            long actualTime = RedisUtils.getTTLwithRandom(time);

            if (isHotKey) {
                this.setWithLogicalExpire(key, r, actualTime, unit);
            } else {
                this.set(key, r, actualTime, unit);
            }
            localCache.put(key, JSONUtil.toJsonStr(r)); // 同步写入L1

        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            unlock(lockKey);
        }
        return r;
    }

    // 解决缓存穿透问题（Redis存空值）
    @Deprecated
    public <R, ID> R queryWithPassThrough(String keyPrefix, ID id, Class<R> type,
            Function<ID, R> dbFallback, Long time, TimeUnit unit) {
            // 1. 从redis中查询商铺缓存
            String key = keyPrefix + id;
            String json = stringRedisTemplate.opsForValue().get(key);
            // 2. 判断是否存在
            if (StrUtil.isNotBlank(json)) { // 判断是否为空或空字符串
                // 3. 存在，直接返回
                return JSONUtil.toBean(json, type);
            }
            if (json != null) {   // 不为空，但为空字符串，说明缓存中存的是空值
                return null;
            }
            // 4. 不存在，根据id查询数据库
            R r = dbFallback.apply(id);
            // 5. 不存在，返回错误
            if (r == null) {
                // 将空值写入redis
                stringRedisTemplate.opsForValue().set(key, "", RedisConstants.CACHE_NULL_TTL, TimeUnit.MINUTES);
                return null;
            }
            // 6. 存在，写入redis
            this.set(key, r, time, unit);
            return r;
    }

    // 解决缓存击穿（互斥锁）
    @Deprecated
    public <R, ID> R queryWithMutex(String keyPrefix, String lockPrefix, ID id, Class<R> type,
            Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        String key = keyPrefix + id;
        String json = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(json)) {
            return JSONUtil.toBean(json, type);
        }
        if (json != null) {
            return null;
        }

        String lockKey = lockPrefix + id;
        R r = null;
        try {
            boolean isLock = tryLock(lockKey);
            if (!isLock) {
                Thread.sleep(50);
                return queryWithMutex(keyPrefix, lockPrefix, id, type, dbFallback, time, unit);
            }
            r = dbFallback.apply(id);
            if (r == null) {
                stringRedisTemplate.opsForValue().set(key, "", RedisConstants.CACHE_NULL_TTL, TimeUnit.MINUTES);
                return null;
            }
            this.set(key, r, time, unit);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            unlock(lockKey);
        }
        return r;
    }

    // 解决缓存击穿（逻辑过期）
    @Deprecated
    public <R, ID> R queryWithLogicalExpire(String keyPrefix, String lockPrefix, ID id, Class<R> type,
            Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        String key = keyPrefix + id;
        String json = stringRedisTemplate.opsForValue().get(key);
        // 未命中，说明不是热点key，直接返回null
        if (StrUtil.isBlank(json)) {
            return null;
        }
        // 命中，需要先把json反序列化为对象
        RedisData redisData = JSONUtil.toBean(json, RedisData.class);
        R r = JSONUtil.toBean((JSONObject) redisData.getData(), type);
        LocalDateTime expireTime = redisData.getExpireTime();

        // 未过期，直接返回
        if (expireTime.isAfter(LocalDateTime.now())) {
            return r;
        }
        // 已过期，尝试获取锁
        String lockKey = lockPrefix + id;
        boolean isLock = tryLock(lockKey);
        if (isLock) {
            // 成功获取锁后，开启独立线程执行缓存重建
            CACHE_REBUILD_EXECUTOR.submit(() -> {
                try {
                    // 查询数据库
                    R r1 = dbFallback.apply(id);
                    // 重建缓存
                    this.setWithLogicalExpire(key, r1, time, unit);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                } finally {
                    unlock(lockKey);
                }
            });
        }
        // 返回过期的旧数据
        return r;
    }
}
