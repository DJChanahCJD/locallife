package com.locallife.api.config;

import com.locallife.api.fallback.ItemClientFallback;
import com.locallife.common.utils.UserContext;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.springframework.context.annotation.Bean;

import feign.Logger;

/**
 * OpenFeign默认配置
 *
 * @author DJChan
 */
public class DefaultFeignConfig {

    // 设置Feign日志级别为FULL
    // 记录所有请求和响应的明细，包括头信息、请求体、元数据。
    @Bean
    public Logger.Level feignLoggerLevel() {
        return Logger.Level.FULL;
    }

    // 定义一个匿名类，作为请求拦截器，在请求头加上用户信息userId
    @Bean
    public RequestInterceptor feignUserIdRequestInterceptor() {
        return new RequestInterceptor() {
            @Override
            public void apply(RequestTemplate requestTemplate) {
                // 1. 从UserContext中获取userId（需要依赖common模块）
                Long userId = UserContext.getUser();
                if (userId != null) {
                    requestTemplate.header("userId", userId.toString());
                }
            }
        };
    }

    @Bean
    public ItemClientFallback itemClientFallback() {
        return new ItemClientFallback();
    }

}
