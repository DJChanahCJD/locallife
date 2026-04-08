package com.locallife.config;

import java.util.concurrent.TimeUnit;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.github.benmanes.caffeine.cache.LoadingCache;

/**
 * 缓存配置类
 * 配置Caffeine本地缓存和Spring Cache
 */
@Configuration
public class CacheConfig {

    /**
     * 配置Caffeine缓存构建器
     * @return Caffeine缓存构建器
     */
    @Bean
    Cache<Object, Object> caffeineCache() {
        return Caffeine.newBuilder()
                // 初始容量
                .initialCapacity(100)
                // 最大容量
                .maximumSize(1000)
                // 写入后过期时间（2分钟，尽可能小于Redis的TTL）
                .expireAfterWrite(2, TimeUnit.MINUTES)
                // 记录缓存命中率等统计信息
                .recordStats()
                .build();
    }
}