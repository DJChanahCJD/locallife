package com.locallife.api.client;

import com.locallife.api.config.DefaultFeignConfig;
import com.locallife.api.dto.ItemDTO;
import com.locallife.api.dto.OrderDetailDTO;
import com.locallife.api.fallback.ItemClientFallback;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Collection;
import java.util.List;

/**
 * OpenFeign客户端
 *
 * @author
 * @date 2023/10/29 16:53
 */
@FeignClient(
        value = "item-service",
        configuration = DefaultFeignConfig.class,
        fallbackFactory = ItemClientFallback.class)    // 服务名，配置局部生效
public interface ItemClient {

    // 请求方式、请求路径、请求参数、返回值
    @GetMapping("/items")
    List<ItemDTO> queryItemByIds(@RequestParam("ids") Collection<Long> ids);

    @PutMapping("/items/stock/deduct")
    void deductStock(@RequestBody List<OrderDetailDTO> items);

    @GetMapping("/items/hi")
    String hi();
}
