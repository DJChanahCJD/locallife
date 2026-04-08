package com.locallife.service;

import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import javax.annotation.Resource;

import org.springframework.stereotype.Service;

import com.locallife.utils.MultiLevelCacheClient;

/**
 * 缓存服务类
 * 封装常用的缓存操作，提供更简洁的API
 */
@Service
public class CacheService {
    
    @Resource
    private MultiLevelCacheClient multiLevelCacheClient;

    /**
     * 设置普通缓存
     * @param key 缓存键
     * @param value 缓存值
     * @param timeout 过期时间（秒）
     */
    public void set(String key, Object value, long timeout) {
        multiLevelCacheClient.set(key, value, timeout, TimeUnit.SECONDS);
    }

    /**
     * 设置热点缓存（带逻辑过期）
     * @param key 缓存键
     * @param value 缓存值
     * @param timeout 过期时间（秒）
     */
    public void setHot(String key, Object value, long timeout) {
        multiLevelCacheClient.setWithLogicalExpire(key, value, timeout, TimeUnit.SECONDS);
    }

    /**
     * 查询缓存
     * @param keyPrefix 键前缀
     * @param id 主键
     * @param type 返回值类型
     * @param dbFallback 数据库查询函数
     * @param timeout 过期时间（秒）
     * @return 缓存值
     */
    public <R, ID> R query(String keyPrefix, ID id, Class<R> type, Function<ID, R> dbFallback, long timeout) {
        return multiLevelCacheClient.queryWithMultiLevelCache(keyPrefix, id, type, dbFallback, timeout, TimeUnit.SECONDS, false);
    }

    /**
     * 查询热点缓存
     * @param keyPrefix 键前缀
     * @param id 主键
     * @param type 返回值类型
     * @param dbFallback 数据库查询函数
     * @param timeout 过期时间（秒）
     * @return 缓存值
     */
    public <R, ID> R queryHot(String keyPrefix, ID id, Class<R> type, Function<ID, R> dbFallback, long timeout) {
        return multiLevelCacheClient.queryWithMultiLevelCache(keyPrefix, id, type, dbFallback, timeout, TimeUnit.SECONDS, true);
    }

    /**
     * 删除缓存
     * @param key 缓存键
     */
    public void delete(String key) {
        multiLevelCacheClient.delete(key);
    }

    /**
     * 获取缓存统计信息
     * @return 缓存统计信息
     */
    public String getCacheStats() {
        return multiLevelCacheClient.getCacheStats();
    }
}