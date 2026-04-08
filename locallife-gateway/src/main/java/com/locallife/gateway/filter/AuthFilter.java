package com.locallife.gateway.filter;

import com.locallife.common.config.AuthProperties;
import com.locallife.common.exception.UnauthorizedException;
import com.locallife.common.utils.CommonConstants;
import com.locallife.common.utils.JwtTool;
import lombok.RequiredArgsConstructor;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;


// 全局过滤器
@Component
@RequiredArgsConstructor
public class AuthFilter implements GlobalFilter, Ordered {

    private final AuthProperties authProperties;

    private final JwtTool jwtTool;

    private final AntPathMatcher antPathMatcher = new AntPathMatcher();

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        // 1. 获取请求头
        ServerHttpRequest request = exchange.getRequest();
        HttpHeaders headers = request.getHeaders();

        // 2. 判断是否需要拦截
        if (isExcludePath(request.getPath().toString())) {
            // 如果不需要拦截，直接放行
            return chain.filter(exchange);
        }

        // 3. 拦截后，获取请求头中的token
        String token = headers.getFirst("Authorization");

        // 4. 解析token
        Long userId = null;
        try {
            userId = jwtTool.parseToken(token);
        } catch (UnauthorizedException e) {
            // 5. 如果不存在，拦截请求，返回401，直接返回
            ServerHttpResponse response = exchange.getResponse();
            response.setStatusCode(org.springframework.http.HttpStatus.UNAUTHORIZED);
            return response.setComplete();
        }

        // 5. 如果存在，将userInfo 存入exchange中
        String userInfo = userId.toString();
        ServerWebExchange ex = exchange.mutate()
                .request(b -> b.header(CommonConstants.USER_ID, userInfo))
                .build();

        // 6.将exchange信息传递给下一个filter
        return chain.filter(ex);
    }

    private boolean isExcludePath(String path) {
        for (String pattern : authProperties.getExcludePaths()) {
            if (antPathMatcher.match(pattern, path)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 返回执行顺序，确保JWT校验优先执行
     *
     * @return
     */
    @Override
    public int getOrder() {
        return 0;   // 最高优先级
    }
}

