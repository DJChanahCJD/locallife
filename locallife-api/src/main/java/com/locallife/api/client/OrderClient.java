package com.locallife.api.client;

import com.locallife.api.config.DefaultFeignConfig;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;

/**
 * OpenFeign客户端
 *
 * @author
 * @date 2023/10/29 16:53
 */
@FeignClient(value = "order-service", configuration = DefaultFeignConfig.class)    // 服务名，配置局部生效
public interface OrderClient {

    /**
     * 更新订单信息
     *
     * @param orderId 订单信息
     * @return void
     */
    @PutMapping("/{orderId}")
    void markOrderPaySuccess(@PathVariable("orderId") Long orderId);

    @GetMapping("/orders/hi")
    String hi();
}
