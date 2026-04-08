package com.locallife.config;

import javax.annotation.Resource;

import com.locallife.utils.RefreshTokenInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.locallife.utils.LoginInterceptor;

@Configuration
public class MvcConfig implements WebMvcConfigurer {
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 不管什么路径，先刷新Token时间
        registry.addInterceptor(new RefreshTokenInterceptor(stringRedisTemplate)).order(0);
        registry.addInterceptor(new LoginInterceptor())
                .excludePathPatterns(
                "/user/code",
                "/user/login",
                "/blog/hot",
                "/shop/**",
                "/shop-type/**",
                "/**/**",   //  测试用，生产环境需要删除
                "/cache/stats",
                "/upload/**",   //  测试用，生产环境需要删除
                "/voucher/**"   //  测试用，生产环境需要删除
        ).order(1); //  然后再验证用户是否存在
    }

}
