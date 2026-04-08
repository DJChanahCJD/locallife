package com.locallife.controller;

import javax.annotation.Resource;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.locallife.dto.Result;
import com.locallife.service.CacheService;

import lombok.extern.slf4j.Slf4j;

/**
 * 缓存监控控制器
 * 提供缓存统计信息和性能指标
 */
@Slf4j
@RestController
@RequestMapping("/cache")
public class CacheController {

    @Resource
    private CacheService cacheService;

    /**
     * 获取缓存统计信息
     * @return 缓存统计信息
     */
    @GetMapping("/stats")
    public Result getCacheStats() {
        try {
            String stats = cacheService.getCacheStats();
            log.info("获取缓存统计信息: {}", stats);
            return Result.ok(stats);
        } catch (Exception e) {
            log.error("获取缓存统计信息失败", e);
            return Result.fail("获取缓存统计信息失败");
        }
    }
}